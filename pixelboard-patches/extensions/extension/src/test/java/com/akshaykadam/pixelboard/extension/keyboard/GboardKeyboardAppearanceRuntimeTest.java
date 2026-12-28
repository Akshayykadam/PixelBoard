package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.drawable.ColorDrawable;
import android.inputmethodservice.InputMethodService.Insets;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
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
    public void invertedCornersSkipFloatingAndOneHandedHosts() {
        Context context = RuntimeEnvironment.getApplication();
        FrameLayout base = new FrameLayout(context);
        base.setLayoutParams(new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        assertTrue(GboardKeyboardAppearanceRuntime.allowsInvertedCorners(base));

        KeyboardSideFrame side = new KeyboardSideFrame(context);
        FrameLayout sideControlsHolder = new FrameLayout(context);
        sideControlsHolder.addView(side);
        base.addView(sideControlsHolder);
        assertFalse(GboardKeyboardAppearanceRuntime.allowsInvertedCorners(base));
        side.setVisibility(View.GONE);
        assertTrue(GboardKeyboardAppearanceRuntime.allowsInvertedCorners(base));

        base.getLayoutParams().width = ViewGroup.LayoutParams.WRAP_CONTENT;
        assertFalse(GboardKeyboardAppearanceRuntime.allowsInvertedCorners(base));
    }

    @Test
    public void dockedCornerStripResizesTheAppToTheNotchAndLeavesItTouchable() {
        Insets insets = new Insets();
        insets.contentTopInsets = 120;
        insets.visibleTopInsets = 120;
        insets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION;
        insets.touchableRegion.set(20, 120, 320, 420);
        insets.touchableRegion.union(new Rect(330, 120, 370, 170));

        assertTrue(GboardKeyboardAppearanceRuntime.applyCornerInsets(insets, 20, 120, 320, 28));
        assertEquals(148, insets.contentTopInsets);
        assertEquals(148, insets.visibleTopInsets);
        assertFalse(insets.touchableRegion.contains(150, 147));
        assertTrue(insets.touchableRegion.contains(150, 148));
        assertTrue(insets.touchableRegion.contains(350, 130));
        assertFalse(GboardKeyboardAppearanceRuntime.applyCornerInsets(insets, 20, 120, 320, 28));
    }

    @Test
    public void cornerInsetsPreserveNativeBoundsWhenACandidatePanelExtendsHigher() {
        Insets insets = new Insets();
        insets.contentTopInsets = 120;
        insets.visibleTopInsets = 96;
        insets.touchableInsets = Insets.TOUCHABLE_INSETS_REGION;
        insets.touchableRegion.set(20, 96, 320, 420);

        assertFalse(GboardKeyboardAppearanceRuntime.applyCornerInsets(insets, 20, 120, 320, 28));
        assertEquals(120, insets.contentTopInsets);
        assertEquals(96, insets.visibleTopInsets);
        assertTrue(insets.touchableRegion.contains(150, 120));
    }

    @Test
    public void headerInsetsPreserveNativeHeightAndVerticalPaddingOnRebind() {
        Context context = RuntimeEnvironment.getApplication();
        View header = new View(context);
        header.setLayoutParams(new ViewGroup.LayoutParams(300, 60));
        header.setPadding(3, 7, 5, 11);
        GboardExpressiveLookRuntime.HeaderSideSpacing spacing =
                new GboardExpressiveLookRuntime.HeaderSideSpacing(header);

        spacing.apply(header, 12);
        spacing.apply(header, 12);
        assertEquals(60, header.getLayoutParams().height);
        assertEquals(15, header.getPaddingLeft());
        assertEquals(7, header.getPaddingTop());
        assertEquals(17, header.getPaddingRight());
        assertEquals(11, header.getPaddingBottom());

        header.getLayoutParams().height = 48;
        header.setPadding(4, 8, 6, 12);
        spacing.apply(header, 12);
        assertEquals(48, header.getLayoutParams().height);
        assertEquals(16, header.getPaddingLeft());
        assertEquals(8, header.getPaddingTop());
        assertEquals(18, header.getPaddingRight());
        assertEquals(12, header.getPaddingBottom());

        spacing.apply(header, 0);
        assertEquals(4, header.getPaddingLeft());
        assertEquals(6, header.getPaddingRight());
    }

    @Test
    public void sunburstAnchorFollowsAnEndAlignedIconInsideAWideKey() {
        Context context = RuntimeEnvironment.getApplication();
        FrameLayout key = new FrameLayout(context);
        ImageView icon = new ImageView(context);
        icon.setImageDrawable(new ColorDrawable(Color.WHITE));
        FrameLayout.LayoutParams iconParams = new FrameLayout.LayoutParams(
                20, 20, Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        iconParams.rightMargin = 20;
        key.addView(icon, iconParams);
        key.measure(View.MeasureSpec.makeMeasureSpec(120, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(56, View.MeasureSpec.EXACTLY));
        key.layout(0, 0, 120, 56);
        Rect bounds = new Rect();

        assertTrue(GboardExpressiveLookRuntime.findToolbarIconBounds(key, bounds, new RectF()));
        assertEquals(90f, bounds.exactCenterX(), 0f);
        assertEquals(28f, bounds.exactCenterY(), 0f);

        icon.setVisibility(View.GONE);
        assertFalse(GboardExpressiveLookRuntime.findToolbarIconBounds(key, bounds, new RectF()));
    }

    private static final class KeyboardSideFrame extends View {
        KeyboardSideFrame(Context context) {
            super(context);
        }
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
