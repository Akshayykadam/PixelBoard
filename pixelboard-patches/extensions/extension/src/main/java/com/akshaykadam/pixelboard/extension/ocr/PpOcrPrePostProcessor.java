package com.akshaykadam.pixelboard.extension.ocr;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Image preprocessing and post-processing utilities for PP-OCRv5 detection and recognition.
 */
public final class PpOcrPrePostProcessor {
    private static final int DET_MAX_SIDE = 960;
    private static final int DET_STRIDE = 32;
    private static final float[] DET_MEAN_BGR = { 0.485f, 0.456f, 0.406f };
    private static final float[] DET_STD_BGR = { 0.229f, 0.224f, 0.225f };

    private static final float DET_THRESH = 0.3f;
    private static final float DET_BOX_THRESH = 0.6f;
    private static final float DET_UNCLIP_RATIO = 1.5f;
    private static final int DET_MAX_CANDIDATES = 1000;
    private static final int DET_MIN_COMPONENT_SIZE = 3;

    private static final int REC_HEIGHT = 48;
    private static final int REC_MIN_WIDTH = 16;
    private static final int REC_MAX_WIDTH = 3200;
    private static final float[] REC_MEAN_BGR = { 0.5f, 0.5f, 0.5f };
    private static final float[] REC_STD_BGR = { 0.5f, 0.5f, 0.5f };

    private static final float BLOCK_MAX_VERTICAL_GAP_RATIO = 1.2f;
    private static final float BLOCK_MAX_HORIZONTAL_GAP_RATIO = 2.5f;
    private static final float BLOCK_MAX_HEIGHT_RATIO = 2.2f;

    private static final Comparator<OcrResult.RectBox> TOP_THEN_LEFT_COMPARATOR =
            new Comparator<OcrResult.RectBox>() {
                @Override
                public int compare(OcrResult.RectBox a, OcrResult.RectBox b) {
                    int cmp = Integer.compare(a.top, b.top);
                    if (cmp != 0) {
                        return cmp;
                    }
                    cmp = Integer.compare(a.left, b.left);
                    if (cmp != 0) {
                        return cmp;
                    }
                    cmp = Integer.compare(a.bottom, b.bottom);
                    if (cmp != 0) {
                        return cmp;
                    }
                    return Integer.compare(a.right, b.right);
                }
            };

    private static final Comparator<OcrResult.RectBox> LEFT_THEN_TOP_COMPARATOR =
            new Comparator<OcrResult.RectBox>() {
                @Override
                public int compare(OcrResult.RectBox a, OcrResult.RectBox b) {
                    int cmp = Integer.compare(a.left, b.left);
                    if (cmp != 0) {
                        return cmp;
                    }
                    cmp = Integer.compare(a.top, b.top);
                    if (cmp != 0) {
                        return cmp;
                    }
                    cmp = Integer.compare(a.bottom, b.bottom);
                    if (cmp != 0) {
                        return cmp;
                    }
                    return Integer.compare(a.right, b.right);
                }
            };

    private PpOcrPrePostProcessor() {
    }

    /**
     * Detector CHW tensor and geometry metadata for mapping boxes back to original coordinates.
     */
    public static final class DetectorInput {
        public final float[] tensor;
        public final int detWidth;
        public final int detHeight;
        public final int origWidth;
        public final int origHeight;
        public final float scaleX;
        public final float scaleY;

        public DetectorInput(
                float[] tensor,
                int detWidth,
                int detHeight,
                int origWidth,
                int origHeight,
                float scaleX,
                float scaleY) {
            this.tensor = tensor;
            this.detWidth = detWidth;
            this.detHeight = detHeight;
            this.origWidth = origWidth;
            this.origHeight = origHeight;
            this.scaleX = scaleX;
            this.scaleY = scaleY;
        }
    }

    /**
     * Recognizer CHW tensor cropped to a single text line and resized to height 48.
     */
    public static final class RecognizerInput {
        public final float[] tensor;
        public final int width;
        public final int height;

        public RecognizerInput(float[] tensor, int width, int height) {
            this.tensor = tensor;
            this.width = width;
            this.height = height;
        }
    }

