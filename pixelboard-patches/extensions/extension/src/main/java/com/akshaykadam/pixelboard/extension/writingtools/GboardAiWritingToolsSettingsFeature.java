/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.writingtools;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesFeatureAvailability;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

public final class GboardAiWritingToolsSettingsFeature
        implements GboardPatchesSettingsContract.Feature {
    private static final String TAG = "GboardPatches";
    private static final String[] BACKEND_TYPES = {
            GboardAiWritingToolsSettings.BACKEND_GBOARD_SERVER,
            GboardAiWritingToolsSettings.BACKEND_PRIVATE_INFERENCE_AICORE,
            GboardAiWritingToolsSettings.BACKEND_PRIVATE_INFERENCE_ASTREA
    };
    private final String headerBadge;
    private final String entryTitle;
    private final String entrySummary;
    private final String headerSummary;
    private final String errorTitle;
    private final String errorSummary;
    private final String enabledTitle;
    private final String enabledSummary;
    private final String allKeyboardsTitle;
    private final String allKeyboardsSummary;
    private final String sectionBehavior;

    public GboardAiWritingToolsSettingsFeature(Context context) {
        headerBadge = GboardSettingsText.get(context, R.string.gboard_patches_header_badge);
        entryTitle = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_title);
        entrySummary = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_summary);
        headerSummary = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_header_summary);
        errorTitle = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_error_title);
        errorSummary = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_error_summary);
        enabledTitle = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_enabled_title);
        enabledSummary = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_enabled_summary);
        allKeyboardsTitle = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_all_keyboards_title);
        allKeyboardsSummary = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_all_keyboards_summary);
        sectionBehavior = GboardSettingsText.get(context,
                R.string.gboard_patches_ai_writing_tools_section_behavior);
    }

    @Override
    public String getEntryTitle() {
        return entryTitle;
    }

    @Override
    public String getEntrySummary() {
        return entrySummary;
    }

    @Override
    public boolean isAvailable(Context context) {
        return GboardPatchesFeatureAvailability.hasFeature(
                context,
                GboardPatchesFeatureAvailability.FEATURE_AI_WRITING_TOOLS);
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        try {
            if (host == null || host.getContext() == null) {
                return buildErrorScreen();
            }

            SharedPreferences preferences =
                    GboardAiWritingToolsSettings.preferences(host.getContext());
            GboardAiWritingToolsSettings.ensureDefaults(preferences);

            boolean enabled = GboardAiWritingToolsSettings.readEnabled(preferences);
            boolean allKeyboardsEnabled =
                    GboardAiWritingToolsSettings.readAllKeyboardsEnabled(preferences);

            List<GboardPatchesSettingsContract.Row> behaviorRows =
                    new ArrayList<GboardPatchesSettingsContract.Row>();
            behaviorRows.add(new GboardPatchesSettingsContract.ToggleRow(
                    enabledTitle,
                    enabledSummary,
                    true,
                    enabled,
                    value -> GboardAiWritingToolsSettings.writeEnabled(preferences, value)));
            behaviorRows.add(new GboardPatchesSettingsContract.ToggleRow(
                    allKeyboardsTitle,
                    allKeyboardsSummary,
                    enabled,
                    allKeyboardsEnabled,
                    value -> GboardAiWritingToolsSettings.writeAllKeyboardsEnabled(
                            preferences,
                            value)));
            if (GboardAiWritingToolsDeviceSupport.isSupportedDevice()) {
                behaviorRows.add(buildBackendRow(host, preferences, enabled));
            }

            return new GboardPatchesSettingsContract.Screen(
                    entryTitle,
                    headerBadge,
                    entryTitle,
                    headerSummary,
                    Collections.emptyList(),
                    Collections.singletonList(new GboardPatchesSettingsContract.Section(
                            sectionBehavior,
                            behaviorRows)),
                    GboardPatchesSettingsContract.RefreshPolicy.none(),
                    GboardPatchesSettingsContract.PanelStyle.FLAT);
        } catch (Throwable throwable) {
            Log.w(TAG, "Failed to render AI Writing Tools settings screen", throwable);
            return buildErrorScreen();
        }
    }

    private GboardPatchesSettingsContract.SelectorRow buildBackendRow(
            GboardPatchesSettingsContract.FeatureHost host, SharedPreferences preferences,
            boolean enabled) {
        Context context = host.getContext();
        String[] labels = {
                GboardSettingsText.get(context, R.string.gboard_patches_writing_backend_cloud),
                GboardSettingsText.get(context, R.string.gboard_patches_writing_backend_aicore),
                GboardSettingsText.get(context, R.string.gboard_patches_writing_backend_astrea)
        };
        String current = GboardAiWritingToolsSettings.readBackendType(preferences);
        String currentLabel = labels[java.util.Arrays.asList(BACKEND_TYPES).indexOf(current)];
        return new GboardPatchesSettingsContract.SelectorRow(
                GboardSettingsText.get(context, R.string.gboard_patches_ai_writing_tools_backend_type_title),
                GboardSettingsText.get(context, R.string.gboard_patches_ai_writing_tools_backend_type_summary),
                currentLabel,
                enabled,
                () -> GboardPatchesSettingsContract.showChoiceDialog(host,
                        GboardSettingsText.get(context,
                                R.string.gboard_patches_ai_writing_tools_backend_type_dialog_title),
                        labels, BACKEND_TYPES.clone(), current, null, null,
                        value -> {
                            if (GboardAiWritingToolsSettings.writeBackendType(preferences, value)) {
                                GboardPatchesSettingsContract.refresh(host);
                            }
                        }));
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
}
