package com.akshaykadam.pixelboard.extension.clipboard;

import android.content.ContentUris;
import android.content.Context;
import android.content.SharedPreferences;
import android.database.ContentObserver;
import android.database.Cursor;
import android.net.Uri;
import android.os.Environment;
import android.os.FileObserver;
import android.os.SystemClock;
import android.provider.MediaStore.Images.Media;
import java.io.File;
import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

/** Uses screenshot file events to deliver published MediaStore rows to the native clipboard observer. */
public final class GboardScreenshotClipboardRuntime {
    static final String PREF_KEY_ENABLED = "enable_screenshot_in_clipboard";
    private static final long RECENT_CAPTURE_MS = 60_000;
    private static final long DUPLICATE_WINDOW_MS = 15_000;
    private static final int RECENT_IMPORT_LIMIT = 64;
    private static final long[] PUBLISH_RETRY_MS = {100, 250, 500, 1_000};
    private static final String[] SCREENSHOT_DIRECTORIES = {
        "Pictures/Screenshots", "DCIM/Screenshots", "Screenshots"
    };
    private static final Pattern CAPTURE_TIME = Pattern.compile(
            "^(?:screenshot|screen_capture)[ _-](\\d{4})-?(\\d{2})-?(\\d{2})[ _t-]"
                    + "(\\d{2})-?(\\d{2})-?(\\d{2})(?!\\d)");
    private static final ScheduledExecutorService WORKER = Executors.newSingleThreadScheduledExecutor(
            task -> new Thread(task, "PixelBoardScreenshotClipboard"));
    private static final Map<String, Long> RECENT_IMPORTS = new LinkedHashMap<>();
    private static volatile ScreenshotMonitor monitor;

    private GboardScreenshotClipboardRuntime() {
    }

    static boolean isEnabled(Context context) {
        try {
            SharedPreferences preferences = GboardClipboardHistorySettings.gboardPreferences(context);
            return preferences != null && preferences.getBoolean(PREF_KEY_ENABLED, true);
        } catch (RuntimeException ignored) {
            return false;
        }
    }

    public static synchronized void startWatching(Context context, ContentObserver observer) {
        if (observer == null || !isEnabled(context)) {
            return;
        }
        if (monitor != null && monitor.observer == observer) {
            return;
        }
        if (monitor != null) {
            WORKER.execute(monitor::close);
        }
        ScreenshotMonitor next = new ScreenshotMonitor(context.getApplicationContext(), observer);
        monitor = next;
        WORKER.execute(next::refreshDirectories);
    }

    public static synchronized void stopWatching(ContentObserver observer) {
        ScreenshotMonitor current = monitor;
        if (current != null && current.observer == observer) {
            monitor = null;
            WORKER.execute(current::close);
        }
    }

    public static boolean shouldImport(Context context, Uri uri, String path) {
        if (!isEnabled(context)) {
            return false;
        }
        try (Cursor cursor = context.getContentResolver().query(uri,
                new String[] {Media.RELATIVE_PATH, Media.DISPLAY_NAME, Media.DATE_ADDED, Media.DATE_TAKEN, Media.IS_PENDING},
                null, null, null)) {
            if (cursor == null || !cursor.moveToFirst() || cursor.getInt(4) != 0
                    || !isRecentScreenshot(cursor.getString(0), cursor.getString(1), cursor.getLong(2),
                            cursor.getLong(3), System.currentTimeMillis())) {
                return false;
            }
        } catch (RuntimeException ignored) {
            // The media row may disappear or photo access may be revoked while the callback is queued.
            return false;
        }
        return isEnabled(context) && rememberImport(uri, path);
    }

    static boolean isRecentScreenshot(String directory, String name, long dateAddedSeconds,
            long dateTakenMillis, long nowMillis) {
        if (directory == null || name == null
                || !isRecentTimestamp(TimeUnit.SECONDS.toMillis(dateAddedSeconds), nowMillis)
                || (dateTakenMillis > 0 && !isRecentTimestamp(dateTakenMillis, nowMillis))) {
            return false;
        }
        String displayName = name.toLowerCase(Locale.ROOT);
        if (!displayName.startsWith("screenshot_") && !displayName.startsWith("screenshot-")
                && !displayName.startsWith("screenshot ") && !displayName.startsWith("screen_capture_")) {
            return false;
        }
        for (String screenshotDirectory : SCREENSHOT_DIRECTORIES) {
            if (directory.equalsIgnoreCase(screenshotDirectory) || directory.equalsIgnoreCase(screenshotDirectory + "/")) {
                return hasRecentCaptureTime(displayName, dateTakenMillis, nowMillis);
            }
        }
        return false;
    }