    public static DetectorInput prepareDetectorInput(int[] argbPixels, int width, int height) {
        validateImagePixels(argbPixels, width, height);

        int maxSide = Math.max(width, height);
        float ratio = maxSide > DET_MAX_SIDE ? (float) DET_MAX_SIDE / (float) maxSide : 1.0f;
        int resizeW = Math.round(width * ratio);
        int resizeH = Math.round(height * ratio);
        int detW = Math.max(DET_STRIDE, Math.round(resizeW / (float) DET_STRIDE) * DET_STRIDE);
        int detH = Math.max(DET_STRIDE, Math.round(resizeH / (float) DET_STRIDE) * DET_STRIDE);

        float[] tensor = resizeRegionToBgrChw(
                argbPixels,
                width,
                0,
                0,
                width,
                height,
                detW,
                detH,
                DET_MEAN_BGR,
                DET_STD_BGR);

        return new DetectorInput(
                tensor,
                detW,
                detH,
                width,
                height,
                (float) detW / (float) width,
                (float) detH / (float) height);
    }

    public static List<OcrResult.RectBox> extractTextBoxes(
            float[] probMap,
            DetectorInput detectorInput) {
        if (detectorInput == null) {
            throw new IllegalArgumentException("detectorInput must not be null");
        }
        return extractTextBoxes(
                probMap,
                detectorInput.detWidth,
                detectorInput.detHeight,
                detectorInput.origWidth,
                detectorInput.origHeight);
    }

    public static List<OcrResult.RectBox> extractTextBoxes(
            float[] probMap,
            int detW,
            int detH,
            int origW,
            int origH) {
        if (probMap == null
                || probMap.length == 0
                || detW <= 0
                || detH <= 0
                || origW <= 0
                || origH <= 0) {
            return Collections.emptyList();
        }
        long expectedLen = (long) detW * (long) detH;
        if (probMap.length < expectedLen) {
            throw new IllegalArgumentException(
                    "probMap length " + probMap.length + " is smaller than " + expectedLen);
        }

        int total = detW * detH;
        boolean[] visited = new boolean[total];
        // Pre-allocate a single primitive queue so large components never risk stack overflow.
        int[] queue = new int[total];
        List<OcrResult.RectBox> boxes = new ArrayList<OcrResult.RectBox>();
        float scaleX = (float) origW / (float) detW;
        float scaleY = (float) origH / (float) detH;

        for (int y = 0; y < detH; y++) {
            if (boxes.size() >= DET_MAX_CANDIDATES) {
                break;
            }
            int rowBase = y * detW;
            for (int x = 0; x < detW; x++) {
                if (boxes.size() >= DET_MAX_CANDIDATES) {
                    break;
                }
                int startIdx = rowBase + x;
                if (visited[startIdx] || !(probMap[startIdx] > DET_THRESH)) {
                    continue;
                }

                int head = 0;
                int tail = 0;
                queue[tail++] = startIdx;
                visited[startIdx] = true;

                int minX = x;
                int maxX = x;
                int minY = y;
                int maxY = y;
                int pixelCount = 0;
                double probSum = 0.0d;

                while (head < tail) {
                    int idx = queue[head++];
                    int cx = idx % detW;
                    int cy = idx / detW;

                    if (cx < minX) {
                        minX = cx;
                    }
                    if (cx > maxX) {
                        maxX = cx;
                    }
                    if (cy < minY) {
                        minY = cy;
                    }
                    if (cy > maxY) {
                        maxY = cy;
                    }
                    pixelCount++;
                    probSum += probMap[idx];

                    if (cx + 1 < detW) {
                        int rightIdx = idx + 1;
                        if (!visited[rightIdx] && probMap[rightIdx] > DET_THRESH) {
                            visited[rightIdx] = true;
                            queue[tail++] = rightIdx;
                        }
                    }
                    if (cx - 1 >= 0) {
                        int leftIdx = idx - 1;
                        if (!visited[leftIdx] && probMap[leftIdx] > DET_THRESH) {
                            visited[leftIdx] = true;
                            queue[tail++] = leftIdx;
                        }
                    }
                    if (cy + 1 < detH) {
                        int downIdx = idx + detW;
                        if (!visited[downIdx] && probMap[downIdx] > DET_THRESH) {
                            visited[downIdx] = true;
                            queue[tail++] = downIdx;
                        }
                    }
                    if (cy - 1 >= 0) {
                        int upIdx = idx - detW;
                        if (!visited[upIdx] && probMap[upIdx] > DET_THRESH) {
                            visited[upIdx] = true;
                            queue[tail++] = upIdx;
                        }
                    }
                }

                int unclippedW = maxX - minX + 1;
                int unclippedH = maxY - minY + 1;
                if (unclippedW < DET_MIN_COMPONENT_SIZE || unclippedH < DET_MIN_COMPONENT_SIZE) {
                    continue;
                }
                if (probSum / (double) pixelCount < DET_BOX_THRESH) {
                    continue;
                }

                float area = (float) unclippedW * (float) unclippedH;
                float perimeter = 2.0f * (unclippedW + unclippedH);
                float distance = area * DET_UNCLIP_RATIO / perimeter;

                float expLeft = clampFloat(minX - distance, 0.0f, detW);
                float expTop = clampFloat(minY - distance, 0.0f, detH);
                float expRight = clampFloat((maxX + 1) + distance, 0.0f, detW);
                float expBottom = clampFloat((maxY + 1) + distance, 0.0f, detH);

                int origLeft = clampInt(Math.round(expLeft * scaleX), 0, origW - 1);
                int origTop = clampInt(Math.round(expTop * scaleY), 0, origH - 1);
                int origRight = clampInt(Math.round(expRight * scaleX), origLeft + 1, origW);
                int origBottom = clampInt(Math.round(expBottom * scaleY), origTop + 1, origH);

                boxes.add(new OcrResult.RectBox(origLeft, origTop, origRight, origBottom));
            }
        }

        return sortBoxesInReadingOrder(boxes);
    }

