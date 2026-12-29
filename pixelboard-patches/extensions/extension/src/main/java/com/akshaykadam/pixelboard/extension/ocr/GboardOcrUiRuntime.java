package com.akshaykadam.pixelboard.extension.ocr;

import android.animation.Animator;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.text.TextUtils;
import android.util.DisplayMetrics;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.PopupWindow;
import android.widget.RelativeLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.keyboard.KeyboardThemeColors;
import com.akshaykadam.pixelboard.extension.keyboard.M3ExpressiveMotion;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.WeakHashMap;

/**
 * Manages the bottom-right Material 3 Expressive OCR mode and script switcher pill,
 * its upward floating selector menu, and the top-center status banner in Gboard's
 * Scan Text camera screen.
 */
public final class GboardOcrUiRuntime {
    public static final String PILL_TAG = "pixelboard_ocr_switcher_pill";
    public static final String PILL_MODE_TAG = "pixelboard_ocr_pill_mode";
    public static final String PILL_DETAIL_TAG = "pixelboard_ocr_pill_detail";
    public static final String PILL_CHEVRON_TAG = "pixelboard_ocr_pill_chevron";
    public static final String STATUS_BANNER_TAG = "pixelboard_ocr_status_banner";

    private static final String PILL_ICON_TAG = "pixelboard_ocr_pill_icon";
    private static final String INSERT_PANEL_TAG = ".ocr_insert_panel";
    private static final String PREVIEW_VIEW_CLASS = "androidx.camera.view.PreviewView";
    private static final String PREVIEW_VIEW_SIMPLE = "PreviewView";
    private static final long BANNER_ERROR_TIMEOUT_MS = 5000L;
    private static final long BANNER_INFO_TIMEOUT_MS = 8000L;
    private static final int PILL_MARGIN_BOTTOM_DP = 21;
    private static final int PILL_MARGIN_END_DP = 14;
    private static final int PILL_MARGIN_SIDE_DP = 12;
    private static final int PILL_RESTING_RADIUS_DP = 24;
    private static final int PILL_PRESSED_RADIUS_DP = 15;
    private static final int PILL_EXPANDED_RADIUS_DP = 14;
    private static final int DEFAULT_INSERT_PANEL_HEIGHT_DP = 73;

    private static final WeakHashMap<Object, PeerUiSession> UI_SESSIONS =
            new WeakHashMap<Object, PeerUiSession>();
    private static final WeakHashMap<View, ValueAnimator> PILL_RADIUS_ANIMATORS =
            new WeakHashMap<View, ValueAnimator>();
    private static final Object BANNER_LOCK = new Object();
    private static WeakReference<ViewGroup> activeHostContainerRef;
    private static Runnable pendingBannerDismissRunnable;

    private GboardOcrUiRuntime() {
    }

    public static void onKeyboardActivated(Object peer) {
        if (peer == null) {
            return;
        }
        Context context = GboardOcrRuntime.resolveContext(peer);
        if (context == null) {
            return;
        }
        GboardOcrRuntime.updateApplicationContext(context);
        GboardOcrRuntime.refreshActiveLanguageTagFromPeer(peer);

        ViewGroup hostContainer = resolveHostContainer(peer);
        if (hostContainer == null) {
            return;
        }
        synchronized (BANNER_LOCK) {
            activeHostContainerRef = new WeakReference<ViewGroup>(hostContainer);
        }
        Context viewContext = hostContainer.getContext() != null
                ? hostContainer.getContext()
                : context;
        OcrExpressivePalette palette = OcrExpressivePalette.forContext(viewContext);

        boolean enabled = GboardOcrSettings.isCameraSwitcherEnabled(context);
        synchronized (UI_SESSIONS) {
            PeerUiSession session = UI_SESSIONS.get(peer);
            if (!enabled) {
                if (session != null) {
                    dismissPopupQuietly(session);
                    removePreDrawHook(session);
                    detachView(session.pillRef != null ? session.pillRef.get() : null);
                    session.pillRef = null;
                }
                detachView(hostContainer.findViewWithTag(PILL_TAG));
                return;
            }

            if (session == null) {
                session = new PeerUiSession();
                UI_SESSIONS.put(peer, session);
            }

            View existingInHost = hostContainer.findViewWithTag(PILL_TAG);
            LinearLayout pill = isExpressivePill(existingInHost)
                    ? (LinearLayout) existingInHost
                    : null;
            if (pill == null) {
                if (existingInHost != null) {
                    detachView(existingInHost);
                }
                View previousPill = session.pillRef != null ? session.pillRef.get() : null;
                detachView(previousPill);
                pill = createPillView(viewContext, peer, palette);
                hostContainer.addView(pill, buildPillLayoutParams(hostContainer, viewContext));
            } else {
                bindPillInteractions(pill, peer);
            }

            boolean expanded = session.popup != null && session.popup.isShowing();
            updatePillState(pill, context, palette);
            setPillExpanded(pill, palette, expanded, false);
            pill.setVisibility(View.VISIBLE);
            pill.bringToFront();
            session.pillRef = new WeakReference<View>(pill);
            ensurePreDrawHook(session, hostContainer, peer);
            syncInsertPanelOffset(session, hostContainer, pill, false);
        }
    }

    public static void onKeyboardDeactivated(Object peer) {
        if (peer == null) {
            return;
        }
        synchronized (UI_SESSIONS) {
            PeerUiSession session = UI_SESSIONS.remove(peer);
            if (session != null) {
                dismissPopupQuietly(session);
                removePreDrawHook(session);
                View pill = session.pillRef != null ? session.pillRef.get() : null;
                session.pillRef = null;
                cancelPillAnimators(pill);
                detachView(pill);
            }
        }
        ViewGroup hostContainer = resolveHostContainer(peer);
        if (hostContainer != null) {
            detachView(hostContainer.findViewWithTag(PILL_TAG));
            detachView(hostContainer.findViewWithTag(STATUS_BANNER_TAG));
        }
        hideStatusBanner();
        synchronized (BANNER_LOCK) {
            if (activeHostContainerRef != null && activeHostContainerRef.get() == hostContainer) {
                activeHostContainerRef = null;
            }
        }
        GboardOcrRuntime.clearPeerSession(peer);
    }

    public static void showStatusBanner(final String message, final boolean isError) {
        if (message == null || message.trim().isEmpty()) {
            return;
        }
        dispatchUi(new Runnable() {
            @Override
            public void run() {
                ViewGroup hostContainer;
                synchronized (BANNER_LOCK) {
                    hostContainer = activeHostContainerRef != null
                            ? activeHostContainerRef.get()
                            : null;
                }
                if (hostContainer == null || hostContainer.getContext() == null) {
                    return;
                }
                Context ctx = hostContainer.getContext();
                OcrExpressivePalette palette = OcrExpressivePalette.forContext(ctx);
                View existing = hostContainer.findViewWithTag(STATUS_BANNER_TAG);
                TextView banner = existing instanceof TextView ? (TextView) existing : null;
                if (banner == null) {
                    banner = createStatusBannerView(ctx);
                    hostContainer.addView(banner, buildStatusBannerLayoutParams(hostContainer, ctx));
                }
                applyBannerStyle(banner, ctx, palette, isError);
                banner.setText(message);
                banner.setVisibility(View.VISIBLE);
                banner.bringToFront();

                scheduleBannerAutoHide(isError ? BANNER_ERROR_TIMEOUT_MS : BANNER_INFO_TIMEOUT_MS);
            }
        });
    }

    public static void hideStatusBanner() {
        dispatchUi(new Runnable() {
            @Override
            public void run() {
                ViewGroup hostContainer;
                synchronized (BANNER_LOCK) {
                    cancelPendingBannerDismissLocked();
                    hostContainer = activeHostContainerRef != null
                            ? activeHostContainerRef.get()
                            : null;
                }
                if (hostContainer != null) {
                    detachView(hostContainer.findViewWithTag(STATUS_BANNER_TAG));
                }
            }
        });
    }

    static PopupWindow getActivePopupForTesting(Object peer) {
        if (peer == null) {
            return null;
        }
        synchronized (UI_SESSIONS) {
            PeerUiSession session = UI_SESSIONS.get(peer);
            return session != null ? session.popup : null;
        }
    }

    static void syncInsertPanelOffsetForTesting(Object peer) {
        if (peer == null) {
            return;
        }
        synchronized (UI_SESSIONS) {
            PeerUiSession session = UI_SESSIONS.get(peer);
            if (session == null) {
                return;
            }
            ViewGroup hostContainer = session.hostContainerRef != null
                    ? session.hostContainerRef.get()
                    : resolveHostContainer(peer);
            View pill = session.pillRef != null ? session.pillRef.get() : null;
            if (hostContainer != null && pill != null) {
                syncInsertPanelOffset(session, hostContainer, pill, false);
            }
        }
    }

    static void resetForTesting() {
        synchronized (BANNER_LOCK) {
            cancelPendingBannerDismissLocked();
            ViewGroup hostContainer = activeHostContainerRef != null
                    ? activeHostContainerRef.get()
                    : null;
            activeHostContainerRef = null;
            if (hostContainer != null) {
                detachView(hostContainer.findViewWithTag(STATUS_BANNER_TAG));
            }
        }
        synchronized (UI_SESSIONS) {
            for (PeerUiSession session : UI_SESSIONS.values()) {
                if (session != null) {
                    dismissPopupQuietly(session);
                    removePreDrawHook(session);
                    View pill = session.pillRef != null ? session.pillRef.get() : null;
                    session.pillRef = null;
                    cancelPillAnimators(pill);
                    detachView(pill);
                }
            }
            UI_SESSIONS.clear();
        }
    }

    private static boolean isExpressivePill(View view) {
        return view instanceof LinearLayout && view.findViewWithTag(PILL_MODE_TAG) != null;
    }

