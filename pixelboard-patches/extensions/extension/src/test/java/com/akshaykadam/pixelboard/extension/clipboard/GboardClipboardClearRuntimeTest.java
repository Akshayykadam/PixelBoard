package com.akshaykadam.pixelboard.extension.clipboard;

import android.util.SparseArray;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;

@RunWith(RobolectricTestRunner.class)
public final class GboardClipboardClearRuntimeTest {

    @Before
    public void setUp() {
        GboardClipboardClearRuntime.configure("c|n|d|n|ap|gO");
    }

    @Test
    public void clearItemsUnpinnedOnlySkipsSentinelsAndPinnedItems() {
        FakeClipItem sentinel = new FakeClipItem(-1L, false);
        FakeClipItem pinned = new FakeClipItem(101L, true);
        FakeClipItem unpinned1 = new FakeClipItem(102L, false);
        FakeClipItem unpinned2 = new FakeClipItem(103L, false);

        FakeAdapter adapter = new FakeAdapter(Arrays.asList(sentinel, pinned, unpinned1, unpinned2));
        FakeClipboardKeyboard keyboard = new FakeClipboardKeyboard(adapter);

        GboardClipboardClearRuntime.clearItems(keyboard, false);

        assertEquals(1, adapter.notifyCount);
        assertFalse(keyboard.lastKeepEditMode);
        assertEquals(2, keyboard.lastDeleted.size());
        assertTrue(keyboard.lastDeleted.keyAt(0) < 0);
        assertTrue(keyboard.lastDeleted.indexOfValue(unpinned1) >= 0);
        assertTrue(keyboard.lastDeleted.indexOfValue(unpinned2) >= 0);
        assertEquals(Arrays.asList(sentinel, pinned), adapter.n);
    }

    @Test
    public void clearItemsAllDeletesPinnedAndUnpinnedWhilePreservingSentinels() {
        FakeClipItem sentinel = new FakeClipItem(-1L, false);
        FakeClipItem pinned = new FakeClipItem(201L, true);
        FakeClipItem unpinned = new FakeClipItem(202L, false);

        FakeAdapter adapter = new FakeAdapter(Arrays.asList(sentinel, pinned, unpinned));
        FakeClipboardKeyboard keyboard = new FakeClipboardKeyboard(adapter);

        GboardClipboardClearRuntime.clearItems(keyboard, true);

        assertEquals(1, adapter.notifyCount);
        assertEquals(2, keyboard.lastDeleted.size());
        assertTrue(keyboard.lastDeleted.indexOfValue(pinned) >= 0);
        assertTrue(keyboard.lastDeleted.indexOfValue(unpinned) >= 0);
        assertEquals(1, adapter.n.size());
        assertEquals(sentinel, adapter.n.get(0));
    }

    private static final class FakeClipItem {
        final long d;
        private final boolean pinned;

        FakeClipItem(long id, boolean pinned) {
            this.d = id;
            this.pinned = pinned;
        }

        @SuppressWarnings("unused")
        public boolean n() {
            return pinned;
        }
    }

    private static final class FakeAdapter {
        final List<FakeClipItem> n;
        int notifyCount;

        FakeAdapter(List<FakeClipItem> initial) {
            this.n = new ArrayList<>(initial);
        }

        @SuppressWarnings("unused")
        public void gO() {
            notifyCount++;
        }
    }

    private static final class FakeClipboardKeyboard {
        final FakeAdapter c;
        SparseArray<Object> lastDeleted;
        boolean lastKeepEditMode = true;

        FakeClipboardKeyboard(FakeAdapter adapter) {
            this.c = adapter;
        }

        @SuppressWarnings("unused")
        private void ap(SparseArray<Object> items, boolean keepEditMode) {
            this.lastDeleted = items;
            this.lastKeepEditMode = keepEditMode;
            for (int i = 0; i < items.size(); i++) {
                c.n.remove(items.valueAt(i));
            }
        }
    }
}
