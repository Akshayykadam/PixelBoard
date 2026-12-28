package com.akshaykadam.pixelboard.extension.clipboard;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.ClipboardManager;
import android.content.Context;
import android.net.Uri;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public class GboardClipboardSyncRuntimeTest {

    static class FakeClipboardDataHandler implements ClipboardManager.OnPrimaryClipChangedListener {
        Context c;
        ClipboardManager d;
        final AtomicBoolean suggestionVisible = new AtomicBoolean(true);
        final AtomicBoolean resetCalled = new AtomicBoolean(false);
        final AtomicBoolean clipChangedCalled = new AtomicBoolean(false);

        FakeClipboardDataHandler(Context context) {
            this.c = context;
        }

        // On Gboard 18.8.3 r() resets the primary clip, it does not check screenshots.
        public void r() {
            resetCalled.set(true);
            suggestionVisible.set(false);
        }

        @Override
        public void onPrimaryClipChanged() {
            clipChangedCalled.set(true);
        }
    }

    static class FakeClipboardDataHandlerWithScreenshot extends FakeClipboardDataHandler {
        android.database.ContentObserver p;
        final AtomicBoolean qCalled = new AtomicBoolean(false);
        final AtomicBoolean observerDispatched = new AtomicBoolean(false);

        FakeClipboardDataHandlerWithScreenshot(Context context) {
            super(context);
            this.p = new android.database.ContentObserver(null) {
                @Override
                public void onChange(boolean selfChange, android.net.Uri uri) {
                    observerDispatched.set(true);
                }

                @Override
                public void onChange(boolean selfChange) {
                    observerDispatched.set(true);
                }
            };
        }

        public void q(boolean enable) {
            qCalled.set(enable);
        }
    }

    static class ModernClipboardDataHandler extends FakeClipboardDataHandlerWithScreenshot {
        final AtomicBoolean vCalled = new AtomicBoolean(false);

        ModernClipboardDataHandler(Context context) {
            super(context);
        }

        public void v(boolean enable) {
            vCalled.set(enable);
        }
    }

    @Test
    public void testSyncOnStartInputView_nullHandlerDoesNotThrow() {
        GboardClipboardSyncRuntime.syncOnStartInputView(null, "q");
    }

    @Test
    public void testSyncOnStartInputView_initializesClipboardManagerAndTriggersSync() {
        Context context = RuntimeEnvironment.getApplication();
        FakeClipboardDataHandler handler = new FakeClipboardDataHandler(context);

        // Before sync, ClipboardManager field d is null (as on Android 10+ devices)
        GboardClipboardSyncRuntime.syncOnStartInputView(handler, "q");

        // ClipboardManager must have been initialized from Context
        assertNotNull(handler.d);
        // onPrimaryClipChanged must have been invoked
        assertTrue(handler.clipChangedCalled.get());
    }

    @Test
    public void testSyncOnStartInputView_startsLegacyObserverWithoutResettingSuggestion() {
        Context context = RuntimeEnvironment.getApplication();
        FakeClipboardDataHandlerWithScreenshot handler = new FakeClipboardDataHandlerWithScreenshot(context);

        GboardClipboardSyncRuntime.syncOnStartInputView(handler, "q");

        // ContentObserver q(true) must have been invoked
        assertTrue(handler.qCalled.get());
        // Null URI notifications are ignored by the native screenshot observer.
        assertFalse(handler.observerDispatched.get());
        assertFalse(handler.resetCalled.get());
        assertTrue(handler.suggestionVisible.get());
        // onPrimaryClipChanged must have been invoked
        assertTrue(handler.clipChangedCalled.get());
    }

    @Test
    public void modernObserverStartsWithoutClearingScreenshotSuggestionAcrossInputSessions() {
        ModernClipboardDataHandler handler = new ModernClipboardDataHandler(RuntimeEnvironment.getApplication());

        GboardClipboardSyncRuntime.syncOnStartInputView(handler, "v");
        GboardClipboardSyncRuntime.syncOnStartInputView(handler, "v");

        assertTrue(handler.vCalled.get());
        assertFalse(handler.qCalled.get());
        assertFalse(handler.resetCalled.get());
        assertTrue(handler.suggestionVisible.get());
        assertTrue(handler.clipChangedCalled.get());
    }

    @Test
    public void screenshotOptOutBlocksObserverAndQueuedImportButStillSyncsCopiedText() {
        Context context = RuntimeEnvironment.getApplication();
        var prefs = GboardClipboardHistorySettings.gboardPreferences(context);
        prefs.edit().putBoolean(GboardScreenshotClipboardRuntime.PREF_KEY_ENABLED, false).commit();
        try {
            ModernClipboardDataHandler handler = new ModernClipboardDataHandler(context);
            GboardClipboardSyncRuntime.syncOnStartInputView(handler, "v");

            assertFalse(handler.vCalled.get());
            assertTrue(handler.clipChangedCalled.get());
            assertFalse(GboardScreenshotClipboardRuntime.shouldImport(
                    context, Uri.parse("content://media/external/images/media/1"), "Screenshot.png"));

            prefs.edit().putBoolean(GboardScreenshotClipboardRuntime.PREF_KEY_ENABLED, true).commit();
            GboardClipboardSyncRuntime.syncOnStartInputView(handler, "v");
            assertTrue(handler.vCalled.get());
        } finally {
            prefs.edit().remove(GboardScreenshotClipboardRuntime.PREF_KEY_ENABLED).commit();
        }
    }
}
