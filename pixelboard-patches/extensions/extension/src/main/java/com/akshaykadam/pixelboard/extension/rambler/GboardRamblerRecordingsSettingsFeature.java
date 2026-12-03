/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.rambler;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.media.MediaPlayer;
import android.text.format.DateUtils;
import android.text.format.Formatter;
import android.util.Log;

import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsActivity;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.net.ConnectException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.TimeoutException;

/** Lists saved Rambler recordings, and how long they are kept. */
public final class GboardRamblerRecordingsSettingsFeature
        implements GboardPatchesSettingsContract.Feature {
    private static final String TAG = "PixelBoard";
    /** The only Gboard version GboardRamblerRecordingPatch hooks. */
    private static final String SUPPORTED_VERSION_PREFIX = "18.6.3.";
    private static final int PREVIEW_LENGTH = 80;

    private static final String[] RETENTIONS = {
            GboardRamblerSettings.RETENTION_OFF,
            GboardRamblerSettings.RETENTION_1_DAY,
            GboardRamblerSettings.RETENTION_7_DAYS,
            GboardRamblerSettings.RETENTION_30_DAYS,
            GboardRamblerSettings.RETENTION_FOREVER,
    };
    private static final int[] RETENTION_LABELS = {
            R.string.gboard_patches_rambler_recordings_keep_off,
            R.string.gboard_patches_rambler_recordings_keep_1d,
            R.string.gboard_patches_rambler_recordings_keep_7d,
            R.string.gboard_patches_rambler_recordings_keep_30d,
            R.string.gboard_patches_rambler_recordings_keep_forever,
    };

    private final Context textContext;

    public GboardRamblerRecordingsSettingsFeature(Context context) {
        textContext = context;
        GboardRamblerRecordings.setTranscriber(
                GboardRamblerS3Transcriber.create(context.getClassLoader()));
    }

    @Override
    public String getEntryTitle() {
        return text(textContext, R.string.gboard_patches_rambler_recordings_title);
    }

    @Override
    public String getEntrySummary() {
        return text(textContext, R.string.gboard_patches_rambler_recordings_summary);
    }

    @Override
    public boolean isAvailable(Context context) {
        try {
            String version = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0).versionName;
            return version != null && version.startsWith(SUPPORTED_VERSION_PREFIX);
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(
            GboardPatchesSettingsContract.FeatureHost host) {
        Context context = host.getContext();
        GboardRamblerRecordings.purge(context);
        String retention = GboardRamblerSettings.readRecordingRetention(context);
        List<GboardRamblerRecordings.Recording> recordings = GboardRamblerRecordings.list(context);

        String[] labels = new String[RETENTION_LABELS.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = text(context, RETENTION_LABELS[i]);
        }
        GboardPatchesSettingsContract.Row keep = new GboardPatchesSettingsContract.SelectorRow(
                text(context, R.string.gboard_patches_rambler_recordings_keep_title),
                GboardSettingsText.format(context,
                        R.string.gboard_patches_rambler_recordings_keep_summary,
                        Formatter.formatShortFileSize(
                                context, GboardRamblerRecordings.usedBytes(context))),
                labels[Arrays.asList(RETENTIONS).indexOf(retention)],
                true,
                () -> GboardPatchesSettingsContract.showChoiceDialog(
                        host,
                        text(context, R.string.gboard_patches_rambler_recordings_keep_title),
                        labels,
                        RETENTIONS,
                        retention,
                        null,
                        () -> {
                        },
                        value -> chooseRetention(host, value)));

        List<GboardPatchesSettingsContract.Row> rows =
                new ArrayList<GboardPatchesSettingsContract.Row>();
        for (GboardRamblerRecordings.Recording recording : recordings) {
            rows.add(new GboardPatchesSettingsContract.NavigationRow(
                    preview(context, recording),
                    formatDate(context, recording.id) + " · " + formatDuration(recording),
                    true,
                    () -> GboardPatchesSettingsContract.openFeature(
                            host, new Detail(context, recording.id))));
        }
        if (rows.isEmpty()) {
            rows.add(new GboardPatchesSettingsContract.DetailRow(
                    text(context, R.string.gboard_patches_rambler_recordings_empty), null, true));
        }
        return new GboardPatchesSettingsContract.Screen(
                getEntryTitle(),
                text(context, R.string.gboard_patches_header_badge),
                getEntryTitle(),
                "",
                Collections.emptyList(),
                Arrays.asList(
                        new GboardPatchesSettingsContract.Section(
                                text(context,
                                        R.string.gboard_patches_rambler_recordings_section_list),
                                rows),
                        new GboardPatchesSettingsContract.Section(
                                text(context,
                                        R.string.gboard_patches_rambler_recordings_section_storage),
                                Collections.singletonList(keep))));
    }

    /** Never lets a shorter period delete recordings unasked. */
    static void chooseRetention(GboardPatchesSettingsContract.FeatureHost host, String retention) {
        Context context = host.getContext();
        int expired = GboardRamblerRecordings.countExpired(context, retention);
        if (expired == 0) {
            applyRetention(host, retention);
            return;
        }
        confirmDelete(host,
                expired == 1
                        ? text(context, R.string.gboard_patches_rambler_recordings_confirm_one)
                        : GboardSettingsText.format(context,
                                R.string.gboard_patches_rambler_recordings_confirm_many, expired),
                () -> applyRetention(host, retention));
    }

    private static void confirmDelete(GboardPatchesSettingsContract.FeatureHost host,
            String title, Runnable action) {
        Context context = host.getContext();
        GboardPatchesSettingsContract.showManagedDialog(host, onDismiss -> {
            AlertDialog dialog = GboardPatchesSettingsActivity.dialogBuilder(context)
                    .setTitle(title)
                    .setMessage(text(context,
                            R.string.gboard_patches_rambler_recordings_confirm_message))
                    .setPositiveButton(
                            text(context,
                                    R.string.gboard_patches_rambler_recordings_confirm_action),
                            (ignored, which) -> action.run())
                    .setNegativeButton(text(context, R.string.gboard_patches_dialog_cancel), null)
                    .create();
            dialog.setOnDismissListener(ignored -> onDismiss.run());
            dialog.show();
            return true;
        });
    }

    private static void applyRetention(
            GboardPatchesSettingsContract.FeatureHost host, String retention) {
        if (GboardRamblerSettings.writeRecordingRetention(host.getContext(), retention)) {
            GboardRamblerRecordings.purge(host.getContext());
        }
        GboardPatchesSettingsContract.refresh(host);
    }

    private static String text(Context context, int resId) {
        return GboardSettingsText.get(context, resId);
    }

    private static String formatDate(Context context, long id) {
        return DateUtils.formatDateTime(context, id, DateUtils.FORMAT_SHOW_DATE
                | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH);
    }

    private static String formatDuration(GboardRamblerRecordings.Recording recording) {
        return DateUtils.formatElapsedTime(recording.durationSeconds());
    }

    private static String preview(
            Context context, GboardRamblerRecordings.Recording recording) {
        switch (recording.outcome) {
            case RECORDING:
                return text(context, R.string.gboard_patches_rambler_recordings_recording);
            case TRANSCRIBING:
                return text(context, R.string.gboard_patches_rambler_recordings_transcribing);
            case TEXT:
                String line = recording.text.replace('\n', ' ');
                return line.length() <= PREVIEW_LENGTH
                        ? line
                        : line.substring(0, PREVIEW_LENGTH) + "…";
            default:
                return text(context, R.string.gboard_patches_rambler_recordings_no_text_row);
        }
    }

    /** One recording: play, retry, copy, delete. */
    private static final class Detail implements GboardPatchesSettingsContract.Feature {
        private final long id;
        private final String title;
        private MediaPlayer player;

        Detail(Context context, long id) {
            this.id = id;
            title = formatDate(context, id);
        }

        @Override
        public String getEntryTitle() {
            return title;
        }

        @Override
        public String getEntrySummary() {
            return "";
        }

        @Override
        public void onHidden(GboardPatchesSettingsContract.FeatureHost host) {
            stopPlayer();
        }

        @Override
        public GboardPatchesSettingsContract.Screen buildScreen(
                GboardPatchesSettingsContract.FeatureHost host) {
            Context context = host.getContext();
            GboardRamblerRecordings.Recording recording =
                    GboardRamblerRecordings.find(context, id);
            List<GboardPatchesSettingsContract.Row> rows =
                    new ArrayList<GboardPatchesSettingsContract.Row>();
            if (recording == null) {
                rows.add(new GboardPatchesSettingsContract.DetailRow(
                        text(context, R.string.gboard_patches_rambler_recordings_deleted),
                        null, true));
            } else {
                addRows(host, context, recording, rows);
            }
            return new GboardPatchesSettingsContract.Screen(
                    getEntryTitle(),
                    text(context, R.string.gboard_patches_header_badge),
                    getEntryTitle(),
                    "",
                    rows);
        }

        private void addRows(GboardPatchesSettingsContract.FeatureHost host, Context context,
                GboardRamblerRecordings.Recording recording,
                List<GboardPatchesSettingsContract.Row> rows) {
            boolean hasText = recording.text != null;
            rows.add(new GboardPatchesSettingsContract.DetailRow(
                    detailText(context, recording),
                    formatDuration(recording), true));
            if (recording.outcome == GboardRamblerRecordings.Outcome.RECORDING) {
                return;
            }
            rows.add(new GboardPatchesSettingsContract.CommandRow(
                    text(context, player == null
                            ? R.string.gboard_patches_rambler_recordings_play
                            : R.string.gboard_patches_rambler_recordings_stop),
                    null, true, () -> togglePlayer(host, recording)));
            if (GboardRamblerRecordings.hasTranscriber()) {
                rows.add(new GboardPatchesSettingsContract.CommandRow(
                        text(context, R.string.gboard_patches_rambler_recordings_retry),
                        null,
                        !GboardRamblerRecordings.isTranscribing(),
                        () -> retry(host, context)));
            }
            if (hasText) {
                rows.add(new GboardPatchesSettingsContract.CommandRow(
                        text(context, R.string.gboard_patches_rambler_recordings_copy),
                        null, true, () -> copy(host, context, recording.text)));
            }
            rows.add(new GboardPatchesSettingsContract.CommandRow(
                    text(context, R.string.gboard_patches_rambler_recordings_delete),
                    null, true, () -> confirmDelete(host,
                            text(context, R.string.gboard_patches_rambler_recordings_delete_title),
                            () -> delete(host, context))));
        }

        private static String detailText(
                Context context, GboardRamblerRecordings.Recording recording) {
            if (recording.text != null) {
                return recording.text;
            }
            return recording.outcome == GboardRamblerRecordings.Outcome.NO_TEXT
                    ? text(context, R.string.gboard_patches_rambler_recordings_no_text)
                    : preview(context, recording);
        }

        private void togglePlayer(GboardPatchesSettingsContract.FeatureHost host,
                GboardRamblerRecordings.Recording recording) {
            if (player != null) {
                stopPlayer();
            } else {
                try {
                    player = new MediaPlayer();
                    player.setDataSource(new GboardRamblerWavSource(recording.audio));
                    player.setOnCompletionListener(ignored -> {
                        stopPlayer();
                        GboardPatchesSettingsContract.refresh(host);
                    });
                    player.setOnPreparedListener(MediaPlayer::start);
                    player.prepareAsync();
                } catch (Throwable throwable) {
                    Log.w(TAG, "Failed to play Rambler recording", throwable);
                    stopPlayer();
                }
            }
            GboardPatchesSettingsContract.refresh(host);
        }

        private void stopPlayer() {
            if (player != null) {
                player.release();
                player = null;
            }
        }

        private void retry(GboardPatchesSettingsContract.FeatureHost host, Context context) {
            GboardRamblerRecordings.retry(context, id, failure -> {
                if (failure != null) {
                    GboardPatchesSettingsContract.showMessage(
                            host, text(context, retryFailureMessage(failure)));
                }
                GboardPatchesSettingsContract.refresh(host);
            });
            GboardPatchesSettingsContract.refresh(host);
        }

        private static int retryFailureMessage(Throwable failure) {
            if (failure instanceof ConnectException) {
                return R.string.gboard_patches_rambler_recordings_retry_unreachable;
            }
            if (failure instanceof TimeoutException) {
                return R.string.gboard_patches_rambler_recordings_retry_timeout;
            }
            return R.string.gboard_patches_rambler_recordings_retry_failed;
        }

        private static void copy(GboardPatchesSettingsContract.FeatureHost host,
                Context context, String recordedText) {
            ClipboardManager clipboard = context.getSystemService(ClipboardManager.class);
            clipboard.setPrimaryClip(ClipData.newPlainText(null, recordedText));
            GboardPatchesSettingsContract.showMessage(host,
                    text(context, R.string.gboard_patches_rambler_recordings_copied));
        }

        @SuppressWarnings("deprecation")
        private void delete(GboardPatchesSettingsContract.FeatureHost host, Context context) {
            stopPlayer();
            GboardRamblerRecordings.delete(context, id);
            if (context instanceof Activity) {
                ((Activity) context).onBackPressed();
            } else {
                GboardPatchesSettingsContract.refresh(host);
            }
        }
    }
}
