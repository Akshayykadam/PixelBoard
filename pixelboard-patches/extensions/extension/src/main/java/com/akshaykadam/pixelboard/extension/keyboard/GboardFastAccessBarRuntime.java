/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.keyboard;

import java.util.List;

/**
 * Runtime helpers for preventing two-stage IME height bounces when Gboard's
 * Fast Access Emoji Row ({@code FastAccessBarExtension}) is enabled.
 */
public final class GboardFastAccessBarRuntime {
    static final String FAST_ACCESS_BAR_EXTENSION_CLASS =
            "com.google.android.apps.inputmethod.libs.search.fastaccessbar.FastAccessBarExtension";

    private GboardFastAccessBarRuntime() {
    }

    /**
     * Returns {@code true} when {@code extensionClass} represents Gboard's
     * {@code FastAccessBarExtension}.
     */
    public static boolean isFastAccessBarExtensionClass(Class<?> extensionClass) {
        return extensionClass != null
                && FAST_ACCESS_BAR_EXTENSION_CLASS.equals(extensionClass.getName());
    }

    /**
     * Picks the best synchronous seed list for cold-starting the Fast Access Emoji Row
     * {@code BindingRecyclerView} before its asynchronous SQLite frequency query completes.
     */
    public static List<?> selectColdStartSeed(List<?> cachedRecent, List<?> defaultEmojis) {
        if (cachedRecent != null && !cachedRecent.isEmpty()) {
            return cachedRecent;
        }
        if (defaultEmojis != null && !defaultEmojis.isEmpty()) {
            return defaultEmojis;
        }
        return null;
    }
}
