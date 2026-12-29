package com.akshaykadam.pixelboard.extension.ocr;

import org.junit.Assert;
import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

public final class PpOcrPrePostProcessorTest {

    @Test
    public void prepareDetectorInputRoundsDimensionsToMultiplesOf32Within960() {
        PpOcrPrePostProcessor.DetectorInput tiny =
                PpOcrPrePostProcessor.prepareDetectorInput(new int[16 * 10], 16, 10);
        Assert.assertEquals(32, tiny.detWidth);
        Assert.assertEquals(32, tiny.detHeight);
        Assert.assertEquals(16, tiny.origWidth);
        Assert.assertEquals(10, tiny.origHeight);
        Assert.assertEquals(3 * 32 * 32, tiny.tensor.length);

        PpOcrPrePostProcessor.DetectorInput wide =
                PpOcrPrePostProcessor.prepareDetectorInput(new int[1920 * 1080], 1920, 1080);
        Assert.assertEquals(960, wide.detWidth);
        Assert.assertEquals(544, wide.detHeight);
        Assert.assertEquals(0, wide.detWidth % 32);
        Assert.assertEquals(0, wide.detHeight % 32);
        Assert.assertTrue(wide.detWidth <= 960 && wide.detHeight <= 960);

        PpOcrPrePostProcessor.DetectorInput tall =
                PpOcrPrePostProcessor.prepareDetectorInput(new int[600 * 1600], 600, 1600);
        Assert.assertEquals(352, tall.detWidth);
        Assert.assertEquals(960, tall.detHeight);
        Assert.assertEquals(0, tall.detWidth % 32);
        Assert.assertEquals(0, tall.detHeight % 32);
    }

    @Test
    public void prepareDetectorInputUsesBgrChannelOrderAndImagenetNormalization() {
        int width = 32;
        int height = 32;
        int[] pixels = new int[width * height];
        // Distinct R=16, G=128, B=240 to catch any RGB/BGR swap or channel offset mismatch.
        int color = (0xFF << 24) | (16 << 16) | (128 << 8) | 240;
        Arrays.fill(pixels, color);

        PpOcrPrePostProcessor.DetectorInput input =
                PpOcrPrePostProcessor.prepareDetectorInput(pixels, width, height);

        float expectedB = (240.0f / 255.0f - 0.485f) / 0.229f;
        float expectedG = (128.0f / 255.0f - 0.456f) / 0.224f;
        float expectedR = (16.0f / 255.0f - 0.406f) / 0.225f;

        int planeSize = input.detWidth * input.detHeight;
        Assert.assertEquals(3 * planeSize, input.tensor.length);
        for (int idx : new int[] { 0, planeSize / 2, planeSize - 1 }) {
            Assert.assertEquals(expectedB, input.tensor[idx], 1e-5f);
            Assert.assertEquals(expectedG, input.tensor[planeSize + idx], 1e-5f);
            Assert.assertEquals(expectedR, input.tensor[2 * planeSize + idx], 1e-5f);
        }
    }

