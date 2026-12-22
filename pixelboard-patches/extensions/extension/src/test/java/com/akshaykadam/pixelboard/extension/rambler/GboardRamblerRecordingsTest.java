package com.akshaykadam.pixelboard.extension.rambler;

import android.content.Context;
import android.content.ContextWrapper;

import com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsTestHost;

import org.junit.After;
import org.junit.Assert;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

@RunWith(RobolectricTestRunner.class)
public final class GboardRamblerRecordingsTest {
    private static final long DAY_MS = TimeUnit.DAYS.toMillis(1);

    private Context context;
    private File directory;

    @SuppressWarnings("unused")
    private static final class FakeAction {
        String d;
    }

    @SuppressWarnings("unused")
    private static final class FakeSpan {
        int b = 64;
        String c;
        boolean d;
        FakeAction j = new FakeAction();

        FakeSpan(String text, boolean isFinal, String transcript) {
            c = text;
            d = isFinal;
            j.d = transcript;
        }
    }

    @Before
    @After
    public void reset() throws Exception {
        GboardRamblerRecordings.resetForTests();
        GboardRamblerSettings.resetForTests();
        context = RuntimeEnvironment.getApplication();
        directory = new File(context.getNoBackupFilesDir(), "rambler_recordings");
        GboardRamblerSettings.writeRecordingRetention(
                context, GboardRamblerSettings.DEFAULT_RECORDING_RETENTION);
    }

    @Test
    public void savesExactlyWhatGboardReads() throws Exception {
        byte[] audio = audio(5_000);
        InputStream tee = GboardRamblerRecordings.tee(context, new ByteArrayInputStream(audio));

        byte[] read = readAll(tee);
        tee.close();

        Assert.assertArrayEquals(audio, read);
        GboardRamblerRecordings.Recording recording = only();
        Assert.assertArrayEquals(audio, Files.readAllBytes(recording.audio.toPath()));
        Assert.assertEquals(GboardRamblerRecordings.Outcome.NO_TEXT, recording.outcome);
    }

    @Test
    public void audioIsOnDiskWhileStillRecording() throws Exception {
        InputStream tee = GboardRamblerRecordings.tee(
                context, new ByteArrayInputStream(audio(64_000)));
        tee.read(new byte[32_000], 0, 32_000);

        GboardRamblerRecordings.Recording recording = only();
        Assert.assertEquals(32_000L, recording.audio.length());
        Assert.assertEquals(1L, recording.durationSeconds());
        Assert.assertEquals(GboardRamblerRecordings.Outcome.RECORDING, recording.outcome);

        GboardRamblerRecordings.delete(context, recording.id);
        GboardRamblerSettings.writeRecordingRetention(
                context, GboardRamblerSettings.RETENTION_OFF);
        GboardRamblerRecordings.purge(context);
        Assert.assertTrue("a recording in progress is never deleted", recording.audio.exists());
    }

    @Test
    public void streamsThatAreNotALiveMicrophoneAreLeftAlone() {
        InputStream replay = new ByteArrayInputStream(audio(10));
        Assert.assertSame(replay, GboardRamblerRecordings.teeMicrophone(replay, false));
        Assert.assertNull(GboardRamblerRecordings.teeMicrophone(null, false));
    }

    @Test
    public void finalTextIsAppendedAndPartialsAreIgnored() throws Exception {
        record(100);
        GboardRamblerRecordings.onVoiceText(spans(new FakeSpan("part", false, "")));
        Assert.assertNull(only().text);

        GboardRamblerRecordings.onVoiceText(spans(new FakeSpan("Grüße", true, "")));
        Assert.assertEquals("Grüße", only().text);
        Assert.assertEquals(GboardRamblerRecordings.Outcome.TEXT, only().outcome);

        GboardRamblerRecordings.onVoiceText(spans(new FakeSpan("", true, "")));
        GboardRamblerRecordings.onVoiceText(spans(new FakeSpan("later", true, "")));
        Assert.assertEquals("Grüße\nlater", only().text);
    }

    @Test
    public void finalsWithoutAVoiceActionAreIgnored() throws Exception {
        record(100);
        FakeSpan raw = new FakeSpan("raw", true, "");
        raw.b = 0;
        GboardRamblerRecordings.onVoiceText(spans(raw));
        Assert.assertEquals(GboardRamblerRecordings.Outcome.NO_TEXT, only().outcome);

        GboardRamblerRecordings.onVoiceText(spans(new FakeSpan("real", true, "")));
        Assert.assertEquals("real", only().text);
    }

    @Test
    public void emptyFinalTextFallsBackToTheTranscript() throws Exception {
        record(100);
        GboardRamblerRecordings.onVoiceText(spans(new FakeSpan("", true, "what was said")));
        Assert.assertEquals("what was said", only().text);
    }

