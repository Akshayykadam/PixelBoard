/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.keyboard;

import android.animation.ValueAnimator;
import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.InsetDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.ImageView;

import com.akshaykadam.pixelboard.extension.settings.GboardExpressiveLookSettings;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Material 3 Expressive look and motion (issue #133): sunburst-shaped toolbar
 * buttons with press/rotation morphs, no divider line above the emoji row at
 * the rounded keyboard top, spring key-press/popup physics, and smooth panel
 * and toolbar spacing transitions.
 *
 * <p>Called from Gboard's top-rounded keyboard module, {@code SoftKeyView}, and
 * {@code BasicPopupView}. Every step is best effort and leaves the stock look
 * in place when the expected views are not found.</p>
 */
public final class GboardExpressiveLookRuntime {
    private static final String TAG = "GboardPatches";

    static final int SUNBURST_WAVES = 12;
    static final int CLOVER_WAVES = 4;
    static final float SUNBURST_DEPTH = 0.04f;
    /** Pressed keys soften about halfway toward a circle; active keys morph to a 4-leaf clover. */
    static final float SUNBURST_PRESSED_DEPTH = 0.02f;
    static final float SUNBURST_ACTIVE_DEPTH = 0f;
    static final float CLOVER_DEPTH = 0.11f;
    static final float CLOVER_PRESSED_DEPTH = 0.075f;
    static final float SUNBURST_SCALE = 0.80f;
    private static final float HEADER_SUNBURST_ENLARGEMENT = 1.15f;
    private static final float STOCK_HEADER_CIRCLE_DP = 34f;
    static final float SUNBURST_PRESSED_SCALE = 0.90f;
    static final float SUNBURST_ACTIVE_PRESSED_SCALE = 0.94f;
    static final float TOOLBAR_ACCESS_POINT_ICON_SCALE = 1.14f;
    static final float SUNBURST_STEP_DEGREES = 360f / SUNBURST_WAVES;
    private static final int SUNBURST_PATH_STEPS = 216;
    private static final int FALLBACK_SUNBURST_FILL = 0xFFD7C4FF;
    private static final int FALLBACK_SUNBURST_ICON = 0xFF2A1450;
    static final String IME_ACTION_KEY_ID = "key_pos_ime_action";

    static final String MENU_KEY_ID = "key_pos_header_access_points_menu";
    static final String MIC_KEY_ID = "key_pos_header_power_key";
    static final String CANDIDATES_HOLDER_ID = "softkey_holder_fixed_candidates";
    static final String SHOW_MORE_CANDIDATES_ID = "key_pos_show_more_candidates";
    static final String PROACTIVE_SUGGESTIONS_ID = "key_pos_proactive_suggestions";
    static final String KEYBOARD_HEADER_AREA_TAG = ".keyboard-header-area";
    static final String TOOLBAR_HOLDER_ID = "keyboard_header_view_holder";
    // Obfuscated resource IDs for the keyboard and voice-action slots in the companion widget.
    private static final int[][] VOICE_TOOLBAR_KEYS = {
            {0x7f0b2a71, 0x7f0b2a81}, // Gboard 18.8.3
            {0x7f0b2a35, 0x7f0b2a45}, // Gboard 18.6.3
    };
    /** android:tag on the emoji row (fast access bar) container in Gboard's layout. */
    static final String EMOJI_ROW_DIVIDER_TAG = ".divider.horizontal.for-fast-access-bar";
    /** Extra space above the toolbar when it is the top row, clear of the rounded corners. */
    static final int TOOLBAR_TOP_SPACING_DP = 8;
    /** Symmetric horizontal margin so toolbar buttons sit clear of the rounded corners and screen edges. */
    static final int TOOLBAR_SIDE_SPACING_DP = 12;

    private static final float KEY_PRESS_SCALE_REGULAR = 0.96f;
    private static final float KEY_PRESS_SCALE_WIDE_X = 0.985f;
    private static final float KEY_PRESS_SCALE_WIDE_Y = 0.96f;
    private static final float KEY_WIDE_ASPECT_THRESHOLD = 1.45f;
    private static final float TRANSFORM_EPSILON = 0.01f;

    /** Views found on the last keyboard view change, re-checked before every frame. */
    private static final class Targets implements ViewTreeObserver.OnPreDrawListener {
        final WeakReference<View> rootRef;
        WeakReference<View> menuKey = new WeakReference<View>(null);
        WeakReference<View> micKey = new WeakReference<View>(null);
        WeakReference<View> emojiRow = new WeakReference<View>(null);
        WeakReference<View> toolbarHolder = new WeakReference<View>(null);

        Targets(View root) {
            this.rootRef = new WeakReference<View>(root);
        }

        @Override
        public boolean onPreDraw() {
            try {
                View holder = toolbarHolder.get();
                View root = rootRef.get();
                if ((holder == null || !holder.isAttachedToWindow()) && root != null) {
                    holder = findViewByIdName(root, TOOLBAR_HOLDER_ID);
                    if (holder != null) {
                        toolbarHolder = new WeakReference<View>(holder);
                    }
                }
                View menu = null;
                View mic = null;
                // Style every visible header child inside toolbarHolder (including incoming
                // crossfade children alongside an outgoing one), preferring the last child.
                if (holder instanceof ViewGroup && holder.isAttachedToWindow()) {
                    ViewGroup holderGroup = (ViewGroup) holder;
                    for (int i = 0; i < holderGroup.getChildCount(); i++) {
                        View child = holderGroup.getChildAt(i);
                        if (child.getVisibility() != View.VISIBLE) {
                            continue;
                        }
                        View childMenu = findShownViewByIdName(child, MENU_KEY_ID);
                        View childMic = findShownViewByIdName(child, MIC_KEY_ID);
                        styleSunburst(childMenu);
                        styleSunburst(childMic);
                        if (childMenu != null) {
                            menu = childMenu;
                        }
                        if (childMic != null) {
                            mic = childMic;
                        }
                    }
                    menuKey = new WeakReference<View>(menu);
                    micKey = new WeakReference<View>(mic);
                } else {
                    menu = menuKey.get();
                    mic = micKey.get();
                    styleSunburst(menu);
                    styleSunburst(mic);
                }
                hideTopDivider(emojiRow.get());
                spaceToolbar(holder, menu, mic);
                scaleToolbarIcons(holder, menu, mic);
            } catch (Throwable throwable) {
                Log.w(TAG, "[expressive] pre-draw failed", throwable);
            }
            return true;
        }
    }

    private static final class VoiceToolbar implements View.OnAttachStateChangeListener,
            ViewTreeObserver.OnPreDrawListener {
        private final View widget;
        private final int keyboardId;
        private final int actionId;
        private ViewTreeObserver observer;

        VoiceToolbar(View widget, int keyboardId, int actionId) {
            this.widget = widget;
            this.keyboardId = keyboardId;
            this.actionId = actionId;
        }

        @Override
        public void onViewAttachedToWindow(View view) {
            observer = view.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
        }

        @Override
        public void onViewDetachedFromWindow(View view) {
            if (observer != null && observer.isAlive()) {
                observer.removeOnPreDrawListener(this);
            }
            observer = null;
        }

        @Override
        public boolean onPreDraw() {
            try {
                if (widget.isShown()) {
                    // Gboard rebinds the same action slot as microphone, Done, or editor action.
                    styleSunburst(widget.findViewById(keyboardId), true);
                    styleSunburst(widget.findViewById(actionId), true);
                }
            } catch (Throwable throwable) {
                Log.w(TAG, "[expressive] voice toolbar styling failed", throwable);
            }
            return true;
        }
    }

    private static final Map<View, Boolean> voiceToolbars =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, Targets> targetsByRoot =
            Collections.synchronizedMap(new WeakHashMap<View, Targets>());
    private static final Map<View, Boolean> toolbarMarginInitialized =
            Collections.synchronizedMap(new WeakHashMap<View, Boolean>());
    private static final Map<View, int[]> originalToolbarMargins =
            Collections.synchronizedMap(new WeakHashMap<View, int[]>());
    private static final Map<View, int[]> originalHeaderPaddings =
            Collections.synchronizedMap(new WeakHashMap<View, int[]>());
    private static final Map<View, Integer> originalHeaderHeights =
            Collections.synchronizedMap(new WeakHashMap<View, Integer>());
    private static volatile int lastResolvedKeyboardBg;
    private static volatile int[] lastKeyboardSunburstColors;
    private static volatile String lastSummary;

    private GboardExpressiveLookRuntime() {
    }

    public static void onKeyboardView(View view) {
        try {
            if (view == null || !GboardExpressiveLookSettings.isEnabled(view.getContext())) {
                return;
            }
            // Runs after the module has applied its rounded outline.
            view.post(() -> applySafely(view));
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] failed to schedule", throwable);
        }
    }

    public static void onCompanionWidget(View widget) {
        try {
            if (widget == null || voiceToolbars.containsKey(widget)
                    || !GboardExpressiveLookSettings.isEnabled(widget.getContext())) {
                return;
            }
            for (int[] keyIds : VOICE_TOOLBAR_KEYS) {
                if (widget.findViewById(keyIds[0]) instanceof ViewGroup
                        && widget.findViewById(keyIds[1]) instanceof ViewGroup) {
                    VoiceToolbar toolbar = new VoiceToolbar(widget, keyIds[0], keyIds[1]);
                    widget.addOnAttachStateChangeListener(toolbar);
                    voiceToolbars.put(widget, Boolean.TRUE);
                    if (widget.isAttachedToWindow()) {
                        toolbar.onViewAttachedToWindow(widget);
                    }
                    return;
                }
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] voice toolbar setup failed", throwable);
        }
    }

    /**
     * Called from {@code SoftKeyView.setPressed(boolean)}. Key press scale bounce
     * is disabled (issue #236) so keys like {@code ?123} stay steady; only ensure
     * no stale view scale remains on the key.
     */
    public static void onSoftKeyPressed(View key, boolean pressed) {
        try {
            if (key == null) {
                return;
            }
            resetKeyScaleIfNeeded(key);
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] softkey reset failed", throwable);
        }
    }

    /**
     * Called from {@code BasicPopupView} when a key preview popup is bound.
     * Kept as a no-op entrypoint so key preview popups appear crisply without bounce.
     */
    public static void onPopupView(View popup) {
    }

    static void applySafely(View view) {
        try {
            View root = view.getRootView();
            if (root.getWidth() == 0 || root.getHeight() == 0) {
                return;
            }
            Targets targets = targetsByRoot.get(root);
            if (targets == null) {
                targets = new Targets(root);
                targetsByRoot.put(root, targets);
                root.getViewTreeObserver().addOnPreDrawListener(targets);
            }
            View menuKey = findShownViewByIdName(root, MENU_KEY_ID);
            View micKey = findShownViewByIdName(root, MIC_KEY_ID);
            if (menuKey != null) {
                targets.menuKey = new WeakReference<View>(menuKey);
            }
            if (micKey != null) {
                targets.micKey = new WeakReference<View>(micKey);
            }
            View emojiRow = findViewByTag(root, EMOJI_ROW_DIVIDER_TAG);
            if (emojiRow != null) {
                targets.emojiRow = new WeakReference<View>(emojiRow);
            }
            View toolbarHolder = findViewByIdName(root, TOOLBAR_HOLDER_ID);
            if (toolbarHolder != null) {
                targets.toolbarHolder = new WeakReference<View>(toolbarHolder);
            }
            targets.onPreDraw();
            logIfChanged("[expressive] menu=" + (targets.menuKey.get() != null)
                    + " mic=" + (targets.micKey.get() != null)
                    + " emojiRow=" + (targets.emojiRow.get() != null)
                    + " toolbar=" + (targets.toolbarHolder.get() != null));
        } catch (Throwable throwable) {
            Log.w(TAG, "[expressive] failed to apply", throwable);
        }
    }

    private static void logIfChanged(String summary) {
        if (!summary.equals(lastSummary)) {
            lastSummary = summary;
            Log.w(TAG, summary);
        }
    }

    // ---- Keyboard / panel entrance guards -----------------------------------

    /**
     * The entrance slide only runs on a keyboard view Gboard has not scaled or
     * shifted itself (for example in one-handed or floating mode).
     */
    static boolean canSlideKeyboardEntrance(
            float scaleX, float scaleY, float translationX, float translationY) {
        return Math.abs(scaleX - 1.0f) <= TRANSFORM_EPSILON
                && Math.abs(scaleY - 1.0f) <= TRANSFORM_EPSILON
                && Math.abs(translationX) <= TRANSFORM_EPSILON
                && Math.abs(translationY) <= TRANSFORM_EPSILON;
    }

    static float[] keyPressScale(int width, int height) {
        if (height > 0 && width > height * KEY_WIDE_ASPECT_THRESHOLD) {
            return new float[] {KEY_PRESS_SCALE_WIDE_X, KEY_PRESS_SCALE_WIDE_Y};
        }
        return new float[] {KEY_PRESS_SCALE_REGULAR, KEY_PRESS_SCALE_REGULAR};
    }

    private static void resetKeyScaleIfNeeded(View key) {
        if (key.getScaleX() != 1.0f || key.getScaleY() != 1.0f) {
            key.animate().cancel();
            key.setScaleX(1.0f);
            key.setScaleY(1.0f);
        }
    }

    // ---- Emoji row top divider -----------------------------------------------

    /**
     * Gboard outlines the emoji row (fast access bar) with a 1dp stroke whose
     * side edges are pushed off screen, leaving a line above and below the row.
     * Shifting that background up by the stroke width clips the top line away
     * and keeps the one between the emoji row and the toolbar.
     */
    private static void hideTopDivider(View emojiRow) {
        if (emojiRow == null || !emojiRow.isAttachedToWindow()) {
            return;
        }
        Drawable background = emojiRow.getBackground();
        if (background == null || background instanceof TopEdgeClippedDrawable) {
            return;
        }
        emojiRow.setBackground(new TopEdgeClippedDrawable(background, dp(emojiRow, 2)));
    }

    /** Marker wrapper so the emoji row background is only shifted once. */
    static final class TopEdgeClippedDrawable extends InsetDrawable {
        TopEdgeClippedDrawable(Drawable drawable, int clippedTop) {
            super(drawable, 0, -clippedTop, 0, 0);
        }
    }

    // ---- Toolbar spacing -----------------------------------------------------

    /**
     * Insets visible prime/candidate headers inside {@code toolbarHolder} via
     * inner padding (+ extra header height for the top inset) rather than outer
     * {@code MarginLayoutParams}. Keeping {@code toolbarHolder} full-bleed lets
     * the header's own themed background reach the rounded top and side edges
     * instead of exposing a differently colored strip of {@code .keyboard-background}
     * (issue #234), while maintaining consistent height across non-English
     * toolbar <-> candidate transitions (issue #240).
     */
    private static void spaceToolbar(View toolbarHolder, View menuKey, View micKey) {
        if (toolbarHolder == null || !toolbarHolder.isAttachedToWindow()) {
            return;
        }
        if (toolbarHolder.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams params =
                    (ViewGroup.MarginLayoutParams) toolbarHolder.getLayoutParams();
            int[] baseMargins = originalToolbarMargins.get(toolbarHolder);
            if (baseMargins == null) {
                baseMargins = new int[] {params.leftMargin, params.topMargin, params.rightMargin};
                originalToolbarMargins.put(toolbarHolder, baseMargins);
            }
            if (params.leftMargin != baseMargins[0]
                    || params.topMargin != baseMargins[1]
                    || params.rightMargin != baseMargins[2]) {
                params.leftMargin = baseMargins[0];
                params.topMargin = baseMargins[1];
                params.rightMargin = baseMargins[2];
                toolbarHolder.setLayoutParams(params);
            }
        }
        if (!(toolbarHolder instanceof ViewGroup) || !(toolbarHolder.getParent() instanceof ViewGroup)) {
            return;
        }
        // The emoji / GIF / sticker headers live in the same holder; spacing them
        // exposes a lighter strip of the keyboard background above the header.
        boolean hostsSunburstToolbar = isShownInside(menuKey, toolbarHolder)
                || isShownInside(micKey, toolbarHolder);
        boolean hostsCandidates = hasShownPrimeHeaderOrCandidates(toolbarHolder);
        int sideSpacing = dp(toolbarHolder, toolbarSideSpacingDp(hostsSunburstToolbar));
        int topSpacing = dp(toolbarHolder, toolbarTopSpacingDp(
                isFirstVisibleChild(toolbarHolder), hostsSunburstToolbar, hostsCandidates));

        boolean initialized = Boolean.TRUE.equals(toolbarMarginInitialized.get(toolbarHolder));
        if (!initialized) {
            toolbarMarginInitialized.put(toolbarHolder, Boolean.TRUE);
        }

        ViewGroup holderGroup = (ViewGroup) toolbarHolder;
        for (int i = 0; i < holderGroup.getChildCount(); i++) {
            View child = holderGroup.getChildAt(i);
            if (child.getVisibility() != View.VISIBLE) {
                continue;
            }
            applyInnerHeaderSpacing(child, sideSpacing, topSpacing, initialized);
        }
    }

    private static void applyInnerHeaderSpacing(
            View headerView, int sideSpacing, int topSpacing, boolean animateTopShift) {
        int[] basePadding = originalHeaderPaddings.get(headerView);
        if (basePadding == null) {
            basePadding = new int[] {
                    headerView.getPaddingLeft(),
                    headerView.getPaddingTop(),
                    headerView.getPaddingRight(),
                    headerView.getPaddingBottom(),
            };
            originalHeaderPaddings.put(headerView, basePadding);
        }
        int wantedLeft = basePadding[0] + sideSpacing;
        int wantedTop = basePadding[1] + topSpacing;
        int wantedRight = basePadding[2] + sideSpacing;
        int wantedBottom = basePadding[3];
        int previousTopPadding = headerView.getPaddingTop();
        if (headerView.getPaddingLeft() != wantedLeft
                || previousTopPadding != wantedTop
                || headerView.getPaddingRight() != wantedRight
                || headerView.getPaddingBottom() != wantedBottom) {
            headerView.setPadding(wantedLeft, wantedTop, wantedRight, wantedBottom);
        }

        ViewGroup.LayoutParams childParams = headerView.getLayoutParams();
        if (childParams != null) {
            Integer baseHeight = originalHeaderHeights.get(headerView);
            if (baseHeight == null) {
                baseHeight = Integer.valueOf(childParams.height);
                originalHeaderHeights.put(headerView, baseHeight);
            }
            if (baseHeight.intValue() > 0) {
                int wantedHeight = baseHeight.intValue() + topSpacing;
                if (childParams.height != wantedHeight) {
                    int previousHeight = childParams.height;
                    childParams.height = wantedHeight;
                    headerView.setLayoutParams(childParams);
                    if (animateTopShift && previousHeight > 0
                            && M3ExpressiveMotion.shouldAnimate(headerView.getContext())) {
                        int delta = wantedHeight - previousHeight;
                        headerView.animate().cancel();
                        headerView.setTranslationY(headerView.getTranslationY() - delta);
                        headerView.animate()
                                .translationY(0f)
                                .setDuration(M3ExpressiveMotion.DURATION_SMOOTH_SPATIAL_MS)
                                .setInterpolator(M3ExpressiveMotion.spatialSmooth())
                                .start();
                    }
                }
            }
        }
    }

    static int toolbarTopSpacingDp(boolean firstVisibleRow, boolean hostsSunburstToolbar) {
        return toolbarTopSpacingDp(firstVisibleRow, hostsSunburstToolbar, false);
    }

    static int toolbarTopSpacingDp(
            boolean firstVisibleRow, boolean hostsSunburstToolbar, boolean hostsCandidates) {
        return firstVisibleRow && (hostsSunburstToolbar || hostsCandidates)
                ? TOOLBAR_TOP_SPACING_DP
                : 0;
    }

    private static boolean hasShownPrimeHeaderOrCandidates(View toolbarHolder) {
        if (toolbarHolder instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) toolbarHolder;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child.getVisibility() == View.VISIBLE
                        && KEYBOARD_HEADER_AREA_TAG.equals(child.getTag())) {
                    return true;
                }
            }
        }
        return findShownViewByIdName(toolbarHolder, CANDIDATES_HOLDER_ID) != null
                || findShownViewByIdName(toolbarHolder, SHOW_MORE_CANDIDATES_ID) != null
                || findShownViewByIdName(toolbarHolder, PROACTIVE_SUGGESTIONS_ID) != null
                || hasShownCandidateClass(toolbarHolder);
    }

    private static boolean hasShownCandidateClass(View view) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return false;
        }
        String className = view.getClass().getSimpleName();
        if (className.endsWith("CandidatesHolderView")
                || className.endsWith("CandidatesRecyclerView")) {
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasShownCandidateClass(group.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    static int toolbarSideSpacingDp(boolean hostsSunburstToolbar) {
        return hostsSunburstToolbar ? TOOLBAR_SIDE_SPACING_DP : 0;
    }

    private static void scaleToolbarIcons(View toolbarHolder, View menuKey, View micKey) {
        if (toolbarHolder == null || !toolbarHolder.isAttachedToWindow()) {
            return;
        }
        boolean hostsSunburstToolbar = isShownInside(menuKey, toolbarHolder)
                || isShownInside(micKey, toolbarHolder);
        if (!hostsSunburstToolbar) {
            return;
        }
        scaleSoftKeyIconsRecursively(toolbarHolder, menuKey, micKey);
    }

    private static void scaleSoftKeyIconsRecursively(View view, View menuKey, View micKey) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return;
        }
        if (view.getClass().getName().endsWith(".SoftKeyView")) {
            boolean isSunburstKey = view == menuKey || view == micKey
                    || (menuKey != null && view.getId() != View.NO_ID && view.getId() == menuKey.getId())
                    || (micKey != null && view.getId() != View.NO_ID && view.getId() == micKey.getId());
            if (!isSunburstKey) {
                applyIconScaleInsideSoftKey(view, view, TOOLBAR_ACCESS_POINT_ICON_SCALE);
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                scaleSoftKeyIconsRecursively(group.getChildAt(i), menuKey, micKey);
            }
        }
    }

    private static void applyIconScaleInsideSoftKey(View hostKey, View current, float targetScale) {
        if (current instanceof ImageView) {
            ImageView icon = (ImageView) current;
            if (icon.getDrawable() == null) {
                return;
            }
            int width = icon.getWidth();
            int height = icon.getHeight();
            int minSize = dp(icon, 12);
            if (width > 0 && height > 0
                    && (width < minSize || height < minSize
                            || Math.abs(width - height) > dp(icon, 8))) {
                return;
            }
            if (hostKey.isPressed()) {
                return;
            }
            if (Math.abs(icon.getScaleX() - targetScale) > 0.005f
                    || Math.abs(icon.getScaleY() - targetScale) > 0.005f) {
                icon.setScaleX(targetScale);
                icon.setScaleY(targetScale);
            }
            return;
        }
        if (current instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) current;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyIconScaleInsideSoftKey(hostKey, group.getChildAt(i), targetScale);
            }
        }
    }

    private static boolean isShownInside(View view, View ancestor) {
        if (view == null || !view.isShown()) {
            return false;
        }
        for (Object parent = view.getParent(); parent instanceof View;
                parent = ((View) parent).getParent()) {
            if (parent == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static boolean isFirstVisibleChild(View child) {
        ViewGroup parent = (ViewGroup) child.getParent();
        for (int i = 0; i < parent.getChildCount(); i++) {
            View sibling = parent.getChildAt(i);
            if (sibling == child) {
                return true;
            }
            if (sibling.getVisibility() == View.VISIBLE) {
                return false;
            }
        }
        return false;
    }

    private static View findViewByTag(View view, String tag) {
        if (tag.equals(view.getTag())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewByTag(group.getChildAt(i), tag);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    // ---- Sunburst toolbar buttons -------------------------------------------

    /**
     * Puts the animated sunburst behind a toolbar key. Runs before every frame because
     * Gboard rebinds these keys (for example on ?123), so it only touches what
     * Gboard has reset; unchanged views are left alone to avoid redraw loops.
     */
    private static void styleSunburst(View button) {
        styleSunburst(button, false);
    }

    private static void styleSunburst(View button, boolean voiceToolbar) {
        if (button == null || !button.isAttachedToWindow()
                || button.getVisibility() != View.VISIBLE) {
            return;
        }
        int[] colors = sunburstColors(button, voiceToolbar);
        Drawable existingBg = button.getBackground();
        if (existingBg instanceof SunburstRipple) {
            ((SunburstRipple) existingBg).updateColors(colors[0], colors[1]);
        } else {
            button.setBackground(new SunburstRipple(colors[0], colors[1], button, voiceToolbar));
        }
        if (button instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) button;
            for (int i = 0; i < group.getChildCount(); i++) {
                clearDecoration(group.getChildAt(i), colors[1], voiceToolbar);
            }
        }
    }

    /** Drops the key's own circle so only the sunburst shows, and tints its icon. */
    private static void clearDecoration(View view, int iconColor, boolean voiceToolbar) {
        if (voiceToolbar && view.getTag() instanceof String
                && ((String) view.getTag()).startsWith(".icon.for-voice-")) {
            return;
        }
        if (view.getBackground() != null) {
            view.setBackground(null);
        }
        if (view instanceof ImageView) {
            ImageView icon = (ImageView) view;
            if (icon.getColorFilter() != null) {
                icon.clearColorFilter();
            }
            ColorStateList tint = icon.getImageTintList();
            if (tint == null || tint.isStateful() || tint.getDefaultColor() != iconColor) {
                icon.setImageTintList(ColorStateList.valueOf(iconColor));
            }
            return;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                clearDecoration(group.getChildAt(i), iconColor, voiceToolbar);
            }
        }
    }

    private static View findShownViewByIdName(View view, String idName) {
        if (view.getVisibility() != View.VISIBLE) {
            return null;
        }
        int id = view.getId();
        if (id != View.NO_ID && (id >>> 24) != 0x01) {
            try {
                if (idName.equals(view.getResources().getResourceEntryName(id))) {
                    return view;
                }
            } catch (Resources.NotFoundException ignored) {
                // Generated ids have no entry name.
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = group.getChildCount() - 1; i >= 0; i--) {
                View found = findShownViewByIdName(group.getChildAt(i), idName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static View findViewByIdName(View view, String idName) {
        int id = view.getId();
        if (id != View.NO_ID && (id >>> 24) != 0x01) {
            try {
                if (idName.equals(view.getResources().getResourceEntryName(id))) {
                    return view;
                }
            } catch (Resources.NotFoundException ignored) {
                // Generated ids have no entry name.
            }
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findViewByIdName(group.getChildAt(i), idName);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static int[] sunburstColors(View button, boolean voiceToolbar) {
        View root = button != null ? button.getRootView() : null;
        int keyboardBg = KeyboardThemeColors.extractKeyboardBackgroundColor(root);
        int toolbarIconColor = findToolbarIconColor(root, button);

        if (!voiceToolbar && root != null) {
            View imeAction = findShownViewByIdName(root, IME_ACTION_KEY_ID);
            if (imeAction != null) {
                int fill = KeyboardThemeColors.extractKeyFillColor(imeAction, keyboardBg);
                if (fill != 0) {
                    int icon = KeyboardThemeColors.ensureContrastingIcon(
                            fill, KeyboardThemeColors.extractForegroundColor(imeAction));
                    return rememberKeyboardColors(keyboardBg, fill, icon);
                }
            }
            if (button != null && !(button.getBackground() instanceof SunburstRipple)) {
                int ownFill = KeyboardThemeColors.extractKeyFillColor(button, keyboardBg);
                if (ownFill != 0 && (keyboardBg == 0
                        || KeyboardThemeColors.colorDistance(ownFill, keyboardBg) >= 28)) {
                    int icon = KeyboardThemeColors.ensureContrastingIcon(
                            ownFill, KeyboardThemeColors.extractForegroundColor(button));
                    return rememberKeyboardColors(keyboardBg, ownFill, icon);
                }
            }
        }

        int[] cached = lastKeyboardSunburstColors;
        if (cached != null && (voiceToolbar || keyboardBg == 0
                || KeyboardThemeColors.colorDistance(keyboardBg, lastResolvedKeyboardBg) < 18)) {
            return cached;
        }

        if (root != null && !voiceToolbar) {
            int sampleFill = findShownKeycapFill(root, keyboardBg, button);
            if (sampleFill != 0) {
                int liftedFill = KeyboardThemeColors.deriveSurfaceColor(
                        sampleFill, toolbarIconColor, 0.14f);
                int icon = KeyboardThemeColors.ensureContrastingIcon(liftedFill, toolbarIconColor);
                return rememberKeyboardColors(keyboardBg, liftedFill, icon);
            }
        }

        if (keyboardBg != 0) {
            int fill = KeyboardThemeColors.deriveSurfaceColor(keyboardBg, toolbarIconColor, 0.24f);
            int icon = KeyboardThemeColors.ensureContrastingIcon(fill, toolbarIconColor);
            if (voiceToolbar) {
                return new int[] {fill, icon};
            }
            return rememberKeyboardColors(keyboardBg, fill, icon);
        }

        return new int[] {FALLBACK_SUNBURST_FILL, FALLBACK_SUNBURST_ICON};
    }

    private static int[] rememberKeyboardColors(int keyboardBg, int fill, int icon) {
        int[] resolved = new int[] {fill, icon};
        if (keyboardBg != 0) {
            lastResolvedKeyboardBg = keyboardBg;
        }
        lastKeyboardSunburstColors = resolved;
        return resolved;
    }

    private static int findToolbarIconColor(View root, View excludeButton) {
        if (root == null) {
            return 0;
        }
        View holder = findShownViewByIdName(root, TOOLBAR_HOLDER_ID);
        View scope = holder != null ? holder : root;
        return findFirstNonSunburstIconColor(scope, excludeButton);
    }

    private static int findFirstNonSunburstIconColor(View view, View excludeButton) {
        if (view == null || view.getVisibility() != View.VISIBLE || view == excludeButton) {
            return 0;
        }
        if (view.getBackground() instanceof SunburstRipple) {
            return 0;
        }
        if (view.getClass().getName().endsWith(".SoftKeyView")) {
            return KeyboardThemeColors.extractForegroundColor(view);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                int c = findFirstNonSunburstIconColor(group.getChildAt(i), excludeButton);
                if (c != 0) {
                    return c;
                }
            }
        }
        return 0;
    }

    private static int findShownKeycapFill(View view, int keyboardBg, View excludeButton) {
        if (view == null || view.getVisibility() != View.VISIBLE || view == excludeButton) {
            return 0;
        }
        if (view.getBackground() instanceof SunburstRipple) {
            return 0;
        }
        if (view.getClass().getName().endsWith(".SoftKeyView")) {
            int fill = KeyboardThemeColors.extractKeyFillColor(view, keyboardBg);
            if (fill != 0 && (keyboardBg == 0
                    || KeyboardThemeColors.colorDistance(fill, keyboardBg) >= 18)) {
                return fill;
            }
            return 0;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                int fill = findShownKeycapFill(group.getChildAt(i), keyboardBg, excludeButton);
                if (fill != 0) {
                    return fill;
                }
            }
        }
        return 0;
    }

    /**
     * Sunburst fill with a ripple confined to the same shape. There is no
     * separate mask layer: the ripple is clipped to the animated fill itself,
     * so it squishes and morphs with the shape instead of showing a full-size
     * sunburst behind it.
     */
    static final class SunburstRipple extends RippleDrawable
            implements KeyboardThemeColors.ModOwnedDrawable {
        private final SunburstDrawable sunburst;
        private int rippleIconColor;

        SunburstRipple(int fillColor, int iconColor, View hostView, boolean voiceToolbar) {
            this(new SunburstDrawable(fillColor, hostView, voiceToolbar), iconColor);
        }

        private SunburstRipple(SunburstDrawable sunburst, int iconColor) {
            super(ColorStateList.valueOf(rippleColorForIcon(iconColor)), sunburst, null);
            this.sunburst = sunburst;
            this.rippleIconColor = iconColor;
        }

        void updateColors(int fillColor, int iconColor) {
            sunburst.setFillColor(fillColor);
            if (rippleIconColor != iconColor) {
                rippleIconColor = iconColor;
                setColor(ColorStateList.valueOf(rippleColorForIcon(iconColor)));
            }
        }

        private static int rippleColorForIcon(int iconColor) {
            return (iconColor & 0x00FFFFFF) | 0x33000000;
        }
    }

    static float sunburstDiameter(int shortSide, float density, boolean voiceToolbar) {
        float diameter = shortSide * SUNBURST_SCALE;
        if (voiceToolbar) {
            return diameter;
        }
        // A bigger touch target on a wide or tall layout shouldn't grow the visible button.
        return Math.min(diameter, STOCK_HEADER_CIRCLE_DP * density) * HEADER_SUNBURST_ENLARGEMENT;
    }

    /** Wave depth the shape settles at: sunburst at rest, clover while active. */
    static float sunburstTargetDepth(boolean pressed, boolean activated) {
        if (activated) {
            return SUNBURST_ACTIVE_DEPTH;
        }
        return pressed ? SUNBURST_PRESSED_DEPTH : SUNBURST_DEPTH;
    }

    static float sunburstTargetCloverWeight(boolean activated) {
        return activated ? 1.0f : 0f;
    }

    static float sunburstTargetCloverDepth(boolean pressed) {
        return pressed ? CLOVER_PRESSED_DEPTH : CLOVER_DEPTH;
    }

    static float sunburstTargetScale(boolean pressed, boolean activated) {
        if (!pressed) {
            return 1.0f;
        }
        return activated ? SUNBURST_ACTIVE_PRESSED_SCALE : SUNBURST_PRESSED_SCALE;
    }

    /**
     * Filled 12-wave sunburst centred in the drawable bounds. Pressing squishes
     * it and softens the waves; while Gboard marks the key activated (features
     * menu open, dictation running) it springs into a soft 4-leaf clover, and
     * unfurls back into a sunburst, turning one tooth, when that ends.
     */
    static final class SunburstDrawable extends Drawable {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final WeakReference<View> hostRef;
        private final boolean voiceToolbar;
        private final float density;

        private boolean pressed;
        private boolean activated;
        private float currentScale = 1.0f;
        private float currentDepth = SUNBURST_DEPTH;
        private float currentCloverWeight;
        private float currentCloverDepth = CLOVER_DEPTH;
        private float currentRotationDeg;
        private float lastBuiltDepth = -1f;
        private float lastBuiltCloverWeight = -1f;
        private float lastBuiltCloverDepth = -1f;
        private int fillColor;
        private ValueAnimator activeAnimator;

        SunburstDrawable(int color, View hostView, boolean voiceToolbar) {
            this.fillColor = color;
            paint.setColor(color);
            this.hostRef = new WeakReference<View>(hostView);
            this.voiceToolbar = voiceToolbar;
            this.density = hostView.getResources().getDisplayMetrics().density;
        }

        void setFillColor(int color) {
            if (this.fillColor != color) {
                this.fillColor = color;
                paint.setColor(color);
                invalidateSelf();
            }
        }

        @Override
        public boolean isStateful() {
            return true;
        }

        @Override
        protected boolean onStateChange(int[] stateSet) {
            boolean nowPressed = hasState(stateSet, android.R.attr.state_pressed);
            boolean nowActivated = hasState(stateSet, android.R.attr.state_activated);
            if (nowPressed == pressed && nowActivated == activated) {
                return super.onStateChange(stateSet);
            }
            boolean pressChanged = nowPressed != pressed;
            boolean wasActivated = activated;
            pressed = nowPressed;
            activated = nowActivated;
            animateStateTransition(pressChanged, wasActivated);
            return true;
        }

        private void animateStateTransition(boolean pressChanged, boolean wasActivated) {
            View host = hostRef.get();
            Context context = host != null ? host.getContext() : null;
            float startScale = currentScale;
            float startDepth = currentDepth;
            float startCloverWeight = currentCloverWeight;
            float startCloverDepth = currentCloverDepth;
            float startRotation = currentRotationDeg;
            float targetScale = sunburstTargetScale(pressed, activated);
            float targetDepth = sunburstTargetDepth(pressed, activated);
            float targetCloverWeight = sunburstTargetCloverWeight(activated);
            float targetCloverDepth = sunburstTargetCloverDepth(pressed);
            float targetRotation;
            if (pressed && pressChanged) {
                targetRotation = startRotation + (SUNBURST_STEP_DEGREES * 0.4f);
            } else if (activated) {
                // Keep the 4-leaf clover aligned cleanly on the diagonal corners.
                targetRotation = 0f;
            } else {
                // Release, or unfurling from a clover: settle on the next tooth.
                targetRotation = nextAlignedRotation(startRotation);
            }
            boolean morphing = activated != wasActivated;

            if (activeAnimator != null) {
                activeAnimator.cancel();
                activeAnimator = null;
            }
            if (host == null || !M3ExpressiveMotion.shouldAnimate(context)) {
                currentScale = targetScale;
                currentDepth = targetDepth;
                currentCloverWeight = targetCloverWeight;
                currentCloverDepth = targetCloverDepth;
                currentRotationDeg = targetRotation % 360f;
                rebuildPathForCurrentBounds();
                invalidateSelf();
                return;
            }
            ValueAnimator animator = ValueAnimator.ofFloat(0f, 1f);
            if (pressed && pressChanged && !morphing) {
                animator.setDuration(M3ExpressiveMotion.DURATION_SUNBURST_PRESS_MS);
                animator.setInterpolator(M3ExpressiveMotion.pressIn());
            } else if (morphing) {
                animator.setDuration(M3ExpressiveMotion.DURATION_DEFAULT_SPATIAL_MS);
                animator.setInterpolator(M3ExpressiveMotion.spatialDefault());
            } else {
                animator.setDuration(M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS);
                animator.setInterpolator(M3ExpressiveMotion.spatialFast());
            }
            animator.addUpdateListener(animation -> {
                float f = (Float) animation.getAnimatedValue();
                currentScale = startScale + (targetScale - startScale) * f;
                currentDepth = Math.max(0f, startDepth + (targetDepth - startDepth) * f);
                currentCloverWeight = Math.max(0f, Math.min(1f,
                        startCloverWeight + (targetCloverWeight - startCloverWeight) * f));
                currentCloverDepth = Math.max(0f,
                        startCloverDepth + (targetCloverDepth - startCloverDepth) * f);
                currentRotationDeg = startRotation + (targetRotation - startRotation) * f;
                rebuildPathForCurrentBounds();
                invalidateSelf();
            });
            activeAnimator = animator;
            animator.start();
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            lastBuiltDepth = -1f;
            lastBuiltCloverWeight = -1f;
            lastBuiltCloverDepth = -1f;
            rebuildPathForCurrentBounds();
        }

        private void rebuildPathForCurrentBounds() {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            if (Math.abs(currentDepth - lastBuiltDepth) < 0.0002f
                    && Math.abs(currentCloverWeight - lastBuiltCloverWeight) < 0.0002f
                    && Math.abs(currentCloverDepth - lastBuiltCloverDepth) < 0.0002f) {
                return;
            }
            lastBuiltDepth = currentDepth;
            lastBuiltCloverWeight = currentCloverWeight;
            lastBuiltCloverDepth = currentCloverDepth;
            buildSunburstPath(path, bounds.exactCenterX(), bounds.exactCenterY(),
                    sunburstDiameter(Math.min(bounds.width(), bounds.height()), density, voiceToolbar) / 2f,
                    currentDepth, currentCloverWeight, currentCloverDepth);
        }

        @Override
        public void draw(Canvas canvas) {
            Rect bounds = getBounds();
            if (bounds.isEmpty()) {
                return;
            }
            if (currentScale == 1.0f && currentRotationDeg == 0f) {
                canvas.drawPath(path, paint);
                return;
            }
            float cx = bounds.exactCenterX();
            float cy = bounds.exactCenterY();
            canvas.save();
            if (currentRotationDeg != 0f) {
                canvas.rotate(currentRotationDeg, cx, cy);
            }
            if (currentScale != 1.0f) {
                canvas.scale(currentScale, currentScale, cx, cy);
            }
            canvas.drawPath(path, paint);
            canvas.restore();
        }

        @Override
        public void setAlpha(int alpha) {
            paint.setAlpha(alpha);
            invalidateSelf();
        }

        @Override
        public void setColorFilter(ColorFilter colorFilter) {
            paint.setColorFilter(colorFilter);
            invalidateSelf();
        }

        @Override
        public int getOpacity() {
            return PixelFormat.TRANSLUCENT;
        }
    }

    static float nextAlignedRotation(float currentDeg) {
        return (float) (Math.ceil((currentDeg + 1.0f) / SUNBURST_STEP_DEGREES) * SUNBURST_STEP_DEGREES);
    }

    private static boolean hasState(int[] stateSet, int wanted) {
        if (stateSet == null) {
            return false;
        }
        for (int state : stateSet) {
            if (state == wanted) {
                return true;
            }
        }
        return false;
    }

    static void buildSunburstPath(Path path, float centerX, float centerY, float radius) {
        buildSunburstPath(path, centerX, centerY, radius, SUNBURST_DEPTH, 0f, CLOVER_DEPTH);
    }

    static void buildSunburstPath(Path path, float centerX, float centerY, float radius, float depth) {
        buildSunburstPath(path, centerX, centerY, radius, depth, 0f, CLOVER_DEPTH);
    }

    static void buildSunburstPath(
            Path path,
            float centerX,
            float centerY,
            float radius,
            float sunburstDepth,
            float cloverWeight,
            float cloverDepth) {
        path.reset();
        for (int i = 0; i <= SUNBURST_PATH_STEPS; i++) {
            double theta = 2 * Math.PI * i / SUNBURST_PATH_STEPS;
            float base = sunburstRadius(radius, theta, sunburstDepth);
            float r = cloverWeight <= 0f
                    ? base
                    : base + cloverWeight * (cloverRadius(radius, theta, cloverDepth) - base);
            float x = centerX + (float) (r * Math.cos(theta - Math.PI / 2));
            float y = centerY + (float) (r * Math.sin(theta - Math.PI / 2));
            if (i == 0) {
                path.moveTo(x, y);
            } else {
                path.lineTo(x, y);
            }
        }
        path.close();
    }

    /** Outer radius at angle {@code theta}: peaks touch {@code radius}, valleys dip by 2 x depth. */
    static float sunburstRadius(float radius, double theta) {
        return sunburstRadius(radius, theta, SUNBURST_DEPTH);
    }

    static float sunburstRadius(float radius, double theta, float depth) {
        return (float) (radius * (1 - depth + depth * Math.cos(SUNBURST_WAVES * theta)));
    }

    /** M3 Expressive 4-leaf soft clover with rounded diagonal lobes at 45, 135, 225, 315 degrees. */
    static float cloverRadius(float radius, double theta, float depth) {
        return (float) (radius * (1 - depth - depth * Math.cos(CLOVER_WAVES * theta)));
    }

    private static int dp(View view, int value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }
}
