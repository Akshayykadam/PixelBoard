package com.akshaykadam.pixelboard.extension.keyboard;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.Region;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.DrawableWrapper;
import android.graphics.drawable.GradientDrawable;
import android.inputmethodservice.InputMethodService;
import android.os.Build;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewOutlineProvider;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.view.Window;

import com.akshaykadam.pixelboard.extension.settings.GboardExpressiveLookSettings;
import com.akshaykadam.pixelboard.extension.themes.GboardCustomThemeManager;

import java.lang.ref.WeakReference;
import java.util.WeakHashMap;

/** Applies optional visual changes after Gboard lays out the keyboard. */
public final class GboardKeyboardAppearanceRuntime {
    private static final String BASE_TAG = ".keyboard-base-area";
    private static final int STOCK_OPAQUE_BACKDROP = 0xff21272b;
    private static final float INVERTED_SHADOW_ALPHA = 0.42f;
    private static final ViewOutlineProvider INVERTED_OUTLINE = new ViewOutlineProvider() {
        @Override
        public void getOutline(View view, Outline outline) {
            Drawable background = view.getBackground();
            if (background instanceof InvertedBackground && !isFeaturesMenuOpen(view)) {
                background.getOutline(outline);
            } else {
                outline.setEmpty();
            }
        }
    };
    private static final WeakHashMap<View, Backdrop> backdrops = new WeakHashMap<>();
    private static SharedPreferences preferences;

    private GboardKeyboardAppearanceRuntime() {}

    private static SharedPreferences preferences(Context context) {
        if (preferences == null) {
            preferences = GboardExpressiveLookSettings.preferences(context);
        }
        return preferences;
    }

    public static void onKeyboardLayout(View keyboard) {
        scheduleBackdrop(keyboard, null);
    }

    public static void adjustKeyboardInsets(InputMethodService service, InputMethodService.Insets insets) {
        if (!service.isInputViewShown() || service.isFullscreenMode()) {
            return;
        }
        Dialog dialog = service.getWindow();
        Window window = dialog == null ? null : dialog.getWindow();
        View decor = window == null ? null : window.peekDecorView();
        if (decor == null) {
            return;
        }
        for (Backdrop backdrop : backdrops.values()) {
            View base = backdrop.baseView.get();
            if (base == null || !backdrop.inverted || !base.isShown() || base.getRootView() != decor
                    || !allowsInvertedCorners(base)
                    || !(base.getBackground() instanceof InvertedBackground)) {
                continue;
            }
            InvertedBackground background = (InvertedBackground) base.getBackground();
            base.getLocationInWindow(backdrop.windowLocation);
            int left = backdrop.windowLocation[0];
            int top = backdrop.windowLocation[1];
            int width = base.getWidth();
            int depth = Math.min(background.radius, Math.min(width / 2, base.getHeight()));
            if (applyCornerInsets(insets, left, top, left + width, depth)) {
                return;
            }
        }
    }

    static boolean applyCornerInsets(
            InputMethodService.Insets insets, int left, int top, int right, int depth) {
        if (depth <= 0 || left >= right || top != insets.contentTopInsets || top != insets.visibleTopInsets) {
            return false;
        }
        // Let the editor draw into the notch, where the keyboard only has decorative corners.
        int edge = top + depth;
        insets.contentTopInsets = edge;
        insets.visibleTopInsets = edge;
        if (insets.touchableInsets == InputMethodService.Insets.TOUCHABLE_INSETS_REGION) {
            insets.touchableRegion.op(left, top, right, edge, Region.Op.DIFFERENCE);
        }
        return true;
    }

    public static void onFeaturesMenuVisibilityChanged(View panel) {
        if (isFeaturesMenu(panel)) {
            scheduleBackdrop(panel, panel);
        }
    }

