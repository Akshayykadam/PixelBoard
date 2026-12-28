package com.akshaykadam.pixelboard.extension.writingtools;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserManager;
import android.util.Log;

import java.lang.reflect.Method;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Restores Gboard server handler readiness tags in 18.8.3+ when AI Writing Tools runs
 * with the server backend instead of on-device/hybrid AICore provisioning.
 */
public final class GboardAiWritingToolsHandlerTagRuntime {

    static final int HANDLER_TYPE_UNSET = 1;
    static final int HANDLER_TYPE_IMAGEN_SERVER = 2;

    private static volatile Context applicationContext;
    private static final AtomicReference<Method> PENDING_UNLOCK_REFRESH = new AtomicReference<>();

    private GboardAiWritingToolsHandlerTagRuntime() {
    }

    /**
     * Promotes an unset proofread handler type to {@code IMAGEN_SERVER} when AI Writing Tools is
     * active with the server backend (or when private inference is unsupported and falls back).
     */
    public static int resolveCurrentHandlerType(int currentHandlerType) {
        if (currentHandlerType != HANDLER_TYPE_UNSET) {
            return currentHandlerType;
        }
        return shouldUseServerHandlerFallback()
                ? HANDLER_TYPE_IMAGEN_SERVER
                : HANDLER_TYPE_UNSET;
    }

    /**
     * Returns whether {@code HandlerEverProvisionedTag} must stay posted for server-backed
     * AI Writing Tools so {@code JarvisAccessPointProviderModule} and {@code JarvisExtension}
     * can initialize without on-device/hybrid provisioning.
     */
    public static boolean shouldPreserveHandlerEverProvisioned() {
        return shouldUseServerHandlerFallback();
    }

    /** Retain the native tag updater until credential-protected settings are available. */
    public static void trackHandlerTagUpdate(Class<?> tagClass, String updateMethodName) {
        trackHandlerTagUpdate(GboardAiWritingToolsRuntime.resolveContext(), tagClass, updateMethodName);
    }

    static void trackHandlerTagUpdate(Context context, Class<?> tagClass, String updateMethodName) {
        if (context == null || isUserUnlocked(context) || PENDING_UNLOCK_REFRESH.get() != null) {
            return;
        }
        try {
            Method method = tagClass.getDeclaredMethod(updateMethodName);
            method.setAccessible(true);
            PENDING_UNLOCK_REFRESH.compareAndSet(null, method);
            // Unlock may have raced registration. This native update will read unlocked settings.
            if (isUserUnlocked(context)) {
                PENDING_UNLOCK_REFRESH.compareAndSet(method, null);
            }
        } catch (ReflectiveOperationException | RuntimeException exception) {
            Log.w("GboardPatches", "Could not prepare Writing Tools refresh after unlock", exception);
        }
    }

    static void refreshAfterUnlock() {
        Method method = PENDING_UNLOCK_REFRESH.getAndSet(null);
        if (method == null) {
            return;
        }
        try {
            method.invoke(null);
        } catch (ReflectiveOperationException | RuntimeException exception) {
            Log.w("GboardPatches", "Could not refresh Writing Tools after unlock", exception);
        }
    }

    static boolean shouldUseServerHandlerFallback() {
        return shouldUseServerHandlerFallback(resolveApplicationContext());
    }

    static boolean shouldUseServerHandlerFallback(Context context) {
        if (context == null || !isUserUnlocked(context)) {
            return false;
        }
        try {
            SharedPreferences preferences = GboardAiWritingToolsSettings.preferences(context);
            if (!GboardAiWritingToolsSettings.readEnabled(preferences)) {
                return false;
            }
            return GboardAiWritingToolsSettings.BACKEND_GBOARD_SERVER.equals(
                    GboardAiWritingToolsSettings.effectiveBackendType(preferences));
        } catch (IllegalStateException ignored) {
            return false;
        }
    }

    static void setApplicationContextForTesting(Context context) {
        applicationContext = context == null ? null : context.getApplicationContext();
    }

    private static Context resolveApplicationContext() {
        Context cached = applicationContext;
        if (cached != null) {
            return cached;
        }
        Context reflected = GboardAiWritingToolsRuntime.reflectedApplicationContext(
                "android.app.ActivityThread",
                "currentApplication");
        if (reflected == null) {
            reflected = GboardAiWritingToolsRuntime.reflectedApplicationContext(
                    "android.app.AppGlobals",
                    "getInitialApplication");
        }
        if (reflected != null) {
            applicationContext = reflected.getApplicationContext();
        }
        return applicationContext;
    }

    private static boolean isUserUnlocked(Context context) {
        UserManager userManager = context.getSystemService(UserManager.class);
        return userManager == null || userManager.isUserUnlocked();
    }
}
