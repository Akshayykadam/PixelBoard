package com.akshaykadam.pixelboard.extension.clipboard;

import android.content.Context;
import android.content.res.ColorStateList;
import android.content.res.Resources;
import android.content.res.TypedArray;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.graphics.drawable.ShapeDrawable;
import android.graphics.drawable.shapes.RoundRectShape;
import android.os.Build;
import android.util.Log;
import android.util.SparseArray;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.TextView;
import com.akshaykadam.pixelboard.extension.keyboard.KeyboardThemeColors;
import com.akshaykadam.pixelboard.extension.settings.GboardExpressiveLookSettings;
import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * Adds a Clear menu button to the Gboard clipboard header bar (opening a Material 3
 * popup with "Clear unpinned" and "Clear all"), reusing Gboard's native theme styling
 * and deletion pipeline.
 */
public final class GboardClipboardClearRuntime {

    private static final String TAG = "PixelBoardClipboard";
    private static final String ICON_CLEAR_UNPINNED = "ic_pixelboard_clipboard_clear_unpinned";
    private static final String ICON_CLEAR_ALL = "ic_pixelboard_clipboard_clear_all";
    private static final String TAG_WRAPPER = ".oval-navigation-highlight";
    private static final String TAG_RIPPLE = ".nav_back_key.item-ripple.on-surface";
    private static final String TAG_ICON = ".label.non-linear-scale";
    private static final String CLEAR_MENU_DESCRIPTION = "Clear clipboard options";

    private static final String[] HEADER_SOFTKEY_IDS = new String[] {
            "key_pos_clipboard_back_to_prime",
            "key_pos_clipboard_batch_delete",
            "key_pos_clipboard_batch_pin",
            "key_pos_clipboard_edit_and_add",
    };

    private static final Map<View, HeaderHolder> HEADERS_BY_CONTAINER = new WeakHashMap<>();
    private static final Map<Object, WeakReference<View>> HEADER_BY_KEYBOARD = new WeakHashMap<>();
    private static final Map<View, ViewTreeObserver.OnPreDrawListener> PRE_DRAW_BY_HEADER = new WeakHashMap<>();
    private static final Map<View, int[]> ORIGINAL_PADDING_BY_HEADER = new WeakHashMap<>();

    private static volatile Config config;

    private GboardClipboardClearRuntime() {
    }

    public static void configure(String spec) {
        if (spec == null || spec.isEmpty()) {
            return;
        }
        String[] parts = spec.split("\\|", -1);
        if (parts.length != 6) {
            Log.w(TAG, "Invalid clipboard clear config spec: " + spec);
            return;
        }
        config = new Config(parts[0], parts[1], parts[2], parts[3], parts[4], parts[5]);
    }

    public static void onClipboardActivated(Object clipboardKeyboard, View headerView) {
        if (clipboardKeyboard == null || headerView == null) {
            return;
        }
        try {
            synchronized (HEADER_BY_KEYBOARD) {
                HEADER_BY_KEYBOARD.put(clipboardKeyboard, new WeakReference<>(headerView));
            }
            HeaderHolder holder = ensureButtons(clipboardKeyboard, headerView);
            if (holder == null) {
                return;
            }
            holder.keyboardRef = new WeakReference<>(clipboardKeyboard);
            ensurePreDrawHook(holder, headerView);
            syncTheme(holder, headerView);
            refreshButtonsState(clipboardKeyboard, holder, true);
            headerView.post(() -> {
                syncTheme(holder, headerView);
                refreshButtonsState(clipboardKeyboard, holder, holder.inNormalMode);
            });
        } catch (Throwable t) {
            Log.w(TAG, "Failed to setup clipboard clear buttons", t);
        }
    }

    public static void onClipboardViewStateChanged(Object clipboardKeyboard, int state) {
        if (clipboardKeyboard == null) {
            return;
        }
        try {
            View headerView = resolveHeaderView(clipboardKeyboard);
            if (headerView == null) {
                return;
            }
            HeaderHolder holder = findHolder(headerView);
            if (holder == null) {
                holder = ensureButtons(clipboardKeyboard, headerView);
            }
            if (holder == null) {
                return;
            }
            boolean normalMode = (state == 0 || state == 5);
            holder.inNormalMode = normalMode;
            refreshButtonsState(clipboardKeyboard, holder, normalMode);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to update clipboard clear buttons for view state", t);
        }
    }

