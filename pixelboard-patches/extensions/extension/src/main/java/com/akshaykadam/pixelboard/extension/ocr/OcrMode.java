package com.akshaykadam.pixelboard.extension.ocr;

import java.util.Locale;

/**
 * OCR engine mode selected for Gboard Scan Text recognition.
 */
public enum OcrMode {
    OFFLINE_PPOCR("offline_ppocr"),
    CLOUD_GOOGLE_VISION("cloud_google_vision"),
    CLOUD_OPENAI("cloud_openai"),
    STOCK_MLKIT("stock_mlkit");

    private final String wireValue;

    OcrMode(String wireValue) {
        this.wireValue = wireValue;
    }

    public String wireValue() {
        return wireValue;
    }

    public static OcrMode fromWireValue(String value) {
        if (value == null) {
            return OFFLINE_PPOCR;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        if (normalized.isEmpty()) {
            return OFFLINE_PPOCR;
        }
        for (OcrMode mode : values()) {
            if (mode.wireValue.equals(normalized)) {
                return mode;
            }
        }
        return OFFLINE_PPOCR;
    }
}
