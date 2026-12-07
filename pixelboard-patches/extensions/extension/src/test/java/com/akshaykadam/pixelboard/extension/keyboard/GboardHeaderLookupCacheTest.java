package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;

public class GboardHeaderLookupCacheTest {

    @Before
    public void setUp() {
        GboardHeaderLookupCache.clearCacheForTests();
    }

    @After
    public void tearDown() {
        GboardHeaderLookupCache.clearCacheForTests();
    }

    @Test
    public void appResourceIdCheckRejectsFrameworkAndMissingIds() {
        assertFalse(GboardHeaderLookupCache.isAppResourceId(-1));
        assertFalse(GboardHeaderLookupCache.isAppResourceId(0));
        assertFalse(GboardHeaderLookupCache.isAppResourceId(42));
        assertFalse(GboardHeaderLookupCache.isAppResourceId(0x01020000));
        assertTrue(GboardHeaderLookupCache.isAppResourceId(0x7f0b0123));
    }

    @Test
    public void cacheStoresOnlyValidAppResourceIds() {
        GboardHeaderLookupCache.cacheResolvedId("key_pos_header_access_points_menu", 0x7f0b0555);
        assertEquals(0x7f0b0555, GboardHeaderLookupCache.getCachedId("key_pos_header_access_points_menu"));

        GboardHeaderLookupCache.cacheResolvedId("framework_id", 0x01020001);
        assertEquals(0, GboardHeaderLookupCache.getCachedId("framework_id"));

        GboardHeaderLookupCache.cacheResolvedId("missing_id", 0);
        assertEquals(0, GboardHeaderLookupCache.getCachedId("missing_id"));

        GboardHeaderLookupCache.cacheResolvedId(null, 0x7f0b0555);
        assertEquals(0, GboardHeaderLookupCache.getCachedId(null));
    }

    @Test
    public void lookupMethodsHandleNullArgumentsSafely() {
        assertNull(GboardHeaderLookupCache.findViewByIdName(null, "keyboard_header_view_holder"));
        assertNull(GboardHeaderLookupCache.findShownViewByIdName(null, "keyboard_header_view_holder"));
    }
}
