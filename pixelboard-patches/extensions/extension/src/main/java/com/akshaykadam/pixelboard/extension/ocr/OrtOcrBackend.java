package com.akshaykadam.pixelboard.extension.ocr;

import java.io.File;
import java.io.FileNotFoundException;
import java.nio.FloatBuffer;
import java.util.Collections;
import java.util.Map;
import java.util.Set;

import ai.onnxruntime.OnnxTensor;
import ai.onnxruntime.OnnxValue;
import ai.onnxruntime.OrtEnvironment;
import ai.onnxruntime.OrtException;
import ai.onnxruntime.OrtSession;
import ai.onnxruntime.TensorInfo;

/**
 * ONNX Runtime inference backend caching the detector session and active script recognizer session.
 */
public final class OrtOcrBackend implements OcrInferenceBackend {
    private static final String FALLBACK_INPUT_NAME = "x";
    private static final String FALLBACK_OUTPUT_NAME = "fetch_name_0";
    private static final int MAX_INTRA_OP_THREADS = 4;

    private final Object sessionLock = new Object();
    private final SessionSlot detectorSlot = new SessionSlot();
    private final SessionSlot recognizerSlot = new SessionSlot();
    private OrtEnvironment environment;

    @Override
    public float[] runDetector(File modelFile, float[] chwInput, int width, int height)
            throws Exception {
        final int expected = width * height;
        return executeModel(
                detectorSlot,
                modelFile,
                chwInput,
                width,
                height,
                new OutputReader<float[]>() {
                    @Override
                    public float[] read(OnnxTensor outputTensor) {
                        FloatBuffer buffer = outputTensor.getFloatBuffer();
                        if (buffer == null) {
                            throw new IllegalStateException(
                                    "Detector output tensor is not floating-point");
                        }
                        int count = buffer.remaining();
                        if (count < expected) {
                            throw new IllegalStateException(
                                    "Detector output size " + count + " is smaller than "
                                            + expected);
                        }
                        float[] probMap = new float[count];
                        buffer.get(probMap);
                        return probMap;
                    }
                });
    }

    @Override
    public float[][] runRecognizer(File modelFile, float[] chwInput, int width, int height)
            throws Exception {
        return executeModel(
                recognizerSlot,
                modelFile,
                chwInput,
                width,
                height,
                new OutputReader<float[][]>() {
                    @Override
                    public float[][] read(OnnxTensor outputTensor) throws OrtException {
                        TensorInfo info = outputTensor.getInfo();
                        long[] outShape = info.getShape();
                        int timeSteps;
                        int numClasses;
                        if (outShape.length == 3) {
                            timeSteps = (int) outShape[1];
                            numClasses = (int) outShape[2];
                        } else if (outShape.length == 2) {
                            timeSteps = (int) outShape[0];
                            numClasses = (int) outShape[1];
                        } else {
                            throw new IllegalStateException(
                                    "Unexpected recognizer output rank: " + outShape.length);
                        }
                        if (timeSteps <= 0 || numClasses <= 0) {
                            return new float[0][0];
                        }

                        FloatBuffer buffer = outputTensor.getFloatBuffer();
                        if (buffer == null) {
                            throw new IllegalStateException(
                                    "Recognizer output tensor is not floating-point");
                        }
                        int required = timeSteps * numClasses;
                        if (buffer.remaining() < required) {
                            throw new IllegalStateException(
                                    "Recognizer output size " + buffer.remaining()
                                            + " is smaller than " + required);
                        }

                        float[][] logits = new float[timeSteps][numClasses];
                        for (int t = 0; t < timeSteps; t++) {
                            buffer.get(logits[t]);
                        }
                        return logits;
                    }
                });
    }

    @Override
    public void close() {
        synchronized (sessionLock) {
            detectorSlot.close();
            recognizerSlot.close();
            environment = null;
        }
    }

