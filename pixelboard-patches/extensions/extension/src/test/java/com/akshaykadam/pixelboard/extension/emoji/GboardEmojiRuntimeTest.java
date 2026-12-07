package com.akshaykadam.pixelboard.extension.emoji;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;

public final class GboardEmojiRuntimeTest {

    private static final String RECENT_SQL =
            "SELECT emoji, MAX(last_event_millis) as last_shared_timestamp "
                    + "FROM emoji_shares GROUP BY emoji ORDER BY last_shared_timestamp DESC LIMIT ?";

    @Before
    public void setUp() {
        GboardEmojiRuntime.resetForTesting();
    }

    @Test
    public void recentModePreservesStockQueryAndCache() {
        Assert.assertEquals(RECENT_SQL, GboardEmojiRuntime.resolveEmojiSharesQuery(RECENT_SQL, false));
        Assert.assertTrue(GboardEmojiRuntime.resolveUseCache(true, false));
        Assert.assertFalse(GboardEmojiRuntime.resolveUseCache(false, false));
    }

    @Test
    public void frequentModeUsesTotalSharesQueryAndBypassesRecencyCache() {
        String resolved = GboardEmojiRuntime.resolveEmojiSharesQuery(RECENT_SQL, true);
        Assert.assertEquals(GboardEmojiRuntime.FREQUENT_EMOJI_SHARES_SQL, resolved);
        Assert.assertTrue(resolved.contains("SUM(shares) as total_shares"));
        Assert.assertTrue(resolved.contains("ORDER BY total_shares DESC, last_shared_timestamp DESC"));
        Assert.assertFalse(GboardEmojiRuntime.resolveUseCache(true, true));
    }

    @Test
    public void switchingBackToRecentForcesOneCacheRefreshThenResumesCaching() {
        Assert.assertFalse(GboardEmojiRuntime.resolveUseCache(true, true));
        // First read after disabling must bypass cache so frequent results aren't stuck in LruCache.
        Assert.assertFalse(GboardEmojiRuntime.resolveUseCache(true, false));
        // Subsequent reads can use cache normally again.
        Assert.assertTrue(GboardEmojiRuntime.resolveUseCache(true, false));
    }
}
