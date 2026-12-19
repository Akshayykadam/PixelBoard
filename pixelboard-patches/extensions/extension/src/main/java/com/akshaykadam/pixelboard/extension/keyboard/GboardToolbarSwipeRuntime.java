package com.akshaykadam.pixelboard.extension.keyboard;

import android.app.Dialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.res.Resources;
import android.inputmethodservice.InputMethodService;
import android.os.SystemClock;
import android.util.Log;
import android.view.ActionMode;
import android.view.HapticFeedbackConstants;
import android.view.InputDevice;
import android.view.KeyEvent;
import android.view.Menu;
import android.view.MenuItem;
import android.view.MotionEvent;
import android.view.SearchEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Swipe left/right on the suggestion strip to open the toolbar (features menu)
 * without tapping the grid button.
 *
 * Implemented by wrapping the IME window's {@link Window.Callback}, so touches are
 * seen before any Gboard view handles them. When a horizontal swipe that started
 * on the suggestion strip is recognised, the touch is cancelled for Gboard (no
 * suggestion gets committed) and a synthetic tap is sent to the grid/menu key.
 */
public final class GboardToolbarSwipeRuntime {

    private static final String TAG = "PixelBoardSwipe";

    private static final String TOOLBAR_HOLDER_ID = "keyboard_header_view_holder";
    private static final String MENU_KEY_ID = "key_pos_header_access_points_menu";
    private static final String MIC_KEY_ID = "key_pos_header_power_key";

    /** Minimum horizontal travel, in dp, before a swipe is recognised. */
    private static final float MIN_SWIPE_DP = 40f;
    /** Horizontal travel must exceed vertical travel by this factor. */
    private static final float HORIZONTAL_DOMINANCE = 1.6f;
    private static final long RETRIGGER_GUARD_MS = 500L;
    private static final long TAP_HOLD_MS = 40L;

    private GboardToolbarSwipeRuntime() {
    }

    /** Called for every keyboard view; installs the window wrapper once per IME window. */
    public static void install(final View view) {
        try {
            if (view == null) {
                return;
            }
            view.post(new Runnable() {
                @Override
                public void run() {
                    installNow(view);
                }
            });
        } catch (Throwable throwable) {
            Log.w(TAG, "failed to schedule swipe install", throwable);
        }
    }

    private static void installNow(View view) {
        try {
            if (!view.isAttachedToWindow()) {
                return;
            }
            InputMethodService ime = unwrapIme(view.getContext());
            if (ime == null) {
                return;
            }
            Dialog dialog = ime.getWindow();
            Window window = dialog == null ? null : dialog.getWindow();
            if (window == null || window.getDecorView() != view.getRootView()) {
                return;
            }
            Window.Callback current = window.getCallback();
            if (current == null || current instanceof SwipeCallback) {
                return;
            }
            window.setCallback(new SwipeCallback(current, window));
            Log.i(TAG, "toolbar swipe installed");
        } catch (Throwable throwable) {
            Log.w(TAG, "failed to install swipe", throwable);
        }
    }