    private <T> T executeModel(
            SessionSlot slot,
            File modelFile,
            float[] chwInput,
            int width,
            int height,
            OutputReader<T> reader) throws Exception {
        validateInputs(modelFile, chwInput, width, height);
        String path = modelFile.getAbsolutePath();

        synchronized (sessionLock) {
            OrtEnvironment env = getOrCreateEnvironment();
            if (slot.session == null || !path.equals(slot.modelPath)) {
                slot.close();
                slot.session = createSession(env, path);
                slot.modelPath = path;
            }

            String inputName = resolveFirstName(slot.session.getInputNames(), FALLBACK_INPUT_NAME);
            Set<String> sessionOutputs = slot.session.getOutputNames();
            String outputName = resolveFirstName(sessionOutputs, FALLBACK_OUTPUT_NAME);
            long[] shape = new long[] { 1L, 3L, height, width };

            try (OnnxTensor inputTensor = OnnxTensor.createTensor(
                    env, FloatBuffer.wrap(chwInput), shape);
                 OrtSession.Result result = runSession(
                         slot.session, inputName, inputTensor, sessionOutputs, outputName)) {
                return reader.read(findOutputTensor(result, outputName));
            }
        }
    }

    private OrtEnvironment getOrCreateEnvironment() {
        if (environment == null) {
            environment = OrtEnvironment.getEnvironment();
        }
        return environment;
    }

    private static OrtSession createSession(OrtEnvironment env, String modelPath)
            throws OrtException {
        try (OrtSession.SessionOptions options = new OrtSession.SessionOptions()) {
            int cpus = Runtime.getRuntime().availableProcessors();
            int threads = Math.max(1, Math.min(MAX_INTRA_OP_THREADS, cpus / 2));
            options.setIntraOpNumThreads(threads);
            options.setOptimizationLevel(OrtSession.SessionOptions.OptLevel.ALL_OPT);
            return env.createSession(modelPath, options);
        }
    }

    private static OrtSession.Result runSession(
            OrtSession session,
            String inputName,
            OnnxTensor inputTensor,
            Set<String> sessionOutputs,
            String outputName) throws OrtException {
        Map<String, OnnxTensor> inputs = Collections.singletonMap(inputName, inputTensor);
        if (sessionOutputs != null && !sessionOutputs.isEmpty()) {
            return session.run(inputs, Collections.singleton(outputName));
        }
        return session.run(inputs);
    }

    private static OnnxTensor findOutputTensor(OrtSession.Result result, String outputName) {
        OnnxValue matched = null;
        for (Map.Entry<String, OnnxValue> entry : result) {
            if (outputName.equals(entry.getKey())) {
                matched = entry.getValue();
                break;
            }
        }
        if (matched == null && result.size() > 0) {
            matched = result.get(0);
        }
        if (!(matched instanceof OnnxTensor)) {
            throw new IllegalStateException("ONNX output is missing or not an OnnxTensor");
        }
        return (OnnxTensor) matched;
    }

    private static String resolveFirstName(Set<String> names, String fallback) {
        if (names != null && !names.isEmpty()) {
            String first = names.iterator().next();
            if (first != null && !first.isEmpty()) {
                return first;
            }
        }
        return fallback;
    }

    private static void validateInputs(
            File modelFile,
            float[] chwInput,
            int width,
            int height) throws FileNotFoundException {
        if (modelFile == null || !modelFile.isFile()) {
            throw new FileNotFoundException(
                    "ONNX model file does not exist: "
                            + (modelFile == null ? "null" : modelFile.getAbsolutePath()));
        }
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "Tensor dimensions must be positive: " + width + "x" + height);
        }
        long expected = 3L * (long) width * (long) height;
        if (chwInput == null || chwInput.length != expected) {
            throw new IllegalArgumentException(
                    "chwInput length must equal " + expected);
        }
    }

    private static void closeQuietly(OrtSession session) {
        if (session != null) {
            try {
                session.close();
            } catch (Exception ignored) {
            }
        }
    }

    private interface OutputReader<T> {
        T read(OnnxTensor outputTensor) throws Exception;
    }

    private static final class SessionSlot {
        OrtSession session;
        String modelPath;

        void close() {
            closeQuietly(session);
            session = null;
            modelPath = null;
        }
    }
}
