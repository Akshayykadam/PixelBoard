/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.settings;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

/** Gboard flags and native preference for rounded (Belka) keycaps. */
public final class GboardRoundedKeysSettings {
    private static final String TAG = "GboardPatches";

    /** Gboard's internal preference key read at theme-application time. */
    static final String GBOARD_PREF_KEY_ENABLE_ROUNDED_KEYS =
            "enable_rounded_keys";

    // Phenotype flag names that gate the rounded key feature.
    // These are checked in the flag override hook at runtime.
    public static final String FLAG_BELKA_ROUNDED_KEYBOARD = "belka_rounded_keyboard";
    public static final String FLAG_BELKA_UI = "belka_ui";
    public static final String FLAG_BELKA_BACKGROUND = "belka_background";
    public static final String FLAG_MORE_PILL_KEYS = "more_pill_keys";
    public static final String FLAG_ENABLE_ROUNDED_KEY_BY_DEFAULT =
            "enable_rounded_key_by_default";
    public static final String FLAG_ENABLE_ROUNDED_KEYS =
            "enable_rounded_keys";

    private GboardRoundedKeysSettings() {
    }

    /**
     * Returns {@code true} if the given Phenotype flag name is one of the
     * Belka flags that must be forced to {@code true} for rounded keys.
     */
    public static boolean isRoundedKeyPhenotypeFlag(String flagName) {
        return FLAG_BELKA_ROUNDED_KEYBOARD.equals(flagName)
                || FLAG_BELKA_UI.equals(flagName)
                || FLAG_BELKA_BACKGROUND.equals(flagName)
                || FLAG_MORE_PILL_KEYS.equals(flagName)
                || FLAG_ENABLE_ROUNDED_KEY_BY_DEFAULT.equals(flagName)
                || FLAG_ENABLE_ROUNDED_KEYS.equals(flagName);
    }

    /**
     * Writes to Gboard's own default SharedPreferences to set the
     * {@code enable_rounded_keys} preference that Gboard reads at
     * theme-application time.
     *
     * <p>Since the PixelBoard extension runs inside the same Dalvik VM
     * as Gboard, it has full access to the host app's SharedPreferences.</p>
     *
     * @param context Application context
     * @param enabled {@code true} to enable rounded keys
     */
    public static void applyToGboardPreferences(Context context, boolean enabled) {
        if (context == null) {
            return;
        }
        try {
            // Gboard reads from its default SharedPreferences file.
            SharedPreferences gboardPrefs = context.getSharedPreferences(
                    context.getPackageName() + "_preferences",
                    Context.MODE_PRIVATE);
            if (enabled == gboardPrefs.getBoolean(GBOARD_PREF_KEY_ENABLE_ROUNDED_KEYS, false)) {
                return;
            }
            if (enabled) {
                gboardPrefs.edit()
                        .putBoolean(GBOARD_PREF_KEY_ENABLE_ROUNDED_KEYS, true)
                        .apply();
            } else {
                gboardPrefs.edit()
                        .remove(GBOARD_PREF_KEY_ENABLE_ROUNDED_KEYS)
                        .apply();
            }
            Log.w(TAG, "[rounded-keys] gboard-pref=" + enabled);
        } catch (Throwable throwable) {
            Log.w(TAG, "[rounded-keys] failed to apply to Gboard preferences",
                    throwable);
        }
    }
}
