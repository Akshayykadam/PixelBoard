/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.updater;

import android.app.Activity;
import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.net.Uri;

import com.akshaykadam.pixelboard.extension.BuildConfig;
import com.akshaykadam.pixelboard.extension.R;
import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract;
import com.akshaykadam.pixelboard.extension.settings.GboardSettingsText;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Settings feature exposing the in-app PixelBoard Update screen with What's New notes,
 * direct APK downloading from GitHub, and package installation.
 */
public final class PixelBoardUpdateFeature implements GboardPatchesSettingsContract.Feature {

    private final Context appContext;
    private final String entryTitle;
    private final String entrySummary;
    private final String headerBadge;
    private final String headerTitle;
    private final String headerSummary;

    public PixelBoardUpdateFeature(Context context) {
        appContext = context != null ? context.getApplicationContext() : null;
        entryTitle = GboardSettingsText.get(context, R.string.gboard_patches_update_title);
        entrySummary = GboardSettingsText.get(context, R.string.gboard_patches_update_summary);
        headerBadge = GboardSettingsText.get(context, R.string.gboard_patches_header_badge);
        headerTitle = GboardSettingsText.get(context, R.string.gboard_patches_update_header_title);
        headerSummary = GboardSettingsText.get(context, R.string.gboard_patches_update_header_summary);
    }

    @Override
    public String getEntryTitle() {
        return entryTitle;
    }

    @Override
    public String getEntrySummary() {
        PixelBoardUpdateManager updateManager = PixelBoardUpdateManager.getInstance();
        ReleaseInfo releaseInfo = updateManager.getCurrentReleaseInfo();
        PixelBoardUpdateManager.Status status = updateManager.getCurrentStatus();

        if (status == PixelBoardUpdateManager.Status.UPDATE_AVAILABLE && releaseInfo != null) {
            String size = releaseInfo.getFormattedFileSize();
            return size.isEmpty()
                    ? GboardSettingsText.format(appContext, R.string.gboard_patches_update_entry_available, releaseInfo.getVersion())
                    : GboardSettingsText.format(appContext, R.string.gboard_patches_update_entry_available_with_size, releaseInfo.getVersion(), size);
        } else if (status == PixelBoardUpdateManager.Status.UP_TO_DATE && releaseInfo != null) {
            return GboardSettingsText.format(appContext, R.string.gboard_patches_update_entry_uptodate, releaseInfo.getVersion());
        }
        return entrySummary;
    }

    @Override
    public boolean isAvailable(Context context) {
        return context != null && context.getResources().getIdentifier(
                "pixelboard_patches_updates_title", "string", context.getPackageName()) != 0;
    }

    private static final long ONE_HOUR_MS = 3600000L;

    @Override
    public void onVisible(GboardPatchesSettingsContract.FeatureHost host) {
        if (host == null) {
            return;
        }
        Context context = host.getContext();
        PixelBoardUpdateManager updateManager = PixelBoardUpdateManager.getInstance();

        // Auto-check on first screen visit if enabled and hasn't checked in 1 hour
        if (PixelBoardUpdateManager.isAutoCheckEnabled(context)
                && updateManager.getCurrentStatus() == PixelBoardUpdateManager.Status.IDLE) {
            long lastCheck = PixelBoardUpdateManager.getLastCheckTime(context);
            long now = System.currentTimeMillis();
            if (now - lastCheck > ONE_HOUR_MS) {
                String installedVersion = resolveInstalledVersion(context);
                updateManager.checkForUpdates(context, installedVersion, (status, releaseInfo, msg) -> {
                    GboardPatchesSettingsContract.refresh(host);
                });
            }
        }
    }

