package com.akshaykadam.pixelboard.extension.ocr;

/**
 * Checked exception raised when cloud or on-device OCR execution fails.
 */
public class OcrException extends Exception {
    public OcrException(String message) {
        super(message);
    }

    public OcrException(String message, Throwable cause) {
        super(message, cause);
    }
}
