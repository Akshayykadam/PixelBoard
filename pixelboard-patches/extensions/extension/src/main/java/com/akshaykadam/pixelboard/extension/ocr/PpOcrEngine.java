package com.akshaykadam.pixelboard.extension.ocr;

import java.io.Closeable;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Offline PP-OCRv5 detection and CTC text recognition engine backed by ONNX Runtime.
 */
public final class PpOcrEngine implements Closeable {
    private final GboardOcrModelManager modelManager;
    private final OcrInferenceBackend backend;
    private final Object dictLock = new Object();
    private String cachedYmlPath;
    private long cachedYmlLastModified = -1L;
    private List<String> cachedDictionary;

    public PpOcrEngine(GboardOcrModelManager modelManager) {
        this(modelManager, new OrtOcrBackend());
    }

    public PpOcrEngine(GboardOcrModelManager modelManager, OcrInferenceBackend backend) {
        if (modelManager == null) {
            throw new IllegalArgumentException("modelManager must not be null");
        }
        if (backend == null) {
            throw new IllegalArgumentException("backend must not be null");
        }
        this.modelManager = modelManager;
        this.backend = backend;
    }

    public OcrResult.OcrDocument recognize(
            int[] argbPixels,
            int width,
            int height,
            OcrScript script,
            GboardOcrModelManager.ProgressCallback progress) throws Exception {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "Image dimensions must be positive: " + width + "x" + height);
        }
        long expectedPixels = (long) width * (long) height;
        if (argbPixels == null || argbPixels.length < expectedPixels) {
            throw new IllegalArgumentException(
                    "argbPixels buffer too small for " + width + "x" + height);
        }

        OcrScript resolvedScript = resolveConcreteScript(script);
        String language = resolvedScript.modelSpec() != null
                ? resolvedScript.modelSpec().key
                : resolvedScript.wireValue();

        GboardOcrModelManager.ModelFiles modelFiles =
                modelManager.ensureModelsReady(resolvedScript, progress);
        List<String> dictionary = loadDictionary(modelFiles.recognizerYml);

        PpOcrPrePostProcessor.DetectorInput detInput =
                PpOcrPrePostProcessor.prepareDetectorInput(argbPixels, width, height);
        float[] probMap = backend.runDetector(
                modelFiles.detectorOnnx,
                detInput.tensor,
                detInput.detWidth,
                detInput.detHeight);

        List<OcrResult.RectBox> lineBoxes = PpOcrPrePostProcessor.extractTextBoxes(
                probMap,
                detInput.detWidth,
                detInput.detHeight,
                width,
                height);
        if (lineBoxes.isEmpty()) {
            return OcrResult.OcrDocument.empty();
        }

        List<OcrResult.OcrLine> lines = new ArrayList<OcrResult.OcrLine>(lineBoxes.size());
        for (OcrResult.RectBox lineBox : lineBoxes) {
            PpOcrPrePostProcessor.RecognizerInput recInput =
                    PpOcrPrePostProcessor.prepareRecognizerInput(argbPixels, width, height, lineBox);
            float[][] logits = backend.runRecognizer(
                    modelFiles.recognizerOnnx,
                    recInput.tensor,
                    recInput.width,
                    recInput.height);
            OcrResult.OcrLine line = PpOcrPrePostProcessor.decodeCtcWithWords(
                    logits,
                    dictionary,
                    lineBox,
                    language);
            if (line != null) {
                lines.add(line);
            }
        }

        return PpOcrPrePostProcessor.groupLinesIntoDocument(lines);
    }

    @Override
    public void close() {
        backend.close();
        synchronized (dictLock) {
            cachedYmlPath = null;
            cachedYmlLastModified = -1L;
            cachedDictionary = null;
        }
    }

    private List<String> loadDictionary(File ymlFile) throws IOException {
        if (ymlFile == null || !ymlFile.isFile()) {
            throw new IOException("Recognizer YAML dictionary file is missing");
        }
        String path = ymlFile.getAbsolutePath();
        long lastModified = ymlFile.lastModified();
        synchronized (dictLock) {
            if (cachedDictionary != null
                    && path.equals(cachedYmlPath)
                    && lastModified == cachedYmlLastModified) {
                return cachedDictionary;
            }
        }

        List<String> parsed;
        try (InputStream stream = new FileInputStream(ymlFile)) {
            parsed = PpOcrDictParser.parseCtcDictionary(stream);
        }

        synchronized (dictLock) {
            cachedYmlPath = path;
            cachedYmlLastModified = lastModified;
            cachedDictionary = parsed;
        }
        return parsed;
    }

    private static OcrScript resolveConcreteScript(OcrScript script) {
        if (script == null || script == OcrScript.AUTO || script.modelSpec() == null) {
            return OcrScript.resolveFromLanguageTag(null);
        }
        return script;
    }
}
