package com.akshaykadam.pixelboard.extension.rambler;

import org.junit.Assert;
import org.junit.Test;

import java.lang.reflect.Proxy;
import java.net.ConnectException;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.TimeoutException;

public final class GboardRamblerS3TranscriberTest {
    /** Gboard 18.8.3's ktf, as far as the transcriber uses it. */
    interface FakeCallback {
        void b(Object error);

        void f();

        void i(Object stopReason);

        void j();

        void k(Object voiceText);
    }

    enum FakeError { NETWORK, OTHER }

    @SuppressWarnings("unused")
    private static final class FakeVoiceText {
        final List<Object> b;

        FakeVoiceText(Object... spans) {
            b = Arrays.asList(spans);
        }
    }

    @SuppressWarnings("unused")
    private static final class FakeAction {
        String d = "";
    }

    @SuppressWarnings("unused")
    private static final class FakeSpan {
        int b = 64;
        String c;
        boolean d;
        FakeAction j = new FakeAction();

        FakeSpan(String text, boolean isFinal) {
            c = text;
            d = isFinal;
        }
    }

    @Test
    public void isMissingWithoutGboard() {
        Assert.assertNull(GboardRamblerS3Transcriber.create(getClass().getClassLoader()));
    }

    @Test
    public void joinsFinalTextUntilGboardIsDone() throws Exception {
        GboardRamblerS3Transcriber.Result result = new GboardRamblerS3Transcriber.Result(5_000L);
        FakeCallback callback = callback(result);
        callback.k(new FakeVoiceText(new FakeSpan("Partial", false)));
        callback.k(new FakeVoiceText(new FakeSpan("One. ", true), new FakeSpan("Two.", true)));
        // onStopListening comes before the last text and must not end the wait.
        callback.i(FakeError.OTHER);
        callback.k(new FakeVoiceText(new FakeSpan("Three.", true)));
        callback.j();
        Assert.assertEquals("One. Two.\nThree.", result.await());
    }

    @Test
    public void reportsNoConnectionApartFromOtherErrors() throws Exception {
        GboardRamblerS3Transcriber.Result offline = new GboardRamblerS3Transcriber.Result(5_000L);
        callback(offline).b(FakeError.NETWORK);
        assertThrows(ConnectException.class, offline);

        GboardRamblerS3Transcriber.Result other = new GboardRamblerS3Transcriber.Result(5_000L);
        callback(other).b(FakeError.OTHER);
        Exception failure = assertThrows(Exception.class, other);
        Assert.assertFalse(failure instanceof ConnectException);
        Assert.assertEquals("OTHER", failure.getMessage());
    }

    @Test
    public void aFailedStartEndsTheWait() throws Exception {
        GboardRamblerS3Transcriber.Result result = new GboardRamblerS3Transcriber.Result(5_000L);
        callback(result).f();
        Exception failure = assertThrows(Exception.class, result);
        Assert.assertFalse(failure instanceof ConnectException);
    }

    @Test
    public void timesOutWithoutAnAnswer() throws Exception {
        assertThrows(TimeoutException.class, new GboardRamblerS3Transcriber.Result(10L));
    }

    private static FakeCallback callback(GboardRamblerS3Transcriber.Result result) {
        return (FakeCallback) Proxy.newProxyInstance(FakeCallback.class.getClassLoader(),
                new Class<?>[] {FakeCallback.class}, result::onCall);
    }

    private static <T extends Exception> T assertThrows(
            Class<T> type, GboardRamblerS3Transcriber.Result result) throws Exception {
        try {
            result.await();
        } catch (Exception exception) {
            Assert.assertTrue(exception.toString(), type.isInstance(exception));
            return type.cast(exception);
        }
        throw new AssertionError("expected " + type.getSimpleName());
    }
}