    @Test
    public void extractTextBoxesFindsReadingOrderedUnclippedBoxesAndFiltersNoiseAndTinyBlobs() {
        int detW = 200;
        int detH = 160;
        int origW = 400;
        int origH = 320;
        float[] probMap = new float[detW * detH];

        // Top line: two boxes on the same visual row (right slightly higher than left).
        fillRect(probMap, detW, 20, 22, 60, 32, 0.90f);
        fillRect(probMap, detW, 90, 20, 150, 30, 0.85f);

        // Bottom line: well separated vertically.
        fillRect(probMap, detW, 30, 100, 110, 112, 0.92f);

        // Noise dot: above 0.30 binarization threshold, below 0.60 box_thresh.
        fillRect(probMap, detW, 160, 60, 175, 70, 0.45f);

        // Degenerate tiny component: < 3 px height despite high probability.
        fillRect(probMap, detW, 160, 130, 180, 132, 0.95f);

        List<OcrResult.RectBox> boxes =
                PpOcrPrePostProcessor.extractTextBoxes(probMap, detW, detH, origW, origH);

        Assert.assertEquals(3, boxes.size());

        // Reading order: top-left, top-right, bottom.
        OcrResult.RectBox topLeft = boxes.get(0);
        OcrResult.RectBox topRight = boxes.get(1);
        OcrResult.RectBox bottom = boxes.get(2);

        Assert.assertTrue(topLeft.left < topRight.left);
        Assert.assertTrue(topLeft.bottom < bottom.top);
        Assert.assertTrue(topRight.bottom < bottom.top);

        // Verify unclip expansion and scaling back to 400x320.
        // Core topLeft in det space is [20, 22, 60, 32] (40x10); scaled core is [40, 44, 120, 64].
        Assert.assertTrue(topLeft.left < 40);
        Assert.assertTrue(topLeft.top < 44);
        Assert.assertTrue(topLeft.right > 120);
        Assert.assertTrue(topLeft.bottom > 64);

        for (OcrResult.RectBox box : boxes) {
            Assert.assertTrue(box.left >= 0 && box.top >= 0);
            Assert.assertTrue(box.right <= origW && box.bottom <= origH);
            Assert.assertTrue(box.left < box.right && box.top < box.bottom);
        }
    }

    @Test
    public void extractTextBoxesHandlesEmptyProbMapLargeBlobAndCapsAt1000Candidates() {
        Assert.assertTrue(
                PpOcrPrePostProcessor.extractTextBoxes(new float[32 * 32], 32, 32, 32, 32)
                        .isEmpty());
        Assert.assertTrue(
                PpOcrPrePostProcessor.extractTextBoxes(new float[0], 32, 32, 32, 32)
                        .isEmpty());

        // Large contiguous blob checks iterative BFS does not stack-overflow.
        int bigW = 480;
        int bigH = 480;
        float[] bigBlob = new float[bigW * bigH];
        fillRect(bigBlob, bigW, 20, 20, 460, 460, 0.9f);
        List<OcrResult.RectBox> bigResult =
                PpOcrPrePostProcessor.extractTextBoxes(bigBlob, bigW, bigH, bigW, bigH);
        Assert.assertEquals(1, bigResult.size());

        // 40 x 30 = 1200 separated 3x3 components with 2px gaps -> capped at 1000.
        int gridW = 220;
        int gridH = 160;
        float[] manyComponents = new float[gridW * gridH];
        for (int row = 0; row < 30; row++) {
            for (int col = 0; col < 40; col++) {
                int x0 = 2 + col * 5;
                int y0 = 2 + row * 5;
                fillRect(manyComponents, gridW, x0, y0, x0 + 3, y0 + 3, 0.95f);
            }
        }
        List<OcrResult.RectBox> capped =
                PpOcrPrePostProcessor.extractTextBoxes(manyComponents, gridW, gridH, gridW, gridH);
        Assert.assertEquals(1000, capped.size());
    }

