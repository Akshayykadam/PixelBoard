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
public final class GboardOcrBridgeTest {

    public static final class FakeElement {
        public final String text;
        public final Rect rect;
        public final List<Point> corners;
        public final String language;

        public FakeElement(
                String text,
                Rect rect,
                List<Point> corners,
                String language) {
            this.text = text;
            this.rect = rect;
            this.corners = corners;
            this.language = language;
        }
    }

    public static final class FakeLine {
        public final String text;
        public final Rect rect;
        public final List<Point> corners;
        public final String language;
        public final List<?> elements;
        public final float angle;

        public FakeLine(
                String text,
                Rect rect,
                List<Point> corners,
                String language,
                List<?> elements,
                float angle) {
            this.text = text;
            this.rect = rect;
            this.corners = corners;
            this.language = language;
            this.elements = elements;
            this.angle = angle;
        }
    }

    public static final class FakeTextBlock {
        public final String text;
        public final Rect rect;
        public final List<Point> corners;
        public final String language;
        public final List<?> lines;

        public FakeTextBlock(
                String text,
                Rect rect,
                List<Point> corners,
                String language,
                List<?> lines) {
            this.text = text;
            this.rect = rect;
            this.corners = corners;
            this.language = language;
            this.lines = lines;
        }
    }

    public static final class FakeText {
        public final List<?> blocks;

        public FakeText(List<?> blocks) {
            this.blocks = blocks;
        }
    }

    public interface FakeOnSuccessCallback {
        void e(Object result);
    }

    public static final class FakeTaskImpl {
        public Object result;
        public Exception exception;
        public boolean tryResultCalled;
        public FakeOnSuccessCallback attachedListener;

        public FakeTaskImpl() {
        }

        public boolean d(Object value) {
            tryResultCalled = true;
            return true;
        }

        public void q(Object value) {
            this.result = value;
            if (attachedListener != null && value != null) {
                attachedListener.e(value);
            }
        }

        public void p(Exception error) {
            this.exception = error;
        }

        public FakeTaskImpl n(FakeOnSuccessCallback listener) {
            this.attachedListener = listener;
            if (result != null && listener != null) {
                listener.e(result);
            }
            return this;
        }
    }

    @Test
    public void convertsOcrDocumentHierarchyAndPreservesRectangleInvariant() {
        GboardOcrBridge bridge = GboardOcrBridge.create(
                FakeTaskImpl.class,
                FakeText.class,
                FakeTextBlock.class,
                FakeLine.class,
                FakeElement.class);

        OcrResult.RectBox w1Box = new OcrResult.RectBox(10, 20, 80, 50);
        OcrResult.RectBox w2Box = new OcrResult.RectBox(90, 20, 160, 50);
        OcrResult.RectBox line1Box = new OcrResult.RectBox(10, 20, 160, 50);
        OcrResult.RectBox w3Box = new OcrResult.RectBox(12, 80, 92, 110);
        OcrResult.RectBox line2Box = new OcrResult.RectBox(12, 80, 92, 110);

        OcrResult.OcrWord word1 = new OcrResult.OcrWord("Привет", w1Box, "ru");
        OcrResult.OcrWord word2 = new OcrResult.OcrWord("мир", w2Box, "ru");
        OcrResult.OcrLine line1 = new OcrResult.OcrLine(
                "Привет мир", line1Box, "ru", 1.5f, Arrays.asList(word1, word2));
        OcrResult.OcrBlock block1 = new OcrResult.OcrBlock(
                "Привет мир", line1Box, "ru", Collections.singletonList(line1));

        OcrResult.OcrWord word3 = new OcrResult.OcrWord("Scan", w3Box, "en");
        OcrResult.OcrLine line2 = new OcrResult.OcrLine(
                "Scan", line2Box, "en", 0.0f, Collections.singletonList(word3));
        OcrResult.OcrBlock block2 = new OcrResult.OcrBlock(
                "Scan", line2Box, "en", Collections.singletonList(line2));

        OcrResult.OcrDocument doc = new OcrResult.OcrDocument(Arrays.asList(block1, block2));

        Object converted = bridge.toGboardText(doc);
        Assert.assertTrue(converted instanceof FakeText);
        FakeText text = (FakeText) converted;
        Assert.assertEquals(2, text.blocks.size());

        FakeTextBlock outBlock1 = (FakeTextBlock) text.blocks.get(0);
        Assert.assertEquals("Привет мир", outBlock1.text);
        Assert.assertEquals("ru", outBlock1.language);
        assertRectangleInvariant(outBlock1.rect, outBlock1.corners);
        Assert.assertEquals(1, outBlock1.lines.size());

        FakeLine outLine1 = (FakeLine) outBlock1.lines.get(0);
        Assert.assertEquals("Привет мир", outLine1.text);
        Assert.assertEquals(1.5f, outLine1.angle, 0.0001f);
        assertRectangleInvariant(outLine1.rect, outLine1.corners);
        Assert.assertEquals(2, outLine1.elements.size());

        FakeElement outWord1 = (FakeElement) outLine1.elements.get(0);
        FakeElement outWord2 = (FakeElement) outLine1.elements.get(1);
        Assert.assertEquals("Привет", outWord1.text);
        Assert.assertEquals("ru", outWord1.language);
        assertRectangleInvariant(outWord1.rect, outWord1.corners);
        Assert.assertEquals("мир", outWord2.text);
        assertRectangleInvariant(outWord2.rect, outWord2.corners);

        FakeTextBlock outBlock2 = (FakeTextBlock) text.blocks.get(1);
        FakeLine outLine2 = (FakeLine) outBlock2.lines.get(0);
        FakeElement outWord3 = (FakeElement) outLine2.elements.get(0);
        Assert.assertEquals("Scan", outWord3.text);
        Assert.assertEquals("en", outWord3.language);
        assertRectangleInvariant(outWord3.rect, outWord3.corners);
    }