    public static RecognizerInput prepareRecognizerInput(
            int[] argbPixels,
            int width,
            int height,
            OcrResult.RectBox box) {
        validateImagePixels(argbPixels, width, height);
        if (box == null) {
            throw new IllegalArgumentException("box must not be null");
        }

        int cropLeft = clampInt(box.left, 0, width - 1);
        int cropTop = clampInt(box.top, 0, height - 1);
        int cropRight = clampInt(box.right, cropLeft + 1, width);
        int cropBottom = clampInt(box.bottom, cropTop + 1, height);
        int cropW = cropRight - cropLeft;
        int cropH = cropBottom - cropTop;

        int recW = Math.round(REC_HEIGHT * ((float) cropW / (float) cropH));
        recW = clampInt(recW, REC_MIN_WIDTH, REC_MAX_WIDTH);

        float[] tensor = resizeRegionToBgrChw(
                argbPixels,
                width,
                cropLeft,
                cropTop,
                cropW,
                cropH,
                recW,
                REC_HEIGHT,
                REC_MEAN_BGR,
                REC_STD_BGR);

        return new RecognizerInput(tensor, recW, REC_HEIGHT);
    }

    public static OcrResult.OcrLine decodeCtcWithWords(
            float[] flatLogits,
            int timeSteps,
            int numClasses,
            List<String> dictionary,
            OcrResult.RectBox lineBox,
            String language) {
        if (flatLogits == null || timeSteps <= 0 || numClasses <= 0) {
            return null;
        }
        long expected = (long) timeSteps * (long) numClasses;
        if (flatLogits.length < expected) {
            throw new IllegalArgumentException(
                    "flatLogits length " + flatLogits.length + " is smaller than " + expected);
        }
        float[][] reshaped = new float[timeSteps][numClasses];
        for (int t = 0; t < timeSteps; t++) {
            System.arraycopy(flatLogits, t * numClasses, reshaped[t], 0, numClasses);
        }
        return decodeCtcWithWords(reshaped, dictionary, lineBox, language);
    }

