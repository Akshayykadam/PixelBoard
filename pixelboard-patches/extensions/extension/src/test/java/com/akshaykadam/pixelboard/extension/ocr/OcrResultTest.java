package com.akshaykadam.pixelboard.extension.ocr;

import android.graphics.Point;
import android.graphics.Rect;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class OcrResultTest {

    @Test
    public void rectBoxNormalizesDegenerateAndInvertedBounds() {
        OcrResult.RectBox collapsed = new OcrResult.RectBox(10, 20, 10, 20);
        Assert.assertEquals(10, collapsed.left);
        Assert.assertEquals(20, collapsed.top);
        Assert.assertEquals(11, collapsed.right);
        Assert.assertEquals(21, collapsed.bottom);

        OcrResult.RectBox inverted = new OcrResult.RectBox(50, 60, 12, 15);
        Assert.assertEquals(50, inverted.left);
        Assert.assertEquals(60, inverted.top);
        Assert.assertEquals(51, inverted.right);
        Assert.assertEquals(61, inverted.bottom);

        Rect androidRect = inverted.toAndroidRect();
        Assert.assertEquals(new Rect(50, 60, 51, 61), androidRect);
    }

    @Test
    public void rectBoxProducesClockwiseAxisAlignedCornersWithEqualOppositeSides() {
        OcrResult.RectBox box = new OcrResult.RectBox(12, 24, 112, 74);
        List<Point> corners = box.toAxisAlignedCorners();

        Assert.assertEquals(4, corners.size());
        Assert.assertEquals(new Point(12, 24), corners.get(0));
        Assert.assertEquals(new Point(112, 24), corners.get(1));
        Assert.assertEquals(new Point(112, 74), corners.get(2));
        Assert.assertEquals(new Point(12, 74), corners.get(3));

        double topEdge = Math.hypot(
                corners.get(1).x - corners.get(0).x,
                corners.get(1).y - corners.get(0).y);
        double bottomEdge = Math.hypot(
                corners.get(2).x - corners.get(3).x,
                corners.get(2).y - corners.get(3).y);
        double rightEdge = Math.hypot(
                corners.get(2).x - corners.get(1).x,
                corners.get(2).y - corners.get(1).y);
        double leftEdge = Math.hypot(
                corners.get(0).x - corners.get(3).x,
                corners.get(0).y - corners.get(3).y);

        Assert.assertEquals(topEdge, bottomEdge, 0.0d);
        Assert.assertEquals(rightEdge, leftEdge, 0.0d);
    }

    @Test
    public void ocrWordRejectsNullEmptyAndBlankText() {
        OcrResult.RectBox bounds = new OcrResult.RectBox(0, 0, 20, 10);

        for (String invalid : Arrays.asList(null, "", "   ", "\t\n")) {
            try {
                new OcrResult.OcrWord(invalid, bounds, "en");
                Assert.fail("Expected IllegalArgumentException for blank text");
            } catch (IllegalArgumentException expected) {
                // Expected.
            }
        }

        OcrResult.OcrWord valid = new OcrResult.OcrWord("  hello  ", bounds, "en");
        Assert.assertEquals("hello", valid.text);
        Assert.assertEquals(bounds, valid.bounds);
        Assert.assertEquals("en", valid.language);
    }

    @Test
    public void ocrDocumentEmptyAndFullTextBehavior() {
        OcrResult.OcrDocument empty = OcrResult.OcrDocument.empty();
        Assert.assertTrue(empty.isEmpty());
        Assert.assertEquals("", empty.fullText());

        OcrResult.RectBox b1 = new OcrResult.RectBox(0, 0, 100, 30);
        OcrResult.RectBox b2 = new OcrResult.RectBox(0, 40, 100, 70);
        OcrResult.OcrWord w1 = new OcrResult.OcrWord("Привет", b1, "ru");
        OcrResult.OcrWord w2 = new OcrResult.OcrWord("мир", b2, "ru");
        OcrResult.OcrLine l1 = new OcrResult.OcrLine(
                "Привет", b1, "ru", 0f, Collections.singletonList(w1));
        OcrResult.OcrLine l2 = new OcrResult.OcrLine(
                "мир", b2, "ru", 0f, Collections.singletonList(w2));
        OcrResult.OcrBlock block1 = new OcrResult.OcrBlock(
                "Привет", b1, "ru", Collections.singletonList(l1));
        OcrResult.OcrBlock block2 = new OcrResult.OcrBlock(
                "мир", b2, "ru", Collections.singletonList(l2));

        OcrResult.OcrDocument doc = new OcrResult.OcrDocument(Arrays.asList(block1, block2));
        Assert.assertFalse(doc.isEmpty());
        Assert.assertEquals("Привет\nмир", doc.fullText());
    }
}
