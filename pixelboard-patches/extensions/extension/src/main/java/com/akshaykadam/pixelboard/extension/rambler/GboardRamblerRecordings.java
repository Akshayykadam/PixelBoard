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

import java.io.File;
import java.io.FileOutputStream;
import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Keeps every Rambler recording on disk, so a dictation survives a failed connection, a closed
 * keyboard or a killed process.
 *
 * <p>Each recording is {@code <start time>.pcm}: raw audio, written as it is spoken, so there is
 * no header or footer to lose when the process dies. {@code <start time>.txt} holds its text, if
 * any arrived.</p>
 *
 * <p>Nothing here may reach dictation: hooks swallow every failure, and while dictating all file
 * work runs on one background thread.</p>
 */
public final class GboardRamblerRecordings {
    private static final String TAG = "PixelBoard";
    private static final String DIRECTORY = "rambler_recordings";
    private static final String AUDIO = ".pcm";
    private static final String TEXT = ".txt";
    /** Bit of a span's field mask. */
    private static final int HAS_VOICE_ACTION = 64;
    /** 16 kHz mono 16-bit. */
    static final int SAMPLE_RATE = 16_000;
    static final int BYTES_PER_SECOND = SAMPLE_RATE * 2;

    private static final ExecutorService WRITER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "rambler-recordings");
        thread.setDaemon(true);
        return thread;
    });

    /** The last recording. Its text, and that of Gboard's own retry, lands here. */
    private static volatile Recorder current;
    private static volatile long openId;
    private static volatile long transcribingId;
    private static volatile boolean purgedOnStart;
    private static volatile GboardRamblerTranscriber transcriber;

    private GboardRamblerRecordings() {
    }

    // Hooks

    /**
     * Returns a stream that also saves what Gboard reads from the microphone.
     *
     * @param save whether this is a live Rambler microphone; replayed audio is never saved
     */
    public static InputStream teeMicrophone(InputStream audio, boolean save) {
        if (!save) {
            return audio;
        }
        try {
            // Text must never land on an older recording.
            current = null;
            Context context = GboardRambler1803OfficialSelectionRuntime.applicationContext();
            return context == null ? audio : tee(context, audio);
        } catch (Throwable throwable) {
            logFailure("start", throwable);
            return audio;
        }
    }

    /** Runs while Gboard waits to listen, so even reading the settings is left to the writer. */
    static InputStream tee(Context context, InputStream audio) {
        Recorder recorder = new Recorder(context);
        current = recorder;
        WRITER.execute(() -> purge(context));
        return new RecordingStream(audio, recorder);
    }

    /** Saves the final text of a voice text proto's spans. */
    static void onVoiceText(List<?> spans) {
        Recorder recorder = current;
        if (recorder == null) {
            return;
        }
        try {
            String result = finalText(spans);
            if (result.isEmpty()) {
                return;
            }
            WRITER.execute(() -> recorder.addText(result));
        } catch (Throwable throwable) {
            logFailure("read text of", throwable);
        }
    }

    /** Deletes expired recordings once per process. Cheap once done. */
    static void purgeOnStart() {
        if (purgedOnStart) {
            return;
        }
        Context context = GboardRambler1803OfficialSelectionRuntime.applicationContext();
        if (context == null) {
            return;
        }
        purgedOnStart = true;
        WRITER.execute(() -> purge(context));
    }

    /** The text Gboard would insert from a voice text proto's spans. */
    static String finalText(List<?> spans) throws ReflectiveOperationException {
        StringBuilder text = new StringBuilder();
        for (Object span : spans) {
            text.append(finalText(span));
        }
        return text.toString();
    }

    /** Empty unless Gboard would insert the span too: it must be final and carry a VoiceAction. */
    private static String finalText(Object span) throws ReflectiveOperationException {
        if (span == null
                || !Boolean.TRUE.equals(field(span, "d"))
                || (((Integer) field(span, "b")) & HAS_VOICE_ACTION) == 0) {
            return "";
        }
        Object text = field(span, "c");
        if (text instanceof String && !((String) text).isEmpty()) {
            return (String) text;
        }
        // An edit can have no text of its own; keep what was said.
        Object action = field(span, "j");
        Object transcript = action == null ? null : field(action, "d");
        return transcript instanceof String ? (String) transcript : "";
    }

    private static Object field(Object owner, String name) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(owner);
    }

    // Saved recordings

    enum Outcome { RECORDING, TRANSCRIBING, TEXT, NO_TEXT }

    static final class Recording {
        final long id;
        final File audio;
        final Outcome outcome;
        final String text;

        private Recording(File directory, long id) {
            this.id = id;
            audio = file(directory, id, AUDIO);
            text = readText(file(directory, id, TEXT));
            if (id == openId) {
                outcome = Outcome.RECORDING;
            } else if (id == transcribingId) {
                outcome = Outcome.TRANSCRIBING;
            } else {
                outcome = text != null ? Outcome.TEXT : Outcome.NO_TEXT;
            }
        }

        long durationSeconds() {
            return audio.length() / BYTES_PER_SECOND;
        }
    }

    /** Newest first. */
    static List<Recording> list(Context context) {
        File directory = directory(context);
        List<Recording> recordings = new ArrayList<Recording>();
        for (File file : files(directory)) {
            if (file.getName().endsWith(AUDIO)) {
                recordings.add(new Recording(directory, idOf(file)));
            }
        }
        recordings.sort((left, right) -> Long.compare(right.id, left.id));
        return recordings;
    }

    /** Returns null once the recording is gone. */
    static Recording find(Context context, long id) {
        File directory = directory(context);
        return file(directory, id, AUDIO).exists() ? new Recording(directory, id) : null;
    }

    static long usedBytes(Context context) {
        long bytes = 0L;
        for (File file : files(directory(context))) {
            bytes += file.length();
        }
        return bytes;
    }

    static synchronized void delete(Context context, long id) {
        if (id == openId) {
            return;
        }
        for (File file : files(directory(context))) {
            if (idOf(file) == id) {
                file.delete();
            }
        }
    }

    /** How many recordings the given retention would delete now. */
    static int countExpired(Context context, String retention) {
        int count = 0;
        for (Recording recording : list(context)) {
            if (isExpired(recording.id, retention)) {
                count++;
            }
        }
        return count;
    }

    static synchronized void purge(Context context) {
        try {
            if (GboardRamblerSettings.preferences(context) == null) {
                // The chosen period is unknown, so delete nothing.
                return;
            }
            String retention = GboardRamblerSettings.readRecordingRetention(context);
            for (File file : files(directory(context))) {
                if (isExpired(idOf(file), retention)) {
                    file.delete();
                }
            }
        } catch (Throwable throwable) {
            logFailure("purge", throwable);
        }
    }

    private static boolean isExpired(long id, String retention) {
        return id != openId && System.currentTimeMillis() - id
                >= GboardRamblerSettings.recordingRetentionMs(retention);
    }

    // Retry

    /** The way to transcribe a saved recording; without one there is no Retry. */
    public static void setTranscriber(GboardRamblerTranscriber newTranscriber) {
        transcriber = newTranscriber;
    }

    static boolean hasTranscriber() {
        return transcriber != null;
    }

    static boolean isTranscribing() {
        return transcribingId != 0L;
    }

    interface RetryCallback {
        /** @param failure null once the text is saved */
        void onFinished(Throwable failure);
    }

    static void retry(Context context, long id, RetryCallback callback) {
        GboardRamblerTranscriber retryTranscriber = transcriber;
        if (retryTranscriber == null || isTranscribing()) {
            return;
        }
        transcribingId = id;
        new Thread(() -> {
            Throwable failure = null;
            try {
                File directory = directory(context);
                String text = retryTranscriber.transcribe(context, file(directory, id, AUDIO));
                if (text == null || text.isEmpty()) {
                    throw new IOException("no text");
                }
                saveText(directory, id, text);
            } catch (Throwable throwable) {
                logFailure("transcribe", throwable);
                failure = throwable;
            }
            transcribingId = 0L;
            callback.onFinished(failure);
        }, "rambler-retry").start();
    }

    // Files

    private static File directory(Context context) {
        // Never backed up, and unreadable to other apps.
        return new File(context.getNoBackupFilesDir(), DIRECTORY);
    }

    private static File file(File directory, long id, String extension) {
        return new File(directory, id + extension);
    }

    private static List<File> files(File directory) {
        File[] files = directory.listFiles((parent, name) -> name.matches("\\d+\\..+"));
        return files == null ? new ArrayList<File>() : Arrays.asList(files);
    }

    private static long idOf(File file) {
        String name = file.getName();
        return Long.parseLong(name.substring(0, name.indexOf('.')));
    }

    private static String readText(File file) {
        try {
            return file.exists()
                    ? new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8)
                    : null;
        } catch (IOException ignored) {
            return null;
        }
    }

    private static synchronized void saveText(File directory, long id, String text)
            throws IOException {
        if (!file(directory, id, AUDIO).exists()) {
            return;
        }
        // Rename into place, so a kill never leaves half a text.
        File partial = file(directory, id, TEXT + ".tmp");
        Files.write(partial.toPath(), text.getBytes(StandardCharsets.UTF_8));
        if (!partial.renameTo(file(directory, id, TEXT))) {
            throw new IOException("rename failed");
        }
    }

    /** Only the class: a message could carry a path or text. */
    private static void logFailure(String action, Throwable throwable) {
        try {
            Log.w(TAG, "Failed to " + action + " Rambler recording: "
                    + throwable.getClass().getSimpleName());
        } catch (Throwable ignored) {
        }
    }

    /** One recording in progress. Everything but construction runs on the writer thread. */
    private static final class Recorder {
        private final Context context;
        private File directory;
        private long id;
        private OutputStream output;
        private boolean stopped;

        Recorder(Context context) {
            this.context = context;
        }

        void append(byte[] audio) {
            if (stopped) {
                return;
            }
            try {
                if (output == null) {
                    if (GboardRamblerSettings.RETENTION_OFF.equals(
                            GboardRamblerSettings.readRecordingRetention(context))) {
                        stopped = true;
                        return;
                    }
                    open();
                }
                output.write(audio);
            } catch (Throwable throwable) {
                // For example a full disk. Keep what was saved so far.
                logFailure("save", throwable);
                stop();
            }
        }

        private void open() throws IOException {
            File target = directory(context);
            target.mkdirs();
            long start = System.currentTimeMillis();
            // Append, so a repeated start time can never erase an older recording.
            output = new FileOutputStream(file(target, start, AUDIO), true);
            directory = target;
            id = start;
            openId = start;
        }

        void stop() {
            if (stopped) {
                return;
            }
            stopped = true;
            try {
                if (output != null) {
                    output.close();
                }
            } catch (Throwable throwable) {
                logFailure("close", throwable);
            }
            if (openId == id) {
                openId = 0L;
            }
        }

        void addText(String text) {
            if (directory == null) {
                return;
            }
            try {
                String earlier = readText(file(directory, id, TEXT));
                saveText(directory, id, earlier == null ? text : earlier + "\n" + text);
            } catch (Throwable throwable) {
                logFailure("save text of", throwable);
            }
        }
    }

    private static final class RecordingStream extends FilterInputStream {
        private final Recorder recorder;

        RecordingStream(InputStream audio, Recorder recorder) {
            super(audio);
            this.recorder = recorder;
        }

        @Override
        public int read(byte[] buffer, int offset, int length) throws IOException {
            int count = super.read(buffer, offset, length);
            try {
                if (count > 0) {
                    byte[] audio = Arrays.copyOfRange(buffer, offset, offset + count);
                    WRITER.execute(() -> recorder.append(audio));
                } else if (count < 0) {
                    WRITER.execute(recorder::stop);
                }
            } catch (Throwable throwable) {
                logFailure("queue", throwable);
            }
            return count;
        }

        @Override
        public void close() throws IOException {
            try {
                WRITER.execute(recorder::stop);
            } catch (Throwable throwable) {
                logFailure("queue", throwable);
            }
            super.close();
        }
    }

    static void awaitWriterForTests() throws Exception {
        WRITER.submit(() -> {
        }).get();
    }

    static void resetForTests() throws Exception {
        awaitWriterForTests();
        current = null;
        openId = 0L;
        transcribingId = 0L;
        purgedOnStart = false;
        transcriber = null;
    }
}