    private static void ensurePreDrawHook(
            PeerUiSession session,
            final ViewGroup hostContainer,
            Object peer) {
        View existingHost = session.hostContainerRef != null
                ? session.hostContainerRef.get()
                : null;
        if (existingHost == hostContainer && session.preDrawListener != null) {
            return;
        }
        removePreDrawHook(session);
        ViewTreeObserver observer = hostContainer.getViewTreeObserver();
        if (observer == null || !observer.isAlive()) {
            return;
        }
        final WeakReference<Object> peerRef = new WeakReference<Object>(peer);
        final WeakReference<ViewGroup> hostRef = new WeakReference<ViewGroup>(hostContainer);
        ViewTreeObserver.OnPreDrawListener listener = new ViewTreeObserver.OnPreDrawListener() {
            @Override
            public boolean onPreDraw() {
                Object activePeer = peerRef.get();
                ViewGroup activeHost = hostRef.get();
                if (activePeer == null || activeHost == null) {
                    return true;
                }
                synchronized (UI_SESSIONS) {
                    PeerUiSession current = UI_SESSIONS.get(activePeer);
                    if (current != null && current.pillRef != null) {
                        View pill = current.pillRef.get();
                        if (pill != null) {
                            syncInsertPanelOffset(current, activeHost, pill, true);
                        }
                    }
                }
                return true;
            }
        };
        observer.addOnPreDrawListener(listener);
        session.hostContainerRef = hostRef;
        session.preDrawListener = listener;
    }

