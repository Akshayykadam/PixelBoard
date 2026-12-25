package com.akshaykadam.pixelboard.extension.keyboard;

import org.junit.Assert;
import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public class GboardExpressiveLookRuntimeTest {

    @Test
    public void sunburstPeaksTouchTheRadius() {
        Assert.assertEquals(50f, GboardExpressiveLookRuntime.sunburstRadius(50f, 0), 0.001f);
        Assert.assertEquals(50f, GboardExpressiveLookRuntime.sunburstRadius(
                50f, 2 * Math.PI / GboardExpressiveLookRuntime.SUNBURST_WAVES), 0.001f);
    }

    @Test
    public void sunburstValleysAreGentle() {
        double valley = Math.PI / GboardExpressiveLookRuntime.SUNBURST_WAVES;
        float expected = 50f * (1 - 2 * GboardExpressiveLookRuntime.SUNBURST_DEPTH);
        Assert.assertEquals(expected, GboardExpressiveLookRuntime.sunburstRadius(50f, valley), 0.001f);
        Assert.assertTrue(expected > 44f);
    }

    @Test
    public void activeToolbarKeysMorphIntoFourLeafClover() {
        // Gboard marks the open menu key and the dictating mic key as activated.
        Assert.assertEquals(1f, GboardExpressiveLookRuntime.sunburstTargetCloverWeight(true), 0.0001f);
        Assert.assertEquals(0f, GboardExpressiveLookRuntime.sunburstTargetCloverWeight(false), 0.0001f);
        Assert.assertEquals(1f, GboardExpressiveLookRuntime.sunburstTargetScale(false, true), 0.0001f);
        Assert.assertEquals(50f,
                GboardExpressiveLookRuntime.cloverRadius(50f, Math.PI / 4, GboardExpressiveLookRuntime.CLOVER_DEPTH),
                0.001f);
        Assert.assertTrue(
                GboardExpressiveLookRuntime.cloverRadius(50f, 0, GboardExpressiveLookRuntime.CLOVER_DEPTH) < 45f);
    }

    @Test
    public void restingToolbarKeysStaySunbursts() {
        Assert.assertEquals(GboardExpressiveLookRuntime.SUNBURST_DEPTH,
                GboardExpressiveLookRuntime.sunburstTargetDepth(false, false), 0.0001f);
        Assert.assertEquals(1f, GboardExpressiveLookRuntime.sunburstTargetScale(false, false), 0.0001f);
    }

    @Test
    public void pressingSquishesTheShapeAndSoftensItTowardACircle() {
        float pressedDepth = GboardExpressiveLookRuntime.sunburstTargetDepth(true, false);
        Assert.assertTrue(pressedDepth > 0f);
        Assert.assertTrue(pressedDepth < GboardExpressiveLookRuntime.SUNBURST_DEPTH);
        Assert.assertTrue(GboardExpressiveLookRuntime.sunburstTargetScale(true, false) < 1f);
        Assert.assertTrue(GboardExpressiveLookRuntime.sunburstTargetScale(true, true) < 1f);
    }

    @Test
    public void flatDepthDrawsAPerfectCircle() {
        for (int i = 0; i < 24; i++) {
            double theta = 2 * Math.PI * i / 24;
            Assert.assertEquals(50f, GboardExpressiveLookRuntime.sunburstRadius(50f, theta, 0f), 0.001f);
        }
    }

    @Test
    public void toolbarSideSpacingAndIconScaleApplyToSunburstToolbar() {
        Assert.assertEquals(
                GboardExpressiveLookRuntime.TOOLBAR_SIDE_SPACING_DP,
                GboardExpressiveLookRuntime.toolbarSideSpacingDp(true));
        Assert.assertEquals(0, GboardExpressiveLookRuntime.toolbarSideSpacingDp(false));
        Assert.assertTrue(GboardExpressiveLookRuntime.TOOLBAR_ACCESS_POINT_ICON_SCALE > 1.0f);
    }

    @Test
    public void keyboardEntrancePlaysOnlyForTheFirstViewInAWindow() {
        // Genuine window show: bounce on and system animations on.
        Assert.assertTrue(GboardExpressiveLookRuntime.shouldAnimateKeyboardEntrance(
                false, true, true));
        // Panel switch (?123 / =\< / ABC) inside an already-showing window must not
        // replay the slide, even with key bounce enabled (issue #293).
        Assert.assertFalse(GboardExpressiveLookRuntime.shouldAnimateKeyboardEntrance(
                true, true, true));
        Assert.assertFalse(GboardExpressiveLookRuntime.shouldAnimateKeyboardEntrance(
                false, false, true));
        Assert.assertFalse(GboardExpressiveLookRuntime.shouldAnimateKeyboardEntrance(
                false, true, false));
    }

    @Test
    public void headerSpacingKeepsStockHeightWithoutTranslationSlide() throws Exception {
        // Re-applying an 8dp top height/padding inset after every panel bind
        // (Gboard resets header height/padding on ?123 / ABC) caused a toolbar
        // slide, a crossfade-interrupting animator cancel, a one-frame IME
        // height dip, and an emoji-panel height jump (issues #288, #293).
        String source = new String(Files.readAllBytes(Paths.get(
                "src/main/java/com/akshaykadam/pixelboard/extension/keyboard/"
                        + "GboardExpressiveLookRuntime.java")), StandardCharsets.UTF_8);

        Assert.assertFalse(source.contains("headerView.animate()"));
        Assert.assertFalse(source.contains("animateTopShift"));
        Assert.assertFalse(source.contains("TOOLBAR_TOP_SPACING_DP"));
        Assert.assertFalse(source.contains("toolbarTopSpacingDp"));
        Assert.assertTrue(source.contains("return !layoutChanged;"));
    }

    @Test
    public void keyboardEntranceSlideSkipsViewsGboardHasTransformed() {
        Assert.assertTrue(GboardExpressiveLookRuntime.canSlideKeyboardEntrance(1f, 1f, 0f, 0f));
        // One-handed mode shrinks and shifts the keyboard view.
        Assert.assertFalse(GboardExpressiveLookRuntime.canSlideKeyboardEntrance(0.8f, 0.8f, 0f, 0f));
        Assert.assertFalse(GboardExpressiveLookRuntime.canSlideKeyboardEntrance(1f, 1f, 120f, 0f));
        Assert.assertFalse(GboardExpressiveLookRuntime.canSlideKeyboardEntrance(1f, 1f, 0f, 40f));
    }

    @Test
    public void headerSunburstIsFifteenPercentWiderAndFitsInsideTheKey() {
        Assert.assertEquals(36.8f, GboardExpressiveLookRuntime.sunburstDiameter(40, 1f, false), 0.001f);
        Assert.assertEquals(32f, GboardExpressiveLookRuntime.sunburstDiameter(40, 1f, true), 0.001f);
    }

    @Test
    public void headerSunburstStopsGrowingAboveTheStockCircleSize() {
        Assert.assertEquals(39.1f, GboardExpressiveLookRuntime.sunburstDiameter(60, 1f, false), 0.001f);
        Assert.assertEquals(78.2f, GboardExpressiveLookRuntime.sunburstDiameter(120, 2f, false), 0.001f);
        Assert.assertEquals(48f, GboardExpressiveLookRuntime.sunburstDiameter(60, 1f, true), 0.001f);
    }
}