    public static OcrResult.OcrLine decodeCtcWithWords(
            float[][] logits,
            List<String> dictionary,
            OcrResult.RectBox lineBox,
            String language) {
        if (logits == null
                || logits.length == 0
                || dictionary == null
                || dictionary.isEmpty()
                || lineBox == null) {
            return null;
        }

        int totalSteps = logits.length;
        int dictSize = dictionary.size();
        List<DecodedWordSpan> wordSpans = new ArrayList<DecodedWordSpan>();
        StringBuilder currentWord = new StringBuilder();
        int wordStartT = 0;
        int wordEndT = 0;
        int prevClass = 0;
        boolean lastTokenWasWordChar = false;

        for (int t = 0; t < totalSteps; t++) {
            float[] stepLogits = logits[t];
            if (stepLogits == null || stepLogits.length == 0) {
                prevClass = 0;
                lastTokenWasWordChar = false;
                continue;
            }

            int bestClass = argmax(stepLogits);
            if (bestClass == 0) {
                prevClass = 0;
                lastTokenWasWordChar = false;
                continue;
            }

            if (bestClass == prevClass) {
                if (lastTokenWasWordChar && currentWord.length() > 0) {
                    wordEndT = t;
                }
                continue;
            }

            prevClass = bestClass;
            if (bestClass < 0 || bestClass >= dictSize) {
                lastTokenWasWordChar = false;
                continue;
            }

            String token = dictionary.get(bestClass);
            if (token == null || token.isEmpty()) {
                lastTokenWasWordChar = false;
                continue;
            }

            for (int i = 0; i < token.length();) {
                int cp = token.codePointAt(i);
                int charCount = Character.charCount(cp);
                if (Character.isWhitespace(cp)) {
                    if (currentWord.length() > 0) {
                        wordSpans.add(new DecodedWordSpan(
                                currentWord.toString(), wordStartT, wordEndT));
                        currentWord.setLength(0);
                    }
                    lastTokenWasWordChar = false;
                } else {
                    if (currentWord.length() == 0) {
                        wordStartT = t;
                    }
                    wordEndT = t;
                    currentWord.appendCodePoint(cp);
                    lastTokenWasWordChar = true;
                }
                i += charCount;
            }
        }

        if (currentWord.length() > 0) {
            wordSpans.add(new DecodedWordSpan(currentWord.toString(), wordStartT, wordEndT));
        }
        if (wordSpans.isEmpty()) {
            return null;
        }

        String normLanguage = language == null ? "" : language;
        int lineWidth = lineBox.width();
        int wordCount = wordSpans.size();
        List<OcrResult.OcrWord> words = new ArrayList<OcrResult.OcrWord>(wordCount);
        StringBuilder lineText = new StringBuilder();
        int prevRight = lineBox.left;

        for (int i = 0; i < wordCount; i++) {
            DecodedWordSpan span = wordSpans.get(i);
            int rawLeft = lineBox.left
                    + Math.round(lineWidth * (span.tStart / (float) totalSteps));
            int rawRight = lineBox.left
                    + Math.round(lineWidth * ((span.tEnd + 1) / (float) totalSteps));

            int wordLeft;
            int wordRight;
            if (lineWidth >= wordCount) {
                int minLeft = i == 0 ? lineBox.left : prevRight;
                int maxRight = lineBox.right - (wordCount - 1 - i);
                int maxLeft = maxRight - 1;
                wordLeft = clampInt(rawLeft, minLeft, maxLeft);
                wordRight = clampInt(rawRight, wordLeft + 1, maxRight);
                prevRight = wordRight;
            } else {
                wordLeft = clampInt(rawLeft, lineBox.left, lineBox.right - 1);
                wordRight = clampInt(rawRight, wordLeft + 1, lineBox.right);
            }

            OcrResult.RectBox wordBounds = new OcrResult.RectBox(
                    wordLeft, lineBox.top, wordRight, lineBox.bottom);
            OcrResult.OcrWord word = new OcrResult.OcrWord(span.text, wordBounds, normLanguage);
            words.add(word);

            if (lineText.length() > 0) {
                lineText.append(' ');
            }
            lineText.append(word.text);
        }

        return new OcrResult.OcrLine(lineText.toString(), lineBox, normLanguage, 0.0f, words);
    }

