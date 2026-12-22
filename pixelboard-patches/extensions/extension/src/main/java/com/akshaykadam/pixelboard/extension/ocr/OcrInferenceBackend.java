package com.akshaykadam.pixelboard.extension.ocr;

import java.io.Closeable;
import java.io.File;

/**
 * Tensor inference contract decoupling PP-OCRv5 preprocessing/orchestration from ONNX Runtime.
 */
public interface OcrInferenceBackend extends Closeable {
    float[] runDetector(File modelFile, float[] chwInput, int width, int height) throws Exception;

    float[][] runRecognizer(File modelFile, float[] chwInput, int width, int height) throws Exception;

    @Override
    void close();
}
