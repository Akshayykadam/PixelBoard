package com.akshaykadam.pixelboard.extension.ocr;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsActivity;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsFeatureRegistry;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsOrchestrator;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsTestHost;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardOcrSettingsFeatureTest {

    @Rule
    public final TemporaryFolder tempFolder = new TemporaryFolder();

    private Context context;
    private SharedPreferences preferences;

    @Before
    public void setUp() {
        context = RuntimeEnvironment.getApplication();
        GboardOcrSettings.preferences(context);
        preferences = GboardOcrSettings.preferences(context);
        Assert.assertNotNull(preferences);
        preferences.edit().clear().commit();
        GboardOcrModelManager.resetForTesting();
        GboardOcrRuntime.resetForTesting();
    }

    @After
    public void tearDown() {
        GboardOcrRuntime.resetForTesting();
        GboardOcrModelManager.resetForTesting();
    }

    @Test
    public void buildScreenBuildsFourExpectedSectionsAndHandlesNullContext() throws Exception {
        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_empty"),
                null);
        GboardOcrSettingsFeature feature = new GboardOcrSettingsFeature(null, modelManager);
        RecordingHost host = new RecordingHost(context);

        GboardPatchesSettingsContract.Screen screen = feature.buildScreen(host);
        Assert.assertEquals("Scan Text OCR", screen.getToolbarTitle());
        Assert.assertEquals("Scan Text OCR", screen.getHeaderTitle());
        Assert.assertEquals(
                GboardPatchesSettingsContract.RefreshScope.NONE,
                screen.getRefreshPolicy().getScope());

        List<GboardPatchesSettingsContract.Section> sections = screen.getSections();
        Assert.assertEquals(4, sections.size());
        Assert.assertEquals("Engine & Quick Switcher", sections.get(0).getTitle());
        Assert.assertEquals("Offline PP-OCRv5 Models", sections.get(1).getTitle());
        Assert.assertEquals("Google Cloud Vision API", sections.get(2).getTitle());
        Assert.assertEquals("OpenAI-compatible Vision API", sections.get(3).getTitle());

        GboardPatchesSettingsContract.Screen errorScreen =
                feature.buildScreen(new RecordingHost(null));
        Assert.assertTrue(errorScreen.getSections().isEmpty());
        Assert.assertEquals(1, errorScreen.getStatusBlocks().size());
    }

    @Test
    public void selectingModeViaChoiceDialogPersistsAndRefreshes() throws Exception {
        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_mode"),
                null);
        GboardOcrSettingsFeature feature = new GboardOcrSettingsFeature(context, modelManager);
        RecordingHost host = new RecordingHost(context);

        GboardPatchesSettingsContract.Screen screen = feature.buildScreen(host);
        GboardPatchesSettingsContract.SelectorRow modeRow =
                findSelectorRow(screen.getRows(), "OCR engine");
        Assert.assertNotNull(modeRow);
        Assert.assertEquals("Offline (PP-OCRv5 ONNX)", modeRow.getCurrentValue());

        modeRow.getAction().run();
        Assert.assertNotNull(host.choiceConsumer);
        Assert.assertEquals(OcrMode.OFFLINE_PPOCR.wireValue(), host.choiceCurrentValue);
        Assert.assertEquals(OcrMode.values().length, host.choiceValues.length);

        host.choiceConsumer.accept(OcrMode.CLOUD_OPENAI.wireValue());

        Assert.assertEquals(OcrMode.CLOUD_OPENAI, GboardOcrSettings.readMode(context));
        Assert.assertEquals(1, host.getRefreshCount());

        GboardPatchesSettingsContract.Screen updated = feature.buildScreen(host);
        GboardPatchesSettingsContract.SelectorRow updatedRow =
                findSelectorRow(updated.getRows(), "OCR engine");
        Assert.assertNotNull(updatedRow);
        Assert.assertEquals("OpenAI-compatible Vision API", updatedRow.getCurrentValue());
    }

    @Test
    public void selectingScriptViaChoiceDialogPersistsAndRefreshes() throws Exception {
        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_script"),
                null);
        GboardOcrSettingsFeature feature = new GboardOcrSettingsFeature(context, modelManager);
        RecordingHost host = new RecordingHost(context);

        GboardPatchesSettingsContract.Screen screen = feature.buildScreen(host);
        GboardPatchesSettingsContract.SelectorRow scriptRow =
                findSelectorRow(screen.getRows(), "Recognition script");
        Assert.assertNotNull(scriptRow);
        Assert.assertEquals("Auto (active keyboard language)", scriptRow.getCurrentValue());

        scriptRow.getAction().run();
        Assert.assertNotNull(host.choiceConsumer);
        Assert.assertEquals(OcrScript.AUTO.wireValue(), host.choiceCurrentValue);
        Assert.assertEquals(OcrScript.values().length, host.choiceValues.length);

        host.choiceConsumer.accept(OcrScript.CYRILLIC.wireValue());

        Assert.assertEquals(OcrScript.CYRILLIC, GboardOcrSettings.readOfflineScript(context));
        Assert.assertEquals(1, host.getRefreshCount());

        GboardPatchesSettingsContract.Screen updated = feature.buildScreen(host);
        GboardPatchesSettingsContract.SelectorRow updatedRow =
                findSelectorRow(updated.getRows(), "Recognition script");
        Assert.assertNotNull(updatedRow);
        Assert.assertEquals("Cyrillic (Russian, etc.)", updatedRow.getCurrentValue());
    }

    @Test
    public void editingCloudCredentialsPersistsRefreshesAndMasksApiKeys() throws Exception {
        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_cloud"),
                null);
        GboardOcrSettingsFeature feature = new GboardOcrSettingsFeature(context, modelManager);
        RecordingHost host = new RecordingHost(context);

        GboardPatchesSettingsContract.Screen initial = feature.buildScreen(host);

        GboardPatchesSettingsContract.CommandRow googleKeyRow =
                findCommandRow(initial.getRows(), "Google Cloud Vision API key");
        Assert.assertNotNull(googleKeyRow);
        Assert.assertEquals("Not configured", googleKeyRow.getSummary());
        googleKeyRow.getAction().run();
        Assert.assertEquals("", host.textInputInitialValue);
        host.textInputConsumer.accept("  AIzaSySecretKey1234  ");
        Assert.assertEquals("AIzaSySecretKey1234", GboardOcrSettings.readGoogleVisionApiKey(context));
        Assert.assertEquals(1, host.getRefreshCount());

        GboardPatchesSettingsContract.CommandRow openAiUrlRow =
                findCommandRow(initial.getRows(), "API base URL");
        Assert.assertNotNull(openAiUrlRow);
        Assert.assertEquals("https://api.openai.com/v1", openAiUrlRow.getSummary());
        openAiUrlRow.getAction().run();
        Assert.assertEquals("https://api.openai.com/v1", host.textInputInitialValue);
        host.textInputConsumer.accept("https://openrouter.ai/api/v1");
        Assert.assertEquals(
                "https://openrouter.ai/api/v1",
                GboardOcrSettings.readOpenAiBaseUrl(context));
        Assert.assertEquals(2, host.getRefreshCount());

        GboardPatchesSettingsContract.CommandRow openAiKeyRow =
                findCommandRow(initial.getRows(), "API key");
        Assert.assertNotNull(openAiKeyRow);
        Assert.assertEquals("Not configured", openAiKeyRow.getSummary());
        openAiKeyRow.getAction().run();
        Assert.assertEquals("", host.textInputInitialValue);
        host.textInputConsumer.accept("sk-super-secret-5678");
        Assert.assertEquals("sk-super-secret-5678", GboardOcrSettings.readOpenAiApiKey(context));
        Assert.assertEquals(3, host.getRefreshCount());

        GboardPatchesSettingsContract.CommandRow openAiModelRow =
                findCommandRow(initial.getRows(), "Vision model");
        Assert.assertNotNull(openAiModelRow);
        Assert.assertEquals("gpt-4o-mini", openAiModelRow.getSummary());
        openAiModelRow.getAction().run();
        Assert.assertEquals("gpt-4o-mini", host.textInputInitialValue);
        host.textInputConsumer.accept("gpt-4.1-mini");
        Assert.assertEquals("gpt-4.1-mini", GboardOcrSettings.readOpenAiModel(context));
        Assert.assertEquals(4, host.getRefreshCount());

        GboardPatchesSettingsContract.Screen updated = feature.buildScreen(host);
        GboardPatchesSettingsContract.CommandRow updatedGoogleKeyRow =
                findCommandRow(updated.getRows(), "Google Cloud Vision API key");
        GboardPatchesSettingsContract.CommandRow updatedOpenAiUrlRow =
                findCommandRow(updated.getRows(), "API base URL");
        GboardPatchesSettingsContract.CommandRow updatedOpenAiKeyRow =
                findCommandRow(updated.getRows(), "API key");
        GboardPatchesSettingsContract.CommandRow updatedOpenAiModelRow =
                findCommandRow(updated.getRows(), "Vision model");

        Assert.assertTrue(updatedGoogleKeyRow.getSummary().contains("••••1234"));
        Assert.assertFalse(updatedGoogleKeyRow.getSummary().contains("AIzaSySecretKey1234"));
        updatedGoogleKeyRow.getAction().run();
        Assert.assertFalse(host.textInputInitialValue.contains("AIzaSySecretKey1234"));

        Assert.assertEquals("https://openrouter.ai/api/v1", updatedOpenAiUrlRow.getSummary());

        Assert.assertTrue(updatedOpenAiKeyRow.getSummary().contains("••••5678"));
        Assert.assertFalse(updatedOpenAiKeyRow.getSummary().contains("sk-super-secret-5678"));
        updatedOpenAiKeyRow.getAction().run();
        Assert.assertFalse(host.textInputInitialValue.contains("sk-super-secret-5678"));

        Assert.assertEquals("gpt-4.1-mini", updatedOpenAiModelRow.getSummary());
    }

    @Test
    public void togglingCameraSwitcherPersistsBooleanAndRefreshes() throws Exception {
        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_camera"),
                null);
        GboardOcrSettingsFeature feature = new GboardOcrSettingsFeature(context, modelManager);
        RecordingHost host = new RecordingHost(context);

        GboardPatchesSettingsContract.Screen screen = feature.buildScreen(host);
        GboardPatchesSettingsContract.ToggleRow cameraRow =
                findToggleRow(screen.getRows(), "On-screen quick switcher");
        Assert.assertNotNull(cameraRow);
        Assert.assertTrue(cameraRow.isChecked());
        Assert.assertTrue(cameraRow.getSummary().toString().contains("OCR engines and scripts"));

        cameraRow.getToggleAction().accept(false);
        Assert.assertFalse(GboardOcrSettings.isCameraSwitcherEnabled(context));
        Assert.assertEquals(1, host.getRefreshCount());

        GboardPatchesSettingsContract.Screen updated = feature.buildScreen(host);
        GboardPatchesSettingsContract.ToggleRow updatedRow =
                findToggleRow(updated.getRows(), "On-screen quick switcher");
        Assert.assertNotNull(updatedRow);
        Assert.assertFalse(updatedRow.isChecked());
    }

    @Test
    public void autoScriptUsesActiveKeyboardLanguageForReadinessSizeAndDownload()
            throws Exception {
        byte[] detBytes = "det-model-payload".getBytes(StandardCharsets.UTF_8);
        byte[] cyrBytes = "cyr-model-payload".getBytes(StandardCharsets.UTF_8);
        byte[] cyrYml = "PostProcess:\n  character_dict:\n    - А\n".getBytes(StandardCharsets.UTF_8);
        byte[] enBytes = "en-model-payload".getBytes(StandardCharsets.UTF_8);
        byte[] enYml = "PostProcess:\n  character_dict:\n    - A\n".getBytes(StandardCharsets.UTF_8);

        final OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                OcrScript.DETECTOR.key,
                OcrScript.DETECTOR.repoId,
                detBytes.length,
                sha256Hex(detBytes),
                false);
        final OcrScript.ModelSpec cyrSpec = new OcrScript.ModelSpec(
                OcrScript.CYRILLIC.modelSpec().key,
                OcrScript.CYRILLIC.modelSpec().repoId,
                cyrBytes.length,
                sha256Hex(cyrBytes),
                true);
        final OcrScript.ModelSpec enSpec = new OcrScript.ModelSpec(
                OcrScript.EN.modelSpec().key,
                OcrScript.EN.modelSpec().repoId,
                enBytes.length,
                sha256Hex(enBytes),
                true);

        final Map<String, byte[]> payloads = new HashMap<String, byte[]>();
        payloads.put(detSpec.onnxUrl(), detBytes);
        payloads.put(cyrSpec.onnxUrl(), cyrBytes);
        payloads.put(cyrSpec.ymlUrl(), cyrYml);
        payloads.put(enSpec.onnxUrl(), enBytes);
        payloads.put(enSpec.ymlUrl(), enYml);

        final List<String> requestedUrls = new ArrayList<String>();
        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_auto_ru"),
                new GboardOcrModelManager.HttpFetcher() {
                    @Override
                    public void downloadTo(
                            String url,
                            OutputStream out,
                            GboardOcrModelManager.ProgressCallback progress) throws IOException {
                        synchronized (requestedUrls) {
                            requestedUrls.add(url);
                        }
                        byte[] data = payloads.get(url);
                        if (data == null) {
                            throw new IOException("Unexpected URL: " + url);
                        }
                        out.write(data);
                    }
                },
                new GboardOcrModelManager.SpecResolver() {
                    @Override
                    public OcrScript.ModelSpec detector() {
                        return detSpec;
                    }

                    @Override
                    public OcrScript.ModelSpec recognizer(OcrScript script) {
                        if (script == OcrScript.CYRILLIC) {
                            return cyrSpec;
                        }
                        if (script == OcrScript.EN) {
                            return enSpec;
                        }
                        return script.modelSpec();
                    }
                });

        Locale previousDefault = Locale.getDefault();
        try {
            Locale.setDefault(Locale.US);
            GboardOcrSettings.writeOfflineScript(context, OcrScript.AUTO);
            GboardOcrRuntime.onOcrExtensionOpen(
                    context,
                    new GboardOcrRuntimeTest.FakeImeDef("ru-RU"));

            GboardOcrSettingsFeature feature = new GboardOcrSettingsFeature(context, modelManager);
            RecordingHost host = new RecordingHost(context);

            GboardPatchesSettingsContract.Screen initial = feature.buildScreen(host);
            GboardPatchesSettingsContract.CommandRow downloadRow =
                    findCommandRow(initial.getRows(), "Download offline models");
            Assert.assertNotNull(downloadRow);
            String initialSummary = downloadRow.getSummary().toString();
            Assert.assertTrue(initialSummary.contains("Cyrillic"));
            Assert.assertTrue(initialSummary.contains("12.3 MB"));
            Assert.assertFalse(initialSummary.contains("English"));

            downloadRow.getAction().run();
            long deadline = System.currentTimeMillis() + 5000L;
            while ((modelManager.getDownloadState().downloading || host.getRefreshCount() == 0)
                    && System.currentTimeMillis() < deadline) {
                Thread.sleep(20L);
            }

            Assert.assertFalse(modelManager.getDownloadState().downloading);
            Assert.assertTrue(modelManager.isScriptReady(OcrScript.CYRILLIC));
            Assert.assertFalse(modelManager.isScriptReady(OcrScript.EN));
            Assert.assertTrue(requestedUrls.contains(cyrSpec.onnxUrl()));
            Assert.assertFalse(requestedUrls.contains(enSpec.onnxUrl()));

            GboardPatchesSettingsContract.Screen afterDownload = feature.buildScreen(host);
            GboardPatchesSettingsContract.CommandRow readyRow =
                    findCommandRow(afterDownload.getRows(), "Download offline models");
            Assert.assertNotNull(readyRow);
            Assert.assertEquals(
                    "Detector and Cyrillic (Russian, etc.) recognizer are installed and ready.",
                    readyRow.getSummary().toString());
        } finally {
            Locale.setDefault(previousDefault);
        }
    }

    @Test
    public void downloadNeededSummaryFormatsPerScriptBundleSizeAndRussianCopy() throws Exception {
        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_sizes"),
                null);
        GboardOcrSettingsFeature enFeature = new GboardOcrSettingsFeature(context, modelManager);
        RecordingHost enHost = new RecordingHost(context);

        GboardOcrSettings.writeOfflineScript(context, OcrScript.CJK);
        GboardPatchesSettingsContract.Screen cjkScreen = enFeature.buildScreen(enHost);
        GboardPatchesSettingsContract.CommandRow cjkRow =
                findCommandRow(cjkScreen.getRows(), "Download offline models");
        Assert.assertNotNull(cjkRow);
        Assert.assertTrue(cjkRow.getSummary().toString().contains("20.4 MB"));

        GboardOcrSettings.writeOfflineScript(context, OcrScript.KOREAN);
        GboardPatchesSettingsContract.Screen koreanScreen = enFeature.buildScreen(enHost);
        GboardPatchesSettingsContract.CommandRow koreanRow =
                findCommandRow(koreanScreen.getRows(), "Download offline models");
        Assert.assertNotNull(koreanRow);
        Assert.assertTrue(koreanRow.getSummary().toString().contains("17.4 MB"));

        Configuration ruConfig = new Configuration(context.getResources().getConfiguration());
        ruConfig.setLocale(new Locale("ru", "RU"));
        Context ruContext = context.createConfigurationContext(ruConfig);
        GboardOcrSettings.writeOfflineScript(context, OcrScript.CJK);

        GboardOcrSettingsFeature ruFeature = new GboardOcrSettingsFeature(ruContext, modelManager);
        GboardPatchesSettingsContract.Screen ruScreen =
                ruFeature.buildScreen(new RecordingHost(ruContext));
        Assert.assertEquals("Движок и быстрый переключатель", ruScreen.getSections().get(0).getTitle());
        GboardPatchesSettingsContract.ToggleRow ruToggle =
                findToggleRow(ruScreen.getRows(), "Быстрый переключатель на экране камеры");
        Assert.assertNotNull(ruToggle);
        Assert.assertFalse(ruToggle.getSummary().toString().contains("фронтальн"));
        GboardPatchesSettingsContract.CommandRow ruDownload =
                findCommandRow(ruScreen.getRows(), "Скачать офлайн-модели");
        Assert.assertNotNull(ruDownload);
        Assert.assertTrue(ruDownload.getSummary().toString().contains("20.4 МБ"));
    }

    @Test
    public void downloadInBackgroundUsesLiveStatusRefreshAndClearCacheDeletesFiles()
            throws Exception {
        byte[] detBytes = "det-model-payload".getBytes(StandardCharsets.UTF_8);
        byte[] cyrBytes = "cyr-model-payload".getBytes(StandardCharsets.UTF_8);
        byte[] cyrYml = "PostProcess:\n  character_dict:\n    - А\n".getBytes(StandardCharsets.UTF_8);

        final OcrScript.ModelSpec detSpec = new OcrScript.ModelSpec(
                OcrScript.DETECTOR.key,
                OcrScript.DETECTOR.repoId,
                detBytes.length,
                sha256Hex(detBytes),
                false);
        final OcrScript.ModelSpec cyrSpec = new OcrScript.ModelSpec(
                OcrScript.CYRILLIC.modelSpec().key,
                OcrScript.CYRILLIC.modelSpec().repoId,
                cyrBytes.length,
                sha256Hex(cyrBytes),
                true);

        final Map<String, byte[]> payloads = new HashMap<String, byte[]>();
        payloads.put(detSpec.onnxUrl(), detBytes);
        payloads.put(cyrSpec.onnxUrl(), cyrBytes);
        payloads.put(cyrSpec.ymlUrl(), cyrYml);

        final CountDownLatch downloadStarted = new CountDownLatch(1);
        final CountDownLatch allowFinish = new CountDownLatch(1);

        GboardOcrModelManager modelManager = new GboardOcrModelManager(
                tempFolder.newFolder("ocr_download"),
                new GboardOcrModelManager.HttpFetcher() {
                    @Override
                    public void downloadTo(
                            String url,
                            OutputStream out,
                            GboardOcrModelManager.ProgressCallback progress) throws IOException {
                        if (url.equals(detSpec.onnxUrl())) {
                            downloadStarted.countDown();
                            try {
                                allowFinish.await(5, TimeUnit.SECONDS);
                            } catch (InterruptedException e) {
                                Thread.currentThread().interrupt();
                                throw new IOException("Interrupted", e);
                            }
                        }
                        byte[] data = payloads.get(url);
                        if (data == null) {
                            throw new IOException("Unexpected URL: " + url);
                        }
                        if (progress != null) {
                            progress.onProgress("", 50);
                        }
                        out.write(data);
                        if (progress != null) {
                            progress.onProgress("", 100);
                        }
                    }
                },
                new GboardOcrModelManager.SpecResolver() {
                    @Override
                    public OcrScript.ModelSpec detector() {
                        return detSpec;
                    }

                    @Override
                    public OcrScript.ModelSpec recognizer(OcrScript script) {
                        return cyrSpec;
                    }
                });

        GboardOcrSettings.writeOfflineScript(context, OcrScript.CYRILLIC);
        GboardOcrSettingsFeature feature = new GboardOcrSettingsFeature(context, modelManager);
        RecordingHost host = new RecordingHost(context);

        GboardPatchesSettingsContract.Screen idleBefore = feature.buildScreen(host);
        GboardPatchesSettingsContract.CommandRow downloadRow =
                findCommandRow(idleBefore.getRows(), "Download offline models");
        Assert.assertNotNull(downloadRow);
        Assert.assertTrue(downloadRow.isEnabled());

        downloadRow.getAction().run();
        Assert.assertTrue(downloadStarted.await(5, TimeUnit.SECONDS));

        GboardPatchesSettingsContract.Screen whileDownloading = feature.buildScreen(host);
        Assert.assertEquals(
                GboardPatchesSettingsContract.RefreshScope.LIVE_STATUS_ONLY,
                whileDownloading.getRefreshPolicy().getScope());
        Assert.assertEquals(750L, whileDownloading.getRefreshPolicy().getIntervalMs());
        GboardPatchesSettingsContract.CommandRow activeRow =
                findCommandRow(whileDownloading.getRows(), "Downloading offline models…");
        Assert.assertNotNull(activeRow);
        Assert.assertFalse(activeRow.isEnabled());
        Assert.assertTrue(activeRow.isAnimating());

        allowFinish.countDown();
        long deadline = System.currentTimeMillis() + 5000L;
        while (modelManager.getDownloadState().downloading && System.currentTimeMillis() < deadline) {
            Thread.sleep(20L);
        }
        Assert.assertFalse(modelManager.getDownloadState().downloading);
        Assert.assertTrue(modelManager.getTotalCacheBytes() > 0L);

        GboardPatchesSettingsContract.Screen afterDownload = feature.buildScreen(host);
        Assert.assertEquals(
                GboardPatchesSettingsContract.RefreshScope.NONE,
                afterDownload.getRefreshPolicy().getScope());
        GboardPatchesSettingsContract.DangerRow clearRow =
                findDangerRow(afterDownload.getRows(), "Clear cached models");
        Assert.assertNotNull(clearRow);
        Assert.assertTrue(clearRow.isEnabled());

        int refreshesBeforeClear = host.getRefreshCount();
        clearRow.getAction().run();
        Assert.assertEquals(0L, modelManager.getTotalCacheBytes());
        Assert.assertEquals(refreshesBeforeClear + 1, host.getRefreshCount());
    }

    @Test
    public void ocrSettingsFeatureIsRegisteredInFeatureRegistry() {
        List<GboardPatchesSettingsContract.Feature> features =
                GboardPatchesSettingsFeatureRegistry.features(context);
        boolean found = false;
        for (GboardPatchesSettingsContract.Feature feature : features) {
            if (feature instanceof GboardOcrSettingsFeature) {
                found = true;
                break;
            }
        }
        Assert.assertTrue("Expected GboardOcrSettingsFeature in registry", found);
    }

    @Test
    public void rootScreenExposesOcrNavigationRowAndOpensOcrSettings() throws Exception {
        GboardOcrSettings.writeMode(context, OcrMode.OFFLINE_PPOCR);
        GboardOcrSettings.writeOfflineScript(context, OcrScript.CYRILLIC);

        GboardPatchesSettingsActivity activity = Robolectric.buildActivity(
                GboardPatchesSettingsActivity.class).setup().get();
        Method buildRootScreenMethod = GboardPatchesSettingsActivity.class
                .getDeclaredMethod("buildRootScreen");
        buildRootScreenMethod.setAccessible(true);
        GboardPatchesSettingsContract.Screen rootScreen =
                (GboardPatchesSettingsContract.Screen) buildRootScreenMethod.invoke(activity);

        Assert.assertNotNull(rootScreen);
        List<GboardPatchesSettingsContract.Section> sections = rootScreen.getSections();
        Assert.assertTrue(sections.size() >= 4);

        GboardPatchesSettingsContract.NavigationRow ocrRow = null;
        for (GboardPatchesSettingsContract.Row row : rootScreen.getRows()) {
            if (row instanceof GboardPatchesSettingsContract.NavigationRow navRow
                    && "Scan Text OCR".contentEquals(navRow.getTitle())) {
                ocrRow = navRow;
                break;
            }
        }
        Assert.assertNotNull("Expected Scan Text OCR entry in root settings screen", ocrRow);
        Assert.assertTrue(ocrRow.getSummary().toString().contains("Cyrillic (Russian, etc.)"));

        ocrRow.getAction().run();
        Field orchestratorField = GboardPatchesSettingsActivity.class
                .getDeclaredField("settingsOrchestrator");
        orchestratorField.setAccessible(true);
        @SuppressWarnings("unchecked")
        GboardPatchesSettingsOrchestrator<
                GboardPatchesSettingsContract.Feature,
                GboardPatchesSettingsContract.Intent> orchestrator =
                (GboardPatchesSettingsOrchestrator<
                        GboardPatchesSettingsContract.Feature,
                        GboardPatchesSettingsContract.Intent>) orchestratorField.get(activity);
        Assert.assertTrue(
                orchestrator.snapshot().getCurrent() instanceof GboardOcrSettingsFeature);
    }

    @Test
    public void buildDirectSettingsIntentTargetsOcrFeatureWithRussianCopy() {
        Intent intent = GboardOcrSettingsFeature.buildDirectSettingsIntent(context);
        Assert.assertNotNull(intent);
        Assert.assertEquals(
                GboardPatchesSettingsActivity.class.getName(),
                intent.getComponent().getClassName());
        ArrayList<String> navPath = intent.getStringArrayListExtra(
                GboardPatchesSettingsActivity.EXTRA_NAVIGATION_PATH);
        Assert.assertNotNull(navPath);
        Assert.assertEquals(1, navPath.size());
        Assert.assertEquals(GboardOcrSettingsFeature.class.getName(), navPath.get(0));
        Assert.assertTrue((intent.getFlags() & Intent.FLAG_ACTIVITY_NEW_TASK) != 0);

        GboardOcrSettings.writeMode(context, OcrMode.CLOUD_GOOGLE_VISION);
        GboardOcrSettingsFeature enFeature = new GboardOcrSettingsFeature(context);
        Assert.assertTrue(
                enFeature.buildRootSummary(context).contains("Not configured"));

        Configuration ruConfig = new Configuration(context.getResources().getConfiguration());
        ruConfig.setLocale(new Locale("ru", "RU"));
        Context ruContext = context.createConfigurationContext(ruConfig);
        GboardOcrSettings.writeMode(ruContext, OcrMode.OFFLINE_PPOCR);
        GboardOcrSettings.writeOfflineScript(ruContext, OcrScript.CYRILLIC);
        GboardOcrSettingsFeature ruFeature = new GboardOcrSettingsFeature(ruContext);
        Assert.assertTrue(
                ruFeature.buildRootSummary(ruContext).contains("Кириллица (русский и др.)"));
    }

    private static GboardPatchesSettingsContract.ToggleRow findToggleRow(
            List<GboardPatchesSettingsContract.Row> rows,
            String title) {
        for (GboardPatchesSettingsContract.Row row : rows) {
            if (row instanceof GboardPatchesSettingsContract.ToggleRow toggleRow
                    && title.contentEquals(toggleRow.getTitle())) {
                return toggleRow;
            }
        }
        return null;
    }

    private static GboardPatchesSettingsContract.SelectorRow findSelectorRow(
            List<GboardPatchesSettingsContract.Row> rows,
            String title) {
        for (GboardPatchesSettingsContract.Row row : rows) {
            if (row instanceof GboardPatchesSettingsContract.SelectorRow selectorRow
                    && title.contentEquals(selectorRow.getTitle())) {
                return selectorRow;
            }
        }
        return null;
    }

    private static GboardPatchesSettingsContract.CommandRow findCommandRow(
            List<GboardPatchesSettingsContract.Row> rows,
            String title) {
        for (GboardPatchesSettingsContract.Row row : rows) {
            if (row instanceof GboardPatchesSettingsContract.CommandRow commandRow
                    && !(row instanceof GboardPatchesSettingsContract.DangerRow)
                    && title.contentEquals(commandRow.getTitle())) {
                return commandRow;
            }
        }
        return null;
    }

    private static GboardPatchesSettingsContract.DangerRow findDangerRow(
            List<GboardPatchesSettingsContract.Row> rows,
            String title) {
        for (GboardPatchesSettingsContract.Row row : rows) {
            if (row instanceof GboardPatchesSettingsContract.DangerRow dangerRow
                    && title.contentEquals(dangerRow.getTitle())) {
                return dangerRow;
            }
        }
        return null;
    }

    private static String sha256Hex(byte[] data) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        byte[] hash = digest.digest(data);
        StringBuilder builder = new StringBuilder(hash.length * 2);
        for (byte b : hash) {
            builder.append(String.format(Locale.ROOT, "%02x", b & 0xFF));
        }
        return builder.toString();
    }

    private static final class RecordingHost extends GboardPatchesSettingsTestHost {
        private String[] choiceValues;
        private String choiceCurrentValue;
        private GboardPatchesSettingsContract.StringValueConsumer choiceConsumer;
        private String textInputInitialValue;
        private GboardPatchesSettingsContract.TextValueConsumer textInputConsumer;

        private RecordingHost(Context context) {
            super(context);
        }

        @Override
        public void showChoiceDialog(String title, String[] labels, String[] values,
                String currentValue, String customValue, Runnable customAction,
                GboardPatchesSettingsContract.StringValueConsumer valueConsumer) {
            this.choiceValues = values;
            this.choiceCurrentValue = currentValue;
            this.choiceConsumer = valueConsumer;
        }

        @Override
        public void showTextInputDialog(String title, String hint, String initialValue,
                GboardPatchesSettingsContract.TextValueConsumer consumer) {
            this.textInputInitialValue = initialValue;
            this.textInputConsumer = consumer;
        }
    }
}
