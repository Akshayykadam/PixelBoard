package com.akshaykadam.pixelboard.extension.translate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.content.ClipData;
import android.net.Uri;
import android.os.PersistableBundle;
import android.text.InputType;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardTranslateClipboardRuntimeTest {
    @Test
    public void acceptsPlainTextAndPreservesItsSpacing() {
        assertEquals("  नमस्कार  ",
                GboardTranslateClipboardRuntime.plainText(ClipData.newPlainText("sample", "  नमस्कार  ")));
        assertNull(GboardTranslateClipboardRuntime.plainText(ClipData.newPlainText("empty", "\n ")));
        assertNull(GboardTranslateClipboardRuntime.plainText(null));
    }

    @Test
    public void ignoresSensitiveAndNonTextClips() {
        ClipData sensitive = ClipData.newPlainText("sample", "secret");
        PersistableBundle extras = new PersistableBundle();
        extras.putBoolean("android.content.extra.IS_SENSITIVE", true);
        sensitive.getDescription().setExtras(extras);
        assertNull(GboardTranslateClipboardRuntime.plainText(sensitive));
        assertNull(GboardTranslateClipboardRuntime.plainText(
                ClipData.newRawUri("file", Uri.parse("content://fixture/image"))));
    }

    @Test
    public void ignoresPasswordEditors() {
        assertTrue(GboardTranslateClipboardRuntime.allowsClipboard(InputType.TYPE_CLASS_TEXT));
        assertFalse(GboardTranslateClipboardRuntime.allowsClipboard(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD));
        assertFalse(GboardTranslateClipboardRuntime.allowsClipboard(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD));
        assertFalse(GboardTranslateClipboardRuntime.allowsClipboard(
                InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD));
        assertFalse(GboardTranslateClipboardRuntime.allowsClipboard(
                InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_VARIATION_PASSWORD));
    }

    @Test
    public void leavesStockTranslationAloneOutsideClipboardMode() {
        Object stock = new Object();
        assertSame(stock, GboardTranslateClipboardRuntime.previewReceiver(stock, "example"));
        assertSame(stock, GboardTranslateClipboardRuntime.commitReceiver(stock));
    }
}