    @Override
    public GboardPatchesSettingsContract.Screen buildScreen(GboardPatchesSettingsContract.FeatureHost host) {
        Context context = host.getContext();
        String installedVersion = resolveInstalledVersion(context);
        PixelBoardUpdateManager updateManager = PixelBoardUpdateManager.getInstance();
        ReleaseInfo releaseInfo = updateManager.getCurrentReleaseInfo();
        if (releaseInfo == null) {
            releaseInfo = updateManager.getCachedReleaseInfo(context);
        }
        PixelBoardUpdateManager.Status status = updateManager.getCurrentStatus();
        if (status == PixelBoardUpdateManager.Status.IDLE
                && releaseInfo != null
                && releaseInfo.isNewerThan(installedVersion)) {
            status = PixelBoardUpdateManager.Status.UPDATE_AVAILABLE;
        }

        List<GboardPatchesSettingsContract.StatusBlock> statusBlocks = new ArrayList<>();
        List<GboardPatchesSettingsContract.Section> sections = new ArrayList<>();

        // 1. Build Status Block only for errors (update & download status live directly in the Actions row)
        if (status == PixelBoardUpdateManager.Status.ERROR) {
            String errorSummary = updateManager.getLastErrorMessage().isEmpty()
                    ? GboardSettingsText.get(context, R.string.gboard_patches_update_status_error_summary)
                    : GboardSettingsText.format(context, R.string.gboard_patches_update_error_browser_hint,
                            updateManager.getLastErrorMessage());
            statusBlocks.add(new GboardPatchesSettingsContract.StatusBlock(
                    GboardSettingsText.get(context, R.string.gboard_patches_update_status_error_title),
                    errorSummary,
                    GboardPatchesSettingsContract.StatusTone.WARNING));
        }

        // 2. Actions Section
        List<GboardPatchesSettingsContract.Row> actionRows = new ArrayList<>();
        final ReleaseInfo targetRelease = releaseInfo;
        if (status == PixelBoardUpdateManager.Status.UPDATE_AVAILABLE && targetRelease != null) {
            String updateTitle = GboardSettingsText.format(
                    context, R.string.gboard_patches_update_action_available_title, targetRelease.getVersion());
            String downloadSummary = targetRelease.hasApkAsset()
                    ? GboardSettingsText.format(context, R.string.gboard_patches_update_action_available_summary,
                            targetRelease.getFormattedFileSize(), targetRelease.getFormattedDate())
                    : GboardSettingsText.get(context, R.string.gboard_patches_update_action_open_github);

            actionRows.add(new GboardPatchesSettingsContract.PrimaryCommandRow(
                    updateTitle,
                    downloadSummary,
                    true,
                    () -> {
                        if (context instanceof Activity activity) {
                            updateManager.downloadAndInstall(activity, targetRelease, () -> {
                                GboardPatchesSettingsContract.refresh(host);
                            });
                        } else {
                            PixelBoardUpdateManager.openReleasePage(context, targetRelease.getApkDownloadUrl());
                        }
                    }));

            actionRows.add(new GboardPatchesSettingsContract.NavigationRow(
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_view_github),
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_view_github_summary),
                    true,
                    () -> PixelBoardUpdateManager.openReleasePage(context, targetRelease.getHtmlUrl())));
        } else if (status == PixelBoardUpdateManager.Status.DOWNLOADING) {
            int pct = updateManager.getDownloadProgressPercent();
            long dlBytes = updateManager.getDownloadedBytes();
            long totBytes = updateManager.getTotalBytes();
            String rowTitle = pct >= 0
                    ? GboardSettingsText.format(context, R.string.gboard_patches_update_downloading_percent, pct)
                    : GboardSettingsText.get(context, R.string.gboard_patches_update_downloading);
            String rowSummary = totBytes > 0L
                    ? GboardSettingsText.format(context, R.string.gboard_patches_update_downloading_bytes,
                            formatMb(dlBytes), formatMb(totBytes))
                    : GboardSettingsText.get(context, R.string.gboard_patches_update_downloading_in_progress);
            actionRows.add(new GboardPatchesSettingsContract.PrimaryCommandRow(
                    rowTitle,
                    rowSummary,
                    false,
                    null,
                    true));

            String githubUrl = targetRelease != null ? targetRelease.getHtmlUrl() : PixelBoardUpdateManager.GITHUB_REPO_RELEASES_WEB;
            actionRows.add(new GboardPatchesSettingsContract.NavigationRow(
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_view_github),
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_view_github_summary),
                    true,
                    () -> PixelBoardUpdateManager.openReleasePage(context, githubUrl)));
        } else if (status == PixelBoardUpdateManager.Status.DOWNLOAD_COMPLETED) {
            actionRows.add(new GboardPatchesSettingsContract.PrimaryCommandRow(
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_install_title),
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_install_summary),
                    true,
                    () -> {
                        Uri apkUri = updateManager.getLastDownloadedApkUri();
                        if (apkUri != null) {
                            PixelBoardUpdateManager.promptInstallApk(context, apkUri);
                        } else if (targetRelease != null) {
                            if (context instanceof Activity activity) {
                                updateManager.downloadAndInstall(activity, targetRelease, () -> {
                                    GboardPatchesSettingsContract.refresh(host);
                                });
                            }
                        }
                    }));

            String githubUrl = targetRelease != null ? targetRelease.getHtmlUrl() : PixelBoardUpdateManager.GITHUB_REPO_RELEASES_WEB;
            actionRows.add(new GboardPatchesSettingsContract.NavigationRow(
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_view_github),
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_view_github_summary),
                    true,
                    () -> PixelBoardUpdateManager.openReleasePage(context, githubUrl)));
        } else {
            long lastCheck = PixelBoardUpdateManager.getLastCheckTime(context);
            String checkSummary;
            if (status == PixelBoardUpdateManager.Status.CHECKING) {
                checkSummary = GboardSettingsText.get(context, R.string.gboard_patches_update_status_checking_summary);
            } else if (status == PixelBoardUpdateManager.Status.UP_TO_DATE) {
                String relative = lastCheck > 0L
                        ? formatRelativeTime(context, lastCheck)
                        : GboardSettingsText.get(context, R.string.gboard_patches_update_time_just_now);
                checkSummary = GboardSettingsText.format(context, R.string.gboard_patches_update_checked_uptodate, relative);
            } else if (lastCheck > 0L) {
                checkSummary = GboardSettingsText.format(
                        context, R.string.gboard_patches_update_last_checked, formatRelativeTime(context, lastCheck));
            } else {
                checkSummary = GboardSettingsText.get(context, R.string.gboard_patches_update_check_prompt);
            }

            actionRows.add(new GboardPatchesSettingsContract.PrimaryCommandRow(
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_check_now),
                    checkSummary,
                    status != PixelBoardUpdateManager.Status.CHECKING,
                    () -> {
                        updateManager.checkForUpdates(context, installedVersion, (resStatus, resInfo, msg) -> {
                            GboardPatchesSettingsContract.refresh(host);
                        });
                    },
                    status == PixelBoardUpdateManager.Status.CHECKING));

            actionRows.add(new GboardPatchesSettingsContract.NavigationRow(
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_view_all_releases),
                    GboardSettingsText.get(context, R.string.gboard_patches_update_action_view_all_releases_summary),
                    true,
                    () -> PixelBoardUpdateManager.openReleasePage(context, PixelBoardUpdateManager.GITHUB_REPO_RELEASES_WEB)));
        }

        sections.add(new GboardPatchesSettingsContract.Section(
                GboardSettingsText.get(context, R.string.gboard_patches_update_section_actions),
                actionRows));

        // 3. "What's New" Section (Changelog Highlights)
        ReleaseInfo changelogRelease;
        if (releaseInfo != null && releaseInfo.isNewerThan(installedVersion)) {
            changelogRelease = releaseInfo;
        } else if (releaseInfo != null && releaseInfo.getVersion().equals(installedVersion)) {
            changelogRelease = releaseInfo;
        } else {
            changelogRelease = new ReleaseInfo(
                    installedVersion,
                    "PixelBoard v" + installedVersion,
                    getDefaultChangelog(),
                    "",
                    PixelBoardUpdateManager.GITHUB_REPO_RELEASES_WEB,
                    "",
                    "",
                    0L);
        }

        List<ReleaseInfo.Highlight> highlights = changelogRelease.getParsedHighlights();
        List<GboardPatchesSettingsContract.Row> changelogRows = new ArrayList<>();

        int maxItems = 7;
        int count = 0;
        if (!highlights.isEmpty()) {
            for (ReleaseInfo.Highlight highlight : highlights) {
                if (count >= maxItems) {
                    break;
                }
                changelogRows.add(new GboardPatchesSettingsContract.DetailRow(
                        highlight.getTitle(),
                        highlight.getDescription(),
                        true));
                count++;
            }
        } else if (!changelogRelease.getTitle().isEmpty()) {
            changelogRows.add(new GboardPatchesSettingsContract.DetailRow(
                    changelogRelease.getTitle(),
                    changelogRelease.getChangelog().isEmpty()
                            ? GboardSettingsText.get(context, R.string.gboard_patches_update_changelog_empty)
                            : changelogRelease.getChangelog(),
                    true));
        }

        final ReleaseInfo finalRel = changelogRelease;
        changelogRows.add(new GboardPatchesSettingsContract.CommandRow(
                GboardSettingsText.get(context, R.string.gboard_patches_update_view_changelog_title),
                GboardSettingsText.get(context, R.string.gboard_patches_update_view_changelog_summary),
                true,
                () -> PixelBoardUpdateManager.openReleasePage(context, finalRel.getHtmlUrl())));

        if (!changelogRows.isEmpty()) {
            String sectionTitle = "PixelBoard v" + changelogRelease.getVersion();
            String sectionDesc = (status == PixelBoardUpdateManager.Status.UPDATE_AVAILABLE)
                    ? GboardSettingsText.get(context, R.string.gboard_patches_update_changelog_upcoming_desc)
                    : GboardSettingsText.get(context, R.string.gboard_patches_update_changelog_release_desc);
            sections.add(new GboardPatchesSettingsContract.Section(
                    sectionTitle,
                    sectionDesc,
                    GboardPatchesSettingsContract.SectionStyle.CHANGELOG,
                    changelogRows));
        }

        // 4. Update Preferences Section
        List<GboardPatchesSettingsContract.Row> prefRows = new ArrayList<>();
        prefRows.add(new GboardPatchesSettingsContract.ToggleRow(
                GboardSettingsText.get(context, R.string.gboard_patches_update_pref_autocheck_title),
                GboardSettingsText.get(context, R.string.gboard_patches_update_pref_autocheck_summary),
                true,
                PixelBoardUpdateManager.isAutoCheckEnabled(context),
                value -> {
                    PixelBoardUpdateManager.setAutoCheckEnabled(context, value);
                    GboardPatchesSettingsContract.refresh(host);
                }));

        sections.add(new GboardPatchesSettingsContract.Section(
                GboardSettingsText.get(context, R.string.gboard_patches_update_section_preferences),
                prefRows));

        // 5. Build Information Section
        List<GboardPatchesSettingsContract.Row> infoRows = new ArrayList<>();
        infoRows.add(new GboardPatchesSettingsContract.DetailRow(
                GboardSettingsText.get(context, R.string.gboard_patches_update_info_installed_version),
                "v" + installedVersion,
                true));
        String baseGboardVer = "v18.6.3 (Release)";
        if (context != null) {
            try {
                PackageInfo pi = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                if (pi != null && pi.versionName != null && !pi.versionName.isEmpty()) {
                    baseGboardVer = "v" + pi.versionName.split("-")[0];
                }
            } catch (Throwable ignored) {
            }
        }
        infoRows.add(new GboardPatchesSettingsContract.DetailRow(
                GboardSettingsText.get(context, R.string.gboard_patches_update_info_base_gboard),
                baseGboardVer,
                true));
        infoRows.add(new GboardPatchesSettingsContract.DetailRow(
                GboardSettingsText.get(context, R.string.gboard_patches_update_info_package_name),
                context != null ? context.getPackageName() : "com.akshaykadam.pixelboard",
                true));
        infoRows.add(new GboardPatchesSettingsContract.DetailRow(
                GboardSettingsText.get(context, R.string.gboard_patches_update_info_author),
                "Akshay Kadam (@Akshayykadam)",
                true));

        sections.add(new GboardPatchesSettingsContract.Section(
                GboardSettingsText.get(context, R.string.gboard_patches_update_section_info),
                infoRows));

        return new GboardPatchesSettingsContract.Screen(
                entryTitle,
                headerBadge,
                headerTitle,
                headerSummary,
                statusBlocks,
                sections,
                GboardPatchesSettingsContract.RefreshPolicy.none(),
                GboardPatchesSettingsContract.PanelStyle.FLAT,
                null,
                false);
    }

    public static String resolveInstalledVersion(Context context) {
        try {
            if (BuildConfig.PATCH_VERSION != null && !BuildConfig.PATCH_VERSION.trim().isEmpty()) {
                return BuildConfig.PATCH_VERSION.trim();
            }
        } catch (Throwable ignored) {
        }
        if (context != null) {
            try {
                PackageInfo packageInfo = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
                if (packageInfo != null && packageInfo.versionName != null) {
                    return packageInfo.versionName;
                }
            } catch (PackageManager.NameNotFoundException ignored) {
            }
        }
        return "1.3.4";
    }

    public static String formatRelativeTime(long timestamp) {
        return formatRelativeTime(null, timestamp);
    }

    public static String formatRelativeTime(Context context, long timestamp) {
        if (timestamp <= 0L) {
            return GboardSettingsText.get(context, R.string.gboard_patches_update_time_never);
        }
        long diff = System.currentTimeMillis() - timestamp;
        if (diff < 60000L) {
            return GboardSettingsText.get(context, R.string.gboard_patches_update_time_just_now);
        } else if (diff < 3600000L) {
            long minutes = diff / 60000L;
            return GboardSettingsText.format(context,
                    minutes == 1
                            ? R.string.gboard_patches_update_time_minute_ago
                            : R.string.gboard_patches_update_time_minutes_ago,
                    minutes);
        } else if (diff < 86400000L) {
            long hours = diff / 3600000L;
            return GboardSettingsText.format(context,
                    hours == 1
                            ? R.string.gboard_patches_update_time_hour_ago
                            : R.string.gboard_patches_update_time_hours_ago,
                    hours);
        } else {
            long days = diff / 86400000L;
            return GboardSettingsText.format(context,
                    days == 1
                            ? R.string.gboard_patches_update_time_day_ago
                            : R.string.gboard_patches_update_time_days_ago,
                    days);
        }
    }

    private static String formatMb(long bytes) {
        if (bytes <= 0L) {
            return "0.0 MB";
        }
        return String.format(java.util.Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0));
    }

    private static String getDefaultChangelog() {
        return "* **Enhanced Clipboard Retention & 100-Item Limit**: Retain unpinned clips for 24 hours by default, store up to 100 recent clips, and pick your duration (1h, 24h, 7d, 30d, Never) with honest duration labels across 83 languages (#129)\n"
                + "* **Support for Gboard v18.6.3 & v18.5.3**: Full dual-version compatibility with signature bypass, AI writing tools, and Rambler dictation\n"
                + "* **Clean Symbol Key Labels**: Fixed \"?attr/\" on question mark key and \"\\?123\" on switch key with automated resource sanitization\n"
                + "* **Advanced Settings & Updates Navigation**: Restored settings menus and polished Material You interface with start alignment for LTR & RTL\n"
                + "* **AI Writing Tools & Dictation Stability**: Rephrase, proofread, and continuous voice typing with automatic punctuation and cursor tracking";
    }
}