    private static void removePreDrawHook(PeerUiSession session) {
        ViewTreeObserver.OnPreDrawListener listener = session.preDrawListener;
        ViewGroup host = session.hostContainerRef != null ? session.hostContainerRef.get() : null;
        session.preDrawListener = null;
        session.hostContainerRef = null;
        session.insertPanelRef = null;
        session.lastTargetTranslationY = 0f;
        if (listener == null || host == null) {
            return;
        }
        try {
            ViewTreeObserver observer = host.getViewTreeObserver();
            if (observer != null && observer.isAlive()) {
                observer.removeOnPreDrawListener(listener);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void syncInsertPanelOffset(
            PeerUiSession session,
            ViewGroup hostContainer,
            View pill,
            boolean animate) {
        if (session == null || hostContainer == null || pill == null) {
            return;
        }
        Context context = pill.getContext();
        if (context == null) {
            return;
        }
        View insertPanel = resolveInsertPanel(session, hostContainer);
        float targetY = 0f;
        if (insertPanel != null && insertPanel.getVisibility() == View.VISIBLE) {
            int panelHeight = insertPanel.getHeight() > 0
                    ? insertPanel.getHeight()
                    : dp(context, DEFAULT_INSERT_PANEL_HEIGHT_DP);
            int shiftDp = Math.max(
                    dp(context, 52),
                    panelHeight - dp(context, PILL_MARGIN_BOTTOM_DP) + dp(context, 10));
            targetY = -shiftDp;
        }
        if (Math.abs(session.lastTargetTranslationY - targetY) <= 0.5f) {
            return;
        }
        session.lastTargetTranslationY = targetY;
        if (animate && M3ExpressiveMotion.shouldAnimate(context) && pill.isAttachedToWindow()) {
            pill.animate()
                    .translationY(targetY)
                    .setDuration(M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS)
                    .setInterpolator(M3ExpressiveMotion.spatialFast())
                    .start();
        } else {
            pill.animate().cancel();
            pill.setTranslationY(targetY);
        }
    }

    private static View resolveInsertPanel(PeerUiSession session, ViewGroup hostContainer) {
        View cached = session.insertPanelRef != null ? session.insertPanelRef.get() : null;
        if (cached != null && cached.getParent() != null) {
            return cached;
        }
        View found = hostContainer.findViewWithTag(INSERT_PANEL_TAG);
        session.insertPanelRef = found != null ? new WeakReference<View>(found) : null;
        return found;
    }

    private static ViewGroup resolveHostContainer(Object peer) {
        View previewView = findPreviewView(peer);
        if (previewView != null) {
            ViewParent parent = previewView.getParent();
            if (parent instanceof FrameLayout || parent instanceof RelativeLayout) {
                return (ViewGroup) parent;
            }
            if (previewView instanceof ViewGroup) {
                return (ViewGroup) previewView;
            }
            if (parent instanceof ViewGroup) {
                return (ViewGroup) parent;
            }
        }
        return findFallbackContainer(peer);
    }

    private static View findPreviewView(Object peer) {
        for (Class<?> current = peer.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (!View.class.isAssignableFrom(field.getType())
                        && !isPreviewViewType(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(peer);
                    if (value instanceof View && isPreviewViewInstance((View) value)) {
                        return (View) value;
                    }
                } catch (Throwable ignored) {
                }
            }
        }

        for (Class<?> current = peer.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (!View.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(peer);
                    if (value instanceof ViewGroup) {
                        View nested = findPreviewViewInHierarchy((ViewGroup) value);
                        if (nested != null) {
                            return nested;
                        }
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return null;
    }

    private static View findPreviewViewInHierarchy(ViewGroup root) {
        for (int i = 0; i < root.getChildCount(); i++) {
            View child = root.getChildAt(i);
            if (isPreviewViewInstance(child)) {
                return child;
            }
            if (child instanceof ViewGroup) {
                View nested = findPreviewViewInHierarchy((ViewGroup) child);
                if (nested != null) {
                    return nested;
                }
            }
        }
        return null;
    }

    private static ViewGroup findFallbackContainer(Object peer) {
        ViewGroup firstViewGroup = null;
        for (Class<?> current = peer.getClass();
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            for (Field field : current.getDeclaredFields()) {
                if (Modifier.isStatic(field.getModifiers())) {
                    continue;
                }
                if (!ViewGroup.class.isAssignableFrom(field.getType())) {
                    continue;
                }
                try {
                    field.setAccessible(true);
                    Object value = field.get(peer);
                    if (value instanceof FrameLayout || value instanceof RelativeLayout) {
                        return (ViewGroup) value;
                    }
                    if (value instanceof ViewGroup && firstViewGroup == null) {
                        firstViewGroup = (ViewGroup) value;
                    }
                } catch (Throwable ignored) {
                }
            }
        }
        return firstViewGroup;
    }

    private static boolean isPreviewViewInstance(View view) {
        return view != null && isPreviewViewType(view.getClass());
    }

    private static boolean isPreviewViewType(Class<?> clazz) {
        for (Class<?> current = clazz;
                current != null && current != Object.class;
                current = current.getSuperclass()) {
            if (PREVIEW_VIEW_CLASS.equals(current.getName())
                    || PREVIEW_VIEW_SIMPLE.equals(current.getSimpleName())) {
                return true;
            }
        }
        return false;
    }

    private static LinearLayout createPillView(
            Context context,
            Object peer,
            OcrExpressivePalette palette) {
        LinearLayout pill = new LinearLayout(context);
        pill.setTag(PILL_TAG);
        pill.setOrientation(LinearLayout.HORIZONTAL);
        pill.setGravity(Gravity.CENTER_VERTICAL);
        pill.setClickable(true);
        pill.setFocusable(false);
        pill.setMinimumHeight(dp(context, 48));
        pill.setPadding(dp(context, 14), dp(context, 6), dp(context, 12), dp(context, 6));
        pill.setElevation(dp(context, 6));

        int restBg = withAlpha(palette.primaryContainer, 0xF2);
        int restStroke = withAlpha(palette.onPrimaryContainer, 0x38);
        pill.setBackground(new ExpressivePillDrawable(
                restBg,
                dp(context, 1),
                restStroke,
                dpF(context, PILL_RESTING_RADIUS_DP),
                withAlpha(palette.onPrimaryContainer, 0x26)));

        int maxLabelWidth = computeMaxPillLabelWidth(context);

        ImageView leadingIcon = new ImageView(context);
        leadingIcon.setTag(PILL_ICON_TAG);
        LinearLayout.LayoutParams iconParams = new LinearLayout.LayoutParams(
                dp(context, 18), dp(context, 18));
        iconParams.setMarginEnd(dp(context, 8));
        leadingIcon.setLayoutParams(iconParams);
        leadingIcon.setImageDrawable(
                new OcrGlyphDrawable(OcrGlyphDrawable.GLYPH_SCAN, palette.onPrimaryContainer));
        pill.addView(leadingIcon);

        LinearLayout textStack = new LinearLayout(context);
        textStack.setOrientation(LinearLayout.VERTICAL);
        textStack.setGravity(Gravity.CENTER_VERTICAL);
        pill.addView(textStack, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        TextView modeLine = new TextView(context);
        modeLine.setTag(PILL_MODE_TAG);
        modeLine.setSingleLine(true);
        modeLine.setEllipsize(TextUtils.TruncateAt.END);
        modeLine.setIncludeFontPadding(false);
        modeLine.setMaxWidth(maxLabelWidth);
        modeLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        modeLine.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            modeLine.setLetterSpacing(0.03f);
        }
        textStack.addView(modeLine);

        TextView detailLine = new TextView(context);
        detailLine.setTag(PILL_DETAIL_TAG);
        detailLine.setSingleLine(true);
        detailLine.setEllipsize(TextUtils.TruncateAt.END);
        detailLine.setIncludeFontPadding(false);
        detailLine.setMaxWidth(maxLabelWidth);
        detailLine.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12.5f);
        detailLine.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        textStack.addView(detailLine);

        ImageView chevron = new ImageView(context);
        chevron.setTag(PILL_CHEVRON_TAG);
        LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(
                dp(context, 16), dp(context, 16));
        chevronParams.setMarginStart(dp(context, 6));
        chevron.setLayoutParams(chevronParams);
        chevron.setImageDrawable(
                new OcrGlyphDrawable(OcrGlyphDrawable.GLYPH_CHEVRON_UP, palette.onPrimaryContainer));
        pill.addView(chevron);

        bindPillInteractions(pill, peer);
        return pill;
    }

    private static int computeMaxPillLabelWidth(Context context) {
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int screenWidthDp = (dm != null && dm.density > 0f && dm.widthPixels > 0)
                ? Math.round(dm.widthPixels / dm.density)
                : 360;
        int maxPillWidthDp = Math.max(112, Math.min(156, (screenWidthDp / 2) - 52));
        return Math.max(dp(context, 48), dp(context, maxPillWidthDp - 74));
    }

    private static void bindPillInteractions(final LinearLayout pill, Object peer) {
        final WeakReference<Object> peerRef = new WeakReference<Object>(peer);
        pill.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                Object activePeer = peerRef.get();
                if (activePeer != null) {
                    toggleQuickSwitcherPopup(activePeer, pill);
                }
            }
        });
        pill.setOnTouchListener(new View.OnTouchListener() {
            @Override
            public boolean onTouch(View view, MotionEvent event) {
                Context context = view.getContext();
                if (context == null || !M3ExpressiveMotion.shouldAnimate(context)
                        || !view.isAttachedToWindow()) {
                    return false;
                }
                int action = event.getActionMasked();
                if (action == MotionEvent.ACTION_DOWN) {
                    view.animate()
                            .scaleX(0.94f)
                            .scaleY(0.94f)
                            .setDuration(M3ExpressiveMotion.DURATION_PRESS_IN_MS)
                            .setInterpolator(M3ExpressiveMotion.pressIn())
                            .start();
                    animatePillCornerRadius(
                            pill,
                            dpF(context, PILL_PRESSED_RADIUS_DP),
                            M3ExpressiveMotion.DURATION_PRESS_IN_MS);
                } else if (action == MotionEvent.ACTION_UP
                        || action == MotionEvent.ACTION_CANCEL) {
                    boolean isExpanded = isPeerPopupShowing(peerRef.get());
                    float releaseRadius = dpF(
                            context,
                            isExpanded ? PILL_EXPANDED_RADIUS_DP : PILL_RESTING_RADIUS_DP);
                    view.animate()
                            .scaleX(1f)
                            .scaleY(1f)
                            .setDuration(M3ExpressiveMotion.DURATION_BOUNCE_FAST_SPATIAL_MS)
                            .setInterpolator(M3ExpressiveMotion.bounceFast())
                            .start();
                    animatePillCornerRadius(
                            pill,
                            releaseRadius,
                            M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS);
                }
                return false;
            }
        });
    }

    private static ViewGroup.LayoutParams buildPillLayoutParams(
            ViewGroup hostContainer,
            Context context) {
        int marginStart = dp(context, PILL_MARGIN_SIDE_DP);
        int marginTop = dp(context, PILL_MARGIN_SIDE_DP);
        int marginEnd = dp(context, PILL_MARGIN_END_DP);
        int marginBottom = dp(context, PILL_MARGIN_BOTTOM_DP);
        if (hostContainer instanceof FrameLayout) {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.BOTTOM | Gravity.END);
            params.setMargins(marginStart, marginTop, marginEnd, marginBottom);
            params.setMarginStart(marginStart);
            params.setMarginEnd(marginEnd);
            return params;
        }
        if (hostContainer instanceof RelativeLayout) {
            RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            params.addRule(RelativeLayout.ALIGN_PARENT_BOTTOM);
            params.addRule(RelativeLayout.ALIGN_PARENT_END);
            params.setMargins(marginStart, marginTop, marginEnd, marginBottom);
            params.setMarginStart(marginStart);
            params.setMarginEnd(marginEnd);
            return params;
        }
        ViewGroup.MarginLayoutParams params = new ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(marginStart, marginTop, marginEnd, marginBottom);
        params.setMarginStart(marginStart);
        params.setMarginEnd(marginEnd);
        return params;
    }

    private static void updatePillState(
            LinearLayout pill,
            Context context,
            OcrExpressivePalette palette) {
        if (pill == null || context == null) {
            return;
        }
        OcrMode mode = GboardOcrSettings.readMode(context);
        String modeLabel = modePillShortName(mode);
        String detailLabel = pillDetailText(context, mode);

        View modeView = pill.findViewWithTag(PILL_MODE_TAG);
        if (modeView instanceof TextView) {
            ((TextView) modeView).setText(modeLabel);
        }
        View detailView = pill.findViewWithTag(PILL_DETAIL_TAG);
        if (detailView instanceof TextView) {
            ((TextView) detailView).setText(detailLabel);
        }
        View iconView = pill.findViewWithTag(PILL_ICON_TAG);
        if (iconView instanceof ImageView) {
            Drawable drawable = ((ImageView) iconView).getDrawable();
            int glyph = isCloudMode(mode)
                    ? OcrGlyphDrawable.GLYPH_CLOUD
                    : OcrGlyphDrawable.GLYPH_SCAN;
            if (drawable instanceof OcrGlyphDrawable) {
                ((OcrGlyphDrawable) drawable).setGlyph(glyph);
            } else {
                ((ImageView) iconView).setImageDrawable(
                        new OcrGlyphDrawable(glyph, palette.onPrimaryContainer));
            }
        }
        pill.setContentDescription(modeLabel + " \u2014 " + detailLabel);
    }

    private static void setPillExpanded(
            LinearLayout pill,
            OcrExpressivePalette palette,
            boolean expanded,
            boolean animate) {
        if (pill == null) {
            return;
        }
        Context context = pill.getContext();
        if (context == null) {
            return;
        }
        int bg = expanded
                ? palette.primary
                : withAlpha(palette.primaryContainer, 0xF2);
        int fg = expanded
                ? palette.onPrimary
                : palette.onPrimaryContainer;
        int stroke = expanded
                ? withAlpha(palette.onPrimary, 0x33)
                : withAlpha(palette.onPrimaryContainer, 0x38);
        float targetRadius = dpF(
                context,
                expanded ? PILL_EXPANDED_RADIUS_DP : PILL_RESTING_RADIUS_DP);

        Drawable background = pill.getBackground();
        if (background instanceof ExpressivePillDrawable) {
            ExpressivePillDrawable pillDrawable = (ExpressivePillDrawable) background;
            pillDrawable.updateColors(bg, stroke, withAlpha(fg, 0x26));
            if (animate && M3ExpressiveMotion.shouldAnimate(context) && pill.isAttachedToWindow()) {
                animatePillCornerRadius(
                        pill,
                        targetRadius,
                        M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS);
            } else {
                pillDrawable.setCornerRadiusPx(targetRadius);
            }
        }

        View modeView = pill.findViewWithTag(PILL_MODE_TAG);
        if (modeView instanceof TextView) {
            ((TextView) modeView).setTextColor(withAlpha(fg, 0xCC));
        }
        View detailView = pill.findViewWithTag(PILL_DETAIL_TAG);
        if (detailView instanceof TextView) {
            ((TextView) detailView).setTextColor(fg);
        }
        tintGlyphView(pill.findViewWithTag(PILL_ICON_TAG), fg);

        View chevron = pill.findViewWithTag(PILL_CHEVRON_TAG);
        if (chevron != null) {
            tintGlyphView(chevron, fg);
            float targetRotation = expanded ? 180f : 0f;
            if (animate && M3ExpressiveMotion.shouldAnimate(context)
                    && chevron.isAttachedToWindow()) {
                chevron.animate()
                        .rotation(targetRotation)
                        .setDuration(M3ExpressiveMotion.DURATION_FAST_SPATIAL_MS)
                        .setInterpolator(M3ExpressiveMotion.spatialFast())
                        .start();
            } else {
                chevron.animate().cancel();
                chevron.setRotation(targetRotation);
            }
        }
    }

    private static void tintGlyphView(View view, int color) {
        if (view instanceof ImageView) {
            Drawable drawable = ((ImageView) view).getDrawable();
            if (drawable instanceof OcrGlyphDrawable) {
                ((OcrGlyphDrawable) drawable).setColor(color);
            }
        }
    }

    private static void animatePillCornerRadius(
            LinearLayout pill,
            float targetRadiusPx,
            long durationMs) {
        Drawable background = pill.getBackground();
        if (!(background instanceof ExpressivePillDrawable)) {
            return;
        }
        final ExpressivePillDrawable pillDrawable = (ExpressivePillDrawable) background;
        float startRadius = pillDrawable.getCornerRadiusPx();
        if (Math.abs(startRadius - targetRadiusPx) <= 0.5f) {
            pillDrawable.setCornerRadiusPx(targetRadiusPx);
            return;
        }
        ValueAnimator animator = ValueAnimator.ofFloat(startRadius, targetRadiusPx);
        animator.setDuration(durationMs);
        animator.setInterpolator(M3ExpressiveMotion.spatialFast());
        animator.addUpdateListener(new ValueAnimator.AnimatorUpdateListener() {
            @Override
            public void onAnimationUpdate(ValueAnimator animation) {
                pillDrawable.setCornerRadiusPx((Float) animation.getAnimatedValue());
            }
        });
        synchronized (PILL_RADIUS_ANIMATORS) {
            ValueAnimator existing = PILL_RADIUS_ANIMATORS.remove(pill);
            if (existing != null) {
                existing.cancel();
            }
            PILL_RADIUS_ANIMATORS.put(pill, animator);
        }
        animator.start();
    }

    private static void cancelPillAnimators(View pill) {
        if (pill == null) {
            return;
        }
        pill.animate().cancel();
        View chevron = pill.findViewWithTag(PILL_CHEVRON_TAG);
        if (chevron != null) {
            chevron.animate().cancel();
        }
        synchronized (PILL_RADIUS_ANIMATORS) {
            ValueAnimator animator = PILL_RADIUS_ANIMATORS.remove(pill);
            if (animator != null) {
                animator.cancel();
            }
        }
    }

    private static boolean isPeerPopupShowing(Object peer) {
        if (peer == null) {
            return false;
        }
        synchronized (UI_SESSIONS) {
            PeerUiSession session = UI_SESSIONS.get(peer);
            return session != null && session.popup != null && session.popup.isShowing();
        }
    }

    private static void toggleQuickSwitcherPopup(Object peer, LinearLayout anchor) {
        synchronized (UI_SESSIONS) {
            PeerUiSession session = UI_SESSIONS.get(peer);
            if (session != null && session.popup != null && session.popup.isShowing()) {
                dismissPopupQuietly(session);
                return;
            }
        }
        showQuickSwitcherPopup(peer, anchor);
    }

    private static void showQuickSwitcherPopup(Object peer, final LinearLayout anchor) {
        final Context context = anchor.getContext();
        final OcrExpressivePalette palette = OcrExpressivePalette.forContext(context);
        final WeakReference<Object> peerRef = new WeakReference<Object>(peer);

        OcrMode currentMode = GboardOcrSettings.readMode(context);
        OcrScript currentScript = GboardOcrSettings.readOfflineScript(context);
        GboardOcrRuntime.refreshActiveLanguageTagFromPeer(peer);
        String activeLangTag = GboardOcrRuntime.resolveActiveLanguageTag();
        OcrScript autoResolved = OcrScript.resolveFromLanguageTag(activeLangTag);
        GboardOcrModelManager modelManager = resolveModelManagerSafely(context);

        LinearLayout sheetCard = new LinearLayout(context);
        sheetCard.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable cardBg = new GradientDrawable();
        cardBg.setColor(palette.sheetSurface);
        cardBg.setCornerRadius(dpF(context, 28));
        cardBg.setStroke(dp(context, 1), withAlpha(palette.outlineVariant, 0x99));
        sheetCard.setBackground(cardBg);
        sheetCard.setElevation(dp(context, 10));
        sheetCard.setClipToOutline(true);

        LinearLayout header = buildPopupHeader(
                context, palette, currentMode, activeLangTag, peerRef);
        sheetCard.addView(header, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        View divider = new View(context);
        LinearLayout.LayoutParams dividerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(context, 1));
        dividerParams.setMargins(dp(context, 14), 0, dp(context, 14), 0);
        divider.setBackgroundColor(withAlpha(palette.outlineVariant, 0x66));
        sheetCard.addView(divider, dividerParams);

        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 12));

