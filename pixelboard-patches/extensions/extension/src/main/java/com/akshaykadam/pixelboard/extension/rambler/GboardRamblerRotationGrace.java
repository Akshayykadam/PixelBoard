/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.rambler;

import android.content.ComponentCallbacks;
import android.content.Context;
import android.content.res.Configuration;
import android.hardware.display.DisplayManager;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.view.Display;

import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;

/**
 * Keeps a Rambler session alive across a screen rotation.
 *
 * <p>A rotation makes Gboard clear and rebuild its input method data, which deactivates the
 * Agentic Dictation extension and reactivates it about 80 ms later. Gboard's
 * {@code agentic_dictation_deactivation_delay_ms} grace period exists for that gap: a reactivation
 * inside it cancels the pending stop. PixelBoard forces the delay to 0 so closing the keyboard
 * stops Rambler instantly, which also made every rotation abort the session (issue #146).</p>
 *
 * <p>This keeps the instant stop, and only hands Gboard a short grace period while the display
 * has just changed orientation or size.</p>
 */
public final class GboardRamblerRotationGrace {
    private static final String TAG = "GboardPatches";
    private static final String LOG_PREFIX = "[rambler-rotation-grace] ";

    /** Baseline delay Gboard waits before stopping Rambler, preventing timing races on flips/rotations. */
    static final long BASELINE_DEACTIVATION_DELAY_MS = 0L;
    /** Grace Gboard waits before stopping Rambler; reactivation after a rotation takes ~80 ms. */
    static final long DEACTIVATION_GRACE_MS = 2500L;
    /** How long after a display change a deactivation still counts as part of the rotation. */
    static final long DISPLAY_CHANGE_WINDOW_MS = 2000L;

    private static final int UNKNOWN = Integer.MIN_VALUE;
    private static final int MAX_INFO_LOGS = 30;
    private static final AtomicInteger INFO_LOG_COUNT = new AtomicInteger();

    private static final Object LOCK = new Object();
    private static volatile boolean listening;
    private static volatile Context displayContext;
    private static int orientation = UNKNOWN;
    private static int widthDp = UNKNOWN;
    private static int heightDp = UNKNOWN;
    private static int displayRotation = UNKNOWN;
    /** Uptime until which deactivations get the grace; 0 until the display first changes. */
    private static volatile long graceUntil;
    private static volatile LongSupplier clock;

    private GboardRamblerRotationGrace() {
    }

    /** Returns the deactivation delay to hand Gboard: a grace period mid-rotation, else baseline delay. */
    static long deactivationDelayMs() {
        long now = nowUptimeMs();
        // The IME can deactivate before Android dispatches the configuration callback.
        int currentRotation = readDisplayRotation(displayContext);
        synchronized (LOCK) {
            if (recordDisplayRotation(currentRotation)) {
                graceUntil = now + DISPLAY_CHANGE_WINDOW_MS;
            }
        }
        long delay = deactivationDelayMs(now);
        if (delay > BASELINE_DEACTIVATION_DELAY_MS) {
            logInfo("display changed, keeping Rambler alive for " + delay + " ms");
        }
        return delay;
    }

    static long deactivationDelayMs(long nowUptimeMs) {
        long until = graceUntil;
        return until != 0L && nowUptimeMs <= until ? DEACTIVATION_GRACE_MS : BASELINE_DEACTIVATION_DELAY_MS;
    }

    /**
     * Starts tracking display changes. Gboard reads the deactivation delay only inside
     * {@code onDeactivate}, so this must run on earlier flag reads: tracking that starts during
     * the first rotation would take the rotated display as its baseline. Cheap once started.
     */
    static void ensureListening() {
        if (listening) {
            return;
        }
        ensureListening(GboardRambler1803OfficialSelectionRuntime.applicationContext());
    }

    static void ensureListening(final Context context) {
        if (listening || context == null) {
            return;
        }
        synchronized (LOCK) {
            if (listening) {
                return;
            }
            try {
                // Register before taking the baseline, so a change in between is not missed.
                context.registerComponentCallbacks(new ComponentCallbacks() {
                    @Override
                    public void onConfigurationChanged(Configuration newConfig) {
                        record(context, newConfig);
                    }

                    @Override
                    public void onLowMemory() {
                    }
                });
            } catch (RuntimeException failure) {
                logInfo("could not track display changes: " + failure);
            }
            displayContext = context;
            record(context, context.getResources().getConfiguration());
            // Never retry a failed registration on every flag read.
            listening = true;
        }
    }

    private static void record(Context context, Configuration configuration) {
        onDisplayConfigurationWithRotation(configuration.orientation, configuration.screenWidthDp,
                configuration.screenHeightDp, readDisplayRotation(context), nowUptimeMs());
    }

    private static int readDisplayRotation(Context context) {
        if (context == null) {
            return UNKNOWN;
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            try {
                Display display = context.getDisplay();
                if (display != null) {
                    return display.getRotation();
                }
            } catch (UnsupportedOperationException ignored) {
                // Application and device-protected contexts are not bound to a display.
            }
        }
        try {
            DisplayManager manager = (DisplayManager) context.getSystemService(Context.DISPLAY_SERVICE);
            Display display = manager != null ? manager.getDisplay(Display.DEFAULT_DISPLAY) : null;
            return display != null ? display.getRotation() : UNKNOWN;
        } catch (RuntimeException ignored) {
            return UNKNOWN;
        }
    }

    private static long nowUptimeMs() {
        LongSupplier override = clock;
        return override != null ? override.getAsLong() : SystemClock.uptimeMillis();
    }

    static void onDisplayConfiguration(int newOrientation, int newWidthDp, int newHeightDp,
            long nowUptimeMs) {
        onDisplayConfigurationWithRotation(newOrientation, newWidthDp, newHeightDp, UNKNOWN, nowUptimeMs);
    }

    static void onDisplayConfigurationWithRotation(int newOrientation, int newWidthDp, int newHeightDp,
            int newRotation, long nowUptimeMs) {
        synchronized (LOCK) {
            boolean known = orientation != UNKNOWN;
            boolean rotationChanged = recordDisplayRotation(newRotation);
            boolean configChanged = newOrientation != orientation
                    || newWidthDp != widthDp
                    || newHeightDp != heightDp;
            orientation = newOrientation;
            widthDp = newWidthDp;
            heightDp = newHeightDp;
            if ((known && configChanged) || rotationChanged) {
                graceUntil = nowUptimeMs + DISPLAY_CHANGE_WINDOW_MS;
            }
        }
    }

    private static boolean recordDisplayRotation(int newRotation) {
        if (newRotation == UNKNOWN) {
            return false;
        }
        boolean changed = displayRotation != UNKNOWN && newRotation != displayRotation;
        displayRotation = newRotation;
        return changed;
    }

    private static void logInfo(String message) {
        try {
            if (INFO_LOG_COUNT.getAndIncrement() >= MAX_INFO_LOGS) {
                return;
            }
            Log.i(TAG, LOG_PREFIX + message);
        } catch (Throwable ignored) {
        }
    }

    static void setClockForTests(LongSupplier testClock) {
        clock = testClock;
    }

    static void resetForTests() {
        synchronized (LOCK) {
            clock = null;
            INFO_LOG_COUNT.set(0);
            listening = false;
            displayContext = null;
            orientation = UNKNOWN;
            widthDp = UNKNOWN;
            heightDp = UNKNOWN;
            displayRotation = UNKNOWN;
            graceUntil = 0L;
        }
    }
}