    private static boolean hasRecentCaptureTime(String displayName, long dateTakenMillis, long nowMillis) {
        var capture = CAPTURE_TIME.matcher(displayName);
        if (!capture.find()) {
            return dateTakenMillis > 0;
        }
        // A restored or downloaded screenshot can get a new DATE_ADDED and have no DATE_TAKEN.
        try {
            LocalDateTime filenameTime = LocalDateTime.of(
                    Integer.parseInt(capture.group(1)), Integer.parseInt(capture.group(2)),
                    Integer.parseInt(capture.group(3)), Integer.parseInt(capture.group(4)),
                    Integer.parseInt(capture.group(5)), Integer.parseInt(capture.group(6)));
            return isRecentTimestamp(filenameTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), nowMillis);
        } catch (DateTimeException ignored) {
            return false;
        }
    }

    private static boolean isRecentTimestamp(long timestampMillis, long nowMillis) {
        return timestampMillis >= nowMillis - RECENT_CAPTURE_MS && timestampMillis <= nowMillis;
    }

    // The native observer may deliver its own notification for the same row several seconds later.
    private static synchronized boolean rememberImport(Uri uri, String path) {
        long now = SystemClock.elapsedRealtime();
        String key = path + '\n' + uri.getLastPathSegment();
        Long previous = RECENT_IMPORTS.get(key);
        if (previous != null && now - previous < DUPLICATE_WINDOW_MS) {
            return false;
        }
        RECENT_IMPORTS.remove(key);
        if (RECENT_IMPORTS.size() == RECENT_IMPORT_LIMIT) {
            var oldest = RECENT_IMPORTS.keySet().iterator();
            oldest.next();
            oldest.remove();
        }
        RECENT_IMPORTS.put(key, now);
        return true;
    }

    private static final class ScreenshotMonitor {
        private final Context context;
        private final ContentObserver observer;
        private final File root = Environment.getExternalStorageDirectory();
        private final Map<String, FileObserver> directories = new HashMap<>();
        private final Map<String, Long> pending = new HashMap<>();

        ScreenshotMonitor(Context context, ContentObserver observer) {
            this.context = context;
            this.observer = observer;
        }

        void close() {
            for (FileObserver watcher : directories.values()) {
                watcher.stopWatching();
            }
            directories.clear();
            pending.clear();
        }

        void refreshDirectories() {
            if (monitor != this) {
                return;
            }
            watchDirectory("", false);
            watchDirectory("Pictures", false);
            watchDirectory("DCIM", false);
            for (String directory : SCREENSHOT_DIRECTORIES) {
                watchDirectory(directory, true);
            }
        }

        private void watchDirectory(String directory, boolean screenshotDirectory) {
            File folder = new File(root, directory);
            if (directories.containsKey(directory) || !folder.isDirectory()) {
                return;
            }
            int mask = FileObserver.DELETE_SELF | FileObserver.MOVE_SELF | FileObserver.MOVED_TO
                    | (screenshotDirectory ? FileObserver.CLOSE_WRITE : FileObserver.CREATE);
            FileObserver watcher = new FileObserver(folder.getPath(), mask) {
                @Override
                public void onEvent(int event, String name) {
                    WORKER.execute(() -> handleFileEvent(directory, screenshotDirectory, event, name));
                }
            };
            watcher.startWatching();
            directories.put(directory, watcher);
        }

        private void handleFileEvent(String directory, boolean screenshotDirectory, int event, String name) {
            if (monitor != this) {
                return;
            }
            if ((event & (FileObserver.DELETE_SELF | FileObserver.MOVE_SELF)) != 0) {
                FileObserver watcher = directories.remove(directory);
                if (watcher != null) {
                    watcher.stopWatching();
                }
                return;
            }
            if (name == null || name.startsWith(".")) {
                return;
            }
            if (screenshotDirectory) {
                enqueuePublishedImage(directory, name);
                return;
            }
            String child = directory.isEmpty() ? name : directory + "/" + name;
            for (String screenshotPath : SCREENSHOT_DIRECTORIES) {
                if (screenshotPath.equals(child) || screenshotPath.startsWith(child + "/")) {
                    refreshDirectories();
                    // A first screenshot can have been written while the directory watch was starting.
                    File[] files = new File(root, screenshotPath).listFiles();
                    if (files != null) {
                        long cutoff = System.currentTimeMillis() - 3_000;
                        for (File file : files) {
                            if (file.isFile() && !file.getName().startsWith(".") && file.lastModified() >= cutoff) {
                                enqueuePublishedImage(screenshotPath, file.getName());
                            }
                        }
                    }
                }
            }
        }

        private void enqueuePublishedImage(String directory, String name) {
            String key = directory + "/" + name;
            long now = SystemClock.elapsedRealtime();
            pending.entrySet().removeIf(entry -> entry.getValue() <= now);
            if (pending.putIfAbsent(key, now + DUPLICATE_WINDOW_MS) == null) {
                findPublishedImage(directory, name, key, 0);
            }
        }

        private void findPublishedImage(String directory, String name, String key, int attempt) {
            if (monitor != this || !isEnabled(context)) {
                return;
            }
            try (Cursor cursor = context.getContentResolver().query(Media.EXTERNAL_CONTENT_URI,
                    new String[] {Media._ID},
                    Media.RELATIVE_PATH + " = ? AND " + Media.DISPLAY_NAME + " = ? AND " + Media.IS_PENDING + " = 0",
                    new String[] {directory + "/", name}, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    if (monitor == this && isEnabled(context)) {
                        observer.onChange(false, ContentUris.withAppendedId(Media.EXTERNAL_CONTENT_URI, cursor.getLong(0)));
                    }
                    return;
                }
            } catch (RuntimeException ignored) {
                // Media access can be revoked while a file event is queued.
                pending.remove(key);
                return;
            }
            if (attempt < PUBLISH_RETRY_MS.length) {
                WORKER.schedule(() -> findPublishedImage(directory, name, key, attempt + 1),
                        PUBLISH_RETRY_MS[attempt], TimeUnit.MILLISECONDS);
            } else {
                pending.remove(key);
            }
        }
    }
}
