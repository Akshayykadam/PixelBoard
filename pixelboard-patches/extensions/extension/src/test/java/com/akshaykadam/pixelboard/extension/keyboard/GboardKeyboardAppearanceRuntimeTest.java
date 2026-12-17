package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.graphics.Path;
import android.graphics.RectF;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public final class GboardKeyboardAppearanceRuntimeTest {
    @Test
    public void recognizesTheStockOutlineHost() {
        assertTrue(GboardKeyboardAppearanceRuntime.isKeyboardBase(".keyboard-base-area"));
        assertTrue(GboardKeyboardAppearanceRuntime.isKeyboardBase(".keyboard-base-area.keyboard-outline"));
        assertFalse(GboardKeyboardAppearanceRuntime.isKeyboardBase(".keyboard-base-area-other"));
    }

    @Test
    public void invertedOutlineFillsTheCornersAndBodyWithoutCoveringTheNotch() {
        Path silhouette = new Path();
        GboardKeyboardAppearanceRuntime.buildInvertedShape(silhouette, 0, 0, 160, 100, 24);
        Path left = new Path();
        left.addRect(new RectF(0, 9, 3, 23), Path.Direction.CW);
        assertTrue(left.op(silhouette, Path.Op.INTERSECT));
        assertFalse(left.isEmpty());
        Path center = new Path();
        center.addRect(new RectF(30, 0, 130, 23), Path.Direction.CW);
        assertTrue(center.op(silhouette, Path.Op.INTERSECT));
        assertTrue(center.isEmpty());
        Path body = new Path();
        body.addRect(new RectF(30, 25, 130, 95), Path.Direction.CW);
        assertTrue(body.op(silhouette, Path.Op.DIFFERENCE));
        assertTrue(body.isEmpty());
    }
}
