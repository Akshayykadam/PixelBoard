/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.rambler;

import android.content.Context;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.ConnectException;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Transcribes a saved recording the way Gboard's own Rambler Retry does: the audio, encoded as
 * Ogg Opus by Gboard's encoder, goes to its network recognizer in one batch call. The text comes
 * back only here, so it is never typed into a field and never lands on another recording.
 *
 * <p>Gboard 18.8.3 names: kun is its network recognizer and kun.n (kth.n) its batch Retry;
 * krl.s builds the session params (ktt); qhw.e holds the metrics logger. The callback, ktf,
 * reports text with k(abhx), an error with b(kte) or f() and the end with j(); i(sna) only says the
 * mic stopped. Gboard's own provider for kun is registered only once its voice module loads,
 * which a settings screen cannot wait for, so this builds kun itself. On other versions the
 * names do not resolve, so there is no transcriber and no Retry.</p>
 */
final class GboardRamblerS3Transcriber implements GboardRamblerTranscriber {
    /** A 290 s recording took about 30 s on the emulator. */
    private static final long TIMEOUT_MS = 120_000L;
    /** What Gboard's OggOpusInputStream feeds its encoder at a time. */
    private static final int CHUNK_BYTES = 2048;

    private final ClassLoader loader;
    private final AtomicReference<?> metrics;
    private final Constructor<?> newRecognizer;
    private final Constructor<?> newVoiceUtils;
    private final Method sessionParams;
    private final Method recognize;
    private final Method stopRecognition;
    private final Class<?> callbackType;
    private final Class<?> encoderType;
    private final Method encoderInit;
    private final Method encode;
    private final Method encoderFlush;
    private final Method encoderFree;

    /** Returns null unless this Gboard has everything a retry needs. */
    static GboardRamblerTranscriber create(ClassLoader loader) {
        try {
            return new GboardRamblerS3Transcriber(loader);
        } catch (Throwable ignored) {
            return null;
        }
    }

    private GboardRamblerS3Transcriber(ClassLoader loader) throws ReflectiveOperationException {
        this.loader = loader;
        Class<?> params = Class.forName("ktt", false, loader);
        callbackType = Class.forName("ktf", false, loader);
        Class<?> metricsType = Class.forName("qhw", false, loader);
        metrics = (AtomicReference<?>) accessible(metricsType.getDeclaredField("e")).get(null);
        newRecognizer = accessible(Class.forName("kun", false, loader).getDeclaredConstructor(
                Context.class, metricsType, Class.forName("smi", false, loader)));
        Class<?> voiceUtils = Class.forName("krl", false, loader);
        newVoiceUtils = accessible(voiceUtils.getDeclaredConstructor(Context.class));
        sessionParams = accessible(
                voiceUtils.getDeclaredMethod("s", EditorInfo.class, Object.class));
        Class<?> recognizerType = Class.forName("kth", false, loader);
        recognize = accessible(recognizerType.getDeclaredMethod("n",
                byte[].class, params, Class.forName("ksl", false, loader), callbackType));
        stopRecognition = accessible(recognizerType.getDeclaredMethod("j"));
        // Its native methods keep their names on every version.
        encoderType = Class.forName("com.google.audio.hearing.common.OggOpusEncoder", false,
                loader);
        encoderInit = accessible(encoderType.getDeclaredMethod(
                "init", int.class, int.class, int.class, boolean.class));
        encode = accessible(encoderType.getDeclaredMethod(
                "processAudioBytes", long.class, byte[].class, int.class, int.class));
        encoderFlush = accessible(encoderType.getDeclaredMethod("flush", long.class));
        encoderFree = accessible(encoderType.getDeclaredMethod("free", long.class));
    }

    @Override
    public String transcribe(Context context, File pcm) throws Exception {
        Context application = context.getApplicationContext();
        byte[] opus = encode(pcm);
        Result result = new Result(TIMEOUT_MS);
        Object recognizer = newRecognizer.newInstance(application, metrics.get(), null);
        try {
            // Rambler's flags follow its selection. This thread asks for Rambler whatever is
            // selected, so the unary recognizer that lets a long recording through is on.
            GboardRambler1803OfficialSelectionRuntime.enterVoiceSettingsScope();
            try {
                Bundle session = new Bundle();
                session.putString("session_type", "jetson");
                GboardRamblerDictationRuntime.applyDictationPreferences(null, session);
                Object params = sessionParams.invoke(
                        newVoiceUtils.newInstance(application), null, session);
                Object callback = Proxy.newProxyInstance(
                        loader, new Class<?>[] {callbackType}, result::onCall);
                recognize.invoke(recognizer, opus, params, null, callback);
            } finally {
                GboardRambler1803OfficialSelectionRuntime.exitVoiceSettingsScope();
            }
            return result.await();
        } finally {
            stop(recognizer);
        }
    }

