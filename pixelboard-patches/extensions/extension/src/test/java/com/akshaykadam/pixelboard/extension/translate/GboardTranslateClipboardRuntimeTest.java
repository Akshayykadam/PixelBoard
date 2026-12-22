package com.akshaykadam.pixelboard.extension.translate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.os.Looper;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.net.Uri;
import android.os.PersistableBundle;
import android.text.InputType;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardTranslateClipboardRuntimeTest {
    private static final class Keyboard {
        EditText editor;

        @SuppressWarnings("unused")
        void commit(CharSequence text) {
            throw new AssertionError("Unexpected insert");
        }
    }

    @Test
    public void openingTranslateLeavesUnmarkedClipAndManualTranslationAlone() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get();
        Keyboard keyboard = new Keyboard();
        keyboard.editor = new EditText(activity);
        activity.setContentView(keyboard.editor);
        keyboard.editor.setActivated(true);
        EditorInfo target = new EditorInfo();
        target.inputType = InputType.TYPE_CLASS_TEXT;
        activity.getSystemService(ClipboardManager.class)
                .setPrimaryClip(ClipData.newPlainText("sample", "unmarked"));
        GboardTranslateClipboardRuntime.setEditorInfo(keyboard, target);
        try {
            GboardTranslateClipboardRuntime.onOpen(keyboard, keyboard, "commit");
            Shadows.shadowOf(Looper.getMainLooper()).idle();
            assertTrue(keyboard.editor.isAttachedToWindow());
            assertEquals("", keyboard.editor.getText().toString());
            keyboard.editor.setText("manual");
            assertSame(keyboard, GboardTranslateClipboardRuntime.previewReceiver(keyboard, "manual"));
            assertSame(keyboard, GboardTranslateClipboardRuntime.commitReceiver(keyboard));
        } finally {
            GboardTranslateClipboardRuntime.onClose(keyboard);
            activity.finish();
        }
    }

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