    private static boolean isFeaturesMenuOpen(View base) {
        Backdrop backdrop = backdrops.get(base);
        View panel = backdrop == null || backdrop.featuresMenu == null
                ? null : backdrop.featuresMenu.get();
        return panel != null && panel.isAttachedToWindow() && panel.isShown();
    }

    private static boolean hasInvertedCorners(Context context) {
        return preferences(context).getBoolean(
                GboardExpressiveLookSettings.PREF_KEY_INVERT_TOP_CORNERS, false)
                && GboardExpressiveLookSettings.isEnabled(context);
    }

    private static void scheduleBackdrop(View keyboard, View featuresMenu) {
        // Both header and body can lay out in the same frame. Style their common backdrop once.
        View base = findKeyboardBase(keyboard);
        if (base == null && featuresMenu != null) {
            base = findBaseIn(keyboard.getRootView());
        }
        if (base == null) {
            return;
        }
        Backdrop backdrop = backdrops.get(base);
        if (backdrop == null) {
            backdrop = new Backdrop(base);
            backdrops.put(base, backdrop);
        }
        if (featuresMenu != null) {
            backdrop.featuresMenu = new WeakReference<>(featuresMenu);
        }
        backdrop.needsApply = true;
    }

    private static boolean isFeaturesMenu(View view) {
        String name = view.getClass().getSimpleName();
        return "AccessPointsPanelV2".equals(name) || "AccessPointsPanel".equals(name);
    }