        buildEngineSection(
                context, body, anchor, palette, peerRef,
                currentMode, currentScript, autoResolved, modelManager);
        buildOfflineScriptSection(
                context, body, anchor, palette, peerRef,
                currentMode, currentScript, autoResolved, modelManager);

        ScrollView scrollView = new ScrollView(context);
        scrollView.setVerticalScrollBarEnabled(true);
        scrollView.setScrollbarFadingEnabled(false);
        scrollView.addView(body, new ScrollView.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        sheetCard.addView(scrollView, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));

        showMeasuredPopup(peer, anchor, palette, sheetCard, header, body, scrollView, peerRef);
    }

    private static LinearLayout buildPopupHeader(
            final Context context,
            OcrExpressivePalette palette,
            OcrMode currentMode,
            String activeLangTag,
            final WeakReference<Object> peerRef) {
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(context, 14), dp(context, 12), dp(context, 12), dp(context, 10));

        LinearLayout titles = new LinearLayout(context);
        titles.setOrientation(LinearLayout.VERTICAL);
        LinearLayout.LayoutParams titlesParams = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        titlesParams.setMarginEnd(dp(context, 8));
        header.addView(titles, titlesParams);

        TextView titleView = new TextView(context);
        titleView.setText(safeSettingsText(
                context, R.string.gboard_patches_ocr_title, "Multilingual OCR"));
        titleView.setTextColor(palette.onSurface);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14f);
        titleView.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(titleView);

        String subtitle = activeLangTag != null && !activeLangTag.trim().isEmpty()
                ? activeLangTag + " \u00b7 " + modePillShortName(currentMode)
                : modeDisplayLabel(context, currentMode);
        TextView subtitleView = new TextView(context);
        subtitleView.setText(subtitle);
        subtitleView.setTextColor(palette.onSurfaceVariant);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        titles.addView(subtitleView);

        LinearLayout settingsChip = new LinearLayout(context);
        settingsChip.setTag("ocr_open_settings");
        settingsChip.setOrientation(LinearLayout.HORIZONTAL);
        settingsChip.setGravity(Gravity.CENTER_VERTICAL);
        settingsChip.setClickable(true);
        settingsChip.setFocusable(false);
        settingsChip.setPadding(dp(context, 10), dp(context, 7), dp(context, 10), dp(context, 7));
        settingsChip.setBackground(new ExpressivePillDrawable(
                palette.secondaryContainer,
                0,
                Color.TRANSPARENT,
                dpF(context, 18),
                withAlpha(palette.onSecondaryContainer, 0x26)));

        ImageView tuneIcon = new ImageView(context);
        LinearLayout.LayoutParams tuneParams = new LinearLayout.LayoutParams(
                dp(context, 14), dp(context, 14));
        tuneParams.setMarginEnd(dp(context, 5));
        tuneIcon.setLayoutParams(tuneParams);
        tuneIcon.setImageDrawable(
                new OcrGlyphDrawable(OcrGlyphDrawable.GLYPH_SETTINGS, palette.onSecondaryContainer));
        settingsChip.addView(tuneIcon);

        TextView settingsLabel = new TextView(context);
        settingsLabel.setText(safeSettingsText(
                context, R.string.gboard_patches_ocr_open_settings, "OCR Settings\u2026"));
        settingsLabel.setTextColor(palette.onSecondaryContainer);
        settingsLabel.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        settingsLabel.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        settingsLabel.setSingleLine(true);
        settingsChip.addView(settingsLabel);

        settingsChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                dismissActivePopupForPeer(peerRef.get());
                try {
                    Intent intent = GboardOcrSettingsFeature.buildDirectSettingsIntent(context);
                    if (intent != null) {
                        context.startActivity(intent);
                    }
                } catch (Throwable error) {
                    showStatusBanner("Unable to open OCR settings", true);
                }
            }
        });
        header.addView(settingsChip, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        return header;
    }

    private static void buildEngineSection(
            final Context context,
            LinearLayout parent,
            final LinearLayout anchor,
            final OcrExpressivePalette palette,
            final WeakReference<Object> peerRef,
            OcrMode currentMode,
            OcrScript currentScript,
            OcrScript autoResolved,
            GboardOcrModelManager modelManager) {
        TextView sectionHeader = createSectionHeader(
                context,
                palette,
                safeSettingsText(
                        context, R.string.gboard_patches_ocr_section_engine, "OCR Engine"));
        parent.addView(sectionHeader);

        OcrMode[] modes = OcrMode.values();
        for (int i = 0; i < modes.length; i++) {
            final OcrMode mode = modes[i];
            boolean selected = mode == currentMode;
            float[] radii = groupedTileRadii(context, i, modes.length, selected);
            LinearLayout tile = buildEngineTile(
                    context,
                    palette,
                    mode,
                    selected,
                    radii,
                    currentScript,
                    autoResolved,
                    modelManager);
            tile.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    GboardOcrSettings.writeMode(context, mode);
                    updatePillState(anchor, context, palette);
                    Object activePeer = peerRef.get();
                    dismissActivePopupForPeer(activePeer);
                    if (activePeer != null) {
                        GboardOcrRuntime.rerunOnFrozenBitmap(activePeer);
                    }
                }
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i < modes.length - 1) {
                lp.bottomMargin = dp(context, 3);
            }
            parent.addView(tile, lp);
        }
    }

    private static float[] groupedTileRadii(
            Context context,
            int index,
            int count,
            boolean selected) {
        if (selected) {
            float r = dpF(context, 22);
            return new float[] { r, r, r, r, r, r, r, r };
        }
        float outer = dpF(context, 18);
        float inner = dpF(context, 6);
        float top = index == 0 ? outer : inner;
        float bottom = index == count - 1 ? outer : inner;
        return new float[] { top, top, top, top, bottom, bottom, bottom, bottom };
    }

    private static LinearLayout buildEngineTile(
            Context context,
            OcrExpressivePalette palette,
            OcrMode mode,
            boolean selected,
            float[] radii,
            OcrScript currentScript,
            OcrScript autoResolved,
            GboardOcrModelManager modelManager) {
        LinearLayout row = new LinearLayout(context);
        row.setTag("ocr_mode_" + mode.wireValue());
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setClickable(true);
        row.setFocusable(false);
        row.setPadding(dp(context, 10), dp(context, 8), dp(context, 10), dp(context, 8));

        int bg = selected ? palette.selectedContainer : palette.itemSurface;
        int fg = selected ? palette.onSelectedContainer : palette.onSurface;
        int stroke = selected ? Color.TRANSPARENT : withAlpha(palette.outlineVariant, 0x66);
        row.setBackground(new ExpressivePillDrawable(
                bg,
                selected ? 0 : dp(context, 1),
                stroke,
                radii,
                withAlpha(fg, 0x22)));

        FrameLayout badge = new FrameLayout(context);
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(
                dp(context, 30), dp(context, 30));
        badgeParams.setMarginEnd(dp(context, 10));
        badge.setLayoutParams(badgeParams);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(selected ? palette.primary : palette.sheetSurface);
        badgeBg.setCornerRadius(dpF(context, selected ? 15 : 10));
        badge.setBackground(badgeBg);

        ImageView badgeIcon = new ImageView(context);
        badgeIcon.setLayoutParams(new FrameLayout.LayoutParams(
                dp(context, 16), dp(context, 16), Gravity.CENTER));
        badgeIcon.setImageDrawable(new OcrGlyphDrawable(
                isCloudMode(mode) ? OcrGlyphDrawable.GLYPH_CLOUD : OcrGlyphDrawable.GLYPH_SCAN,
                selected ? palette.onPrimary : palette.onSurfaceVariant));
        badge.addView(badgeIcon);
        row.addView(badge);

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        row.addView(textCol, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        TextView titleView = new TextView(context);
        titleView.setText(modeDisplayLabel(context, mode));
        titleView.setTextColor(fg);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 13f);
        titleView.setTypeface(Typeface.create(
                Typeface.DEFAULT, selected ? Typeface.BOLD : Typeface.NORMAL));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(titleView);

        TextView subtitleView = new TextView(context);
        subtitleView.setText(modeBadgeSubtitle(
                context, mode, currentScript, autoResolved, modelManager));
        subtitleView.setTextColor(selected ? withAlpha(fg, 0xCC) : palette.onSurfaceVariant);
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(subtitleView);

        if (selected) {
            ImageView check = new ImageView(context);
            LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(
                    dp(context, 16), dp(context, 16));
            checkParams.setMarginStart(dp(context, 8));
            check.setLayoutParams(checkParams);
            check.setImageDrawable(new OcrGlyphDrawable(OcrGlyphDrawable.GLYPH_CHECK, fg));
            row.addView(check);
        }
        return row;
    }

    private static void buildOfflineScriptSection(
            final Context context,
            LinearLayout parent,
            final LinearLayout anchor,
            final OcrExpressivePalette palette,
            final WeakReference<Object> peerRef,
            OcrMode currentMode,
            OcrScript currentScript,
            OcrScript autoResolved,
            GboardOcrModelManager modelManager) {
        TextView sectionHeader = createSectionHeader(
                context,
                palette,
                safeSettingsText(
                        context,
                        R.string.gboard_patches_ocr_section_offline_models,
                        "Offline Models"));
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        headerParams.topMargin = dp(context, 12);
        parent.addView(sectionHeader, headerParams);

        LinearLayout autoChip = buildAutoScriptChip(
                context, palette, currentMode, currentScript, autoResolved, modelManager);
        autoChip.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                selectOfflineScript(context, OcrScript.AUTO, anchor, palette, peerRef);
            }
        });
        LinearLayout.LayoutParams autoParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        autoParams.bottomMargin = dp(context, 6);
        parent.addView(autoChip, autoParams);

        List<OcrScript> scripts = new ArrayList<OcrScript>();
        for (OcrScript script : OcrScript.values()) {
            if (script != OcrScript.AUTO) {
                scripts.add(script);
            }
        }
        for (int i = 0; i < scripts.size(); i += 2) {
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout.LayoutParams rowParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            if (i + 2 < scripts.size()) {
                rowParams.bottomMargin = dp(context, 6);
            }

            final OcrScript leftScript = scripts.get(i);
            LinearLayout leftChip = buildScriptFilterChip(
                    context, palette, leftScript, currentMode, currentScript, modelManager);
            leftChip.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View view) {
                    selectOfflineScript(context, leftScript, anchor, palette, peerRef);
                }
            });
            LinearLayout.LayoutParams leftParams = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            leftParams.setMarginEnd(dp(context, 6));
            row.addView(leftChip, leftParams);

            if (i + 1 < scripts.size()) {
                final OcrScript rightScript = scripts.get(i + 1);
                LinearLayout rightChip = buildScriptFilterChip(
                        context, palette, rightScript, currentMode, currentScript, modelManager);
                rightChip.setOnClickListener(new View.OnClickListener() {
                    @Override
                    public void onClick(View view) {
                        selectOfflineScript(context, rightScript, anchor, palette, peerRef);
                    }
                });
                row.addView(rightChip, new LinearLayout.LayoutParams(
                        0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            } else {
                View spacer = new View(context);
                row.addView(spacer, new LinearLayout.LayoutParams(0, dp(context, 1), 1f));
            }
            parent.addView(row, rowParams);
        }
    }

    private static void selectOfflineScript(
            Context context,
            OcrScript script,
            LinearLayout anchor,
            OcrExpressivePalette palette,
            WeakReference<Object> peerRef) {
        GboardOcrSettings.writeOfflineScript(context, script);
        if (GboardOcrSettings.readMode(context) != OcrMode.OFFLINE_PPOCR) {
            GboardOcrSettings.writeMode(context, OcrMode.OFFLINE_PPOCR);
        }
        updatePillState(anchor, context, palette);
        Object activePeer = peerRef.get();
        dismissActivePopupForPeer(activePeer);
        if (activePeer != null) {
            GboardOcrRuntime.rerunOnFrozenBitmap(activePeer);
        }
    }

    private static LinearLayout buildAutoScriptChip(
            Context context,
            OcrExpressivePalette palette,
            OcrMode currentMode,
            OcrScript currentScript,
            OcrScript autoResolved,
            GboardOcrModelManager modelManager) {
        boolean configured = currentScript == OcrScript.AUTO;
        boolean selected = configured && currentMode == OcrMode.OFFLINE_PPOCR;
        boolean installed = isScriptReadySafely(modelManager, autoResolved);
        String label = autoKeyword(context) + " \u00b7 " + popupScriptLabel(autoResolved);
        return buildChipLayout(
                context,
                palette,
                "ocr_script_" + OcrScript.AUTO.wireValue(),
                label,
                selected,
                configured,
                installed,
                20,
                14);
    }

    private static LinearLayout buildScriptFilterChip(
            Context context,
            OcrExpressivePalette palette,
            OcrScript script,
            OcrMode currentMode,
            OcrScript currentScript,
            GboardOcrModelManager modelManager) {
        boolean configured = script == currentScript;
        boolean selected = configured && currentMode == OcrMode.OFFLINE_PPOCR;
        boolean installed = isModelInstalledSafely(modelManager, script.modelSpec());
        return buildChipLayout(
                context,
                palette,
                "ocr_script_" + script.wireValue(),
                popupScriptLabel(script),
                selected,
                configured,
                installed,
                20,
                12);
    }

    private static LinearLayout buildChipLayout(
            Context context,
            OcrExpressivePalette palette,
            String tag,
            String label,
            boolean selected,
            boolean configured,
            boolean installed,
            int selectedRadiusDp,
            int unselectedRadiusDp) {
        LinearLayout chip = new LinearLayout(context);
        chip.setTag(tag);
        chip.setOrientation(LinearLayout.HORIZONTAL);
        chip.setGravity(Gravity.CENTER_VERTICAL);
        chip.setClickable(true);
        chip.setFocusable(false);
        chip.setMinimumHeight(dp(context, 38));
        chip.setPadding(dp(context, 10), dp(context, 6), dp(context, 10), dp(context, 6));

        int bg = selected ? palette.selectedContainer : palette.itemSurface;
        int fg = selected ? palette.onSelectedContainer : palette.onSurface;
        int strokeWidth = selected ? 0 : dp(context, configured ? 2 : 1);
        int strokeColor = configured && !selected
                ? palette.primary
                : withAlpha(palette.outlineVariant, 0x99);
        float radius = dpF(context, selected ? selectedRadiusDp : unselectedRadiusDp);
        chip.setBackground(new ExpressivePillDrawable(
                bg, strokeWidth, strokeColor, radius, withAlpha(fg, 0x22)));

        if (configured) {
            ImageView check = new ImageView(context);
            LinearLayout.LayoutParams checkParams = new LinearLayout.LayoutParams(
                    dp(context, 14), dp(context, 14));
            checkParams.setMarginEnd(dp(context, 5));
            check.setLayoutParams(checkParams);
            check.setImageDrawable(new OcrGlyphDrawable(
                    OcrGlyphDrawable.GLYPH_CHECK,
                    selected ? palette.onSelectedContainer : palette.primary));
            chip.addView(check);
        }

        TextView labelView = new TextView(context);
        labelView.setText(label);
        labelView.setTextColor(fg);
        labelView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        labelView.setTypeface(Typeface.create(
                Typeface.DEFAULT, configured ? Typeface.BOLD : Typeface.NORMAL));
        labelView.setSingleLine(true);
        labelView.setEllipsize(TextUtils.TruncateAt.END);
        chip.addView(labelView, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));

        if (installed) {
            View dot = new View(context);
            LinearLayout.LayoutParams dotParams = new LinearLayout.LayoutParams(
                    dp(context, 6), dp(context, 6));
            dotParams.setMarginStart(dp(context, 5));
            dot.setLayoutParams(dotParams);
            GradientDrawable dotDrawable = new GradientDrawable();
            dotDrawable.setShape(GradientDrawable.OVAL);
            dotDrawable.setColor(palette.primary);
            dot.setBackground(dotDrawable);
            chip.addView(dot);
        }
        return chip;
    }

    private static void showMeasuredPopup(
            Object peer,
            LinearLayout anchor,
            OcrExpressivePalette palette,
            LinearLayout sheetCard,
            LinearLayout header,
            LinearLayout body,
            ScrollView scrollView,
            final WeakReference<Object> peerRef) {
        Context context = anchor.getContext();
        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int screenWidth = dm != null && dm.widthPixels > 0 ? dm.widthPixels : dp(context, 360);
        int width = Math.min(dp(context, 304), Math.max(dp(context, 256), screenWidth - dp(context, 28)));

        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        int maxPopupHeight;
        if (loc[1] > dp(context, 180)) {
            maxPopupHeight = Math.min(dp(context, 460), loc[1] - dp(context, 48));
        } else {
            int screenHeight = dm != null && dm.heightPixels > 0 ? dm.heightPixels : dp(context, 640);
            int screenCap = Math.max(dp(context, 280), (screenHeight * 2) / 3);
            maxPopupHeight = Math.min(dp(context, 460), screenCap);
        }

        int widthSpec = View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY);
        int unspec = View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED);
        header.measure(widthSpec, unspec);
        body.measure(widthSpec, unspec);
        int dividerHeight = dp(context, 1);
        int desiredHeight = header.getMeasuredHeight() + dividerHeight + body.getMeasuredHeight();
        int minHeight = Math.min(dp(context, 140), maxPopupHeight);
        int height = Math.min(maxPopupHeight, Math.max(minHeight, desiredHeight));
        int scrollHeight = Math.max(
                dp(context, 72),
                height - header.getMeasuredHeight() - dividerHeight);
        scrollView.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, scrollHeight));
        sheetCard.measure(
                widthSpec,
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY));

        final PopupWindow popup = new PopupWindow(sheetCard, width, height, false);
        popup.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        popup.setOutsideTouchable(true);
        popup.setTouchable(true);
        popup.setElevation(dp(context, 10));
        popup.setInputMethodMode(PopupWindow.INPUT_METHOD_NOT_NEEDED);
        final WeakReference<LinearLayout> anchorRef = new WeakReference<LinearLayout>(anchor);
        popup.setOnDismissListener(new PopupWindow.OnDismissListener() {
            @Override
            public void onDismiss() {
                Object activePeer = peerRef.get();
                if (activePeer != null) {
                    synchronized (UI_SESSIONS) {
                        PeerUiSession session = UI_SESSIONS.get(activePeer);
                        if (session != null && session.popup == popup) {
                            session.popup = null;
                        }
                    }
                }
                LinearLayout activeAnchor = anchorRef.get();
                if (activeAnchor != null && activeAnchor.getContext() != null) {
                    setPillExpanded(
                            activeAnchor,
                            OcrExpressivePalette.forContext(activeAnchor.getContext()),
                            false,
                            true);
                }
            }
        });

        synchronized (UI_SESSIONS) {
            PeerUiSession session = UI_SESSIONS.get(peer);
            if (session == null) {
                session = new PeerUiSession();
                UI_SESSIONS.put(peer, session);
            }
            dismissPopupQuietly(session);
            session.popup = popup;
        }

        int effectiveAnchorW = anchor.getWidth() > 0
                ? anchor.getWidth()
                : anchor.getMeasuredWidth();
        int effectiveAnchorH = anchor.getHeight() > 0
                ? anchor.getHeight()
                : (anchor.getMeasuredHeight() > 0
                        ? anchor.getMeasuredHeight()
                        : dp(context, 48));
        boolean isRtl = anchor.getLayoutDirection() == View.LAYOUT_DIRECTION_RTL;
        int xOff = isRtl ? 0 : (effectiveAnchorW > 0 ? effectiveAnchorW - width : 0);
        int yOff = -(effectiveAnchorH + height + dp(context, 10));

        try {
            popup.showAsDropDown(anchor, xOff, yOff);
            setPillExpanded(anchor, palette, true, true);
            animatePopupEntrance(context, sheetCard, width, height);
        } catch (RuntimeException error) {
            synchronized (UI_SESSIONS) {
                PeerUiSession session = UI_SESSIONS.get(peer);
                if (session != null && session.popup == popup) {
                    session.popup = null;
                }
            }
            setPillExpanded(anchor, palette, false, false);
            try {
                popup.dismiss();
            } catch (Throwable ignored) {
            }
        }
    }

    private static void animatePopupEntrance(
            Context context,
            View card,
            int width,
            int height) {
        if (!M3ExpressiveMotion.shouldAnimate(context) || !card.isAttachedToWindow()) {
            return;
        }
        card.setPivotX(Math.max(0f, width - dp(context, 24)));
        card.setPivotY(height);
        card.setScaleX(0.90f);
        card.setScaleY(0.90f);
        card.setTranslationY(dp(context, 8));
        card.setAlpha(0f);

        ObjectAnimator scaleX = ObjectAnimator.ofFloat(card, View.SCALE_X, 0.90f, 1f);
        ObjectAnimator scaleY = ObjectAnimator.ofFloat(card, View.SCALE_Y, 0.90f, 1f);
        ObjectAnimator transY = ObjectAnimator.ofFloat(
                card, View.TRANSLATION_Y, dp(context, 8), 0f);
        scaleX.setDuration(M3ExpressiveMotion.DURATION_BOUNCE_FAST_SPATIAL_MS);
        scaleY.setDuration(M3ExpressiveMotion.DURATION_BOUNCE_FAST_SPATIAL_MS);
        transY.setDuration(M3ExpressiveMotion.DURATION_BOUNCE_FAST_SPATIAL_MS);
        scaleX.setInterpolator(M3ExpressiveMotion.bounceFast());
        scaleY.setInterpolator(M3ExpressiveMotion.bounceFast());
        transY.setInterpolator(M3ExpressiveMotion.bounceFast());

        ObjectAnimator alpha = ObjectAnimator.ofFloat(card, View.ALPHA, 0f, 1f);
        alpha.setDuration(M3ExpressiveMotion.DURATION_EFFECTS_FAST_MS);
        alpha.setInterpolator(M3ExpressiveMotion.effectsFast());

        AnimatorSet set = new AnimatorSet();
        set.playTogether(new Animator[] { scaleX, scaleY, transY, alpha });
        set.start();
    }

    private static TextView createSectionHeader(
            Context context,
            OcrExpressivePalette palette,
            String text) {
        TextView header = new TextView(context);
        header.setText(text);
        header.setTextColor(palette.primary);
        header.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
        header.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));
        header.setPadding(dp(context, 4), dp(context, 2), dp(context, 4), dp(context, 6));
        return header;
    }

    private static GboardOcrModelManager resolveModelManagerSafely(Context context) {
        try {
            return GboardOcrModelManager.getInstance(context);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean isScriptReadySafely(
            GboardOcrModelManager manager,
            OcrScript script) {
        if (manager == null || script == null) {
            return false;
        }
        try {
            return manager.isScriptReady(script);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isModelInstalledSafely(
            GboardOcrModelManager manager,
            OcrScript.ModelSpec spec) {
        if (manager == null || spec == null) {
            return false;
        }
        try {
            return manager.isModelInstalled(spec);
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean isCloudMode(OcrMode mode) {
        return mode == OcrMode.CLOUD_GOOGLE_VISION || mode == OcrMode.CLOUD_OPENAI;
    }

    private static String modePillShortName(OcrMode mode) {
        if (mode == null) {
            return "PP-OCR";
        }
        switch (mode) {
            case OFFLINE_PPOCR:
                return "PP-OCR";
            case CLOUD_GOOGLE_VISION:
                return "Google Cloud";
            case CLOUD_OPENAI:
                return "OpenAI";
            case STOCK_MLKIT:
                return "ML Kit";
            default:
                return "PP-OCR";
        }
    }

    private static String pillDetailText(Context context, OcrMode mode) {
        if (mode == OcrMode.OFFLINE_PPOCR) {
            OcrScript configured = GboardOcrSettings.readOfflineScript(context);
            if (configured == OcrScript.AUTO) {
                OcrScript resolved = GboardOcrRuntime.resolveEffectiveScript(context);
                return autoKeyword(context) + " \u00b7 " + popupScriptLabel(resolved);
            }
            return popupScriptLabel(configured);
        }
        if (mode == OcrMode.CLOUD_GOOGLE_VISION) {
            return "Vision API";
        }
        if (mode == OcrMode.CLOUD_OPENAI) {
            return GboardOcrSettings.readOpenAiModel(context);
        }
        return "Stock";
    }

    private static String modeDisplayLabel(Context context, OcrMode mode) {
        if (mode == null) {
            return "Offline PP-OCRv5";
        }
        switch (mode) {
            case OFFLINE_PPOCR:
                return safeSettingsText(
                        context,
                        R.string.gboard_patches_ocr_mode_offline_ppocr,
                        "Offline PP-OCRv5");
            case CLOUD_GOOGLE_VISION:
                return safeSettingsText(
                        context,
                        R.string.gboard_patches_ocr_mode_cloud_google_vision,
                        "Google Cloud Vision");
            case CLOUD_OPENAI:
                return safeSettingsText(
                        context,
                        R.string.gboard_patches_ocr_mode_cloud_openai,
                        "OpenAI Vision");
            case STOCK_MLKIT:
                return safeSettingsText(
                        context,
                        R.string.gboard_patches_ocr_mode_stock_mlkit,
                        "Stock ML Kit");
            default:
                return mode.wireValue();
        }
    }

    private static String modeBadgeSubtitle(
            Context context,
            OcrMode mode,
            OcrScript currentScript,
            OcrScript autoResolved,
            GboardOcrModelManager modelManager) {
        if (mode == OcrMode.OFFLINE_PPOCR) {
            OcrScript effective = currentScript == OcrScript.AUTO ? autoResolved : currentScript;
            String ready = isScriptReadySafely(modelManager, effective)
                    ? safeSettingsText(
                            context, R.string.gboard_patches_ocr_cache_detector_ready, "ready")
                    : safeSettingsText(
                            context,
                            R.string.gboard_patches_ocr_cache_detector_missing,
                            "not downloaded");
            return popupScriptLabel(effective) + " \u00b7 " + ready;
        }
        if (mode == OcrMode.CLOUD_GOOGLE_VISION) {
            String key = GboardOcrSettings.readGoogleVisionApiKey(context);
            String masked = GboardOcrSettings.maskApiKey(key);
            return masked.isEmpty()
                    ? safeSettingsText(
                            context, R.string.gboard_patches_ocr_key_not_set, "Not configured")
                    : masked;
        }
        if (mode == OcrMode.CLOUD_OPENAI) {
            return GboardOcrSettings.readOpenAiModel(context);
        }
        return "Google ML Kit";
    }

    private static String autoKeyword(Context context) {
        Locale locale = primaryLocale(context);
        return locale != null && "ru".equalsIgnoreCase(locale.getLanguage())
                ? "\u0410\u0432\u0442\u043e"
                : "Auto";
    }

    private static String popupScriptLabel(OcrScript script) {
        if (script == OcrScript.CYRILLIC) {
            return "Cyrillic (RU)";
        }
        return script != null ? script.shortLabel() : OcrScript.EN.shortLabel();
    }

    private static Locale primaryLocale(Context context) {
        if (context == null) {
            return Locale.getDefault();
        }
        Configuration config = context.getResources().getConfiguration();
        if (config != null) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && !config.getLocales().isEmpty()) {
                return config.getLocales().get(0);
            }
            if (config.locale != null) {
                return config.locale;
            }
        }
        return Locale.getDefault();
    }

    private static String safeSettingsText(Context context, int resId, String fallback) {
        try {
            String value = GboardSettingsText.get(context, resId);
            return value != null && !value.trim().isEmpty() ? value : fallback;
        } catch (Throwable ignored) {
            return fallback;
        }
    }

    private static TextView createStatusBannerView(Context context) {
        TextView banner = new TextView(context);
        banner.setTag(STATUS_BANNER_TAG);
        banner.setClickable(true);
        banner.setFocusable(false);
        banner.setMaxLines(3);
        banner.setEllipsize(TextUtils.TruncateAt.END);
        banner.setGravity(Gravity.CENTER_HORIZONTAL);
        banner.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        banner.setTypeface(Typeface.create(Typeface.DEFAULT, Typeface.BOLD));

        DisplayMetrics dm = context.getResources().getDisplayMetrics();
        int maxW = (dm != null && dm.widthPixels > 0)
                ? Math.min(dp(context, 260), Math.max(dp(context, 160), dm.widthPixels - dp(context, 108)))
                : dp(context, 240);
        banner.setMaxWidth(maxW);
        banner.setPadding(dp(context, 14), dp(context, 8), dp(context, 14), dp(context, 8));
        banner.setElevation(dp(context, 8));
        banner.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View view) {
                hideStatusBanner();
            }
        });
        return banner;
    }

    private static void applyBannerStyle(
            TextView banner,
            Context context,
            OcrExpressivePalette palette,
            boolean isError) {
        int bgColor = isError ? palette.errorContainer : palette.sheetSurface;
        int fgColor = isError
                ? palette.onErrorContainer
                : KeyboardThemeColors.ensureContrastingIcon(bgColor, palette.onSurface);
        int strokeColor = isError ? palette.errorStroke : withAlpha(palette.primary, 0x66);
        banner.setTextColor(fgColor);

        GradientDrawable bg = new GradientDrawable();
        bg.setColor(bgColor);
        bg.setCornerRadius(dpF(context, 20));
        bg.setStroke(dp(context, 1), strokeColor);
        banner.setBackground(bg);
    }

    private static ViewGroup.LayoutParams buildStatusBannerLayoutParams(
            ViewGroup hostContainer,
            Context context) {
        int topMargin = dp(context, 16);
        int sideMargin = dp(context, 54);
        int bottomMargin = dp(context, 12);
        if (hostContainer instanceof FrameLayout) {
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    Gravity.TOP | Gravity.CENTER_HORIZONTAL);
            params.setMargins(sideMargin, topMargin, sideMargin, bottomMargin);
            params.setMarginStart(sideMargin);
            params.setMarginEnd(sideMargin);
            return params;
        }
        if (hostContainer instanceof RelativeLayout) {
            RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT);
            params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
            params.addRule(RelativeLayout.CENTER_HORIZONTAL);
            params.setMargins(sideMargin, topMargin, sideMargin, bottomMargin);
            params.setMarginStart(sideMargin);
            params.setMarginEnd(sideMargin);
            return params;
        }
        ViewGroup.MarginLayoutParams params = new ViewGroup.MarginLayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        params.setMargins(sideMargin, topMargin, sideMargin, bottomMargin);
        params.setMarginStart(sideMargin);
        params.setMarginEnd(sideMargin);
        return params;
    }

    private static void scheduleBannerAutoHide(long delayMs) {
        Looper looper;
        try {
            looper = Looper.getMainLooper();
        } catch (Throwable ignored) {
            looper = null;
        }
        if (looper == null) {
            return;
        }
        final Handler handler = new Handler(looper);
        Runnable dismissTask = new Runnable() {
            @Override
            public void run() {
                hideStatusBanner();
            }
        };
        synchronized (BANNER_LOCK) {
            cancelPendingBannerDismissLocked();
            pendingBannerDismissRunnable = dismissTask;
        }
        handler.postDelayed(dismissTask, delayMs);
    }

    private static void cancelPendingBannerDismissLocked() {
        Runnable pending = pendingBannerDismissRunnable;
        pendingBannerDismissRunnable = null;
        if (pending == null) {
            return;
        }
        try {
            Looper looper = Looper.getMainLooper();
            if (looper != null) {
                new Handler(looper).removeCallbacks(pending);
            }
        } catch (Throwable ignored) {
        }
    }

    private static void dispatchUi(Runnable action) {
        if (action == null) {
            return;
        }
        try {
            Looper looper = Looper.getMainLooper();
            if (looper != null) {
                if (looper == Looper.myLooper()) {
                    action.run();
                } else {
                    new Handler(looper).post(action);
                }
                return;
            }
        } catch (Throwable ignored) {
        }
        action.run();
    }

    private static void dismissActivePopupForPeer(Object peer) {
        if (peer == null) {
            return;
        }
        synchronized (UI_SESSIONS) {
            PeerUiSession session = UI_SESSIONS.get(peer);
            if (session != null) {
                dismissPopupQuietly(session);
            }
        }
    }

    private static void dismissPopupQuietly(PeerUiSession session) {
        PopupWindow popup = session.popup;
        session.popup = null;
        if (popup != null) {
            try {
                if (popup.isShowing()) {
                    popup.dismiss();
                }
            } catch (Throwable ignored) {
            }
        }
        View pill = session.pillRef != null ? session.pillRef.get() : null;
        if (pill instanceof LinearLayout && pill.getContext() != null) {
            setPillExpanded(
                    (LinearLayout) pill,
                    OcrExpressivePalette.forContext(pill.getContext()),
                    false,
                    false);
        }
    }

    private static void detachView(View view) {
        if (view == null) {
            return;
        }
        try {
            view.setVisibility(View.GONE);
            ViewParent parent = view.getParent();
            if (parent instanceof ViewGroup) {
                ((ViewGroup) parent).removeView(view);
            }
        } catch (Throwable ignored) {
        }
    }

    private static int dp(Context context, int value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }

    private static float dpF(Context context, int value) {
        return value * context.getResources().getDisplayMetrics().density;
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | ((alpha & 0xFF) << 24);
    }

    private static final class PeerUiSession {
        WeakReference<View> pillRef;
        WeakReference<ViewGroup> hostContainerRef;
        WeakReference<View> insertPanelRef;
        ViewTreeObserver.OnPreDrawListener preDrawListener;
        PopupWindow popup;
        float lastTargetTranslationY;
    }

    private static final class OcrExpressivePalette {
        final int primary;
        final int onPrimary;
        final int primaryContainer;
        final int onPrimaryContainer;
        final int secondaryContainer;
        final int onSecondaryContainer;
        final int selectedContainer;
        final int onSelectedContainer;
        final int sheetSurface;
        final int itemSurface;
        final int onSurface;
        final int onSurfaceVariant;
        final int outlineVariant;
        final int errorContainer;
        final int onErrorContainer;
        final int errorStroke;

        private OcrExpressivePalette(
                int primary,
                int onPrimary,
                int primaryContainer,
                int onPrimaryContainer,
                int secondaryContainer,
                int onSecondaryContainer,
                int sheetSurface,
                int itemSurface,
                int onSurface,
                int onSurfaceVariant,
                int outlineVariant,
                int errorContainer,
                int onErrorContainer,
                int errorStroke) {
            this.primary = primary | 0xFF000000;
            this.onPrimary = KeyboardThemeColors.ensureContrastingIcon(this.primary, onPrimary);
            this.primaryContainer = primaryContainer | 0xFF000000;
            this.onPrimaryContainer = KeyboardThemeColors.ensureContrastingIcon(
                    this.primaryContainer, onPrimaryContainer);
            this.secondaryContainer = secondaryContainer | 0xFF000000;
            this.onSecondaryContainer = KeyboardThemeColors.ensureContrastingIcon(
                    this.secondaryContainer, onSecondaryContainer);
            this.selectedContainer = this.primaryContainer;
            this.onSelectedContainer = this.onPrimaryContainer;
            this.sheetSurface = sheetSurface | 0xFF000000;
            this.itemSurface = itemSurface | 0xFF000000;
            this.onSurface = KeyboardThemeColors.ensureContrastingIcon(
                    this.sheetSurface, onSurface);
            this.onSurfaceVariant = KeyboardThemeColors.ensureContrastingIcon(
                    this.sheetSurface, onSurfaceVariant);
            this.outlineVariant = outlineVariant | 0xFF000000;
            this.errorContainer = errorContainer | 0xFF000000;
            this.onErrorContainer = KeyboardThemeColors.ensureContrastingIcon(
                    this.errorContainer, onErrorContainer);
            this.errorStroke = errorStroke;
        }

        static OcrExpressivePalette forContext(Context context) {
            Configuration config = context != null && context.getResources() != null
                    ? context.getResources().getConfiguration()
                    : null;
            boolean night = config == null
                    || (config.uiMode & Configuration.UI_MODE_NIGHT_MASK)
                            == Configuration.UI_MODE_NIGHT_YES;

            if (night) {
                int primary = resolveSystemColor(context, "system_primary_dark",
                        resolveSystemColor(context, "system_accent1_200", 0xFFA8C7FA));
                int onPrimary = resolveSystemColor(context, "system_on_primary_dark", 0xFF062E6F);
                int primaryContainer = resolveSystemColor(context, "system_primary_container_dark",
                        resolveSystemColor(context, "system_accent1_700", 0xFF004A77));
                int onPrimaryContainer = resolveSystemColor(
                        context, "system_on_primary_container_dark",
                        resolveSystemColor(context, "system_accent1_100", 0xFFC2E7FF));
                int secondaryContainer = resolveSystemColor(
                        context, "system_secondary_container_dark",
                        resolveSystemColor(context, "system_accent2_700", 0xFF33495E));
                int onSecondaryContainer = resolveSystemColor(
                        context, "system_on_secondary_container_dark", 0xFFD3E4FF);
                int sheetSurface = resolveSystemColor(
                        context, "system_surface_container_high_dark",
                        resolveSystemColor(context, "system_neutral1_800", 0xFF252830));
                int itemSurface = resolveSystemColor(
                        context, "system_surface_container_dark", 0xFF1C1F26);
                int onSurface = resolveSystemColor(context, "system_on_surface_dark", 0xFFE3E6EE);
                int onSurfaceVariant = resolveSystemColor(
                        context, "system_on_surface_variant_dark", 0xFFB5BCC9);
                int outlineVariant = resolveSystemColor(
                        context, "system_outline_variant_dark", 0xFF424754);
                return new OcrExpressivePalette(
                        primary, onPrimary,
                        primaryContainer, onPrimaryContainer,
                        secondaryContainer, onSecondaryContainer,
                        sheetSurface, itemSurface,
                        onSurface, onSurfaceVariant, outlineVariant,
                        0xFF8C1D18, 0xFFF9DEDC, 0x80F2B8B5);
            }

            int primary = resolveSystemColor(context, "system_primary_light",
                    resolveSystemColor(context, "system_accent1_600", 0xFF0B57D0));
            int onPrimary = resolveSystemColor(context, "system_on_primary_light", 0xFFFFFFFF);
            int primaryContainer = resolveSystemColor(context, "system_primary_container_light",
                    resolveSystemColor(context, "system_accent1_100", 0xFFD3E3FD));
            int onPrimaryContainer = resolveSystemColor(
                    context, "system_on_primary_container_light",
                    resolveSystemColor(context, "system_accent1_900", 0xFF041E49));
            int secondaryContainer = resolveSystemColor(
                    context, "system_secondary_container_light",
                    resolveSystemColor(context, "system_accent2_100", 0xFFDCE4F2));
            int onSecondaryContainer = resolveSystemColor(
                    context, "system_on_secondary_container_light", 0xFF131C2B);
            int sheetSurface = resolveSystemColor(
                    context, "system_surface_container_high_light",
                    resolveSystemColor(context, "system_neutral1_100", 0xFFEEF1F6));
            int itemSurface = resolveSystemColor(
                    context, "system_surface_container_lowest_light", 0xFFFFFFFF);
            int onSurface = resolveSystemColor(context, "system_on_surface_light", 0xFF1B1C20);
            int onSurfaceVariant = resolveSystemColor(
                    context, "system_on_surface_variant_light", 0xFF494D57);
            int outlineVariant = resolveSystemColor(
                    context, "system_outline_variant_light", 0xFFC7CDD9);
            return new OcrExpressivePalette(
                    primary, onPrimary,
                    primaryContainer, onPrimaryContainer,
                    secondaryContainer, onSecondaryContainer,
                    sheetSurface, itemSurface,
                    onSurface, onSurfaceVariant, outlineVariant,
                    0xFFFFDAD6, 0xFF410E0B, 0x66BA1A1A);
        }

        private static int resolveSystemColor(Context context, String name, int fallback) {
            if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                return fallback;
            }
            try {
                int id = context.getResources().getIdentifier(name, "color", "android");
                if (id != 0) {
                    return context.getColor(id);
                }
            } catch (Throwable ignored) {
            }
            return fallback;
        }
    }

    private static final class ExpressivePillDrawable extends RippleDrawable
            implements KeyboardThemeColors.ModOwnedDrawable {
        private final GradientDrawable contentDrawable;
        private final GradientDrawable maskDrawable;
        private int strokeWidthPx;
        private float cornerRadiusPx;

        ExpressivePillDrawable(
                int fillColor,
                int strokeWidthPx,
                int strokeColor,
                float cornerRadiusPx,
                int rippleColor) {
            this(
                    buildContent(fillColor, strokeWidthPx, strokeColor, cornerRadiusPx),
                    buildMask(cornerRadiusPx),
                    strokeWidthPx,
                    cornerRadiusPx,
                    rippleColor);
        }

        private ExpressivePillDrawable(
                int fillColor,
                int strokeWidthPx,
                int strokeColor,
                float[] radii,
                int rippleColor) {
            this(
                    buildContent(fillColor, strokeWidthPx, strokeColor, radii),
                    buildMask(radii),
                    strokeWidthPx,
                    radii.length > 0 ? radii[0] : 0f,
                    rippleColor);
        }

        private ExpressivePillDrawable(
                GradientDrawable content,
                GradientDrawable mask,
                int strokeWidthPx,
                float cornerRadiusPx,
                int rippleColor) {
            super(ColorStateList.valueOf(rippleColor), content, mask);
            this.contentDrawable = content;
            this.maskDrawable = mask;
            this.strokeWidthPx = strokeWidthPx;
            this.cornerRadiusPx = cornerRadiusPx;
        }

        void updateColors(int fillColor, int strokeColor, int rippleColor) {
            contentDrawable.setColor(fillColor);
            contentDrawable.setStroke(strokeWidthPx, strokeColor);
            setColor(ColorStateList.valueOf(rippleColor));
            invalidateSelf();
        }

        float getCornerRadiusPx() {
            return cornerRadiusPx;
        }

        void setCornerRadiusPx(float radiusPx) {
            this.cornerRadiusPx = radiusPx;
            contentDrawable.setCornerRadius(radiusPx);
            maskDrawable.setCornerRadius(radiusPx);
            invalidateSelf();
        }

        private static GradientDrawable buildContent(
                int fillColor,
                int strokeWidthPx,
                int strokeColor,
                float cornerRadiusPx) {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setColor(fillColor);
            drawable.setCornerRadius(cornerRadiusPx);
            if (strokeWidthPx > 0) {
                drawable.setStroke(strokeWidthPx, strokeColor);
            }
            return drawable;
        }

        private static GradientDrawable buildContent(
                int fillColor,
                int strokeWidthPx,
                int strokeColor,
                float[] radii) {
            GradientDrawable drawable = new GradientDrawable();
            drawable.setColor(fillColor);
            drawable.setCornerRadii(radii);
            if (strokeWidthPx > 0) {
                drawable.setStroke(strokeWidthPx, strokeColor);
            }
            return drawable;
        }

        private static GradientDrawable buildMask(float cornerRadiusPx) {
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(Color.WHITE);
            mask.setCornerRadius(cornerRadiusPx);
            return mask;
        }

        private static GradientDrawable buildMask(float[] radii) {
            GradientDrawable mask = new GradientDrawable();
            mask.setColor(Color.WHITE);
            mask.setCornerRadii(radii);
            return mask;
        }
    }

    private static final class OcrGlyphDrawable extends Drawable {
        static final int GLYPH_SCAN = 1;
        static final int GLYPH_CLOUD = 2;
        static final int GLYPH_CHEVRON_UP = 3;
        static final int GLYPH_SETTINGS = 4;
        static final int GLYPH_CHECK = 5;

        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private int glyph;
        private int color;
        private int alpha = 255;

        OcrGlyphDrawable(int glyph, int color) {
            this.glyph = glyph;
            this.color = color;
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
        }

        void setGlyph(int glyph) {
            if (this.glyph != glyph) {
                this.glyph = glyph;
                invalidateSelf();
            }
        }

        void setColor(int color) {
            if (this.color != color) {
                this.color = color;
                invalidateSelf();
            }
        }

        @Override
        public void draw(Canvas canvas) {
            int w = getBounds().width();
            int h = getBounds().height();
            if (w <= 0 || h <= 0) {
                return;
            }
            float size = Math.min(w, h);
            float sx = size / 24f;
            float ox = getBounds().left + (w - size) * 0.5f;
            float oy = getBounds().top + (h - size) * 0.5f;

            paint.setColor(color);
            paint.setAlpha(Math.round((Color.alpha(color) * alpha) / 255f));
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1.6f, 2.0f * sx));

            switch (glyph) {
                case GLYPH_SCAN:
                    drawScanGlyph(canvas, ox, oy, sx);
                    break;
                case GLYPH_CLOUD:
                    drawCloudGlyph(canvas, ox, oy, sx);
                    break;
                case GLYPH_CHEVRON_UP:
                    path.reset();
                    path.moveTo(ox + 6.5f * sx, oy + 14.5f * sx);
                    path.lineTo(ox + 12f * sx, oy + 9f * sx);
                    path.lineTo(ox + 17.5f * sx, oy + 14.5f * sx);
                    canvas.drawPath(path, paint);
                    break;
                case GLYPH_SETTINGS:
                    drawSettingsGlyph(canvas, ox, oy, sx);
                    break;
                case GLYPH_CHECK:
                    paint.setStrokeWidth(Math.max(1.8f, 2.2f * sx));
                    path.reset();
                    path.moveTo(ox + 5.5f * sx, oy + 12.5f * sx);
                    path.lineTo(ox + 10f * sx, oy + 17f * sx);
                    path.lineTo(ox + 18.5f * sx, oy + 8f * sx);
                    canvas.drawPath(path, paint);
                    break;
                default:
                    break;
            }
        }

        private void drawScanGlyph(Canvas canvas, float ox, float oy, float sx) {
            path.reset();
            path.moveTo(ox + 3.5f * sx, oy + 8f * sx);
            path.lineTo(ox + 3.5f * sx, oy + 5.5f * sx);
            path.quadTo(ox + 3.5f * sx, oy + 3.5f * sx, ox + 5.5f * sx, oy + 3.5f * sx);
            path.lineTo(ox + 8f * sx, oy + 3.5f * sx);

            path.moveTo(ox + 16f * sx, oy + 3.5f * sx);
            path.lineTo(ox + 18.5f * sx, oy + 3.5f * sx);
            path.quadTo(ox + 20.5f * sx, oy + 3.5f * sx, ox + 20.5f * sx, oy + 5.5f * sx);
            path.lineTo(ox + 20.5f * sx, oy + 8f * sx);

            path.moveTo(ox + 20.5f * sx, oy + 16f * sx);
            path.lineTo(ox + 20.5f * sx, oy + 18.5f * sx);
            path.quadTo(ox + 20.5f * sx, oy + 20.5f * sx, ox + 18.5f * sx, oy + 20.5f * sx);
            path.lineTo(ox + 16f * sx, oy + 20.5f * sx);

            path.moveTo(ox + 8f * sx, oy + 20.5f * sx);
            path.lineTo(ox + 5.5f * sx, oy + 20.5f * sx);
            path.quadTo(ox + 3.5f * sx, oy + 20.5f * sx, ox + 3.5f * sx, oy + 18.5f * sx);
            path.lineTo(ox + 3.5f * sx, oy + 16f * sx);
            canvas.drawPath(path, paint);

            canvas.drawLine(ox + 7f * sx, oy + 10f * sx, ox + 17f * sx, oy + 10f * sx, paint);
            canvas.drawLine(ox + 7f * sx, oy + 14f * sx, ox + 14.5f * sx, oy + 14f * sx, paint);
        }

        private void drawCloudGlyph(Canvas canvas, float ox, float oy, float sx) {
            path.reset();
            path.moveTo(ox + 7f * sx, oy + 17.5f * sx);
            path.lineTo(ox + 17.5f * sx, oy + 17.5f * sx);
            rect.set(ox + 14.5f * sx, oy + 11f * sx, ox + 21f * sx, oy + 17.5f * sx);
            path.arcTo(rect, 90f, -180f, false);
            rect.set(ox + 7.5f * sx, oy + 6.5f * sx, ox + 17f * sx, oy + 16f * sx);
            path.arcTo(rect, 0f, -185f, false);
            rect.set(ox + 3f * sx, oy + 10f * sx, ox + 10.5f * sx, oy + 17.5f * sx);
            path.arcTo(rect, -90f, -180f, false);
            path.close();
            canvas.drawPath(path, paint);
        }

        private void drawSettingsGlyph(Canvas canvas, float ox, float oy, float sx) {
            canvas.drawLine(ox + 4f * sx, oy + 8f * sx, ox + 20f * sx, oy + 8f * sx, paint);
            canvas.drawLine(ox + 4f * sx, oy + 16f * sx, ox + 20f * sx, oy + 16f * sx, paint);
            paint.setStyle(Paint.Style.FILL);
            canvas.drawCircle(ox + 9.5f * sx, oy + 8f * sx, 2.2f * sx, paint);
            canvas.drawCircle(ox + 15.5f * sx, oy + 16f * sx, 2.2f * sx, paint);
        }

        @Override
        public void setAlpha(int alpha) {
            this.alpha = alpha;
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
}
