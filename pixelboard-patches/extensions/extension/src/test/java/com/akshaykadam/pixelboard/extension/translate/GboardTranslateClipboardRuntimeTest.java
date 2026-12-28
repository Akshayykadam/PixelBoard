package com.akshaykadam.pixelboard.extension.translate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.net.Uri;
import android.os.Looper;
import android.os.PersistableBundle;
import android.text.InputType;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.Robolectric;
import org.robolectric.annotation.Config;

import static org.robolectric.Shadows.shadowOf;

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

    @Test
    public void defaultsToStockAndOptInDoesNotPrefillTheClipboard() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            EditText field = new EditText(activity);
            activity.setContentView(field);
            field.setActivated(true);
            activity.getSystemService(ClipboardManager.class)
                    .setPrimaryClip(ClipData.newPlainText("fixture", "already copied"));
            ClassWithEditor keyboard = new ClassWithEditor(field);
            EditorInfo editorInfo = new EditorInfo();
            editorInfo.inputType = InputType.TYPE_CLASS_TEXT;
            GboardTranslateClipboardRuntime.setEditorInfo(keyboard, editorInfo);
            FakeTranslateExtension extension = new FakeTranslateExtension();
            var preferences = GboardPatchesSettings.preferences(activity);

            GboardTranslateClipboardRuntime.onOpen(extension, keyboard, "commit");
            shadowOf(Looper.getMainLooper()).idle();
            assertEquals("", field.getText().toString());
            assertSame(extension, GboardTranslateClipboardRuntime.previewReceiver(extension, "result"));

            preferences.edit().putBoolean(GboardTranslateClipboardRuntime.PREF_KEY_PREVIEW_ENABLED, true)
                    .commit();
            try {
                GboardTranslateClipboardRuntime.onOpen(extension, keyboard, "commit");
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals("", field.getText().toString());
                assertNull(GboardTranslateClipboardRuntime.commitReceiver(extension));
                field.setText("typed input");
                GboardTranslateClipboardRuntime.onOpen(extension, keyboard, "commit");
                shadowOf(Looper.getMainLooper()).idle();
                assertEquals("typed input", field.getText().toString());
            } finally {
                GboardTranslateClipboardRuntime.onClose(keyboard);
                preferences.edit().remove(GboardTranslateClipboardRuntime.PREF_KEY_PREVIEW_ENABLED)
                        .commit();
            }
        }
    }

    private static final class ClassWithEditor {
        final EditText field;

        ClassWithEditor(EditText field) {
            this.field = field;
        }
    }

    private static final class FakeTranslateExtension {
        @SuppressWarnings("unused")
        private void commit(CharSequence text) {
        }
    }
}
