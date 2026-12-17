package com.akshaykadam.pixelboard.extension.themes;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardCustomThemeManagerTest {
    @Test
    public void detectsThemeSurfaceAlphaInDefinitionsAndScopedRules() {
        assertTrue(isTranslucent("@def color_base #11223380;"));
        assertTrue(isTranslucent(".keyboard-header-area { background_color: #11223300; }"));
        assertTrue(isTranslucent("@def glass #11223399;\n"
                + ".keyboard-background { background_color: @glass; }"));
        assertTrue(isTranslucent("@def color_header @glass; @def glass #11223355;"));
    }

    @Test
    public void opaqueSurfacesAndTranslucentKeysKeepTheirBackdrop() {
        assertFalse(isTranslucent("@def color_base #112233ff;\n"
                + ".key { background_color: #11223333; }"));
        assertFalse(isTranslucent("/* .keyboard-background { background_color: #11223300; } */"));
        assertFalse(isTranslucent("@def color_base @glass; @def glass @color_base;"));
    }

    @Test
    public void importAndListingPreserveTranslucentThemeStyles() throws Exception {
        Context context = RuntimeEnvironment.getApplication();
        byte[] css = ("@def color_base #11223355;\n"
                + ".keyboard-background { background_color: @color_base; "
                + "background_corner_radius: 18dp; }").getBytes(StandardCharsets.UTF_8);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            zip.putNextEntry(new ZipEntry("glass.css"));
            zip.write(css);
        }
        GboardCustomThemeManager.ThemeItem imported =
                GboardCustomThemeManager.importFromBytes(context, "Glass.zip", bytes.toByteArray()).get(0);
        assertEquals(0x55112233, imported.bgColor);
        GboardCustomThemeManager.listInstalledThemeFiles(context);
        try (ZipFile zip = new ZipFile(new File(context.getFilesDir(), imported.fileName));
                InputStream stream = zip.getInputStream(zip.getEntry("glass.css"))) {
            assertArrayEquals(css, stream.readAllBytes());
        }
    }

    private static boolean isTranslucent(String css) {
        return GboardCustomThemeManager.hasTranslucentSurface(
                Map.of("theme.css", css.getBytes(StandardCharsets.UTF_8)));
    }
}