    public static OcrResult.OcrDocument groupLinesIntoDocument(List<OcrResult.OcrLine> lines) {
        if (lines == null || lines.isEmpty()) {
            return OcrResult.OcrDocument.empty();
        }

        List<OcrResult.OcrLine> validLines = new ArrayList<OcrResult.OcrLine>(lines.size());
        for (OcrResult.OcrLine line : lines) {
            if (line != null && !line.text.trim().isEmpty()) {
                validLines.add(line);
            }
        }
        if (validLines.isEmpty()) {
            return OcrResult.OcrDocument.empty();
        }

        List<OcrResult.OcrLine> orderedLines = sortLinesInReadingOrder(validLines);
        List<OcrResult.OcrBlock> blocks = new ArrayList<OcrResult.OcrBlock>();
        List<OcrResult.OcrLine> currentLines = new ArrayList<OcrResult.OcrLine>();
        OcrResult.RectBox currentBlockBounds = null;

        for (OcrResult.OcrLine line : orderedLines) {
            if (currentLines.isEmpty()) {
                currentLines.add(line);
                currentBlockBounds = line.bounds;
                continue;
            }

            OcrResult.OcrLine lastLine = currentLines.get(currentLines.size() - 1);
            if (shouldMergeIntoBlock(lastLine, currentBlockBounds, line)) {
                currentLines.add(line);
                currentBlockBounds = unionRect(currentBlockBounds, line.bounds);
            } else {
                blocks.add(buildBlock(currentLines, currentBlockBounds));
                currentLines.clear();
                currentLines.add(line);
                currentBlockBounds = line.bounds;
            }
        }

        if (!currentLines.isEmpty()) {
            blocks.add(buildBlock(currentLines, currentBlockBounds));
        }

        return blocks.isEmpty()
                ? OcrResult.OcrDocument.empty()
                : new OcrResult.OcrDocument(blocks);
    }

    private static boolean shouldMergeIntoBlock(
            OcrResult.OcrLine lastLine,
            OcrResult.RectBox blockBounds,
            OcrResult.OcrLine candidate) {
        int lastH = Math.max(1, lastLine.bounds.height());
        int candH = Math.max(1, candidate.bounds.height());
        int minH = Math.min(lastH, candH);
        int maxH = Math.max(lastH, candH);
        if (maxH > BLOCK_MAX_HEIGHT_RATIO * minH) {
            return false;
        }

        float avgH = 0.5f * (lastH + candH);
        int verticalGap = candidate.bounds.top - lastLine.bounds.bottom;
        if (verticalGap > BLOCK_MAX_VERTICAL_GAP_RATIO * avgH) {
            return false;
        }

        int horizontalGap = Math.max(
                candidate.bounds.left - blockBounds.right,
                blockBounds.left - candidate.bounds.right);
        return horizontalGap <= BLOCK_MAX_HORIZONTAL_GAP_RATIO * avgH;
    }

    private static OcrResult.OcrBlock buildBlock(
            List<OcrResult.OcrLine> blockLines,
            OcrResult.RectBox blockBounds) {
        StringBuilder text = new StringBuilder();
        String language = "";
        for (OcrResult.OcrLine line : blockLines) {
            if (text.length() > 0) {
                text.append('\n');
            }
            text.append(line.text);
            if (language.isEmpty() && !line.language.isEmpty()) {
                language = line.language;
            }
        }
        return new OcrResult.OcrBlock(text.toString(), blockBounds, language, blockLines);
    }

    private static OcrResult.RectBox unionRect(OcrResult.RectBox a, OcrResult.RectBox b) {
        return new OcrResult.RectBox(
                Math.min(a.left, b.left),
                Math.min(a.top, b.top),
                Math.max(a.right, b.right),
                Math.max(a.bottom, b.bottom));
    }

