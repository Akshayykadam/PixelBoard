package com.akshaykadam.pixelboard.extension.ocr;

import android.graphics.Point;
import android.graphics.Rect;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Normalized OCR recognition result hierarchy and geometry primitives.
 */
public final class OcrResult {
    private OcrResult() {
    }

    /**
     * Axis-aligned integer bounding box guaranteeing strictly positive width and height.
     */
    public static final class RectBox {
        public final int left;
        public final int top;
        public final int right;
        public final int bottom;

        public RectBox(int left, int top, int right, int bottom) {
            this.left = left;
            this.top = top;
            this.right = Math.max(left + 1, right);
            this.bottom = Math.max(top + 1, bottom);
        }

        public int left() {
            return left;
        }

        public int top() {
            return top;
        }

        public int right() {
            return right;
        }

        public int bottom() {
            return bottom;
        }

        public int width() {
            return right - left;
        }

        public int height() {
            return bottom - top;
        }

        public Rect toAndroidRect() {
            return new Rect(left, top, right, bottom);
        }

        public List<Point> toAxisAlignedCorners() {
            return Collections.unmodifiableList(Arrays.asList(
                    new Point(left, top),
                    new Point(right, top),
                    new Point(right, bottom),
                    new Point(left, bottom)));
        }

        @Override
        public boolean equals(Object other) {
            if (this == other) {
                return true;
            }
            if (!(other instanceof RectBox)) {
                return false;
            }
            RectBox rectBox = (RectBox) other;
            return left == rectBox.left
                    && top == rectBox.top
                    && right == rectBox.right
                    && bottom == rectBox.bottom;
        }

        @Override
        public int hashCode() {
            return Objects.hash(left, top, right, bottom);
        }

        @Override
        public String toString() {
            return "RectBox[" + left + ", " + top + ", " + right + ", " + bottom + "]";
        }
    }

    /**
     * Single recognized word with guaranteed non-empty trimmed text and normalized bounds.
     */
    public static final class OcrWord {
        public final String text;
        public final RectBox bounds;
        public final String language;

        public OcrWord(String text, RectBox bounds, String language) {
            if (text == null) {
                throw new IllegalArgumentException("OcrWord text must not be null or blank");
            }
            String trimmed = text.trim();
            if (trimmed.isEmpty()) {
                throw new IllegalArgumentException("OcrWord text must not be empty or blank");
            }
            if (bounds == null) {
                throw new IllegalArgumentException("OcrWord bounds must not be null");
            }
            this.text = trimmed;
            this.bounds = bounds;
            this.language = language == null ? "" : language;
        }

        public String text() {
            return text;
        }

        public RectBox bounds() {
            return bounds;
        }

        public String language() {
            return language;
        }
    }

    /**
     * Recognized text line containing ordered words and line orientation angle.
     */
    public static final class OcrLine {
        public final String text;
        public final RectBox bounds;
        public final String language;
        public final float angle;
        public final List<OcrWord> words;

        public OcrLine(
                String text,
                RectBox bounds,
                String language,
                float angle,
                List<OcrWord> words) {
            if (bounds == null) {
                throw new IllegalArgumentException("OcrLine bounds must not be null");
            }
            this.text = text == null ? "" : text;
            this.bounds = bounds;
            this.language = language == null ? "" : language;
            this.angle = angle;
            this.words = words == null
                    ? Collections.<OcrWord>emptyList()
                    : Collections.unmodifiableList(new ArrayList<OcrWord>(words));
        }

        public String text() {
            return text;
        }

        public RectBox bounds() {
            return bounds;
        }

        public String language() {
            return language;
        }

        public float angle() {
            return angle;
        }

        public List<OcrWord> words() {
            return words;
        }
    }

    /**
     * Recognized text block grouping one or more lines.
     */
    public static final class OcrBlock {
        public final String text;
        public final RectBox bounds;
        public final String language;
        public final List<OcrLine> lines;

        public OcrBlock(String text, RectBox bounds, String language, List<OcrLine> lines) {
            if (bounds == null) {
                throw new IllegalArgumentException("OcrBlock bounds must not be null");
            }
            this.text = text == null ? "" : text;
            this.bounds = bounds;
            this.language = language == null ? "" : language;
            this.lines = lines == null
                    ? Collections.<OcrLine>emptyList()
                    : Collections.unmodifiableList(new ArrayList<OcrLine>(lines));
        }

        public String text() {
            return text;
        }

        public RectBox bounds() {
            return bounds;
        }

        public String language() {
            return language;
        }

        public List<OcrLine> lines() {
            return lines;
        }
    }

    /**
     * Top-level OCR document holding recognized blocks.
     */
    public static final class OcrDocument {
        private static final OcrDocument EMPTY =
                new OcrDocument(Collections.<OcrBlock>emptyList());

        public final List<OcrBlock> blocks;

        public OcrDocument(List<OcrBlock> blocks) {
            this.blocks = blocks == null
                    ? Collections.<OcrBlock>emptyList()
                    : Collections.unmodifiableList(new ArrayList<OcrBlock>(blocks));
        }

        public List<OcrBlock> blocks() {
            return blocks;
        }

        public boolean isEmpty() {
            return blocks.isEmpty();
        }

        public String fullText() {
            if (blocks.isEmpty()) {
                return "";
            }
            StringBuilder builder = new StringBuilder();
            for (OcrBlock block : blocks) {
                if (block == null || block.text.isEmpty()) {
                    continue;
                }
                if (builder.length() > 0) {
                    builder.append('\n');
                }
                builder.append(block.text);
            }
            return builder.toString();
        }

        public static OcrDocument empty() {
            return EMPTY;
        }
    }
}