    @Test
    public void prepareRecognizerInputFixesHeight48ClampsWidthAndNormalizesBgr() {
        int imgW = 120;
        int imgH = 120;
        int[] pixels = new int[imgW * imgH];
        // Black background outside crop; distinct R=16, G=128, B=240 inside crop.
        int fgColor = (0xFF << 24) | (16 << 16) | (128 << 8) | 240;
        for (int y = 20; y < 60; y++) {
            for (int x = 10; x < 110; x++) {
                pixels[y * imgW + x] = fgColor;
            }
        }

        // Crop 100x40 -> proportional width at height 48 is 120.
        OcrResult.RectBox normalBox = new OcrResult.RectBox(10, 20, 110, 60);
        PpOcrPrePostProcessor.RecognizerInput normal =
                PpOcrPrePostProcessor.prepareRecognizerInput(pixels, imgW, imgH, normalBox);
        Assert.assertEquals(48, normal.height);
        Assert.assertEquals(120, normal.width);

        float expectedB = (240.0f / 255.0f - 0.5f) / 0.5f;
        float expectedG = (128.0f / 255.0f - 0.5f) / 0.5f;
        float expectedR = (16.0f / 255.0f - 0.5f) / 0.5f;
        int plane = normal.width * normal.height;
        Assert.assertEquals(3 * plane, normal.tensor.length);
        // Sample center pixel to avoid edge interpolation against background if clamped.
        int centerIdx = (normal.height / 2) * normal.width + (normal.width / 2);
        Assert.assertEquals(expectedB, normal.tensor[centerIdx], 1e-5f);
        Assert.assertEquals(expectedG, normal.tensor[plane + centerIdx], 1e-5f);
        Assert.assertEquals(expectedR, normal.tensor[2 * plane + centerIdx], 1e-5f);

        // Narrow crop 2x100 -> clamps min width to 16.
        PpOcrPrePostProcessor.RecognizerInput narrow =
                PpOcrPrePostProcessor.prepareRecognizerInput(
                        new int[10 * 100], 10, 100, new OcrResult.RectBox(2, 0, 4, 100));
        Assert.assertEquals(48, narrow.height);
        Assert.assertEquals(16, narrow.width);

        // Extremely wide crop 5000x10 -> clamps max width to 3200.
        PpOcrPrePostProcessor.RecognizerInput wide =
                PpOcrPrePostProcessor.prepareRecognizerInput(
                        new int[5000 * 10], 5000, 10, new OcrResult.RectBox(0, 0, 5000, 10));
        Assert.assertEquals(48, wide.height);
        Assert.assertEquals(3200, wide.width);
    }

    @Test
    public void decodeCtcWithWordsCollapsesRepeatsSplitsWordsAndMapsMonotonicBounds() {
        List<String> dict = Arrays.asList(
                "",     // 0: CTC blank
                "П",    // 1
                "р",    // 2
                "и",    // 3
                "в",    // 4
                "е",    // 5
                "т",    // 6
                "W",    // 7
                "o",    // 8
                "r",    // 9
                "l",    // 10
                "d",    // 11
                " ");   // 12: space

        // Sequence: "П П р и в 0 е т _ W o r l 0 l d 0" -> "Привет World" (with space + blank).
        // Let's also verify blank separates duplicate 'l' if tested separately; here "Привет World":
        int[] classes = new int[] {
                0, 1, 1, 2, 3, 4, 5, 6, 6, 12, 12, 7, 8, 9, 10, 11, 0
        };
        float[][] logits = buildLogits(classes, dict.size());
        OcrResult.RectBox lineBox = new OcrResult.RectBox(100, 40, 440, 80);

        OcrResult.OcrLine line =
                PpOcrPrePostProcessor.decodeCtcWithWords(logits, dict, lineBox, "cyrillic");

        Assert.assertNotNull(line);
        Assert.assertEquals("Привет World", line.text);
        Assert.assertEquals(lineBox, line.bounds);
        Assert.assertEquals("cyrillic", line.language);
        Assert.assertEquals(2, line.words.size());

        OcrResult.OcrWord first = line.words.get(0);
        OcrResult.OcrWord second = line.words.get(1);
        Assert.assertEquals("Привет", first.text);
        Assert.assertEquals("World", second.text);

        Assert.assertTrue(lineBox.left <= first.bounds.left);
        Assert.assertTrue(first.bounds.left < first.bounds.right);
        Assert.assertTrue(first.bounds.right <= second.bounds.left);
        Assert.assertTrue(second.bounds.left < second.bounds.right);
        Assert.assertTrue(second.bounds.right <= lineBox.right);
        Assert.assertEquals(lineBox.top, first.bounds.top);
        Assert.assertEquals(lineBox.bottom, first.bounds.bottom);
        Assert.assertEquals(lineBox.top, second.bounds.top);
        Assert.assertEquals(lineBox.bottom, second.bounds.bottom);
    }

