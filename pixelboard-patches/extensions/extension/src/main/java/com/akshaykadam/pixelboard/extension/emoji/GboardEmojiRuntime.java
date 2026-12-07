/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.emoji;

import android.content.Context;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardEmojiSettings;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Runtime support for restoring "Frequently used emojis" sorting in Gboard 18.8.3+,
 * where Google removed the {@code enable_frequent_emoji_recent_Tab} Phenotype flag
 * and made {@code EmojiSharesHistory} query only chronological recents.
 */
public final class GboardEmojiRuntime {
    static final String FREQUENT_EMOJI_SHARES_SQL =
            "SELECT emoji, SUM(shares) as total_shares, MAX(last_event_millis) as last_shared_timestamp "
                    + "FROM emoji_shares GROUP BY emoji "
                    + "ORDER BY total_shares DESC, last_shared_timestamp DESC LIMIT ?";

    private static final AtomicBoolean needsRecentCacheRefresh = new AtomicBoolean(false);

    private GboardEmojiRuntime() {
    }

    public static boolean resolveUseCache(boolean originalPresent) {
        return resolveUseCache(originalPresent, isFrequentEnabled());
    }

    static boolean resolveUseCache(boolean originalPresent, boolean frequentEnabled) {
        if (frequentEnabled) {
            needsRecentCacheRefresh.set(true);
            return false;
        }
        // When switching back to Recent, force one fresh chronological query so
        // the in-memory recency cache doesn't keep serving frequent-ordered entries.
        if (needsRecentCacheRefresh.compareAndSet(true, false)) {
            return false;
        }
        return originalPresent;
    }

    public static String resolveEmojiSharesQuery(String originalQuery) {
        return resolveEmojiSharesQuery(originalQuery, isFrequentEnabled());
    }

    static String resolveEmojiSharesQuery(String originalQuery, boolean frequentEnabled) {
        return frequentEnabled ? FREQUENT_EMOJI_SHARES_SQL : originalQuery;
    }

    public static String resolveCategoryTitle(String originalTitle) {
        Context ctx = GboardPatchesSettings.resolveApplicationContext();
        if (ctx != null && GboardEmojiSettings.isFrequentEmojisEnabled(ctx)) {
            try {
                String title = GboardSettingsText.get(ctx, R.string.gboard_patches_frequently_used_emojis_title);
                if (title != null && !title.isEmpty()) {
                    return title;
                }
            } catch (Throwable ignored) {
            }
        }
        return originalTitle;
    }

    private static boolean isFrequentEnabled() {
        Context ctx = GboardPatchesSettings.resolveApplicationContext();
        return ctx != null && GboardEmojiSettings.isFrequentEmojisEnabled(ctx);
    }

    static void resetForTesting() {
        needsRecentCacheRefresh.set(false);
    }
}
