package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

public class GboardFastAccessBarRuntimeTest {

    @Test
    public void recognizesOnlyFastAccessBarExtensionClassName() {
        assertFalse(GboardFastAccessBarRuntime.isFastAccessBarExtensionClass(null));
        assertFalse(GboardFastAccessBarRuntime.isFastAccessBarExtensionClass(String.class));
        assertEquals(
                "com.google.android.apps.inputmethod.libs.search.fastaccessbar.FastAccessBarExtension",
                GboardFastAccessBarRuntime.FAST_ACCESS_BAR_EXTENSION_CLASS);
    }

    @Test
    public void coldStartSeedPrefersCachedRecentOverDefaults() {
        List<String> cached = Arrays.asList("a", "b");
        List<String> defaults = Arrays.asList("x", "y");
        assertEquals(cached, GboardFastAccessBarRuntime.selectColdStartSeed(cached, defaults));
        assertEquals(defaults, GboardFastAccessBarRuntime.selectColdStartSeed(Collections.emptyList(), defaults));
        assertEquals(defaults, GboardFastAccessBarRuntime.selectColdStartSeed(null, defaults));
        assertNull(GboardFastAccessBarRuntime.selectColdStartSeed(null, Collections.emptyList()));
        assertTrue(GboardFastAccessBarRuntime.selectColdStartSeed(cached, null) == cached);
    }
}