    @Test
    public void decodeCtcWithWordsPreservesBlankSeparatedRepeatsSkipsOutOfRangeAndHandlesCjkAndEmpty() {
        List<String> dict = Arrays.asList("", "H", "e", "l", "o", "你", "好", "世", "界", " ");
        OcrResult.RectBox lineBox = new OcrResult.RectBox(10, 20, 210, 60);

        // Blank 0 between 'l' (3) and 'l' (3) preserves both 'l's -> "Hello";
        // Out-of-range indices (-1? no, argmax produces 0..C-1 where C > dict.size()) skipped safely.
        int[] helloClasses = new int[] { 1, 2, 3, 0, 3, 99, 4 };
        float[][] helloLogits = buildLogits(helloClasses, 120);
        OcrResult.OcrLine helloLine =
                PpOcrPrePostProcessor.decodeCtcWithWords(helloLogits, dict, lineBox, "en");
        Assert.assertNotNull(helloLine);
        Assert.assertEquals("Hello", helloLine.text);
        Assert.assertEquals(1, helloLine.words.size());
        Assert.assertEquals("Hello", helloLine.words.get(0).text);

        // CJK spaceless line -> single word with valid box inside lineBox.
        int[] cjkClasses = new int[] { 0, 5, 5, 6, 7, 8, 0 };
        OcrResult.OcrLine cjkLine = PpOcrPrePostProcessor.decodeCtcWithWords(
                buildLogits(cjkClasses, dict.size()), dict, lineBox, "cjk");
        Assert.assertNotNull(cjkLine);
        Assert.assertEquals("你好世界", cjkLine.text);
        Assert.assertEquals(1, cjkLine.words.size());
        Assert.assertEquals("你好世界", cjkLine.words.get(0).text);
        Assert.assertTrue(cjkLine.words.get(0).bounds.left >= lineBox.left);
        Assert.assertTrue(cjkLine.words.get(0).bounds.right <= lineBox.right);

        // Only blank and whitespace logits -> returns null.
        int[] blankSpaceClasses = new int[] { 0, 9, 0, 9, 0 };
        Assert.assertNull(PpOcrPrePostProcessor.decodeCtcWithWords(
                buildLogits(blankSpaceClasses, dict.size()), dict, lineBox, "en"));
    }

    @Test
    public void groupLinesIntoDocumentHandlesEmptyAndGroupsNearbyLinesVertically() {
        Assert.assertTrue(
                PpOcrPrePostProcessor.groupLinesIntoDocument(Collections.<OcrResult.OcrLine>emptyList())
                        .isEmpty());

        OcrResult.RectBox b1 = new OcrResult.RectBox(20, 20, 200, 50);
        OcrResult.RectBox b2 = new OcrResult.RectBox(20, 62, 220, 92);
        OcrResult.RectBox b3 = new OcrResult.RectBox(20, 240, 180, 270);

        OcrResult.OcrLine l1 = new OcrResult.OcrLine(
                "First line", b1, "en", 0f,
                Collections.singletonList(new OcrResult.OcrWord("First", b1, "en")));
        OcrResult.OcrLine l2 = new OcrResult.OcrLine(
                "Second line", b2, "en", 0f,
                Collections.singletonList(new OcrResult.OcrWord("Second", b2, "en")));
        OcrResult.OcrLine l3 = new OcrResult.OcrLine(
                "Separate block", b3, "en", 0f,
                Collections.singletonList(new OcrResult.OcrWord("Separate", b3, "en")));

        OcrResult.OcrDocument doc =
                PpOcrPrePostProcessor.groupLinesIntoDocument(Arrays.asList(l1, l2, l3));

        Assert.assertEquals(2, doc.blocks.size());
        Assert.assertEquals(2, doc.blocks.get(0).lines.size());
        Assert.assertEquals("First line\nSecond line", doc.blocks.get(0).text);
        Assert.assertEquals(new OcrResult.RectBox(20, 20, 220, 92), doc.blocks.get(0).bounds);
        Assert.assertEquals(1, doc.blocks.get(1).lines.size());
        Assert.assertEquals("Separate block", doc.blocks.get(1).text);
    }

