package com.akshaykadam.pixelboard.extension.translate;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Looper;
import android.os.PersistableBundle;
import android.text.InputType;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.PopupWindow;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettings;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.util.Locale;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.Shadows;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardTranslateClipboardRuntimeTest {
    @Test
    public void clipboardControlsFollowInterfaceLocaleWithEnglishFallback() {
        Context app = RuntimeEnvironment.getApplication();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        String[][] samples = {
                {"es-MX", "Usar portapapeles"},
                {"pt-BR", "Usar texto copiado"},
                {"id-ID", "Gunakan papan klip"},
                {"ar-EG", "استخدام الحافظة"},
                {"ja-JP", "貼り付け"},
                {"sv-SE", "Use clipboard"}
        };
        for (String[] sample : samples) {
            config.setLocale(Locale.forLanguageTag(sample[0]));
            Context localized = app.createConfigurationContext(config);
            assertEquals(sample[0], sample[1], GboardSettingsText.get(localized,
                    R.string.gboard_patches_translate_clipboard_use_latest));
        }
    }

    private static final class Keyboard {
        EditText editor;
        CharSequence inserted;

        private void commit(CharSequence text) {
            inserted = text;
        }

        void open() {
            EditorInfo info = new EditorInfo();
            info.inputType = InputType.TYPE_CLASS_TEXT;
            GboardTranslateClipboardRuntime.setEditorInfo(this, info);
            GboardTranslateClipboardRuntime.onOpen(this, this, "commit");
            Shadows.shadowOf(Looper.getMainLooper()).idle();
        }
    }

    @Test
    public void clipboardPanelRequiresOptInAndExplicitPasteAndInsert() {
        try (var controller = Robolectric.buildActivity(Activity.class).setup()) {
            Activity activity = controller.get();
            Keyboard keyboard = new Keyboard();
            keyboard.editor = new EditText(activity);
            activity.setContentView(keyboard.editor);
            keyboard.editor.setActivated(true);
            ClipboardManager clipboard = activity.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText("sample", "old"));
            SharedPreferences prefs = GboardPatchesSettings.preferences(activity);

            keyboard.open();
            assertEquals("", keyboard.editor.getText().toString());
            assertSame(keyboard, GboardTranslateClipboardRuntime.commitReceiver(keyboard));
            assertNull(Shadows.shadowOf(activity.getApplication()).getLatestPopupWindow());

            prefs.edit().putBoolean(GboardPatchesSettings.PREF_KEY_TRANSLATE_CLIPBOARD, true).apply();
            keyboard.open();
            assertEquals("", keyboard.editor.getText().toString());
            PopupWindow popup = Shadows.shadowOf(activity.getApplication()).getLatestPopupWindow();
            ViewGroup panel = (ViewGroup) popup.getContentView();
            ViewGroup actions = (ViewGroup) panel.getChildAt(1);
            assertFalse(actions.getChildAt(1).isEnabled());
            clipboard.setPrimaryClip(ClipData.newPlainText("sample", "new"));
            actions.getChildAt(0).performClick();
            assertEquals("new", keyboard.editor.getText().toString());
            assertNull(GboardTranslateClipboardRuntime.previewReceiver(keyboard, "novo"));
            assertNull(GboardTranslateClipboardRuntime.commitReceiver(keyboard));
            assertNull(keyboard.inserted);
            assertTrue(actions.getChildAt(1).isEnabled());
            actions.getChildAt(1).performClick();
            assertEquals("novo", keyboard.inserted);
            assertEquals("", keyboard.editor.getText().toString());

            GboardTranslateClipboardRuntime.onClose(keyboard);
            prefs.edit().putBoolean(GboardPatchesSettings.PREF_KEY_TRANSLATE_CLIPBOARD, false).apply();
            keyboard.open();
            assertFalse(popup.isShowing());
            assertSame(keyboard, GboardTranslateClipboardRuntime.previewReceiver(keyboard, "test"));
            assertSame(keyboard, GboardTranslateClipboardRuntime.commitReceiver(keyboard));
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