    /**
     * The call may have bound the process to Wi-Fi, and only stopRecognition unbinds it. The
     * rest of what it clears belongs to this recognizer alone. A live dictation running alongside
     * may also have bound the process, to the same active network; unbinding only moves its next
     * new connection to the default network, as its own stop would.
     */
    private void stop(Object recognizer) {
        try {
            stopRecognition.invoke(recognizer);
        } catch (Exception ignored) {
            // The text, or the failure, matters more than tidying up.
        }
    }

    /** Raw 16 kHz mono 16-bit audio to Ogg Opus, as Gboard caches it for its own Retry. */
    private byte[] encode(File pcm) throws Exception {
        byte[] audio = Files.readAllBytes(pcm.toPath());
        // Initialising the class loads the native encoder.
        Class.forName(encoderType.getName(), true, loader);
        Object encoder = encoderType.getDeclaredConstructor().newInstance();
        long handle = (Long) encoderInit.invoke(encoder, 1, 24_000, 16_000, true);
        try {
            ByteArrayOutputStream opus = new ByteArrayOutputStream();
            int length = audio.length & ~1;
            for (int offset = 0; offset < length; offset += CHUNK_BYTES) {
                byte[] chunk = Arrays.copyOfRange(
                        audio, offset, Math.min(length, offset + CHUNK_BYTES));
                opus.write((byte[]) encode.invoke(encoder, handle, chunk, 0, chunk.length));
            }
            opus.write((byte[]) encoderFlush.invoke(encoder, handle));
            return opus.toByteArray();
        } finally {
            encoderFree.invoke(encoder, handle);
        }
    }

    private static <T extends java.lang.reflect.AccessibleObject> T accessible(T member) {
        member.setAccessible(true);
        return member;
    }

    /** Gboard's callback, ktf. Nothing thrown here may reach Gboard. */
    static final class Result {
        private final CountDownLatch finished = new CountDownLatch(1);
        private final StringBuilder text = new StringBuilder();
        private final long timeoutMs;
        private volatile Exception failure;

        Result(long timeoutMs) {
            this.timeoutMs = timeoutMs;
        }

        Object onCall(Object proxy, Method method, Object[] args) {
            switch (method.getName()) {
                case "k":
                    addText(args[0]);
                    return null;
                case "b":
                    // kte is an enum: NETWORK, SERVER_PROTOCOL, SERVER_QUOTA_DRAINED, OTHER...
                    // NETWORK covers every gRPC error, quota and auth included, not only offline.
                    String reason = String.valueOf(args[0]);
                    finish("NETWORK".equals(reason)
                            ? new ConnectException(reason) : new Exception(reason));
                    return null;
                case "f":
                    // Gboard's start failed, with no b to follow.
                    finish(new Exception("start failed"));
                    return null;
                case "j":
                    // onStopRecognition. i(sna) is onStopListening, which comes first.
                    finished.countDown();
                    return null;
                case "hashCode":
                    return System.identityHashCode(proxy);
                case "equals":
                    return proxy == args[0];
                case "toString":
                    return "GboardRamblerS3Transcriber";
                default:
                    return null;
            }
        }

        private void addText(Object voiceText) {
            try {
                Field spans = voiceText.getClass().getDeclaredField("b");
                spans.setAccessible(true);
                String finalText =
                        GboardRamblerRecordings.finalText((List<?>) spans.get(voiceText));
                synchronized (text) {
                    if (!finalText.isEmpty()) {
                        text.append(text.length() == 0 ? "" : "\n").append(finalText);
                    }
                }
            } catch (Exception exception) {
                finish(exception);
            }
        }

        private void finish(Exception exception) {
            failure = exception;
            finished.countDown();
        }

        /** Blocks until Gboard is done, then returns its text or throws its error. */
        String await() throws Exception {
            if (!finished.await(timeoutMs, TimeUnit.MILLISECONDS)) {
                throw new TimeoutException("no answer in " + timeoutMs + " ms");
            }
            if (failure != null) {
                throw failure;
            }
            synchronized (text) {
                return text.toString();
            }
        }
    }
}