    private static InputMethodService unwrapIme(Context context) {
        int guard = 0;
        while (context != null && guard++ < 10) {
            if (context instanceof InputMethodService) {
                return (InputMethodService) context;
            }
            if (!(context instanceof ContextWrapper)) {
                return null;
            }
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

    // ---- Quiet toolbar: open the toolbar row without the big menu body ------------

    private static final long ARM_TIMEOUT_MS = 1500L;

    private static boolean quietArmed;
    private static boolean quietApplying;
    private static long quietArmedAt;
    private static final ArrayList<WeakReference<View>> snapViews = new ArrayList<>();
    private static final ArrayList<Integer> snapVisibility = new ArrayList<>();
    private static final ArrayList<WeakReference<ViewGroup>> snapParents = new ArrayList<>();
    private static final ArrayList<Integer> snapIndex = new ArrayList<>();
    private static final ArrayList<ViewGroup.LayoutParams> snapParams = new ArrayList<>();

    /**
     * Remembers which views are visible right now (outside the header and the features
     * menu) so they can be put back after Gboard swaps the keyboard for the menu.
     */
    private static void armQuietMenu(View decor, View holder) {
        snapViews.clear();
        snapVisibility.clear();
        snapParents.clear();
        snapIndex.clear();
        snapParams.clear();
        View base = findBase(decor);
        collect(base != null ? base : decor, holder);
        quietArmed = true;
        quietArmedAt = SystemClock.uptimeMillis();
    }

    private static View findBase(View view) {
        if (GboardKeyboardAppearanceRuntime.isKeyboardBase(view.getTag())) {
            return view;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findBase(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean isFeaturesMenuPanel(View view) {
        String name = view.getClass().getSimpleName();
        return "AccessPointsPanelV2".equals(name) || "AccessPointsPanel".equals(name);
    }

    private static void collect(View view, View holder) {
        if (view == holder || isFeaturesMenuPanel(view)) {
            return;
        }
        snapViews.add(new WeakReference<View>(view));
        snapVisibility.add(view.getVisibility());
        ViewGroup parent = view.getParent() instanceof ViewGroup ? (ViewGroup) view.getParent() : null;
        snapParents.add(new WeakReference<ViewGroup>(parent));
        snapIndex.add(parent == null ? -1 : parent.indexOfChild(view));
        snapParams.add(view.getLayoutParams());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                collect(group.getChildAt(i), holder);
            }
        }
    }

    /** Hook: called whenever the features-menu panel changes visibility. */
    public static void onFeaturesMenuVisibilityChanged(final View panel) {
        try {
            if (!quietArmed || quietApplying || panel == null) {
                return;
            }
            if (SystemClock.uptimeMillis() - quietArmedAt > ARM_TIMEOUT_MS) {
                quietArmed = false;
                return;
            }
            if (panel.getVisibility() != View.VISIBLE) {
                return;
            }
            quietArmed = false;
            final Runnable apply = new Runnable() {
                @Override
                public void run() {
                    applyQuiet(panel);
                }
            };
            panel.post(apply);
            panel.postDelayed(apply, 120L);
            panel.postDelayed(apply, 300L);
            panel.postDelayed(new Runnable() {
                @Override
                public void run() {
                    verifyQuiet(panel);
                }
            }, 600L);
        } catch (Throwable throwable) {
            Log.w(TAG, "quiet toolbar failed", throwable);
        }
    }

    private static void applyQuiet(View panel) {
        quietApplying = true;
        try {
            // 1) Re-attach views Gboard removed while opening the menu.
            for (int i = 0; i < snapViews.size(); i++) {
                View v = snapViews.get(i).get();
                ViewGroup parent = snapParents.get(i).get();
                if (v != null && parent != null && v.getParent() == null) {
                    int index = Math.min(Math.max(snapIndex.get(i), 0), parent.getChildCount());
                    ViewGroup.LayoutParams lp = snapParams.get(i);
                    if (lp != null) {
                        parent.addView(v, index, lp);
                    } else {
                        parent.addView(v, index);
                    }
                }
            }
            // 2) Restore visibility.
            for (int i = 0; i < snapViews.size(); i++) {
                View v = snapViews.get(i).get();
                if (v != null && v.getVisibility() != snapVisibility.get(i)) {
                    v.setVisibility(snapVisibility.get(i));
                }
            }
            if (panel.getVisibility() != View.GONE) {
                panel.setVisibility(View.GONE);
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "quiet toolbar apply failed", throwable);
        } finally {
            quietApplying = false;
        }
    }

    /** Safety net: if no keyboard body is visible, fall back to the normal menu. */
    private static void verifyQuiet(View panel) {
        quietApplying = true;
        try {
            float minHeight = 100f * panel.getResources().getDisplayMetrics().density;
            boolean bodyVisible = false;
            for (int i = 0; i < snapViews.size(); i++) {
                View v = snapViews.get(i).get();
                if (v != null && v.isShown() && v.getHeight() >= minHeight
                        && v.getClass().getSimpleName().contains("SoftKeyboardView")) {
                    bodyVisible = true;
                    break;
                }
            }
            if (!bodyVisible && panel.getVisibility() != View.VISIBLE) {
                panel.setVisibility(View.VISIBLE);
                Log.w(TAG, "keyboard body not restored; showing normal menu");
            }
        } catch (Throwable throwable) {
            Log.w(TAG, "quiet toolbar verify failed", throwable);
        } finally {
            quietApplying = false;
        }
    }

    // ---- View lookup ---------------------------------------------------------

    private static View findViewByIdName(View view, String idName, boolean shownOnly) {
        if (view == null) {
            return null;
        }
        if (shownOnly && view.getVisibility() != View.VISIBLE) {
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
                View found = findViewByIdName(group.getChildAt(i), idName, shownOnly);
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static boolean hasShownCandidates(View view) {
        if (view == null || view.getVisibility() != View.VISIBLE) {
            return false;
        }
        String name = view.getClass().getSimpleName();
        if (name.endsWith("CandidatesHolderView") || name.endsWith("CandidatesRecyclerView")) {
            return true;
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                if (hasShownCandidates(group.getChildAt(i))) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean containsInWindow(View view, float x, float y) {
        if (view == null || !view.isShown()) {
            return false;
        }
        int[] loc = new int[2];
        view.getLocationInWindow(loc);
        return x >= loc[0] && x < loc[0] + view.getWidth()
                && y >= loc[1] && y < loc[1] + view.getHeight();
    }

    // ---- Window callback -------------------------------------------------------

    private static final class SwipeCallback implements Window.Callback {
        private final Window.Callback delegate;
        private final Window window;
        private final float minSwipePx;
        private final float touchSlop;

        private boolean tracking;
        private boolean swallowing;
        private float downX;
        private float downY;
        private long lastTriggerTime;

        SwipeCallback(Window.Callback delegate, Window window) {
            this.delegate = delegate;
            this.window = window;
            Context context = window.getContext();
            this.minSwipePx = MIN_SWIPE_DP * context.getResources().getDisplayMetrics().density;
            this.touchSlop = ViewConfiguration.get(context).getScaledTouchSlop();
        }

        @Override
        public boolean dispatchTouchEvent(MotionEvent event) {
            try {
                if (handleSwipe(event)) {
                    return true;
                }
            } catch (Throwable throwable) {
                tracking = false;
                swallowing = false;
                Log.w(TAG, "swipe handling failed", throwable);
            }
            return delegate.dispatchTouchEvent(event);
        }

        /** Returns true when the event must not reach Gboard's own views. */
        private boolean handleSwipe(MotionEvent event) {
            int action = event.getActionMasked();
            if (swallowing) {
                if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
                    swallowing = false;
                }
                return true;
            }
            switch (action) {
                case MotionEvent.ACTION_DOWN:
                    tracking = startsOnSuggestionStrip(event);
                    if (tracking) {
                        downX = event.getX();
                        downY = event.getY();
                    }
                    return false;
                case MotionEvent.ACTION_POINTER_DOWN:
                    tracking = false;
                    return false;
                case MotionEvent.ACTION_MOVE:
                    if (!tracking) {
                        return false;
                    }
                    float dx = event.getX() - downX;
                    float dy = event.getY() - downY;
                    float adx = Math.abs(dx);
                    float ady = Math.abs(dy);
                    if (ady > touchSlop * 2f && ady >= adx) {
                        tracking = false; // vertical gesture, leave it to Gboard
                        return false;
                    }
                    if (adx >= minSwipePx && adx >= ady * HORIZONTAL_DOMINANCE) {
                        tracking = false;
                        return triggerToolbar(event);
                    }
                    return false;
                default:
                    tracking = false;
                    return false;
            }
        }

        private boolean startsOnSuggestionStrip(MotionEvent event) {
            View decor = window.getDecorView();
            View holder = findViewByIdName(decor, TOOLBAR_HOLDER_ID, true);
            if (holder == null || !holder.isAttachedToWindow() || !hasShownCandidates(holder)) {
                return false;
            }
            float x = event.getX();
            float y = event.getY();
            if (!containsInWindow(holder, x, y)) {
                return false;
            }
            View menu = findViewByIdName(holder, MENU_KEY_ID, true);
            if (menu == null || !menu.isShown()) {
                return false; // nothing to open
            }
            if (containsInWindow(menu, x, y)) {
                return false;
            }
            View mic = findViewByIdName(holder, MIC_KEY_ID, true);
            return !containsInWindow(mic, x, y);
        }

        private boolean triggerToolbar(MotionEvent current) {
            long now = SystemClock.uptimeMillis();
            if (now - lastTriggerTime < RETRIGGER_GUARD_MS) {
                return false;
            }
            View decor = window.getDecorView();
            View holder = findViewByIdName(decor, TOOLBAR_HOLDER_ID, true);
            View menu = holder == null ? null : findViewByIdName(holder, MENU_KEY_ID, true);
            if (menu == null || !menu.isShown()) {
                return false;
            }
            lastTriggerTime = now;

            // Cancel the gesture for Gboard so no suggestion is committed.
            MotionEvent cancel = MotionEvent.obtain(current);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            delegate.dispatchTouchEvent(cancel);
            cancel.recycle();
            swallowing = true;

            decor.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP);
            armQuietMenu(decor, holder);
            tapView(decor, menu);
            return true;
        }

        private void tapView(final View decor, View target) {
            int[] loc = new int[2];
            target.getLocationInWindow(loc);
            final float x = loc[0] + target.getWidth() / 2f;
            final float y = loc[1] + target.getHeight() / 2f;
            final long downTime = SystemClock.uptimeMillis();
            MotionEvent down = MotionEvent.obtain(downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0);
            down.setSource(InputDevice.SOURCE_TOUCHSCREEN);
            delegate.dispatchTouchEvent(down);
            down.recycle();
            decor.postDelayed(new Runnable() {
                @Override
                public void run() {
                    long upTime = SystemClock.uptimeMillis();
                    MotionEvent up = MotionEvent.obtain(downTime, upTime, MotionEvent.ACTION_UP, x, y, 0);
                    up.setSource(InputDevice.SOURCE_TOUCHSCREEN);
                    delegate.dispatchTouchEvent(up);
                    up.recycle();
                }
            }, TAP_HOLD_MS);
        }

        // ---- Pure delegation ----------------------------------------------------

        @Override
        public boolean dispatchKeyEvent(KeyEvent event) {
            return delegate.dispatchKeyEvent(event);
        }

        @Override
        public boolean dispatchKeyShortcutEvent(KeyEvent event) {
            return delegate.dispatchKeyShortcutEvent(event);
        }

        @Override
        public boolean dispatchTrackballEvent(MotionEvent event) {
            return delegate.dispatchTrackballEvent(event);
        }

        @Override
        public boolean dispatchGenericMotionEvent(MotionEvent event) {
            return delegate.dispatchGenericMotionEvent(event);
        }

        @Override
        public boolean dispatchPopulateAccessibilityEvent(AccessibilityEvent event) {
            return delegate.dispatchPopulateAccessibilityEvent(event);
        }

        @Override
        public View onCreatePanelView(int featureId) {
            return delegate.onCreatePanelView(featureId);
        }

        @Override
        public boolean onCreatePanelMenu(int featureId, Menu menu) {
            return delegate.onCreatePanelMenu(featureId, menu);
        }

        @Override
        public boolean onPreparePanel(int featureId, View view, Menu menu) {
            return delegate.onPreparePanel(featureId, view, menu);
        }

        @Override
        public boolean onMenuOpened(int featureId, Menu menu) {
            return delegate.onMenuOpened(featureId, menu);
        }

        @Override
        public boolean onMenuItemSelected(int featureId, MenuItem item) {
            return delegate.onMenuItemSelected(featureId, item);
        }

        @Override
        public void onWindowAttributesChanged(WindowManager.LayoutParams attrs) {
            delegate.onWindowAttributesChanged(attrs);
        }

        @Override
        public void onContentChanged() {
            delegate.onContentChanged();
        }

        @Override
        public void onWindowFocusChanged(boolean hasFocus) {
            delegate.onWindowFocusChanged(hasFocus);
        }

        @Override
        public void onAttachedToWindow() {
            delegate.onAttachedToWindow();
        }

        @Override
        public void onDetachedFromWindow() {
            delegate.onDetachedFromWindow();
        }

        @Override
        public void onPanelClosed(int featureId, Menu menu) {
            delegate.onPanelClosed(featureId, menu);
        }

        @Override
        public boolean onSearchRequested() {
            return delegate.onSearchRequested();
        }

        @Override
        public boolean onSearchRequested(SearchEvent searchEvent) {
            return delegate.onSearchRequested(searchEvent);
        }

        @Override
        public ActionMode onWindowStartingActionMode(ActionMode.Callback callback) {
            return delegate.onWindowStartingActionMode(callback);
        }

        @Override
        public ActionMode onWindowStartingActionMode(ActionMode.Callback callback, int type) {
            return delegate.onWindowStartingActionMode(callback, type);
        }

        @Override
        public void onActionModeStarted(ActionMode mode) {
            delegate.onActionModeStarted(mode);
        }

        @Override
        public void onActionModeFinished(ActionMode mode) {
            delegate.onActionModeFinished(mode);
        }

        @Override
        public void onProvideKeyboardShortcuts(
                List<android.view.KeyboardShortcutGroup> data, Menu menu, int deviceId) {
            delegate.onProvideKeyboardShortcuts(data, menu, deviceId);
        }

        @Override
        public void onPointerCaptureChanged(boolean hasCapture) {
            delegate.onPointerCaptureChanged(hasCapture);
        }
    }
}
