package com.akshaykadam.pixelboard.extension.ocr;

import android.graphics.Bitmap;

import java.io.ByteArrayOutputStream;
import java.util.Arrays;

/**
 * Downscales and JPEG-compresses bitmaps for cloud OCR payloads.
 */
public final class OcrImageEncoder {
    public static final int MAX_LONG_SIDE = 1600;
    public static final int JPEG_QUALITY = 85;

    private OcrImageEncoder() {
    }

    /**
     * Encoded JPEG payload alongside original bitmap dimensions and applied scale factor.
     */
    public static final class EncodedImage {
        public final byte[] jpegBytes;
        public final int originalWidth;
        public final int originalHeight;
        public final float scaleFactor;

        public EncodedImage(
                byte[] jpegBytes,
                int originalWidth,
                int originalHeight,
                float scaleFactor) {
            if (jpegBytes == null) {
                throw new IllegalArgumentException("jpegBytes must not be null");
            }
            if (originalWidth <= 0 || originalHeight <= 0) {
                throw new IllegalArgumentException("Original dimensions must be positive");
            }
            if (scaleFactor <= 0f || Float.isNaN(scaleFactor) || Float.isInfinite(scaleFactor)) {
                throw new IllegalArgumentException("scaleFactor must be positive and finite");
            }
            this.jpegBytes = Arrays.copyOf(jpegBytes, jpegBytes.length);
            this.originalWidth = originalWidth;
            this.originalHeight = originalHeight;
            this.scaleFactor = scaleFactor;
        }
    }

    public static EncodedImage encodeBitmap(Bitmap bitmap) {
        if (bitmap == null) {
            throw new IllegalArgumentException("bitmap must not be null");
        }
        int originalWidth = bitmap.getWidth();
        int originalHeight = bitmap.getHeight();
        if (originalWidth <= 0 || originalHeight <= 0) {
            throw new IllegalArgumentException("bitmap dimensions must be positive");
        }

        int longSide = Math.max(originalWidth, originalHeight);
        float scaleFactor = 1.0f;
        Bitmap targetBitmap = bitmap;
        boolean createdScaled = false;

        try {
            if (longSide > MAX_LONG_SIDE) {
                scaleFactor = (float) MAX_LONG_SIDE / (float) longSide;
                int targetWidth = Math.max(1, Math.round(originalWidth * scaleFactor));
                int targetHeight = Math.max(1, Math.round(originalHeight * scaleFactor));
                targetBitmap = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true);
                createdScaled = targetBitmap != bitmap;
            }

            ByteArrayOutputStream out = new ByteArrayOutputStream();
            if (!targetBitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)) {
                throw new IllegalStateException("Failed to compress bitmap to JPEG");
            }
            return new EncodedImage(
                    out.toByteArray(),
                    originalWidth,
                    originalHeight,
                    scaleFactor);
        } finally {
            if (createdScaled && targetBitmap != null && !targetBitmap.isRecycled()) {
                targetBitmap.recycle();
            }
        }
    }
}
