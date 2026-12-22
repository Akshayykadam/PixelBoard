package com.akshaykadam.pixelboard.extension.ocr;

import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsActivity;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

/**
 * PixelBoard settings screen for multilingual OCR engine routing, offline PP-OCRv5 models,
 * the on-screen OCR quick switcher, and cloud Vision API credentials.
 */
public final class GboardOcrSettingsFeature implements GboardPatchesSettingsContract.Feature {
    private static final String TAG = "PixelBoard";
    private static final long DOWNLOAD_REFRESH_INTERVAL_MS = 750L;

    private final GboardOcrModelManager modelManagerOverride;
    private final String headerBadge;
    private final String entryTitle;
    private final String entrySummary;
    private final String headerSummary;
    private final String errorTitle;
    private final String errorSummary;

    private final String sectionEngine;
    private final String modeTitle;
    private final String modeSummary;
    private final String modeDialogTitle;
    private final String[] modeLabels;
    private final String[] modeValues;
    private final String cameraSwitcherTitle;
    private final String cameraSwitcherSummary;

    private final String sectionOfflineModels;
    private final String scriptTitle;
    private final String scriptSummary;
    private final String scriptDialogTitle;
    private final String[] scriptLabels;
    private final String[] scriptValues;
    private final String modelDetectorLabel;
    private final String downloadTitle;
    private final String downloadInProgressTitle;
    private final String cacheStatusTitle;
    private final String cacheStatusEmpty;
    private final String cacheDetectorReady;
    private final String cacheDetectorMissing;
    private final String cacheScriptsNone;
    private final String clearCacheTitle;
    private final String clearCacheConfirmTitle;
    private final String clearCacheConfirmMessage;

    private final String sectionGoogleVision;
    private final String googleKeyTitle;
    private final String googleKeyHint;
    private final String keyNotSet;

    private final String sectionOpenAi;
    private final String openAiBaseUrlTitle;
    private final String openAiBaseUrlHint;
    private final String openAiKeyTitle;
    private final String openAiKeyHint;
    private final String openAiModelTitle;
    private final String openAiModelHint;

    public GboardOcrSettingsFeature(Context context) {
        this(context, null);
    }

    GboardOcrSettingsFeature(Context context, GboardOcrModelManager modelManagerOverride) {
        this.modelManagerOverride = modelManagerOverride;
        headerBadge = GboardSettingsText.get(context, R.string.gboard_patches_header_badge);
        entryTitle = GboardSettingsText.get(context, R.string.gboard_patches_ocr_title);
        entrySummary = GboardSettingsText.get(context, R.string.gboard_patches_ocr_summary);
        headerSummary = GboardSettingsText.get(context, R.string.gboard_patches_ocr_header_summary);
        errorTitle = GboardSettingsText.get(context, R.string.gboard_patches_ocr_error_title);
        errorSummary = GboardSettingsText.get(context, R.string.gboard_patches_ocr_error_summary);

        sectionEngine = GboardSettingsText.get(context, R.string.gboard_patches_ocr_section_engine);
        modeTitle = GboardSettingsText.get(context, R.string.gboard_patches_ocr_mode_title);
        modeSummary = GboardSettingsText.get(context, R.string.gboard_patches_ocr_mode_summary);
        modeDialogTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_mode_dialog_title);

        OcrMode[] modes = OcrMode.values();
        modeLabels = new String[modes.length];
        modeValues = new String[modes.length];
        for (int i = 0; i < modes.length; i++) {
            modeValues[i] = modes[i].wireValue();
            modeLabels[i] = GboardSettingsText.get(context, modeLabelResId(modes[i]));
        }

        cameraSwitcherTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_camera_switcher_title);
        cameraSwitcherSummary = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_camera_switcher_summary);

        sectionOfflineModels = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_section_offline_models);
        scriptTitle = GboardSettingsText.get(context, R.string.gboard_patches_ocr_script_title);
        scriptSummary = GboardSettingsText.get(context, R.string.gboard_patches_ocr_script_summary);
        scriptDialogTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_script_dialog_title);

        OcrScript[] scripts = OcrScript.values();
        scriptLabels = new String[scripts.length];
        scriptValues = new String[scripts.length];
        for (int i = 0; i < scripts.length; i++) {
            scriptValues[i] = scripts[i].wireValue();
            scriptLabels[i] = GboardSettingsText.get(context, scriptLabelResId(scripts[i]));
        }

        modelDetectorLabel = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_model_detector);
        downloadTitle = GboardSettingsText.get(context, R.string.gboard_patches_ocr_download_title);
        downloadInProgressTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_download_in_progress_title);
        cacheStatusTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_cache_status_title);
        cacheStatusEmpty = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_cache_status_empty);
        cacheDetectorReady = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_cache_detector_ready);
        cacheDetectorMissing = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_cache_detector_missing);
        cacheScriptsNone = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_cache_scripts_none);
        clearCacheTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_clear_cache_title);
        clearCacheConfirmTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_clear_cache_confirm_title);
        clearCacheConfirmMessage = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_clear_cache_confirm_message);

        sectionGoogleVision = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_section_google_vision);
        googleKeyTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_google_key_title);
        googleKeyHint = GboardSettingsText.get(context, R.string.gboard_patches_ocr_google_key_hint);
        keyNotSet = GboardSettingsText.get(context, R.string.gboard_patches_ocr_key_not_set);

        sectionOpenAi = GboardSettingsText.get(context, R.string.gboard_patches_ocr_section_openai);
        openAiBaseUrlTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_openai_base_url_title);
        openAiBaseUrlHint = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_openai_base_url_hint);
        openAiKeyTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_openai_key_title);
        openAiKeyHint = GboardSettingsText.get(context, R.string.gboard_patches_ocr_openai_key_hint);
        openAiModelTitle = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_openai_model_title);
        openAiModelHint = GboardSettingsText.get(
                context,
                R.string.gboard_patches_ocr_openai_model_hint);
    }

    @Override
    public String getEntryTitle() {
        return entryTitle;
    }

    @Override
    public String getEntrySummary() {
        return entrySummary;
    }

    public String buildRootSummary(Context context) {
        if (context == null) {
            return entrySummary;
        }
        SharedPreferences preferences = GboardOcrSettings.preferences(context);
        OcrMode currentMode = GboardOcrSettings.readMode(preferences);
        String modeLabel = labelForMode(currentMode);
        if (currentMode == OcrMode.OFFLINE_PPOCR) {
            OcrScript currentScript = GboardOcrSettings.readOfflineScript(preferences);
            OcrScript effectiveScript = currentScript == OcrScript.AUTO
                    ? GboardOcrRuntime.resolveEffectiveScript(context)
                    : currentScript;
            String scriptSummaryText = currentScript == OcrScript.AUTO
                    ? labelForScript(OcrScript.AUTO) + " -> " + labelForScript(effectiveScript)
                    : labelForScript(effectiveScript);
            boolean ready = resolveModelManager(context).isScriptReady(effectiveScript);
            String stateLabel = ready ? cacheDetectorReady : cacheDetectorMissing;
            return modeLabel + " \u00b7 " + scriptSummaryText + " (" + stateLabel + ")";
        }
        if (currentMode == OcrMode.CLOUD_GOOGLE_VISION) {
            String key = GboardOcrSettings.readGoogleVisionApiKey(preferences);
            return modeLabel + " \u00b7 " + formatMaskedKeySummary(context, key);
        }
        if (currentMode == OcrMode.CLOUD_OPENAI) {
            String model = GboardOcrSettings.readOpenAiModel(preferences);
            return modeLabel + " \u00b7 " + model;
        }
        return modeLabel;
    }

    public static Intent buildDirectSettingsIntent(Context context) {
        if (context == null) {
            return null;
        }
        Intent intent = new Intent(context, GboardPatchesSettingsActivity.class);
        intent.putStringArrayListExtra(
                GboardPatchesSettingsActivity.EXTRA_NAVIGATION_PATH,
                new ArrayList<String>(Collections.singletonList(
                        GboardOcrSettingsFeature.class.getName())));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK
                | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return intent;
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        try {
            Context context = host != null ? host.getContext() : null;
            if (context == null) {
                return buildErrorScreen();
            }

            SharedPreferences preferences = GboardOcrSettings.preferences(context);
            GboardOcrModelManager modelManager = resolveModelManager(context);

            OcrMode currentMode = GboardOcrSettings.readMode(preferences);
            OcrScript currentScript = GboardOcrSettings.readOfflineScript(preferences);
            boolean cameraSwitcherEnabled = GboardOcrSettings.isCameraSwitcherEnabled(preferences);
            String googleVisionKey = GboardOcrSettings.readGoogleVisionApiKey(preferences);
            String openAiBaseUrl = GboardOcrSettings.readOpenAiBaseUrl(preferences);
            String openAiKey = GboardOcrSettings.readOpenAiApiKey(preferences);
            String openAiModel = GboardOcrSettings.readOpenAiModel(preferences);

            GboardOcrModelManager.DownloadState downloadState = modelManager.getDownloadState();

            List<GboardPatchesSettingsContract.Row> engineRows = buildEngineRows(
                    host,
                    preferences,
                    currentMode,
                    cameraSwitcherEnabled);
            List<GboardPatchesSettingsContract.Row> offlineModelRows = buildOfflineModelRows(
                    host,
                    context,
                    preferences,
                    modelManager,
                    currentScript,
                    downloadState);
            List<GboardPatchesSettingsContract.Row> googleVisionRows = buildGoogleVisionRows(
                    host,
                    context,
                    preferences,
                    googleVisionKey);
            List<GboardPatchesSettingsContract.Row> openAiRows = buildOpenAiRows(
                    host,
                    context,
                    preferences,
                    openAiBaseUrl,
                    openAiKey,
                    openAiModel);

            GboardPatchesSettingsContract.RefreshPolicy refreshPolicy = downloadState.downloading
                    ? GboardPatchesSettingsContract.RefreshPolicy.liveStatusOnly(
                            DOWNLOAD_REFRESH_INTERVAL_MS)
                    : GboardPatchesSettingsContract.RefreshPolicy.none();

            return new GboardPatchesSettingsContract.Screen(
                    entryTitle,
                    headerBadge,
                    entryTitle,
                    headerSummary,
                    Collections.emptyList(),
                    Arrays.asList(
                            new GboardPatchesSettingsContract.Section(
                                    sectionEngine,
                                    engineRows),
                            new GboardPatchesSettingsContract.Section(
                                    sectionOfflineModels,
                                    offlineModelRows),
                            new GboardPatchesSettingsContract.Section(
                                    sectionGoogleVision,
                                    googleVisionRows),
                            new GboardPatchesSettingsContract.Section(
                                    sectionOpenAi,
                                    openAiRows)),
                    refreshPolicy,
                    GboardPatchesSettingsContract.PanelStyle.FLAT);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to render OCR settings screen", throwable);
            return buildErrorScreen();
        }
    }

    private List<GboardPatchesSettingsContract.Row> buildEngineRows(
            GboardPatchesSettingsContract.FeatureHost host,
            SharedPreferences preferences,
            OcrMode currentMode,
            boolean cameraSwitcherEnabled) {
        List<GboardPatchesSettingsContract.Row> rows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        rows.add(new GboardPatchesSettingsContract.SelectorRow(
                modeTitle,
                modeSummary,
                labelForMode(currentMode),
                true,
                () -> showModeDialog(host, preferences, currentMode)));
        rows.add(new GboardPatchesSettingsContract.ToggleRow(
                cameraSwitcherTitle,
                cameraSwitcherSummary,
                true,
                cameraSwitcherEnabled,
                value -> {
                    GboardOcrSettings.writeCameraSwitcherEnabled(preferences, value);
                    GboardPatchesSettingsContract.refresh(host);
                }));
        return rows;
    }

    private List<GboardPatchesSettingsContract.Row> buildOfflineModelRows(
            GboardPatchesSettingsContract.FeatureHost host,
            Context context,
            SharedPreferences preferences,
            GboardOcrModelManager modelManager,
            OcrScript currentScript,
            GboardOcrModelManager.DownloadState downloadState) {
        List<GboardPatchesSettingsContract.Row> rows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        rows.add(new GboardPatchesSettingsContract.SelectorRow(
                scriptTitle,
                scriptSummary,
                labelForScript(currentScript),
                true,
                () -> showScriptDialog(host, preferences, currentScript)));

        final OcrScript effectiveScript = currentScript == OcrScript.AUTO
                ? GboardOcrRuntime.resolveEffectiveScript(context)
                : currentScript;
        String effectiveScriptLabel = labelForScript(effectiveScript);

        if (downloadState.downloading) {
            String activeLabel = formatActiveDownloadKey(downloadState.activeKey);
            String progressSummary = GboardSettingsText.format(
                    context,
                    R.string.gboard_patches_ocr_download_in_progress_summary,
                    activeLabel,
                    Integer.valueOf(downloadState.percent));
            rows.add(new GboardPatchesSettingsContract.CommandRow(
                    downloadInProgressTitle,
                    progressSummary,
                    false,
                    () -> {},
                    null,
                    null,
                    true));
        } else {
            String downloadSummary;
            if (!downloadState.lastError.isEmpty()) {
                downloadSummary = GboardSettingsText.format(
                        context,
                        R.string.gboard_patches_ocr_download_error_summary,
                        downloadState.lastError,
                        effectiveScriptLabel);
            } else if (modelManager.isScriptReady(effectiveScript)) {
                downloadSummary = GboardSettingsText.format(
                        context,
                        R.string.gboard_patches_ocr_download_ready_summary,
                        effectiveScriptLabel);
            } else {
                downloadSummary = GboardSettingsText.format(
                        context,
                        R.string.gboard_patches_ocr_download_needed_summary,
                        effectiveScriptLabel,
                        Double.valueOf(expectedBundleMegabytes(effectiveScript)));
            }
            rows.add(new GboardPatchesSettingsContract.CommandRow(
                    downloadTitle,
                    downloadSummary,
                    true,
                    () -> modelManager.downloadInBackground(
                            effectiveScript,
                            () -> GboardPatchesSettingsContract.refresh(host))));
        }

        long totalCacheBytes = modelManager.getTotalCacheBytes();
        boolean detectorReady = modelManager.isDetectorReady();
        List<OcrScript> installedScripts = modelManager.getInstalledScripts();
        String cacheSummary;
        if (totalCacheBytes <= 0L && !detectorReady && installedScripts.isEmpty()) {
            cacheSummary = cacheStatusEmpty;
        } else {
            String detectorText = detectorReady ? cacheDetectorReady : cacheDetectorMissing;
            String scriptsText = formatInstalledScripts(installedScripts);
            cacheSummary = GboardSettingsText.format(
                    context,
                    R.string.gboard_patches_ocr_cache_status_summary,
                    detectorText,
                    scriptsText,
                    formatBytes(totalCacheBytes));
        }
        rows.add(new GboardPatchesSettingsContract.DetailRow(
                cacheStatusTitle,
                cacheSummary,
                true));

        rows.add(new GboardPatchesSettingsContract.DangerRow(
                clearCacheTitle,
                GboardSettingsText.format(
                        context,
                        R.string.gboard_patches_ocr_clear_cache_summary,
                        formatBytes(totalCacheBytes)),
                !downloadState.downloading && totalCacheBytes > 0L,
                () -> {
                    modelManager.clearAllModels();
                    GboardPatchesSettingsContract.refresh(host);
                },
                clearCacheConfirmTitle,
                clearCacheConfirmMessage));

        return rows;
    }

    private List<GboardPatchesSettingsContract.Row> buildGoogleVisionRows(
            GboardPatchesSettingsContract.FeatureHost host,
            Context context,
            SharedPreferences preferences,
            String googleVisionKey) {
        List<GboardPatchesSettingsContract.Row> rows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        rows.add(new GboardPatchesSettingsContract.CommandRow(
                googleKeyTitle,
                formatMaskedKeySummary(context, googleVisionKey),
                true,
                () -> GboardPatchesSettingsContract.showTextInputDialog(
                        host,
                        googleKeyTitle,
                        googleKeyHint,
                        "",
                        value -> {
                            GboardOcrSettings.writeGoogleVisionApiKey(preferences, value);
                            GboardPatchesSettingsContract.refresh(host);
                        })));
        return rows;
    }

    private List<GboardPatchesSettingsContract.Row> buildOpenAiRows(
            GboardPatchesSettingsContract.FeatureHost host,
            Context context,
            SharedPreferences preferences,
            String openAiBaseUrl,
            String openAiKey,
            String openAiModel) {
        List<GboardPatchesSettingsContract.Row> rows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        rows.add(new GboardPatchesSettingsContract.CommandRow(
                openAiBaseUrlTitle,
                openAiBaseUrl,
                true,
                () -> GboardPatchesSettingsContract.showTextInputDialog(
                        host,
                        openAiBaseUrlTitle,
                        openAiBaseUrlHint,
                        openAiBaseUrl,
                        value -> {
                            GboardOcrSettings.writeOpenAiBaseUrl(preferences, value);
                            GboardPatchesSettingsContract.refresh(host);
                        })));
        rows.add(new GboardPatchesSettingsContract.CommandRow(
                openAiKeyTitle,
                formatMaskedKeySummary(context, openAiKey),
                true,
                () -> GboardPatchesSettingsContract.showTextInputDialog(
                        host,
                        openAiKeyTitle,
                        openAiKeyHint,
                        "",
                        value -> {
                            GboardOcrSettings.writeOpenAiApiKey(preferences, value);
                            GboardPatchesSettingsContract.refresh(host);
                        })));
        rows.add(new GboardPatchesSettingsContract.CommandRow(
                openAiModelTitle,
                openAiModel,
                true,
                () -> GboardPatchesSettingsContract.showTextInputDialog(
                        host,
                        openAiModelTitle,
                        openAiModelHint,
                        openAiModel,
                        value -> {
                            GboardOcrSettings.writeOpenAiModel(preferences, value);
                            GboardPatchesSettingsContract.refresh(host);
                        })));
        return rows;
    }

    private void showModeDialog(
            GboardPatchesSettingsContract.FeatureHost host,
            SharedPreferences preferences,
            OcrMode currentMode) {
        GboardPatchesSettingsContract.showChoiceDialog(
                host,
                modeDialogTitle,
                modeLabels,
                modeValues,
                currentMode.wireValue(),
                null,
                () -> {},
                value -> {
                    GboardOcrSettings.writeMode(preferences, OcrMode.fromWireValue(value));
                    GboardPatchesSettingsContract.refresh(host);
                });
    }

    private void showScriptDialog(
            GboardPatchesSettingsContract.FeatureHost host,
            SharedPreferences preferences,
            OcrScript currentScript) {
        GboardPatchesSettingsContract.showChoiceDialog(
                host,
                scriptDialogTitle,
                scriptLabels,
                scriptValues,
                currentScript.wireValue(),
                null,
                () -> {},
                value -> {
                    GboardOcrSettings.writeOfflineScript(
                            preferences,
                            OcrScript.fromWireValue(value));
                    GboardPatchesSettingsContract.refresh(host);
                });
    }

    private GboardOcrModelManager resolveModelManager(Context context) {
        if (modelManagerOverride != null) {
            return modelManagerOverride;
        }
        return GboardOcrModelManager.getInstance(context);
    }

    private String formatMaskedKeySummary(Context context, String rawKey) {
        String masked = GboardOcrSettings.maskApiKey(rawKey);
        if (masked.isEmpty()) {
            return keyNotSet;
        }
        return GboardSettingsText.format(
                context,
                R.string.gboard_patches_ocr_key_configured,
                masked);
    }

    private String formatActiveDownloadKey(String activeKey) {
        if (activeKey == null || activeKey.trim().isEmpty()) {
            return modelDetectorLabel;
        }
        if (OcrScript.DETECTOR.key.equals(activeKey)) {
            return modelDetectorLabel;
        }
        OcrScript matched = OcrScript.fromWireValue(activeKey);
        if (matched != OcrScript.AUTO) {
            return labelForScript(matched);
        }
        return activeKey;
    }

    private String formatInstalledScripts(List<OcrScript> installedScripts) {
        if (installedScripts == null || installedScripts.isEmpty()) {
            return cacheScriptsNone;
        }
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < installedScripts.size(); i++) {
            if (i > 0) {
                builder.append(", ");
            }
            builder.append(labelForScript(installedScripts.get(i)));
        }
        return builder.toString();
    }

    private String labelForMode(OcrMode mode) {
        if (mode == null) {
            return modeLabels[0];
        }
        for (int i = 0; i < modeValues.length; i++) {
            if (modeValues[i].equals(mode.wireValue())) {
                return modeLabels[i];
            }
        }
        return modeLabels[0];
    }

    private String labelForScript(OcrScript script) {
        if (script == null) {
            return scriptLabels[0];
        }
        for (int i = 0; i < scriptValues.length; i++) {
            if (scriptValues[i].equals(script.wireValue())) {
                return scriptLabels[i];
            }
        }
        return scriptLabels[0];
    }

    private GboardPatchesSettingsContract.Screen buildErrorScreen() {
        List<GboardPatchesSettingsContract.StatusBlock> statusBlocks =
                new ArrayList<GboardPatchesSettingsContract.StatusBlock>();
        statusBlocks.add(new GboardPatchesSettingsContract.StatusBlock(
                errorTitle,
                errorSummary,
                GboardPatchesSettingsContract.StatusTone.WARNING));
        return new GboardPatchesSettingsContract.Screen(
                entryTitle,
                headerBadge,
                entryTitle,
                headerSummary,
                statusBlocks,
                Collections.emptyList());
    }

    private static double expectedBundleMegabytes(OcrScript effectiveScript) {
        OcrScript.ModelSpec recognizerSpec = effectiveScript != null ? effectiveScript.modelSpec() : null;
        long totalBytes = OcrScript.DETECTOR.expectedBytes
                + (recognizerSpec != null ? recognizerSpec.expectedBytes : 0L);
        return totalBytes / (1024.0 * 1024.0);
    }

    private static String formatBytes(long bytes) {
        if (bytes < 1024L) {
            return Math.max(0L, bytes) + " B";
        }
        if (bytes < 1024L * 1024L) {
            return String.format(Locale.US, "%.1f KB", bytes / 1024.0);
        }
        return String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static int modeLabelResId(OcrMode mode) {
        switch (mode) {
            case OFFLINE_PPOCR:
                return R.string.gboard_patches_ocr_mode_offline_ppocr;
            case CLOUD_GOOGLE_VISION:
                return R.string.gboard_patches_ocr_mode_cloud_google_vision;
            case CLOUD_OPENAI:
                return R.string.gboard_patches_ocr_mode_cloud_openai;
            case STOCK_MLKIT:
                return R.string.gboard_patches_ocr_mode_stock_mlkit;
            default:
                return R.string.gboard_patches_ocr_mode_offline_ppocr;
        }
    }

    private static int scriptLabelResId(OcrScript script) {
        switch (script) {
            case AUTO:
                return R.string.gboard_patches_ocr_script_auto;
            case CYRILLIC:
                return R.string.gboard_patches_ocr_script_cyrillic;
            case ESLAV:
                return R.string.gboard_patches_ocr_script_eslav;
            case LATIN:
                return R.string.gboard_patches_ocr_script_latin;
            case EN:
                return R.string.gboard_patches_ocr_script_en;
            case CJK:
                return R.string.gboard_patches_ocr_script_cjk;
            case KOREAN:
                return R.string.gboard_patches_ocr_script_korean;
            case ARABIC:
                return R.string.gboard_patches_ocr_script_arabic;
            case DEVANAGARI:
                return R.string.gboard_patches_ocr_script_devanagari;
            case GREEK:
                return R.string.gboard_patches_ocr_script_greek;
            case THAI:
                return R.string.gboard_patches_ocr_script_thai;
            case TAMIL:
                return R.string.gboard_patches_ocr_script_tamil;
            case TELUGU:
                return R.string.gboard_patches_ocr_script_telugu;
            default:
                return R.string.gboard_patches_ocr_script_auto;
        }
    }
}