    @Test
    public void filteredVoiceTextIsSaved() throws Exception {
        record(100);
        GboardRamblerDictationRuntimeTest.FakeProto proto =
                new GboardRamblerDictationRuntimeTest.FakeProto();
        proto.b = (List) spans(new FakeSpan("hello", true, ""));
        GboardRamblerDictationRuntime.filterVoiceText(proto);
        Assert.assertEquals("hello", only().text);
    }

    @Test
    public void aNewRecordingNeverPassesItsTextToAnOlderOne() throws Exception {
        record(100);
        GboardRamblerSettings.writeRecordingRetention(
                context, GboardRamblerSettings.RETENTION_FOREVER);
        GboardRamblerRecordings.teeMicrophone(new ByteArrayInputStream(audio(10)), true);
        GboardRamblerRecordings.onVoiceText(spans(new FakeSpan("second", true, "")));
        Assert.assertNull(only().text);
    }

    @Test
    public void aFailedSaveNeverReachesDictation() throws Exception {
        Files.write(directory.toPath(), new byte[0]);
        try {
            byte[] audio = audio(5_000);
            InputStream tee = GboardRamblerRecordings.tee(
                    context, new ByteArrayInputStream(audio));
            Assert.assertArrayEquals(audio, readAll(tee));
            tee.close();
            GboardRamblerRecordings.onVoiceText(spans(new FakeSpan("text", true, "")));
            GboardRamblerRecordings.awaitWriterForTests();
        } finally {
            directory.delete();
        }
    }

    @Test
    public void aContextWithoutStorageNeverReachesDictation() throws Exception {
        Context broken = new ContextWrapper(context) {
            @Override
            public File getNoBackupFilesDir() {
                throw new IllegalStateException("locked");
            }
        };
        byte[] audio = audio(100);
        Assert.assertArrayEquals(audio, readAll(
                GboardRamblerRecordings.tee(broken, new ByteArrayInputStream(audio))));
        GboardRamblerRecordings.awaitWriterForTests();
    }

    @Test
    public void microphoneFailuresStillReachGboard() throws Exception {
        InputStream tee = GboardRamblerRecordings.tee(context, new InputStream() {
            @Override
            public int read() throws IOException {
                throw new IOException("mic");
            }

            @Override
            public int read(byte[] buffer, int offset, int length) throws IOException {
                throw new IOException("mic");
            }
        });
        Assert.assertThrows(IOException.class, () -> tee.read(new byte[4], 0, 4));
    }

    @Test
    public void offSavesNothing() throws Exception {
        GboardRamblerSettings.writeRecordingRetention(
                context, GboardRamblerSettings.RETENTION_OFF);
        record(100);
        GboardRamblerRecordings.awaitWriterForTests();
        Assert.assertTrue(GboardRamblerRecordings.list(context).isEmpty());
        Assert.assertNull(directory.list());
    }

    @Test
    public void startingNeverTouchesStorageOnGboardsThread() throws Exception {
        List<Thread> threads = Collections.synchronizedList(new ArrayList<Thread>());
        Context watched = new ContextWrapper(context) {
            @Override
            public Context getApplicationContext() {
                threads.add(Thread.currentThread());
                return super.getApplicationContext();
            }

            @Override
            public File getNoBackupFilesDir() {
                threads.add(Thread.currentThread());
                return super.getNoBackupFilesDir();
            }
        };
        InputStream tee = GboardRamblerRecordings.tee(
                watched, new ByteArrayInputStream(audio(100)));
        readAll(tee);
        tee.close();
        GboardRamblerRecordings.awaitWriterForTests();
        Assert.assertFalse(threads.isEmpty());
        Assert.assertFalse(threads.contains(Thread.currentThread()));
    }

    @Test
    public void purgeDeletesAudioAndTextPastTheChosenPeriod() throws Exception {
        long now = System.currentTimeMillis();
        long recent = now - DAY_MS / 2;
        long old = now - 8 * DAY_MS;
        fake(recent);
        fake(old);
        Files.write(new File(directory, old + ".txt").toPath(), new byte[] {1});

        Assert.assertEquals(0, GboardRamblerRecordings.countExpired(
                context, GboardRamblerSettings.RETENTION_FOREVER));
        Assert.assertEquals(1, GboardRamblerRecordings.countExpired(
                context, GboardRamblerSettings.RETENTION_1_DAY));
        Assert.assertEquals(2, GboardRamblerRecordings.countExpired(
                context, GboardRamblerSettings.RETENTION_OFF));

        GboardRamblerRecordings.purge(context);

        Assert.assertEquals(recent, only().id);
        Assert.assertEquals(1, directory.list().length);
    }

