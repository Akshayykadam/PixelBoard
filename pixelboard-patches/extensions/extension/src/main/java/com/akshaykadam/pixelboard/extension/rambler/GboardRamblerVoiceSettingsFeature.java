/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.rambler;

import android.content.Context;
import android.util.Log;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesFeatureAvailability;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * PixelBoard settings screen for Rambler AI Voice Dictation behavior, Verbatim mode,
 * custom instructions, and Indic transliteration native-script output.
 */
public final class GboardRamblerVoiceSettingsFeature
        implements GboardPatchesSettingsContract.Feature {

    private static final String TAG = "PixelBoard";
    private static final String RAMBLER_HELP_URL = "https://support.google.com/gboard/answer/17468539";
    private final String entryTitle;
    private final String entrySummary;
    private final String headerBadge;
    private final String headerSummary;
    private final String transcriptionSectionTitle;

    public GboardRamblerVoiceSettingsFeature(Context context) {
        entryTitle = GboardSettingsText.get(context, R.string.gboard_patches_rambler_voice_title);
        entrySummary = GboardSettingsText.get(context, R.string.gboard_patches_rambler_voice_summary);
        headerBadge = GboardSettingsText.get(context, R.string.gboard_patches_header_badge);
        headerSummary = GboardSettingsText.get(context, R.string.gboard_patches_rambler_header_summary);
        transcriptionSectionTitle =
                GboardSettingsText.get(context, R.string.gboard_patches_rambler_section_transcription);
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
                GboardPatchesFeatureAvailability.FEATURE_ADVANCED_VOICE_TYPING);
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        if (host == null || host.getContext() == null) {
            return new GboardPatchesSettingsContract.Screen(
                    getEntryTitle(),
                    headerBadge,
                    getEntryTitle(),
                    "",
                    Collections.emptyList());
        }
        Context context = host.getContext();
        boolean ramblerEnabled = GboardRamblerSettings.isRamblerEnabled(context);
        boolean verbatimEnabled = GboardRamblerSettings.isVerbatimModeEnabled(context);

        List<GboardPatchesSettingsContract.Row> transcriptionRows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        transcriptionRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_rambler_use_dictation_title),
                GboardSettingsText.get(context, R.string.gboard_patches_rambler_use_dictation_summary),
                true,
                ramblerEnabled,
                value -> saveRamblerEnabled(host, context, value)));
        transcriptionRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_rambler_verbatim_title),
                GboardSettingsText.get(context, R.string.gboard_patches_rambler_verbatim_summary),
                ramblerEnabled,
                verbatimEnabled,
                value -> saveVerbatimMode(host, context, value)));
        transcriptionRows.add(new GboardPatchesSettingsContract.CommandRow(
                GboardSettingsText.get(context, R.string.gboard_patches_rambler_help_title),
                null,
                true,
                () -> GboardPatchesSettingsContract.openExternalUrl(host, RAMBLER_HELP_URL)));

        return new GboardPatchesSettingsContract.Screen(
                getEntryTitle(),
                headerBadge,
                getEntryTitle(),
                headerSummary,
                Collections.emptyList(),
                Collections.singletonList(
                        new GboardPatchesSettingsContract.Section(
                                transcriptionSectionTitle,
                                transcriptionRows)),
                GboardPatchesSettingsContract.RefreshPolicy.none(),
                GboardPatchesSettingsContract.PanelStyle.FLAT);
    }

    private void saveRamblerEnabled(
            GboardPatchesSettingsContract.FeatureHost host,
            Context context,
            boolean enabled) {
        try {
            GboardRamblerSettings.writeRamblerEnabled(context, enabled);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to update Rambler enabled preference", t);
        }
        refreshSafely(host);
    }

    private void saveVerbatimMode(
            GboardPatchesSettingsContract.FeatureHost host,
            Context context,
            boolean enabled) {
        try {
            GboardRamblerSettings.writeVerbatimModeEnabled(context, enabled);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to update Verbatim Dictation Mode", t);
        }
        refreshSafely(host);
    }

    private void refreshSafely(GboardPatchesSettingsContract.FeatureHost host) {
        try {
            GboardPatchesSettingsContract.refresh(host);
        } catch (Throwable ignored) {
        }
    }
}