    @Test
    public void decodeCtcWithWordsSupportsFlatLogitsAndStrictBoundsOnTightBox() {
        List<String> dict = Arrays.asList("", "A", "B", " ");
        // Two words "A" and "B" packed into a 2-pixel-wide box [10, 5, 12, 15].
        int[] classes = new int[] { 1, 3, 2 };
        float[][] twoDim = buildLogits(classes, dict.size());
        float[] flat = new float[classes.length * dict.size()];
        for (int t = 0; t < classes.length; t++) {
            System.arraycopy(twoDim[t], 0, flat, t * dict.size(), dict.size());
        }
        // Verify NaN at class 0 does not block valid class prediction.
        flat[0] = Float.NaN;

        OcrResult.RectBox tightBox = new OcrResult.RectBox(10, 5, 12, 15);
        OcrResult.OcrLine line = PpOcrPrePostProcessor.decodeCtcWithWords(
                flat, classes.length, dict.size(), dict, tightBox, "en");

        Assert.assertNotNull(line);
        Assert.assertEquals("A B", line.text);
        Assert.assertEquals(2, line.words.size());
        Assert.assertEquals(new OcrResult.RectBox(10, 5, 11, 15), line.words.get(0).bounds);
        Assert.assertEquals(new OcrResult.RectBox(11, 5, 12, 15), line.words.get(1).bounds);
    }

    @Test
    public void groupLinesIntoDocumentSplitsSideBySideColumnsAndLargeHeightDifferences() {
        OcrResult.RectBox leftCol = new OcrResult.RectBox(10, 20, 100, 50);
        OcrResult.RectBox rightCol = new OcrResult.RectBox(300, 20, 420, 50);
        OcrResult.RectBox bodyUnderRight = new OcrResult.RectBox(300, 55, 420, 70);

        OcrResult.OcrLine l1 = new OcrResult.OcrLine(
                "Left", leftCol, "en", 0f,
                Collections.singletonList(new OcrResult.OcrWord("Left", leftCol, "en")));
        OcrResult.OcrLine l2 = new OcrResult.OcrLine(
                "Right", rightCol, "en", 0f,
                Collections.singletonList(new OcrResult.OcrWord("Right", rightCol, "en")));
        OcrResult.OcrLine l3 = new OcrResult.OcrLine(
                "Small", bodyUnderRight, "en", 0f,
                Collections.singletonList(new OcrResult.OcrWord("Small", bodyUnderRight, "en")));

        OcrResult.OcrDocument doc =
                PpOcrPrePostProcessor.groupLinesIntoDocument(Arrays.asList(l1, l2, l3));
        Assert.assertEquals(2, doc.blocks.size());
        Assert.assertEquals("Left", doc.blocks.get(0).text);
        Assert.assertEquals("Right\nSmall", doc.blocks.get(1).text);

        // Height mismatch > 2.2x splits blocks even when vertically close.
        OcrResult.RectBox bigTitle = new OcrResult.RectBox(10, 10, 200, 110);
        OcrResult.RectBox tinyCaption = new OcrResult.RectBox(10, 115, 200, 135);
        OcrResult.OcrDocument splitDoc = PpOcrPrePostProcessor.groupLinesIntoDocument(Arrays.asList(
                new OcrResult.OcrLine("Title", bigTitle, "en", 0f,
                        Collections.singletonList(new OcrResult.OcrWord("Title", bigTitle, "en"))),
                new OcrResult.OcrLine("Caption", tinyCaption, "en", 0f,
                        Collections.singletonList(new OcrResult.OcrWord("Caption", tinyCaption, "en")))));
        Assert.assertEquals(2, splitDoc.blocks.size());
    }

    private static void fillRect(
            float[] map,
            int mapWidth,
            int left,
            int top,
            int right,
            int bottom,
            float value) {
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                map[y * mapWidth + x] = value;
            }
        }
    }

    private static float[][] buildLogits(int[] argmaxClasses, int numClasses) {
        float[][] logits = new float[argmaxClasses.length][numClasses];
        for (int t = 0; t < argmaxClasses.length; t++) {
            for (int c = 0; c < numClasses; c++) {
                logits[t][c] = -10.0f;
            }
            logits[t][argmaxClasses[t]] = 10.0f;
        }
        return logits;
    }
}