    private static <T> List<T> sortByReadingOrder(
            List<T> items,
            final BoundsExtractor<T> extractor) {
        if (items.size() <= 1) {
            return items;
        }
        List<T> byTop = new ArrayList<T>(items);
        Collections.sort(byTop, new Comparator<T>() {
            @Override
            public int compare(T a, T b) {
                return TOP_THEN_LEFT_COMPARATOR.compare(
                        extractor.boundsOf(a),
                        extractor.boundsOf(b));
            }
        });

        Comparator<T> byLeft = new Comparator<T>() {
            @Override
            public int compare(T a, T b) {
                return LEFT_THEN_TOP_COMPARATOR.compare(
                        extractor.boundsOf(a),
                        extractor.boundsOf(b));
            }
        };

        List<T> ordered = new ArrayList<T>(byTop.size());
        List<T> currentRow = new ArrayList<T>();
        OcrResult.RectBox rowAnchor = null;

        for (T item : byTop) {
            OcrResult.RectBox itemBounds = extractor.boundsOf(item);
            if (currentRow.isEmpty()) {
                currentRow.add(item);
                rowAnchor = itemBounds;
                continue;
            }
            if (isSameVisualRow(rowAnchor, itemBounds)) {
                currentRow.add(item);
            } else {
                Collections.sort(currentRow, byLeft);
                ordered.addAll(currentRow);
                currentRow.clear();
                currentRow.add(item);
                rowAnchor = itemBounds;
            }
        }

        if (!currentRow.isEmpty()) {
            Collections.sort(currentRow, byLeft);
            ordered.addAll(currentRow);
        }
        return ordered;
    }

    private static List<OcrResult.RectBox> sortBoxesInReadingOrder(List<OcrResult.RectBox> boxes) {
        return sortByReadingOrder(boxes, new BoundsExtractor<OcrResult.RectBox>() {
            @Override
            public OcrResult.RectBox boundsOf(OcrResult.RectBox item) {
                return item;
            }
        });
    }

    private static List<OcrResult.OcrLine> sortLinesInReadingOrder(List<OcrResult.OcrLine> lines) {
        return sortByReadingOrder(lines, new BoundsExtractor<OcrResult.OcrLine>() {
            @Override
            public OcrResult.RectBox boundsOf(OcrResult.OcrLine item) {
                return item.bounds;
            }
        });
    }

    private static boolean isSameVisualRow(OcrResult.RectBox anchor, OcrResult.RectBox candidate) {
        int overlapY = Math.min(anchor.bottom, candidate.bottom)
                - Math.max(anchor.top, candidate.top);
        if (overlapY <= 0) {
            return false;
        }
        int maxH = Math.max(anchor.height(), candidate.height());
        if (overlapY >= 0.5f * maxH) {
            return true;
        }
        float anchorCenterY = 0.5f * (anchor.top + anchor.bottom);
        float candCenterY = 0.5f * (candidate.top + candidate.bottom);
        int minH = Math.min(anchor.height(), candidate.height());
        return Math.abs(candCenterY - anchorCenterY) <= 0.5f * minH;
    }