    public static void onClipboardDataUpdated(Object clipboardKeyboard) {
        if (clipboardKeyboard == null) {
            return;
        }
        try {
            View headerView = resolveHeaderView(clipboardKeyboard);
            if (headerView == null) {
                return;
            }
            HeaderHolder holder = findHolder(headerView);
            if (holder == null) {
                return;
            }
            refreshButtonsState(clipboardKeyboard, holder, holder.inNormalMode);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to update clipboard clear buttons after data change", t);
        }
    }

    private static View resolveHeaderView(Object clipboardKeyboard) {
        synchronized (HEADER_BY_KEYBOARD) {
            WeakReference<View> ref = HEADER_BY_KEYBOARD.get(clipboardKeyboard);
            return ref == null ? null : ref.get();
        }
    }

    private static HeaderHolder findHolder(View headerView) {
        View container = findViewByName(headerView, "key_pos_clipboard_icons");
        if (container == null) {
            return null;
        }
        synchronized (HEADERS_BY_CONTAINER) {
            return HEADERS_BY_CONTAINER.get(container);
        }
    }

    private static HeaderHolder ensureButtons(Object clipboardKeyboard, View headerView) {
        View rawContainer = findViewByName(headerView, "key_pos_clipboard_icons");
        if (!(rawContainer instanceof ViewGroup)) {
            return null;
        }
        ViewGroup iconsContainer = (ViewGroup) rawContainer;
        synchronized (HEADERS_BY_CONTAINER) {
            HeaderHolder existing = HEADERS_BY_CONTAINER.get(iconsContainer);
            if (existing != null && existing.clearMenuWrapper.getParent() == iconsContainer) {
                return existing;
            }
        }

        Context context = headerView.getContext();
        ButtonViews clearMenuButton = createIconButton(
                context,
                ICON_CLEAR_ALL,
                CLEAR_MENU_DESCRIPTION);

        HeaderHolder holder = new HeaderHolder(
                iconsContainer,
                clearMenuButton.wrapper,
                clearMenuButton.ripple,
                clearMenuButton.icon,
                new WeakReference<>(clipboardKeyboard));

        clearMenuButton.wrapper.setOnClickListener(view -> toggleClearPopup(holder));
        clearMenuButton.wrapper.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override
            public void onViewAttachedToWindow(View v) {
            }

            @Override
            public void onViewDetachedFromWindow(View v) {
                dismissPopup(holder);
            }
        });

        int insertIndex = iconsContainer.getChildCount();
        View switchView = findViewByName(iconsContainer, "key_pos_clipboard_batch_pin");
        if (switchView != null) {
            int switchIndex = iconsContainer.indexOfChild(switchView);
            if (switchIndex >= 0) {
                insertIndex = switchIndex + 1;
            }
        }
        iconsContainer.addView(clearMenuButton.wrapper, insertIndex);

        synchronized (HEADERS_BY_CONTAINER) {
            HEADERS_BY_CONTAINER.put(iconsContainer, holder);
        }
        return holder;
    }

    private static ButtonViews createIconButton(
            Context context,
            String drawableName,
            String description) {
        FrameLayout wrapper = new FrameLayout(context);
        LinearLayout.LayoutParams wrapperParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.MATCH_PARENT);
        wrapperParams.gravity = Gravity.CENTER_VERTICAL;
        wrapper.setLayoutParams(wrapperParams);
        wrapper.setMinimumWidth(dp(context, 42));
        int horizontalPadding = dp(context, 2);
        wrapper.setPadding(horizontalPadding, 0, horizontalPadding, 0);
        wrapper.setClickable(true);
        wrapper.setFocusable(true);
        wrapper.setTag(TAG_WRAPPER);
        wrapper.setContentDescription(description);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            wrapper.setTooltipText(description);
        }

        int rippleSize = dp(context, 38);
        FrameLayout ripple = new FrameLayout(context);
        FrameLayout.LayoutParams rippleParams = new FrameLayout.LayoutParams(
                rippleSize,
                rippleSize,
                Gravity.CENTER);
        ripple.setLayoutParams(rippleParams);
        ripple.setDuplicateParentStateEnabled(true);
        ripple.setTag(TAG_RIPPLE);
        applyFallbackRipple(context, ripple);

        int iconSize = dp(context, 22);
        ImageView icon = new ImageView(context);
        FrameLayout.LayoutParams iconParams = new FrameLayout.LayoutParams(
                iconSize,
                iconSize,
                Gravity.CENTER);
        icon.setLayoutParams(iconParams);
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        icon.setTag(TAG_ICON);

        int drawableId = resolveDrawableId(context, drawableName);
        if (drawableId != 0) {
            Drawable drawable = context.getDrawable(drawableId);
            if (drawable != null) {
                icon.setImageDrawable(drawable.mutate());
            }
        }

        ripple.addView(icon);
        wrapper.addView(ripple);
        return new ButtonViews(wrapper, ripple, icon);
    }

    private static void ensurePreDrawHook(HeaderHolder holder, View headerView) {
        synchronized (PRE_DRAW_BY_HEADER) {
            if (PRE_DRAW_BY_HEADER.containsKey(headerView)) {
                return;
            }
            ViewTreeObserver.OnPreDrawListener listener = () -> {
                if (headerView.isAttachedToWindow()) {
                    applyExpressiveHeaderShapes(headerView, holder);
                }
                return true;
            };
            PRE_DRAW_BY_HEADER.put(headerView, listener);
            headerView.getViewTreeObserver().addOnPreDrawListener(listener);
        }
    }

    private static void syncTheme(HeaderHolder holder, View headerView) {
        Context context = headerView.getContext();
        View editView = findViewByName(headerView, "key_pos_clipboard_edit_and_add");
        ImageView editImage = findFirstImageView(editView);
        View editRipple = (editImage != null && editImage.getParent() instanceof View
                && editImage.getParent() != editView)
                ? (View) editImage.getParent()
                : null;
        TextView titleView = findFirstTextView(headerView);

        holder.resolvedIconColor = syncIconTintAndSize(
                context, holder.clearMenuRipple, holder.clearMenuIcon, editRipple, editImage, titleView);

        holder.activeAlpha = editImage != null ? editImage.getAlpha() : 1.0f;
        applyAlpha(holder);
        applyExpressiveHeaderShapes(headerView, holder);
    }

    private static int syncIconTintAndSize(
            Context context,
            FrameLayout targetRipple,
            ImageView targetIcon,
            View editRipple,
            ImageView editImage,
            TextView titleView) {
        if (editRipple != null && editRipple.getWidth() > 0 && editRipple.getHeight() > 0) {
            int targetSize = Math.min(Math.min(editRipple.getWidth(), editRipple.getHeight()), dp(context, 40));
            ViewGroup.LayoutParams lp = targetRipple.getLayoutParams();
            if (lp != null && (lp.width != targetSize || lp.height != targetSize)) {
                lp.width = targetSize;
                lp.height = targetSize;
                targetRipple.setLayoutParams(lp);
            }
        }

        int resolvedIconColor = 0;
        if (editImage != null) {
            ViewGroup.LayoutParams editLp = editImage.getLayoutParams();
            ViewGroup.LayoutParams iconLp = targetIcon.getLayoutParams();
            if (editLp != null && iconLp != null && editLp.width > 0 && editLp.height > 0
                    && (iconLp.width != editLp.width || iconLp.height != editLp.height)) {
                iconLp.width = editLp.width;
                iconLp.height = editLp.height;
                targetIcon.setLayoutParams(iconLp);
            }
            ColorStateList tintList = editImage.getImageTintList();
            if (tintList != null) {
                targetIcon.setImageTintList(tintList);
                targetIcon.clearColorFilter();
                resolvedIconColor = tintList.getDefaultColor();
            } else {
                ColorFilter colorFilter = editImage.getColorFilter();
                if (colorFilter != null) {
                    targetIcon.setImageTintList(null);
                    targetIcon.setColorFilter(colorFilter);
                }
            }
        }

        if (resolvedIconColor == 0 && targetIcon.getImageTintList() == null && targetIcon.getColorFilter() == null) {
            if (titleView != null) {
                resolvedIconColor = titleView.getCurrentTextColor();
                targetIcon.setColorFilter((ColorFilter) null);
                targetIcon.setImageTintList(ColorStateList.valueOf(resolvedIconColor));
            } else {
                TypedArray ta = context.obtainStyledAttributes(new int[] {android.R.attr.textColorPrimary});
                try {
                    if (ta.hasValue(0)) {
                        resolvedIconColor = ta.getColor(0, 0);
                        if (resolvedIconColor != 0) {
                            targetIcon.setImageTintList(ColorStateList.valueOf(resolvedIconColor));
                        }
                    }
                } finally {
                    ta.recycle();
                }
            }
        } else if (resolvedIconColor == 0 && titleView != null) {
            resolvedIconColor = titleView.getCurrentTextColor();
        }
        return resolvedIconColor;
    }

    private static void applyExpressiveHeaderShapes(View headerView, HeaderHolder holder) {
        Context context = headerView.getContext();
        int iconColor = resolveHeaderIconColor(headerView, holder);
        int rippleColor = (iconColor & 0x00FFFFFF) | 0x26000000;
        boolean expressive = GboardExpressiveLookSettings.isEnabled(context);
        syncHeaderBarPadding(headerView, expressive);

        if (!expressive) {
            if (holder.clearMenuRipple.getBackground() instanceof SquirclePillDrawable) {
                applyFallbackRipple(context, holder.clearMenuRipple);
            }
            return;
        }

        int keyboardBg = KeyboardThemeColors.extractKeyboardBackgroundColor(headerView.getRootView());
        if (keyboardBg != 0) {
            holder.resolvedSurfaceBg = keyboardBg;
        }
        int fillColor = resolveSurfacePillColor(holder.resolvedSurfaceBg, context, iconColor);
        float cornerRadius = dp(context, 12);
        ensureSquirclePill(holder.clearMenuRipple, fillColor, rippleColor, cornerRadius);

        for (String softKeyId : HEADER_SOFTKEY_IDS) {
            View softKey = findViewByName(headerView, softKeyId);
            if (softKey != null && softKey.getVisibility() == View.VISIBLE) {
                styleSoftKeyAsSquircle(softKey, fillColor, rippleColor, cornerRadius);
            }
        }
    }

    private static void syncHeaderBarPadding(View headerView, boolean expressive) {
        int[] original;
        synchronized (ORIGINAL_PADDING_BY_HEADER) {
            original = ORIGINAL_PADDING_BY_HEADER.get(headerView);
            if (original == null) {
                original = new int[] {
                        headerView.getPaddingLeft(),
                        headerView.getPaddingTop(),
                        headerView.getPaddingRight(),
                        headerView.getPaddingBottom(),
                };
                ORIGINAL_PADDING_BY_HEADER.put(headerView, original);
            }
        }
        Context context = headerView.getContext();
        int side = expressive ? dp(context, 10) : 0;
        int top = expressive ? dp(context, 4) : 0;
        int wantedLeft = original[0] + side;
        int wantedTop = original[1] + top;
        int wantedRight = original[2] + side;
        int wantedBottom = original[3];
        if (headerView.getPaddingLeft() != wantedLeft
                || headerView.getPaddingTop() != wantedTop
                || headerView.getPaddingRight() != wantedRight
                || headerView.getPaddingBottom() != wantedBottom) {
            headerView.setPadding(wantedLeft, wantedTop, wantedRight, wantedBottom);
        }
    }

    private static void styleSoftKeyAsSquircle(
            View softKey,
            int fillColor,
            int rippleColor,
            float cornerRadius) {
        ImageView image = findFirstImageView(softKey);
        View rippleContainer = (image != null && image.getParent() instanceof View && image.getParent() != softKey)
                ? (View) image.getParent()
                : null;
        if (rippleContainer != null) {
            clearNonSquircleBackgrounds(softKey, rippleContainer);
            ensureSquirclePill(rippleContainer, fillColor, rippleColor, cornerRadius);
        } else {
            ensureSquirclePill(softKey, fillColor, rippleColor, cornerRadius);
        }
    }

    private static void clearNonSquircleBackgrounds(View root, View targetContainer) {
        if (root == targetContainer) {
            return;
        }
        if (root.getBackground() != null) {
            root.setBackground(null);
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View child = group.getChildAt(i);
                if (child == targetContainer || isDescendant(targetContainer, child)) {
                    clearNonSquircleBackgrounds(child, targetContainer);
                }
            }
        }
    }

    private static boolean isDescendant(View candidate, View ancestor) {
        for (Object p = candidate.getParent(); p instanceof View; p = ((View) p).getParent()) {
            if (p == ancestor) {
                return true;
            }
        }
        return false;
    }

    private static void ensureSquirclePill(View view, int fillColor, int rippleColor, float cornerRadius) {
        Drawable existing = view.getBackground();
        if (existing instanceof SquirclePillDrawable) {
            SquirclePillDrawable pill = (SquirclePillDrawable) existing;
            if (pill.fillColor == fillColor && pill.rippleColor == rippleColor) {
                return;
            }
        }
        view.setBackground(new SquirclePillDrawable(fillColor, rippleColor, cornerRadius));
    }

    private static int resolveHeaderIconColor(View headerView, HeaderHolder holder) {
        if (holder.resolvedIconColor != 0) {
            return holder.resolvedIconColor;
        }
        TextView titleView = findFirstTextView(headerView);
        if (titleView != null) {
            return titleView.getCurrentTextColor();
        }
        return 0xFFE3E3E3;
    }

    static int resolveSurfacePillColor(Context context, int iconColor) {
        return resolveSurfacePillColor(0, context, iconColor);
    }

    static int resolveSurfacePillColor(int keyboardBg, Context context, int iconColor) {
        if (keyboardBg != 0) {
            return KeyboardThemeColors.deriveSurfaceColor(keyboardBg, iconColor, 0.16f);
        }
        boolean darkTheme = Color.luminance(iconColor) > 0.45f;
        return darkTheme ? 0xFF2D2E32 : 0xFFE4E5E9;
    }

    private static final class SquirclePillDrawable extends RippleDrawable
            implements KeyboardThemeColors.ModOwnedDrawable {
        final int fillColor;
        final int rippleColor;

        SquirclePillDrawable(int fillColor, int rippleColor, float cornerRadius) {
            super(
                    ColorStateList.valueOf(rippleColor),
                    roundedRect(fillColor, cornerRadius),
                    roundedRect(0xFFFFFFFF, cornerRadius));
            this.fillColor = fillColor;
            this.rippleColor = rippleColor;
        }

        private static Drawable roundedRect(int color, float r) {
            ShapeDrawable shape = new ShapeDrawable(
                    new RoundRectShape(new float[] {r, r, r, r, r, r, r, r}, null, null));
            shape.getPaint().setColor(color);
            return shape;
        }
    }

    private static void refreshButtonsState(Object clipboardKeyboard, HeaderHolder holder, boolean normalMode) {
        int visibility = normalMode ? View.VISIBLE : View.GONE;
        holder.clearMenuWrapper.setVisibility(visibility);
        if (!normalMode) {
            dismissPopup(holder);
        }

        Counts counts = countItems(clipboardKeyboard);
        holder.hasUnpinned = counts.unpinned > 0;
        holder.hasAny = counts.total > 0;

        holder.clearMenuWrapper.setEnabled(holder.hasAny);
        if (!holder.hasAny) {
            dismissPopup(holder);
        }
        applyAlpha(holder);
    }

    private static void applyAlpha(HeaderHolder holder) {
        float disabledAlpha = holder.activeAlpha * 0.35f;
        holder.clearMenuIcon.setAlpha(holder.hasAny ? holder.activeAlpha : disabledAlpha);
    }

    private static void toggleClearPopup(HeaderHolder holder) {
        if (holder.popup != null && holder.popup.isShowing()) {
            dismissPopup(holder);
            return;
        }
        showClearPopup(holder);
    }

    private static void dismissPopup(HeaderHolder holder) {
        PopupWindow popup = holder.popup;
        holder.popup = null;
        if (popup != null && popup.isShowing()) {
            try {
                popup.dismiss();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void showClearPopup(HeaderHolder holder) {
        View anchor = holder.clearMenuWrapper;
        if (!anchor.isAttachedToWindow()) {
            return;
        }
        Object kb = holder.keyboardRef.get();
        if (kb == null) {
            return;
        }
        Counts counts = countItems(kb);
        holder.hasUnpinned = counts.unpinned > 0;
        holder.hasAny = counts.total > 0;
        if (!holder.hasAny) {
            return;
        }

        Context context = anchor.getContext();
        int keyboardBg = holder.resolvedSurfaceBg != 0
                ? holder.resolvedSurfaceBg
                : KeyboardThemeColors.extractKeyboardBackgroundColor(anchor.getRootView());
        int rawTextColor = holder.resolvedIconColor != 0 ? holder.resolvedIconColor : 0xFFE3E3E3;
        boolean darkTheme = keyboardBg != 0
                ? KeyboardThemeColors.isDark(keyboardBg)
                : Color.luminance(rawTextColor) > 0.45f;
        int cardBg = resolveMenuSurfaceColor(keyboardBg, context, darkTheme, rawTextColor);
        int textColor = KeyboardThemeColors.ensureContrastingIcon(cardBg, rawTextColor);
        int badgeBg = resolveMenuBadgeColor(cardBg, keyboardBg, context, darkTheme, textColor);
        int strokeColor = (textColor & 0x00FFFFFF) | (darkTheme ? 0x29000000 : 0x1A000000);
        int rippleColor = (textColor & 0x00FFFFFF) | 0x26000000;
        int subtitleColor = (textColor & 0x00FFFFFF) | 0xB3000000;

        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(context, 6);
        card.setPadding(pad, pad, pad, pad);
        card.setMinimumWidth(dp(context, 190));
        card.setElevation(dp(context, 8));

        GradientDrawable cardDrawable = new GradientDrawable();
        cardDrawable.setColor(cardBg);
        cardDrawable.setCornerRadius(dp(context, 16));
        cardDrawable.setStroke(dp(context, 1), strokeColor);
        card.setBackground(cardDrawable);

        LinearLayout clearUnpinnedRow = buildPopupOptionRow(
                context,
                ICON_CLEAR_UNPINNED,
                "Clear unpinned",
                "Keep pinned items",
                textColor,
                subtitleColor,
                badgeBg,
                rippleColor,
                holder.hasUnpinned,
                v -> {
                    dismissPopup(holder);
                    Object currentKb = holder.keyboardRef.get();
                    if (currentKb != null) {
                        clearItems(currentKb, false);
                    }
                });
        card.addView(clearUnpinnedRow);

        View spacer = new View(context);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 2)));
        card.addView(spacer);

        LinearLayout clearAllRow = buildPopupOptionRow(
                context,
                ICON_CLEAR_ALL,
                "Clear all",
                "Delete pinned & recent",
                textColor,
                subtitleColor,
                badgeBg,
                rippleColor,
                holder.hasAny,
                v -> {
                    dismissPopup(holder);
                    Object currentKb = holder.keyboardRef.get();
                    if (currentKb != null) {
                        clearItems(currentKb, true);
                    }
                });
        card.addView(clearAllRow);

        card.measure(
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int cardWidth = card.getMeasuredWidth();

        PopupWindow popup = new PopupWindow(
                card,
                cardWidth,
                ViewGroup.LayoutParams.WRAP_CONTENT,
                false);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setTouchable(true);
        popup.setElevation(dp(context, 8));
        popup.setOnDismissListener(() -> {
            if (holder.popup == popup) {
                holder.popup = null;
            }
        });
        holder.popup = popup;

        int xOff = anchor.getWidth() - cardWidth + dp(context, 36);
        int yOff = dp(context, 4);
        popup.showAsDropDown(anchor, xOff, yOff);
    }

    private static LinearLayout buildPopupOptionRow(
            Context context,
            String drawableName,
            String title,
            String subtitle,
            int textColor,
            int subtitleColor,
            int pillBg,
            int rippleColor,
            boolean enabled,
            View.OnClickListener onClick) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        int hPad = dp(context, 10);
        int vPad = dp(context, 8);
        row.setPadding(hPad, vPad, hPad + dp(context, 4), vPad);
        row.setBackground(new SquirclePillDrawable(Color.TRANSPARENT, rippleColor, dp(context, 12)));
        row.setEnabled(enabled);
        row.setClickable(enabled);
        row.setAlpha(enabled ? 1.0f : 0.38f);
        if (enabled) {
            row.setOnClickListener(onClick);
        }

        int badgeSize = dp(context, 34);
        FrameLayout iconBadge = new FrameLayout(context);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(badgeSize, badgeSize);
        badgeParams.setMarginEnd(dp(context, 12));
        iconBadge.setLayoutParams(badgeParams);
        iconBadge.setBackground(new SquirclePillDrawable(pillBg, rippleColor, dp(context, 10)));

        ImageView icon = new ImageView(context);
        int iconSize = dp(context, 20);
        icon.setLayoutParams(new FrameLayout.LayoutParams(iconSize, iconSize, Gravity.CENTER));
        icon.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
        int drawableId = resolveDrawableId(context, drawableName);
        if (drawableId != 0) {
            Drawable drawable = context.getDrawable(drawableId);
            if (drawable != null) {
                icon.setImageDrawable(drawable.mutate());
            }
        }
        icon.setImageTintList(ColorStateList.valueOf(textColor));
        iconBadge.addView(icon);
        row.addView(iconBadge);

        LinearLayout labels = new LinearLayout(context);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextColor(textColor);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        labels.addView(titleView);

        TextView subtitleView = new TextView(context);
        subtitleView.setText(subtitle);
        subtitleView.setTextColor(subtitleColor);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        labels.addView(subtitleView);

        row.addView(labels);
        return row;
    }

    static int resolveMenuSurfaceColor(Context context, boolean darkTheme) {
        return resolveMenuSurfaceColor(0, context, darkTheme, 0);
    }

    static int resolveMenuSurfaceColor(
            int keyboardBg, Context context, boolean darkTheme, int iconColor) {
        if (keyboardBg != 0) {
            return KeyboardThemeColors.deriveMenuCardColor(keyboardBg, iconColor);
        }
        return darkTheme ? 0xFF2B2C30 : 0xFFF7F8FA;
    }

    static int resolveMenuBadgeColor(Context context, boolean darkTheme) {
        return resolveMenuBadgeColor(0, 0, context, darkTheme, 0);
    }

    static int resolveMenuBadgeColor(
            int cardBg, int keyboardBg, Context context, boolean darkTheme, int iconColor) {
        if (keyboardBg != 0 && cardBg != 0) {
            return KeyboardThemeColors.deriveSurfaceColor(cardBg, iconColor, 0.14f);
        }
        return darkTheme ? 0xFF3E4046 : 0xFFE1E2E8;
    }

    private static Counts countItems(Object clipboardKeyboard) {
        Config cfg = config;
        if (cfg == null) {
            return new Counts(0, 0);
        }
        try {
            Object adapter = getField(clipboardKeyboard.getClass(), cfg.adapterField).get(clipboardKeyboard);
            if (adapter == null) {
                return new Counts(0, 0);
            }
            Object rawItems = getField(adapter.getClass(), cfg.itemsField).get(adapter);
            if (!(rawItems instanceof List)) {
                return new Counts(0, 0);
            }
            List<?> items = (List<?>) rawItems;
            int total = 0;
            int unpinned = 0;
            Field idField = null;
            Method isPinnedMethod = null;
            for (int i = 0; i < items.size(); i++) {
                Object item = items.get(i);
                if (item == null) {
                    continue;
                }
                if (idField == null) {
                    idField = getField(item.getClass(), cfg.idField);
                }
                long id = idField.getLong(item);
                if (id < 0L) {
                    continue;
                }
                total++;
                if (isPinnedMethod == null) {
                    isPinnedMethod = getMethod(item.getClass(), cfg.isPinnedMethod);
                }
                boolean pinned = Boolean.TRUE.equals(isPinnedMethod.invoke(item));
                if (!pinned) {
                    unpinned++;
                }
            }
            return new Counts(total, unpinned);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to count clipboard items", t);
            return new Counts(0, 0);
        }
    }

    static void clearItems(Object clipboardKeyboard, boolean includePinned) {
        Config cfg = config;
        if (clipboardKeyboard == null || cfg == null) {
            return;
        }
        try {
            Object adapter = getField(clipboardKeyboard.getClass(), cfg.adapterField).get(clipboardKeyboard);
            if (adapter == null) {
                return;
            }
            Object rawItems = getField(adapter.getClass(), cfg.itemsField).get(adapter);
            if (!(rawItems instanceof List)) {
                return;
            }
            List<?> items = (List<?>) rawItems;
            SparseArray<Object> toDelete = new SparseArray<>();
            Field idField = null;
            Method isPinnedMethod = null;
            for (int i = 0; i < items.size(); i++) {
                Object item = items.get(i);
                if (item == null) {
                    continue;
                }
                if (idField == null) {
                    idField = getField(item.getClass(), cfg.idField);
                }
                long id = idField.getLong(item);
                if (id < 0L) {
                    continue;
                }
                if (!includePinned) {
                    if (isPinnedMethod == null) {
                        isPinnedMethod = getMethod(item.getClass(), cfg.isPinnedMethod);
                    }
                    boolean pinned = Boolean.TRUE.equals(isPinnedMethod.invoke(item));
                    if (pinned) {
                        continue;
                    }
                }
                // Use negative keys so Gboard's adapter removes items cleanly from n without
                // firing conflicting per-item notifyItemRemoved indices before notifyDataSetChanged.
                toDelete.put(-1 - toDelete.size(), item);
            }
            if (toDelete.size() == 0) {
                onClipboardDataUpdated(clipboardKeyboard);
                return;
            }
            Method deleteMethod = getMethod(clipboardKeyboard.getClass(), cfg.deleteMethod, SparseArray.class, boolean.class);
            deleteMethod.invoke(clipboardKeyboard, toDelete, Boolean.FALSE);

            Method notifyChangedMethod = getMethod(adapter.getClass(), cfg.notifyDataSetChangedMethod);
            notifyChangedMethod.invoke(adapter);

            onClipboardDataUpdated(clipboardKeyboard);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to clear clipboard entries (includePinned=" + includePinned + ")", t);
        }
    }

    private static void applyFallbackRipple(Context context, View view) {
        TypedValue out = new TypedValue();
        if (context.getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless, out, true)
                && out.resourceId != 0) {
            view.setBackgroundResource(out.resourceId);
        }
    }

    private static int resolveDrawableId(Context context, String name) {
        Resources res = context.getResources();
        return res.getIdentifier(name, "drawable", context.getPackageName());
    }

    private static View findViewByName(View root, String idName) {
        if (root == null) {
            return null;
        }
        Resources res = root.getResources();
        int id = res.getIdentifier(idName, "id", root.getContext().getPackageName());
        return id != 0 ? root.findViewById(id) : null;
    }

    private static ImageView findFirstImageView(View root) {
        if (root instanceof ImageView) {
            return (ImageView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                ImageView found = findFirstImageView(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static TextView findFirstTextView(View root) {
        if (root instanceof TextView) {
            return (TextView) root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                TextView found = findFirstTextView(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static int dp(Context context, int dp) {
        float density = context.getResources().getDisplayMetrics().density;
        return Math.round(dp * density);
    }

    private static Field getField(Class<?> clazz, String name) throws NoSuchFieldException {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                Field f = current.getDeclaredField(name);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchFieldException(name + " on " + clazz.getName());
    }

    private static Method getMethod(Class<?> clazz, String name, Class<?>... paramTypes)
            throws NoSuchMethodException {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                Method m = current.getDeclaredMethod(name, paramTypes);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        throw new NoSuchMethodException(name + " on " + clazz.getName());
    }

    private static final class Config {
        final String adapterField;
        final String itemsField;
        final String idField;
        final String isPinnedMethod;
        final String deleteMethod;
        final String notifyDataSetChangedMethod;

        Config(
                String adapterField,
                String itemsField,
                String idField,
                String isPinnedMethod,
                String deleteMethod,
                String notifyDataSetChangedMethod) {
            this.adapterField = adapterField;
            this.itemsField = itemsField;
            this.idField = idField;
            this.isPinnedMethod = isPinnedMethod;
            this.deleteMethod = deleteMethod;
            this.notifyDataSetChangedMethod = notifyDataSetChangedMethod;
        }
    }

    private static final class ButtonViews {
        final FrameLayout wrapper;
        final FrameLayout ripple;
        final ImageView icon;

        ButtonViews(FrameLayout wrapper, FrameLayout ripple, ImageView icon) {
            this.wrapper = wrapper;
            this.ripple = ripple;
            this.icon = icon;
        }
    }

    private static final class HeaderHolder {
        final ViewGroup container;
        final FrameLayout clearMenuWrapper;
        final FrameLayout clearMenuRipple;
        final ImageView clearMenuIcon;
        WeakReference<Object> keyboardRef;
        PopupWindow popup;
        boolean inNormalMode = true;
        boolean hasUnpinned;
        boolean hasAny;
        float activeAlpha = 1.0f;
        int resolvedIconColor;
        int resolvedSurfaceBg;

        HeaderHolder(
                ViewGroup container,
                FrameLayout clearMenuWrapper,
                FrameLayout clearMenuRipple,
                ImageView clearMenuIcon,
                WeakReference<Object> keyboardRef) {
            this.container = container;
            this.clearMenuWrapper = clearMenuWrapper;
            this.clearMenuRipple = clearMenuRipple;
            this.clearMenuIcon = clearMenuIcon;
            this.keyboardRef = keyboardRef;
        }
    }

    private static final class Counts {
        final int total;
        final int unpinned;

        Counts(int total, int unpinned) {
            this.total = total;
            this.unpinned = unpinned;
        }
    }
}