    private static View findFeaturesMenuIn(View view) {
        if (isFeaturesMenu(view)) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View panel = findFeaturesMenuIn(group.getChildAt(i));
                if (panel != null) {
                    return panel;
                }
            }
        }
        return null;
    }

    private static View findBaseIn(View view) {
        if (isKeyboardBase(view.getTag())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View base = findBaseIn(group.getChildAt(i));
                if (base != null) {
                    return base;
                }
            }
        }
        return null;
    }

    private static View findKeyboardBase(View base) {
        while (!isKeyboardBase(base.getTag())) {
            ViewParent parent = base.getParent();
            if (!(parent instanceof View)) {
                return null;
            }
            base = (View) parent;
        }
        return base;
    }

    static boolean isKeyboardBase(Object tag) {
        return BASE_TAG.equals(tag) || (tag instanceof String
                && ((String) tag).startsWith(BASE_TAG + "."));
    }

    static boolean allowsInvertedCorners(View base) {
        ViewGroup.LayoutParams params = base.getLayoutParams();
        return base instanceof ViewGroup
                && (params == null || params.width != ViewGroup.LayoutParams.WRAP_CONTENT)
                && !hasVisibleOneHandedControls(base);
    }

    private static boolean hasVisibleOneHandedControls(View view) {
        if (view.getVisibility() != View.VISIBLE) {
            return false;
        }
        String type = view.getClass().getSimpleName();
        if ("KeyboardSideFrame".equals(type)) {
            return true;
        }
        if (view instanceof ViewGroup && !"KeyboardHolder".equals(type)
                && !"KeyboardViewHolder".equals(type)) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasVisibleOneHandedControls(group.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isStockBackdrop(Drawable drawable) {
        if (drawable instanceof ColorDrawable) {
            return ((ColorDrawable) drawable).getColor() == STOCK_OPAQUE_BACKDROP;
        }
        if (drawable instanceof GradientDrawable) {
            android.content.res.ColorStateList color = ((GradientDrawable) drawable).getColor();
            return color != null && color.getDefaultColor() == STOCK_OPAQUE_BACKDROP
                    && !color.isStateful();
        }
        return false;
    }

    static void buildInvertedShape(
            Path path, float left, float top, float right, float bottom, float radius) {
        path.reset();
        path.moveTo(left, top);
        path.cubicTo(left, top + radius * 0.5523f, left + radius * 0.4477f, top + radius,
                left + radius, top + radius);
        path.lineTo(right - radius, top + radius);
        path.cubicTo(right - radius * 0.4477f, top + radius, right, top + radius * 0.5523f,
                right, top);
        path.lineTo(right, bottom);
        path.lineTo(left, bottom);
        path.close();
    }

    private static final class Backdrop implements ViewTreeObserver.OnPreDrawListener,
            View.OnAttachStateChangeListener {
        private final WeakReference<View> baseView;
        private final int[] windowLocation = new int[2];
        private Drawable nativeBackground;
        private Drawable appliedBackground;
        private int nativeTopPadding;
        private int appliedTopPadding;
        private ViewTreeObserver observer;
        private boolean needsApply;
        private boolean inverted;
        private boolean menuShadowSuppressed;
        private int ambientShadowColor;
        private int spotShadowColor;
        private ViewOutlineProvider originalOutlineProvider;
        private boolean originalClipToOutline;
        private WeakReference<View> featuresMenu;

        Backdrop(View base) {
            baseView = new WeakReference<>(base);
            nativeBackground = base.getBackground();
            appliedTopPadding = nativeTopPadding = base.getPaddingTop();
            base.addOnAttachStateChangeListener(this);
            if (base.isAttachedToWindow()) {
                onViewAttachedToWindow(base);
            }
        }

        @Override
        public void onViewAttachedToWindow(View base) {
            observer = base.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
            needsApply = true;
        }

        @Override
        public void onViewDetachedFromWindow(View base) {
            if (observer != null && observer.isAlive()) {
                observer.removeOnPreDrawListener(this);
            }
            observer = null;
        }

        @Override
        public boolean onPreDraw() {
            View base = baseView.get();
            if (base == null || base.getWidth() == 0) {
                return true;
            }
            int previousTopPadding = base.getPaddingTop();
            boolean invert = hasInvertedCorners(base.getContext()) && allowsInvertedCorners(base);
            if (needsApply || inverted != invert || base.getBackground() != appliedBackground
                    || (inverted && previousTopPadding != appliedTopPadding)) {
                needsApply = false;
                apply(base, invert);
            }
            updateOutline(base, inverted);
            updateMenuShadow(base);
            return previousTopPadding == base.getPaddingTop();
        }

        private void apply(View base, boolean invert) {
            Context context = base.getContext();
            boolean useTranslucency = GboardCustomThemeManager.hasTranslucentKeyboardSurface(context);
            Drawable current = base.getBackground();
            boolean replacedByHost = current != appliedBackground;
            if (replacedByHost) {
                nativeBackground = current;
            }
            int left = base.getPaddingLeft();
            int top = base.getPaddingTop();
            int right = base.getPaddingRight();
            int bottom = base.getPaddingBottom();
            if (!inverted || top != appliedTopPadding) {
                nativeTopPadding = top;
            }

            Drawable background = useTranslucency && isStockBackdrop(nativeBackground)
                    ? null : nativeBackground;
            int radius = 0;
            if (invert) {
                radius = Math.round((float) GboardExpressiveLookSettings.TOP_CORNER_RADIUS_DP
                        * base.getResources().getDisplayMetrics().density);
                int fill = background == null && useTranslucency ? Color.TRANSPARENT
                        : KeyboardThemeColors.extractKeyboardBackgroundColor(base);
                // The active theme can change when Gboard switches the header without
                // replacing the base drawable. Refresh the corner color on layout.
                if (current instanceof InvertedBackground && !replacedByHost
                        && ((InvertedBackground) current).getDrawable() == background
                        && ((InvertedBackground) current).radius == radius) {
                    ((InvertedBackground) current).setEdgeColor(fill);
                    background = current;
                } else {
                    // Detach the original first so View won't clear its wrapper's callback.
                    if (current == background && background != null) {
                        base.setBackground(null);
                    }
                    background = new InvertedBackground(background, radius, fill);
                }
            }
            if (background != base.getBackground()) {
                base.setBackground(background);
            }
            appliedTopPadding = nativeTopPadding + radius;
            if (left != base.getPaddingLeft() || appliedTopPadding != base.getPaddingTop()
                    || right != base.getPaddingRight() || bottom != base.getPaddingBottom()) {
                base.setPadding(left, appliedTopPadding, right, bottom);
            }
            if (inverted && !invert) {
                updateOutline(base, false);
            }
            inverted = invert;
            appliedBackground = background;
        }

        private void updateMenuShadow(View base) {
            View panel = featuresMenu == null ? null : featuresMenu.get();
            if (inverted && (panel == null || !panel.isAttachedToWindow())) {
                panel = findFeaturesMenuIn(base.getRootView());
                if (panel != null) {
                    featuresMenu = new WeakReference<>(panel);
                }
            }
            boolean suppressShadow = inverted && isFeaturesMenuOpen(base);
            if (suppressShadow != menuShadowSuppressed) {
                if (suppressShadow) {
                    ambientShadowColor = base.getOutlineAmbientShadowColor();
                    spotShadowColor = base.getOutlineSpotShadowColor();
                }
                base.setOutlineAmbientShadowColor(suppressShadow ? Color.TRANSPARENT : ambientShadowColor);
                base.setOutlineSpotShadowColor(suppressShadow ? Color.TRANSPARENT : spotShadowColor);
                menuShadowSuppressed = suppressShadow;
                base.invalidateOutline();
            }
        }

        private void updateOutline(View base, boolean invert) {
            ViewOutlineProvider provider = base.getOutlineProvider();
            if (invert) {
                if (provider != INVERTED_OUTLINE) {
                    originalOutlineProvider = provider;
                    originalClipToOutline = base.getClipToOutline();
                    base.setClipToOutline(false);
                    base.setOutlineProvider(INVERTED_OUTLINE);
                } else if (base.getClipToOutline()) {
                    base.setClipToOutline(false);
                }
            } else if (inverted && provider == INVERTED_OUTLINE) {
                base.setOutlineProvider(originalOutlineProvider);
                base.setClipToOutline(originalClipToOutline);
            }
        }
    }

    private static final class InvertedBackground extends DrawableWrapper
            implements KeyboardThemeColors.ModOwnedDrawable {
        private final Path edge = new Path();
        private final Path silhouette = new Path();
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final int radius;

        InvertedBackground(Drawable background, int radius, int color) {
            super(background);
            this.radius = radius;
            paint.setColor(color);
        }

        void setEdgeColor(int color) {
            if (paint.getColor() != color) {
                paint.setColor(color);
                invalidateSelf();
            }
        }

        @Override
        protected void onBoundsChange(Rect bounds) {
            super.onBoundsChange(bounds);
            float cornerRadius = Math.min(radius, Math.min(bounds.width() / 2f, bounds.height()));
            buildInvertedShape(edge, bounds.left, bounds.top, bounds.right,
                    bounds.top + cornerRadius, cornerRadius);
            buildInvertedShape(silhouette, bounds.left, bounds.top, bounds.right,
                    bounds.bottom, cornerRadius);
            Drawable background = getDrawable();
            if (background != null) {
                background.setBounds(bounds.left, bounds.top + (int) cornerRadius,
                        bounds.right, bounds.bottom);
            }
        }

        @Override
        @SuppressWarnings("deprecation")
        public void getOutline(Outline outline) {
            if (getBounds().isEmpty() || paint.getAlpha() == 0) {
                outline.setEmpty();
                return;
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                outline.setPath(silhouette);
            } else {
                // Android 10 also accepts concave paths through this older method.
                outline.setConvexPath(silhouette);
            }
            outline.setAlpha(INVERTED_SHADOW_ALPHA * paint.getAlpha() / 255f);
        }

        @Override
        public void draw(Canvas canvas) {
            super.draw(canvas);
            canvas.drawPath(edge, paint);
        }
    }
}
