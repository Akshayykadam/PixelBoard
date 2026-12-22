package com.akshaykadam.pixelboard.extension.ocr;

import org.junit.Assert;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public final class PpOcrEngineTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    @Test
    public void recognizeReturnsEmptyDocumentWhenDetectorFindsNoBoxes() throws Exception {
        TestModelHarness harness = createModelHarness();
        RecordingStubBackend backend = new RecordingStubBackend(
                new float[320 * 256],
                new float[0][0]);

        PpOcrEngine engine = new PpOcrEngine(harness.manager, backend);
        try {
            OcrResult.OcrDocument doc = engine.recognize(
                    new int[320 * 240], 320, 240, OcrScript.CYRILLIC, null);

            Assert.assertTrue(doc.isEmpty());
            Assert.assertEquals(1, backend.detectorCalls);
            Assert.assertEquals(0, backend.recognizerCalls);
        } finally {
            engine.close();
        }
        Assert.assertTrue(backend.closed);
    }

    @Test
    public void recognizeRunsEndToEndCyrillicDetectionRecognitionAndReportsProgress()
            throws Exception {
        TestModelHarness harness = createModelHarness();

        int imgW = 320;
        int imgH = 256;
        float[] probMap = new float[imgW * imgH];
        for (int y = 40; y < 60; y++) {
            for (int x = 30; x < 230; x++) {
                probMap[y * imgW + x] = 0.95f;
            }
        }

        // Dict from CYRILLIC yaml: ["", "П", "р", "и", "в", "е", "т", "м", " ", " "]
        // Emit "Привет мир"
        int[] classes = new int[] { 0, 1, 2, 3, 4, 5, 6, 8, 7, 3, 2, 0 };
        float[][] recLogits = new float[classes.length][10];
        for (int t = 0; t < classes.length; t++) {
            recLogits[t][classes[t]] = 12.0f;
        }

        RecordingStubBackend backend = new RecordingStubBackend(probMap, recLogits);
        PpOcrEngine engine = new PpOcrEngine(harness.manager, backend);

        List<String> progressEvents = new ArrayList<String>();
        try {
            OcrResult.OcrDocument doc = engine.recognize(
                    new int[imgW * imgH],
                    imgW,
                    imgH,
                    OcrScript.CYRILLIC,
                    new GboardOcrModelManager.ProgressCallback() {
                        @Override
                        public void onProgress(String modelKey, int percent) {
                            progressEvents.add(modelKey + ":" + percent);
                        }
                    });

            Assert.assertFalse(progressEvents.isEmpty());
            Assert.assertEquals(1, backend.detectorCalls);
            Assert.assertEquals(1, backend.recognizerCalls);
            Assert.assertEquals(imgW, backend.lastDetectorWidth);
            Assert.assertEquals(imgH, backend.lastDetectorHeight);
            Assert.assertEquals(48, backend.lastRecognizerHeight);
            Assert.assertTrue(backend.lastRecognizerWidth >= 16);
            Assert.assertEquals("det", backend.lastDetectorFile.getParentFile().getName());
            Assert.assertEquals("cyrillic", backend.lastRecognizerFile.getParentFile().getName());

            Assert.assertFalse(doc.isEmpty());
            Assert.assertEquals("Привет мир", doc.fullText());
            Assert.assertEquals(1, doc.blocks.size());

            OcrResult.OcrBlock block = doc.blocks.get(0);
            Assert.assertEquals(1, block.lines.size());

            OcrResult.OcrLine line = block.lines.get(0);
            Assert.assertEquals("Привет мир", line.text);
            Assert.assertEquals(2, line.words.size());
            Assert.assertEquals("Привет", line.words.get(0).text);
            Assert.assertEquals("мир", line.words.get(1).text);
            Assert.assertTrue(line.words.get(0).bounds.right <= line.words.get(1).bounds.left);
        } finally {
            engine.close();
        }
        Assert.assertTrue(backend.closed);
    }

    @Test
    public void recognizeLoadsNewDictionaryWhenSwitchingScript() throws Exception {
        TestModelHarness harness = createModelHarness();

        int imgW = 160;
        int imgH = 128;
        float[] probMap = new float[imgW * imgH];
        for (int y = 30; y < 50; y++) {
            for (int x = 20; x < 120; x++) {
                probMap[y * imgW + x] = 0.90f;
            }
        }

        // Script 1 (CYRILLIC): class 1 = 'П', Script 2 (EN): class 1 = 'A'
        float[][] logits = new float[3][10];
        logits[1][1] = 10.0f;

        RecordingStubBackend backend = new RecordingStubBackend(probMap, logits);
        PpOcrEngine engine = new PpOcrEngine(harness.manager, backend);
        try {
            OcrResult.OcrDocument cyrDoc = engine.recognize(
                    new int[imgW * imgH], imgW, imgH, OcrScript.CYRILLIC, null);
            Assert.assertEquals("П", cyrDoc.fullText());

            OcrResult.OcrDocument enDoc = engine.recognize(
                    new int[imgW * imgH], imgW, imgH, OcrScript.EN, null);
            Assert.assertEquals("A", enDoc.fullText());
            Assert.assertEquals("en", backend.lastRecognizerFile.getParentFile().getName());
        } finally {
            engine.close();
        }
    }

    @Test
    public void recognizeResolvesAutoScriptAndReturnsEmptyWhenRecognizerEmitsOnlyBlanks()
            throws Exception {
        java.util.Locale previous = java.util.Locale.getDefault();
        try {
            java.util.Locale.setDefault(java.util.Locale.US);
            TestModelHarness harness = createModelHarness();

            int imgW = 160;
            int imgH = 128;
            float[] probMap = new float[imgW * imgH];
            for (int y = 30; y < 50; y++) {
                for (int x = 20; x < 120; x++) {
                    probMap[y * imgW + x] = 0.90f;
                }
            }

            // Only CTC blank class 0 across all timesteps -> decoded line is null -> empty document.
            float[][] blankLogits = new float[6][4];
            for (int t = 0; t < blankLogits.length; t++) {
                blankLogits[t][0] = 5.0f;
            }

            RecordingStubBackend backend = new RecordingStubBackend(probMap, blankLogits);
            PpOcrEngine engine = new PpOcrEngine(harness.manager, backend);
            try {
                OcrResult.OcrDocument doc = engine.recognize(
                        new int[imgW * imgH], imgW, imgH, OcrScript.AUTO, null);
                Assert.assertTrue(doc.isEmpty());
                Assert.assertEquals(1, backend.recognizerCalls);
                Assert.assertEquals("en", backend.lastRecognizerFile.getParentFile().getName());
            } finally {
                engine.close();
            }
        } finally {
            java.util.Locale.setDefault(previous);
        }
    }

    private TestModelHarness createModelHarness() throws Exception {
        byte[] detBytes = "stub-det-onnx".getBytes(StandardCharsets.UTF_8);
        byte[] cyrBytes = "stub-cyr-onnx".getBytes(StandardCharsets.UTF_8);
        byte[] enBytes = "stub-en-onnx".getBytes(StandardCharsets.UTF_8);
        byte[] cyrYml = (""
                + "PostProcess:\n"
                + "  character_dict:\n"
                + "    - П\n"
                + "    - р\n"
                + "    - и\n"
                + "    - в\n"
                + "    - е\n"
                + "    - т\n"
                + "    - м\n"
                + "    - ' '\n").getBytes(StandardCharsets.UTF_8);
        byte[] enYml = (""
                + "PostProcess:\n"
                + "  character_dict:\n"
                + "    - A\n"
                + "    - B\n").getBytes(StandardCharsets.UTF_8);

        final OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                "det", "test/det", detBytes.length, sha256Hex(detBytes), false);
        final OcrScript.ModelSpec cyrSpec = new OcrScript.ModelSpec(
                "cyrillic", "test/cyr", cyrBytes.length, sha256Hex(cyrBytes), true);
        final OcrScript.ModelSpec enSpec = new OcrScript.ModelSpec(
                "en", "test/en", enBytes.length, sha256Hex(enBytes), true);

        final Map<String, byte[]> payloads = new HashMap<String, byte[]>();
        payloads.put(detSpec.onnxUrl(), detBytes);
        payloads.put(cyrSpec.onnxUrl(), cyrBytes);
        payloads.put(cyrSpec.ymlUrl(), cyrYml);
        payloads.put(enSpec.onnxUrl(), enBytes);
        payloads.put(enSpec.ymlUrl(), enYml);

        GboardOcrModelManager manager = new GboardOcrModelManager(
                tempFolder.newFolder("engine_models"),
                new GboardOcrModelManager.HttpFetcher() {
                    @Override
                    public void downloadTo(
                            String url,
                            OutputStream out,
                            GboardOcrModelManager.ProgressCallback progress) throws IOException {
                        byte[] data = payloads.get(url);
                        if (data == null) {
                            throw new IOException("Unexpected URL: " + url);
                        }
                        if (progress != null) {
                            progress.onProgress("", 100);
                        }
                        out.write(data);
                    }
                },
                new GboardOcrModelManager.SpecResolver() {
                    @Override
                    public OcrScript.ModelSpec detector() {
                        return detSpec;
                    }

                    @Override
                    public OcrScript.ModelSpec recognizer(OcrScript script) {
                        if (script == OcrScript.CYRILLIC) {
                            return cyrSpec;
                        }
                        if (script == OcrScript.EN) {
                            return enSpec;
                        }
                        return script.modelSpec();
                    }
                });
        return new TestModelHarness(manager);
    }

    private static String sha256Hex(byte[] bytes) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(bytes);
        StringBuilder sb = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            sb.append(Character.forDigit((b >> 4) & 0xF, 16));
            sb.append(Character.forDigit(b & 0xF, 16));
        }
        return sb.toString();
    }

    private static final class TestModelHarness {
        final GboardOcrModelManager manager;

        TestModelHarness(GboardOcrModelManager manager) {
            this.manager = manager;
        }
    }

    private static final class RecordingStubBackend implements OcrInferenceBackend {
        private final float[] probMap;
        private final float[][] recLogits;
        int detectorCalls;
        int recognizerCalls;
        int lastDetectorWidth;
        int lastDetectorHeight;
        int lastRecognizerWidth;
        int lastRecognizerHeight;
        File lastDetectorFile;
        File lastRecognizerFile;
        boolean closed;

        RecordingStubBackend(float[] probMap, float[][] recLogits) {
            this.probMap = probMap;
            this.recLogits = recLogits;
        }

        @Override
        public float[] runDetector(File modelFile, float[] chwInput, int width, int height) {
            detectorCalls++;
            lastDetectorFile = modelFile;
            lastDetectorWidth = width;
            lastDetectorHeight = height;
            Assert.assertEquals(3 * width * height, chwInput.length);
            return Arrays.copyOf(probMap, probMap.length);
        }

        @Override
        public float[][] runRecognizer(File modelFile, float[] chwInput, int width, int height) {
            recognizerCalls++;
            lastRecognizerFile = modelFile;
            lastRecognizerWidth = width;
            lastRecognizerHeight = height;
            Assert.assertEquals(3 * width * height, chwInput.length);
            return recLogits;
        }

        @Override
        public void close() {
            closed = true;
        }
    }
}
