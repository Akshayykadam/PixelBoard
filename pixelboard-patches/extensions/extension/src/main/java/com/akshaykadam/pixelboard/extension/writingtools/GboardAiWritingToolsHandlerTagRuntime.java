package com.akshaykadam.pixelboard.extension.writingtools;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.UserManager;

/**
 * Restores Gboard server handler readiness tags in 18.8.3+ when AI Writing Tools runs
 * with the server backend instead of on-device/hybrid AICore provisioning.
 */
public final class GboardAiWritingToolsHandlerTagRuntime {

    static final int HANDLER_TYPE_UNSET = 1;
    static final int HANDLER_TYPE_IMAGEN_SERVER = 2;

    private static volatile Context applicationContext;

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

    static boolean shouldUseServerHandlerFallback() {
        return shouldUseServerHandlerFallback(resolveApplicationContext());
    }

    static boolean shouldUseServerHandlerFallback(Context context) {
        if (context == null || !isUserUnlocked(context)) {
            return false;
        }
        try {
            SharedPreferences preferences = context.getSharedPreferences(
                    GboardAiWritingToolsSettings.PREF_FILE,
                    Context.MODE_PRIVATE);
            if (!GboardAiWritingToolsSettings.readEnabled(preferences)) {
                return false;
            }
            String backendType = GboardAiWritingToolsSettings.readBackendType(preferences);
            return GboardAiWritingToolsSettings.BACKEND_GBOARD_SERVER.equals(backendType)
                    || !GboardAiWritingToolsDeviceSupport.isSupportedDevice();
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