    @Test
    public void convertsEmptyDocumentAndSynthesizesFallbackElementForWordlessLine() {
        GboardOcrBridge bridge = GboardOcrBridge.create(
                FakeTaskImpl.class,
                FakeText.class,
                FakeTextBlock.class,
                FakeLine.class,
                FakeElement.class);

        FakeText emptyText = (FakeText) bridge.toGboardText(OcrResult.OcrDocument.empty());
        Assert.assertNotNull(emptyText);
        Assert.assertTrue(emptyText.blocks.isEmpty());

        FakeText nullText = (FakeText) bridge.toGboardText(null);
        Assert.assertNotNull(nullText);
        Assert.assertTrue(nullText.blocks.isEmpty());

        OcrResult.RectBox box = new OcrResult.RectBox(5, 10, 50, 30);
        OcrResult.OcrLine wordlessLine = new OcrResult.OcrLine(
                "  Текст  ", box, "ru", Float.NaN, Collections.<OcrResult.OcrWord>emptyList());
        OcrResult.OcrBlock block = new OcrResult.OcrBlock(
                "Текст", box, "ru", Collections.singletonList(wordlessLine));
        FakeText synthesized = (FakeText) bridge.toGboardText(
                new OcrResult.OcrDocument(Collections.singletonList(block)));

        Assert.assertEquals(1, synthesized.blocks.size());
        FakeTextBlock outBlock = (FakeTextBlock) synthesized.blocks.get(0);
        FakeLine outLine = (FakeLine) outBlock.lines.get(0);
        Assert.assertEquals(0.0f, outLine.angle, 0.0f);
        Assert.assertEquals(1, outLine.elements.size());
        FakeElement outElement = (FakeElement) outLine.elements.get(0);
        Assert.assertEquals("Текст", outElement.text);
        assertRectangleInvariant(outElement.rect, outElement.corners);
    }

    @Test
    public void createsCompletesAndFailsObfuscatedTaskImpl() {
        GboardOcrBridge bridge = GboardOcrBridge.create(
                FakeTaskImpl.class,
                FakeText.class,
                FakeTextBlock.class,
                FakeLine.class,
                FakeElement.class);

        Object rawTask = bridge.newTask();
        Assert.assertTrue(rawTask instanceof FakeTaskImpl);
        FakeTaskImpl task = (FakeTaskImpl) rawTask;

        Object gboardText = bridge.toGboardText(OcrResult.OcrDocument.empty());
        bridge.completeTask(task, gboardText);
        Assert.assertSame(gboardText, task.result);
        Assert.assertNull(task.exception);
        Assert.assertFalse(task.tryResultCalled);

        FakeTaskImpl failedTask = (FakeTaskImpl) bridge.newTask();
        OcrException error = new OcrException("failure");
        bridge.failTask(failedTask, error);
        Assert.assertNull(failedTask.result);
        Assert.assertSame(error, failedTask.exception);
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsNullBridgeTypes() {
        GboardOcrBridge.create(
                null,
                FakeText.class,
                FakeTextBlock.class,
                FakeLine.class,
                FakeElement.class);
    }

    private static void assertRectangleInvariant(Rect rect, List<Point> corners) {
        Assert.assertNotNull(rect);
        Assert.assertTrue(rect.left < rect.right);
        Assert.assertTrue(rect.top < rect.bottom);
        Assert.assertNotNull(corners);
        Assert.assertEquals(4, corners.size());

        Point p0 = corners.get(0);
        Point p1 = corners.get(1);
        Point p2 = corners.get(2);
        Point p3 = corners.get(3);

        double topEdge = Math.hypot(p1.x - p0.x, p1.y - p0.y);
        double bottomEdge = Math.hypot(p3.x - p2.x, p3.y - p2.y);
        double rightEdge = Math.hypot(p2.x - p1.x, p2.y - p1.y);
        double leftEdge = Math.hypot(p0.x - p3.x, p0.y - p3.y);

        Assert.assertEquals(topEdge, bottomEdge, 0.0d);
        Assert.assertEquals(rightEdge, leftEdge, 0.0d);
    }
}