    @Test
    public void aShorterPeriodAsksBeforeDeleting() throws Exception {
        fake(System.currentTimeMillis() - 2 * DAY_MS);
        boolean[] asked = {false};
        GboardPatchesSettingsTestHost host = new GboardPatchesSettingsTestHost(context) {
            @Override
            public void showManagedDialog(
                    com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsContract
                            .ManagedDialogAction action) {
                asked[0] = true;
            }
        };

        GboardRamblerRecordingsSettingsFeature.chooseRetention(
                host, GboardRamblerSettings.RETENTION_1_DAY);
        Assert.assertTrue(asked[0]);
        Assert.assertEquals(GboardRamblerSettings.RETENTION_7_DAYS,
                GboardRamblerSettings.readRecordingRetention(context));
        only();

        asked[0] = false;
        GboardRamblerRecordingsSettingsFeature.chooseRetention(
                host, GboardRamblerSettings.RETENTION_30_DAYS);
        Assert.assertFalse(asked[0]);
        Assert.assertEquals(GboardRamblerSettings.RETENTION_30_DAYS,
                GboardRamblerSettings.readRecordingRetention(context));
    }

    @Test
    public void listIsNewestFirstAndDeleteRemovesEveryFile() throws Exception {
        long now = System.currentTimeMillis();
        fake(now - 2_000);
        fake(now - 1_000);
        Files.write(new File(directory, (now - 1_000) + ".txt").toPath(), new byte[0]);
        Assert.assertEquals(now - 1_000, GboardRamblerRecordings.list(context).get(0).id);
        Assert.assertEquals(64_000L, GboardRamblerRecordings.usedBytes(context));

        GboardRamblerRecordings.delete(context, now - 1_000);
        Assert.assertEquals(1, directory.list().length);
        Assert.assertNull(GboardRamblerRecordings.find(context, now - 1_000));
    }

    @Test
    public void retrySavesTheTranscribersText() throws Exception {
        record(100);
        long id = only().id;
        Assert.assertFalse(GboardRamblerRecordings.hasTranscriber());

        IOException offline = new IOException("offline");
        Assert.assertSame(offline, retry(id, (c, pcm) -> {
            throw offline;
        }));
        Assert.assertNotNull(retry(id, (c, pcm) -> ""));
        Assert.assertEquals(GboardRamblerRecordings.Outcome.NO_TEXT, only().outcome);

        Assert.assertNull(retry(id, (c, pcm) -> "bytes " + pcm.length()));
        Assert.assertEquals("bytes 100", only().text);
    }

    @Test
    public void wavSourceAddsAHeaderForTheRecordedLength() throws Exception {
        record(100);
        try (GboardRamblerWavSource wav = new GboardRamblerWavSource(only().audio)) {
            Assert.assertEquals(144L, wav.getSize());
            byte[] header = new byte[144];
            Assert.assertEquals(44, wav.readAt(0L, header, 0, 144));
            ByteBuffer buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN);
            Assert.assertEquals("RIFF", new String(header, 0, 4, StandardCharsets.US_ASCII));
            Assert.assertEquals(136, buffer.getInt(4));
            Assert.assertEquals(16_000, buffer.getInt(24));
            Assert.assertEquals(100, buffer.getInt(40));
            byte[] audio = new byte[100];
            Assert.assertEquals(100, wav.readAt(44L, audio, 0, 100));
            Assert.assertArrayEquals(audio(100), audio);
            Assert.assertEquals(-1, wav.readAt(144L, audio, 0, 1));
        }
    }

    /** Returns the failure, or null once the text is saved. */
    private Throwable retry(long id, GboardRamblerTranscriber transcriber) throws Exception {
        GboardRamblerRecordings.setTranscriber(transcriber);
        CountDownLatch finished = new CountDownLatch(1);
        Throwable[] result = {null};
        GboardRamblerRecordings.retry(context, id, failure -> {
            result[0] = failure;
            finished.countDown();
        });
        Assert.assertTrue(finished.await(5, TimeUnit.SECONDS));
        return result[0];
    }

    private void record(int length) throws Exception {
        InputStream tee = GboardRamblerRecordings.tee(
                context, new ByteArrayInputStream(audio(length)));
        readAll(tee);
        tee.close();
    }

    private GboardRamblerRecordings.Recording only() throws Exception {
        GboardRamblerRecordings.awaitWriterForTests();
        List<GboardRamblerRecordings.Recording> recordings = GboardRamblerRecordings.list(context);
        Assert.assertEquals(1, recordings.size());
        return recordings.get(0);
    }

    private void fake(long id) throws IOException {
        directory.mkdirs();
        Files.write(new File(directory, id + ".pcm").toPath(), audio(32_000));
    }

    private static List<?> spans(FakeSpan span) {
        return Collections.singletonList(span);
    }

    private static byte[] audio(int length) {
        byte[] audio = new byte[length];
        for (int i = 0; i < length; i++) {
            audio[i] = (byte) i;
        }
        return audio;
    }

    /** Reads the way Gboard's Opus encoder stream does. */
    private static byte[] readAll(InputStream stream) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buffer = new byte[2_048];
        int count;
        while ((count = stream.read(buffer, 10, 2_000)) != -1) {
            out.write(buffer, 10, count);
        }
        return out.toByteArray();
    }
}