    private static float[] resizeRegionToBgrChw(
            int[] argbPixels,
            int srcStride,
            int cropLeft,
            int cropTop,
            int cropWidth,
            int cropHeight,
            int dstWidth,
            int dstHeight,
            float[] meanBgr,
            float[] stdBgr) {
        int planeSize = dstWidth * dstHeight;
        float[] tensor = new float[3 * planeSize];
        int gOffset = planeSize;
        int rOffset = 2 * planeSize;

        float invStdB = 1.0f / (255.0f * stdBgr[0]);
        float invStdG = 1.0f / (255.0f * stdBgr[1]);
        float invStdR = 1.0f / (255.0f * stdBgr[2]);
        float biasB = meanBgr[0] / stdBgr[0];
        float biasG = meanBgr[1] / stdBgr[1];
        float biasR = meanBgr[2] / stdBgr[2];

        if (cropWidth == dstWidth && cropHeight == dstHeight) {
            for (int dy = 0; dy < dstHeight; dy++) {
                int srcRow = (cropTop + dy) * srcStride + cropLeft;
                int dstRow = dy * dstWidth;
                for (int dx = 0; dx < dstWidth; dx++) {
                    int argb = argbPixels[srcRow + dx];
                    int r = (argb >> 16) & 0xFF;
                    int g = (argb >> 8) & 0xFF;
                    int b = argb & 0xFF;
                    int dstIdx = dstRow + dx;
                    tensor[dstIdx] = b * invStdB - biasB;
                    tensor[gOffset + dstIdx] = g * invStdG - biasG;
                    tensor[rOffset + dstIdx] = r * invStdR - biasR;
                }
            }
            return tensor;
        }

        int[] x0Table = new int[dstWidth];
        int[] x1Table = new int[dstWidth];
        float[] wxTable = new float[dstWidth];
        float scaleX = (float) cropWidth / (float) dstWidth;
        float maxSrcX = cropWidth - 1.0f;
        for (int dx = 0; dx < dstWidth; dx++) {
            float srcX = clampFloat((dx + 0.5f) * scaleX - 0.5f, 0.0f, maxSrcX);
            int x0 = (int) Math.floor(srcX);
            x0Table[dx] = cropLeft + x0;
            x1Table[dx] = cropLeft + Math.min(cropWidth - 1, x0 + 1);
            wxTable[dx] = srcX - x0;
        }

        float scaleY = (float) cropHeight / (float) dstHeight;
        float maxSrcY = cropHeight - 1.0f;
        for (int dy = 0; dy < dstHeight; dy++) {
            float srcY = clampFloat((dy + 0.5f) * scaleY - 0.5f, 0.0f, maxSrcY);
            int y0 = (int) Math.floor(srcY);
            int y1 = Math.min(cropHeight - 1, y0 + 1);
            float wy = srcY - y0;

            int row0 = (cropTop + y0) * srcStride;
            int row1 = (cropTop + y1) * srcStride;
            int dstRow = dy * dstWidth;

            for (int dx = 0; dx < dstWidth; dx++) {
                int x0 = x0Table[dx];
                int x1 = x1Table[dx];
                float wx = wxTable[dx];

                int p00 = argbPixels[row0 + x0];
                int p01 = argbPixels[row0 + x1];
                int p10 = argbPixels[row1 + x0];
                int p11 = argbPixels[row1 + x1];

                float b = bilerp(p00 & 0xFF, p01 & 0xFF, p10 & 0xFF, p11 & 0xFF, wx, wy);
                float g = bilerp(
                        (p00 >> 8) & 0xFF,
                        (p01 >> 8) & 0xFF,
                        (p10 >> 8) & 0xFF,
                        (p11 >> 8) & 0xFF,
                        wx,
                        wy);
                float r = bilerp(
                        (p00 >> 16) & 0xFF,
                        (p01 >> 16) & 0xFF,
                        (p10 >> 16) & 0xFF,
                        (p11 >> 16) & 0xFF,
                        wx,
                        wy);

                int dstIdx = dstRow + dx;
                tensor[dstIdx] = b * invStdB - biasB;
                tensor[gOffset + dstIdx] = g * invStdG - biasG;
                tensor[rOffset + dstIdx] = r * invStdR - biasR;
            }
        }
        return tensor;
    }

    private static float bilerp(int c00, int c01, int c10, int c11, float wx, float wy) {
        float top = c00 + (c01 - c00) * wx;
        float bottom = c10 + (c11 - c10) * wx;
        return top + (bottom - top) * wy;
    }

    private static int argmax(float[] scores) {
        int bestIdx = 0;
        float bestVal = scores[0];
        for (int i = 1; i < scores.length; i++) {
            float candidate = scores[i];
            if (!Float.isNaN(candidate) && (Float.isNaN(bestVal) || candidate > bestVal)) {
                bestVal = candidate;
                bestIdx = i;
            }
        }
        return Float.isNaN(bestVal) ? 0 : bestIdx;
    }

    private static void validateImagePixels(int[] argbPixels, int width, int height) {
        if (width <= 0 || height <= 0) {
            throw new IllegalArgumentException(
                    "Image dimensions must be positive: " + width + "x" + height);
        }
        long required = (long) width * (long) height;
        if (argbPixels == null || argbPixels.length < required) {
            throw new IllegalArgumentException(
                    "argbPixels buffer too small for " + width + "x" + height);
        }
    }

    private static int clampInt(int value, int min, int max) {
        return Math.max(min, Math.min(max, value));
    }

    private static float clampFloat(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private interface BoundsExtractor<T> {
        OcrResult.RectBox boundsOf(T item);
    }

    private static final class DecodedWordSpan {
        final String text;
        final int tStart;
        final int tEnd;

        DecodedWordSpan(String text, int tStart, int tEnd) {
            this.text = text;
            this.tStart = tStart;
            this.tEnd = tEnd;
        }
    }
}
