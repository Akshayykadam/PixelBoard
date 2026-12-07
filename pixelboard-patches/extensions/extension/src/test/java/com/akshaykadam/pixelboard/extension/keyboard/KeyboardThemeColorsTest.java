package com.akshaykadam.pixelboard.extension.keyboard;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class KeyboardThemeColorsTest {

    @Test
    public void deriveSurfaceAndMenuColorsStayInKeyboardBlueHue() {
        int keyboardBlue = 0xFF1565C0;
        int toolbarIcon = 0xFFA1C1E6;

        int pill = KeyboardThemeColors.deriveSurfaceColor(keyboardBlue, toolbarIcon, 0.16f);
        int card = KeyboardThemeColors.deriveMenuCardColor(keyboardBlue, toolbarIcon);

        int pillBlue = pill & 0xFF;
        int pillRed = (pill >>> 16) & 0xFF;
        assertTrue("Expected blue channel to dominate on blue keyboard theme", pillBlue > pillRed + 60);

        int cardBlue = card & 0xFF;
        int cardRed = (card >>> 16) & 0xFF;
        assertTrue("Expected menu card to remain in blue keyboard hue", cardBlue > cardRed + 70);
        assertTrue(KeyboardThemeColors.isDark(keyboardBlue));
    }

    @Test
    public void deriveMenuCardStaysBrightOnLightKeyboardTheme() {
        int lightBg = 0xFFEDF2FA;
        int darkIcon = 0xFF1F1F1F;

        int card = KeyboardThemeColors.deriveMenuCardColor(lightBg, darkIcon);
        assertFalse(KeyboardThemeColors.isDark(lightBg));
        assertTrue(((card >>> 16) & 0xFF) > 0xF0);
        assertEquals(0xFF1F1F1F, KeyboardThemeColors.ensureContrastingIcon(card, darkIcon));
    }

    @Test
    public void ensureContrastingIconPreservesLegibleAccentIconOrFixesLowContrast() {
        // White on Material Blue Enter key (~3.1:1) is legible and preserved.
        assertEquals(0xFFFFFFFF, KeyboardThemeColors.ensureContrastingIcon(0xFF2196F3, 0xFFFFFFFF));
        // Dark ink on pastel lavender is preserved.
        assertEquals(0xFF2A1450, KeyboardThemeColors.ensureContrastingIcon(0xFFD7C4FF, 0xFF2A1450));
        // Near-same color icon is replaced with crisp contrasting ink.
        int fixedOnMidBlue = KeyboardThemeColors.ensureContrastingIcon(0xFF2196F3, 0xFF1976D2);
        assertTrue(KeyboardThemeColors.contrastRatio(0xFF2196F3, fixedOnMidBlue) >= 4.5);
        int fixedOnDeepBlue = KeyboardThemeColors.ensureContrastingIcon(0xFF1565C0, 0xFF0D47A1);
        assertEquals(0xFFFFFFFF, fixedOnDeepBlue);
    }
}
