package com.akshaykadam.pixelboard.extension.ocr;

import android.content.Context;
import android.content.SharedPreferences;

import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardOcrSettingsTest {
    private Context context;
    private SharedPreferences preferences;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        context.getSharedPreferences(GboardOcrSettings.PREF_FILE, Context.MODE_PRIVATE)
                .edit().clear().commit();
        preferences = GboardOcrSettings.preferences(context);
        Assert.assertNotNull(preferences);
        preferences.edit().clear().commit();
    }

    @Test
    public void readsExpectedDefaultsOnEmptyStoreAndNullInputs() {
        Assert.assertEquals(OcrMode.OFFLINE_PPOCR, GboardOcrSettings.readMode(preferences));
        Assert.assertEquals(OcrScript.AUTO, GboardOcrSettings.readOfflineScript(preferences));
        Assert.assertTrue(GboardOcrSettings.isCameraSwitcherEnabled(preferences));
        Assert.assertEquals("", GboardOcrSettings.readGoogleVisionApiKey(preferences));
        Assert.assertEquals(
                "https://api.openai.com/v1",
                GboardOcrSettings.readOpenAiBaseUrl(preferences));
        Assert.assertEquals("", GboardOcrSettings.readOpenAiApiKey(preferences));
        Assert.assertEquals("gpt-4o-mini", GboardOcrSettings.readOpenAiModel(preferences));

        Assert.assertNull(GboardOcrSettings.preferences(null));
        Assert.assertEquals(
                OcrMode.OFFLINE_PPOCR,
                GboardOcrSettings.readMode((SharedPreferences) null));
        Assert.assertEquals(
                OcrMode.OFFLINE_PPOCR,
                GboardOcrSettings.readMode((Context) null));
        Assert.assertEquals(
                OcrScript.AUTO,
                GboardOcrSettings.readOfflineScript((SharedPreferences) null));
        Assert.assertTrue(GboardOcrSettings.isCameraSwitcherEnabled((SharedPreferences) null));
        Assert.assertEquals("", GboardOcrSettings.readGoogleVisionApiKey((SharedPreferences) null));
        Assert.assertEquals(
                "https://api.openai.com/v1",
                GboardOcrSettings.readOpenAiBaseUrl((SharedPreferences) null));
        Assert.assertEquals("", GboardOcrSettings.readOpenAiApiKey((SharedPreferences) null));
        Assert.assertEquals("gpt-4o-mini", GboardOcrSettings.readOpenAiModel((SharedPreferences) null));

        Assert.assertFalse(GboardOcrSettings.writeMode((SharedPreferences) null, OcrMode.CLOUD_OPENAI));
        Assert.assertFalse(GboardOcrSettings.writeMode((Context) null, OcrMode.CLOUD_OPENAI));
    }

    @Test
    public void roundTripsAllSettings() {
        Assert.assertTrue(GboardOcrSettings.writeMode(preferences, OcrMode.CLOUD_OPENAI));
        Assert.assertTrue(GboardOcrSettings.writeOfflineScript(preferences, OcrScript.CYRILLIC));
        Assert.assertTrue(GboardOcrSettings.writeCameraSwitcherEnabled(preferences, false));
        Assert.assertTrue(GboardOcrSettings.writeGoogleVisionApiKey(preferences, "AIzaSyTestKey1234"));
        Assert.assertTrue(GboardOcrSettings.writeOpenAiBaseUrl(
                preferences,
                "https://openrouter.ai/api/v1"));
        Assert.assertTrue(GboardOcrSettings.writeOpenAiApiKey(preferences, "sk-12345678"));
        Assert.assertTrue(GboardOcrSettings.writeOpenAiModel(preferences, "gpt-4.1-mini"));

        SharedPreferences reloaded = GboardOcrSettings.preferences(
                context.createDeviceProtectedStorageContext());
        Assert.assertEquals(OcrMode.CLOUD_OPENAI, GboardOcrSettings.readMode(reloaded));
        Assert.assertEquals(OcrMode.CLOUD_OPENAI, GboardOcrSettings.readMode(context));
        Assert.assertEquals(OcrScript.CYRILLIC, GboardOcrSettings.readOfflineScript(reloaded));
        Assert.assertFalse(GboardOcrSettings.isCameraSwitcherEnabled(reloaded));
        Assert.assertEquals("AIzaSyTestKey1234", GboardOcrSettings.readGoogleVisionApiKey(reloaded));
        Assert.assertEquals(
                "https://openrouter.ai/api/v1",
                GboardOcrSettings.readOpenAiBaseUrl(reloaded));
        Assert.assertEquals("sk-12345678", GboardOcrSettings.readOpenAiApiKey(reloaded));
        Assert.assertEquals("gpt-4.1-mini", GboardOcrSettings.readOpenAiModel(reloaded));
    }

    @Test
    public void sharesAndMigratesPreferencesBetweenCredentialAndDeviceProtectedContexts() {
        SharedPreferences legacyCe = context.getSharedPreferences(
                GboardOcrSettings.PREF_FILE,
                Context.MODE_PRIVATE);
        legacyCe.edit()
                .putString(GboardOcrSettings.PREF_KEY_MODE, OcrMode.CLOUD_GOOGLE_VISION.wireValue())
                .putString(GboardOcrSettings.PREF_KEY_OFFLINE_SCRIPT, OcrScript.CYRILLIC.wireValue())
                .commit();

        Context deContext = context.createDeviceProtectedStorageContext();
        Assert.assertEquals(
                OcrMode.CLOUD_GOOGLE_VISION,
                GboardOcrSettings.readMode(context));
        Assert.assertEquals(
                OcrScript.CYRILLIC,
                GboardOcrSettings.readOfflineScript(deContext));
    }

    @Test
    public void masksApiKeysWithoutExposingShortOrEmptyValues() {
        Assert.assertEquals("", GboardOcrSettings.maskApiKey(null));
        Assert.assertEquals("", GboardOcrSettings.maskApiKey(""));
        Assert.assertEquals("", GboardOcrSettings.maskApiKey("   "));
        Assert.assertEquals("••••", GboardOcrSettings.maskApiKey("abc"));
        Assert.assertEquals("••••", GboardOcrSettings.maskApiKey("1234"));
        Assert.assertEquals("••••5678", GboardOcrSettings.maskApiKey("sk-12345678"));
    }
}
