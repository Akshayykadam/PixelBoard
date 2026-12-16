package com.akshaykadam.pixelboard.extension.emoji;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.text.TextPaint;
import android.view.MotionEvent;
import android.view.View;
import android.widget.TextView;
import java.util.Collections;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;

@RunWith(RobolectricTestRunner.class)
public class GboardCandidateEmojiRuntimeTest {

    @Before
    @After
    public void tearDown() {
        GboardCandidateEmojiRuntime.resetStateForTest();
    }

    @Test
    public void testContainsEmoji_emptyAndNull() {
        assertFalse(GboardCandidateEmojiRuntime.containsEmoji(null));
        assertFalse(GboardCandidateEmojiRuntime.containsEmoji(""));
        assertFalse(GboardCandidateEmojiRuntime.containsEmoji("   "));
    }

    @Test
    public void testContainsEmoji_plainText() {
        assertFalse(GboardCandidateEmojiRuntime.containsEmoji("Hello world"));
        assertFalse(GboardCandidateEmojiRuntime.containsEmoji("1234567890"));
        assertFalse(GboardCandidateEmojiRuntime.containsEmoji("What is this?"));
        assertFalse(GboardCandidateEmojiRuntime.containsEmoji("test@example.com"));
    }

    @Test
    public void testContainsEmoji_surrogatePairs() {
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("😊"));
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("🚀"));
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("🔥"));
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("Good morning 😊"));
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("👍🏻"));
    }

    @Test
    public void testContainsEmoji_bmpSymbolsAndPresentationSelectors() {
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("❤️"));
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("☕️"));
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("✨"));
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("⭐"));
        assertTrue(GboardCandidateEmojiRuntime.containsEmoji("⚡"));
    }

    @Test
    public void testAdjustCandidatePaint_forcesFullAlphaForEmoji() {
        Context context = RuntimeEnvironment.getApplication();
        TextView textView = new TextView(context);
        TextPaint paint = new TextPaint();

        // 60% translucent secondary text color (alpha ~ 0x99)
        int initialColor = 0x99444444;
        paint.setColor(initialColor);
        textView.setText("😊");

        GboardCandidateEmojiRuntime.adjustCandidatePaint(textView, paint);

        assertEquals(255, paint.getAlpha());
        assertEquals(0xFF444444, paint.getColor());
    }

    @Test
    public void testAdjustCandidatePaint_preservesNormalTextPaint() {
        Context context = RuntimeEnvironment.getApplication();
        TextView textView = new TextView(context);
        TextPaint paint = new TextPaint();

        int initialColor = 0x99444444;
        paint.setColor(initialColor);
        textView.setText("suggested");

        GboardCandidateEmojiRuntime.adjustCandidatePaint(textView, paint);

        assertEquals(initialColor, paint.getColor());
    }

    public static class TestCandidate {
        public final CharSequence a;
        public final CandidateSource e;
        public int l;
        public boolean g;

        public TestCandidate(CharSequence a, int l) {
            this(a, l, false);
        }

        public TestCandidate(CharSequence a, int l, boolean g) {
            this(a, l, g, CandidateSource.RECOMMENDATION);
        }

        public TestCandidate(CharSequence a, int l, boolean g, CandidateSource source) {
            this.a = a;
            this.e = source;
            this.l = l;
            this.g = g;
        }
    }

    enum CandidateSource {
        RAW,
        RECOMMENDATION
    }

    public static class TestHolderView {
        public int d = 3;
    }

    public static class TestTouchHolderView extends View {
        private final View firstKey;

        TestTouchHolderView(Context context) {
            super(context);
            firstKey = new View(context);
        }

        public View B(int slot) {
            return slot == 0 ? firstKey : null;
        }
    }

    @Test
    public void candidateRefreshPreservesTheFirstKeysTouchHandler() {
        Context context = RuntimeEnvironment.getApplication();
        TestTouchHolderView holder = new TestTouchHolderView(context);
        View firstKey = holder.B(0);
        firstKey.setOnTouchListener((view, event) -> true);

        GboardCandidateEmojiRuntime.reorderCandidatesForStrip(
                holder, Collections.singletonList(new TestCandidate("teh", 0)));

        MotionEvent down = MotionEvent.obtain(0, 0, MotionEvent.ACTION_DOWN, 0, 0, 0);
        try {
            assertTrue(firstKey.dispatchTouchEvent(down));
        } finally {
            down.recycle();
        }
    }

    @Test
    public void onlyExplicitRawSelectionsTeachWordsAcrossRestarts() {
        Context context = RuntimeEnvironment.getApplication();
        TestCandidate raw = new TestCandidate("Tappble", 0, false, CandidateSource.RAW);
        TestCandidate recommendation = new TestCandidate("Tappable", 1);

        GboardCandidateEmojiRuntime.onCandidateSelected(context, raw, false);
        GboardCandidateEmojiRuntime.onCandidateSelected(context, recommendation, true);
        assertFalse(GboardCandidateEmojiRuntime.isWordProtected(context, "tappble"));
        assertFalse(GboardCandidateEmojiRuntime.isWordProtected(context, "tappable"));

        GboardCandidateEmojiRuntime.onCandidateSelected(context, raw, true);
        GboardCandidateEmojiRuntime.resetStateForTest();

        assertTrue(GboardCandidateEmojiRuntime.isWordProtected(context, "tappble"));
    }

    @Test
    public void testReorderCandidatesForStrip_movesMiddleEmojiToRightSlot() {
        TestHolderView holderView = new TestHolderView();
        java.util.List<TestCandidate> candidates = new java.util.ArrayList<>();
        candidates.add(new TestCandidate("funny", 0));
        candidates.add(new TestCandidate("😂", 1));
        candidates.add(new TestCandidate("runny", 2));

        GboardCandidateEmojiRuntime.reorderCandidatesForStrip(holderView, candidates);

        assertEquals(3, candidates.size());
        assertEquals("funny", candidates.get(0).a.toString());
        assertEquals(0, GboardCandidateEmojiRuntime.getCandidateSlot(candidates.get(0)));

        assertEquals("runny", candidates.get(1).a.toString());
        assertEquals(1, GboardCandidateEmojiRuntime.getCandidateSlot(candidates.get(1)));

        assertEquals("😂", candidates.get(2).a.toString());
        assertEquals(2, GboardCandidateEmojiRuntime.getCandidateSlot(candidates.get(2)));
    }

    @Test
    public void testReorderCandidatesForStrip_twoCandidates_assignsContiguousSlots() {
        TestHolderView holderView = new TestHolderView();
        java.util.List<TestCandidate> candidates = new java.util.ArrayList<>();
        candidates.add(new TestCandidate("funny", 0));
        candidates.add(new TestCandidate("😂", 1));

        GboardCandidateEmojiRuntime.reorderCandidatesForStrip(holderView, candidates);

        assertEquals(2, candidates.size());
        assertEquals("funny", candidates.get(0).a.toString());
        assertEquals(0, GboardCandidateEmojiRuntime.getCandidateSlot(candidates.get(0)));

        assertEquals("😂", candidates.get(1).a.toString());
        assertEquals(1, GboardCandidateEmojiRuntime.getCandidateSlot(candidates.get(1)));
    }

    @Test
    public void testReorderCandidatesForStrip_noEmoji_untouched() {
        TestHolderView holderView = new TestHolderView();
        java.util.List<TestCandidate> candidates = new java.util.ArrayList<>();
        candidates.add(new TestCandidate("funny", 0));
        candidates.add(new TestCandidate("fun", 1));
        candidates.add(new TestCandidate("runny", 2));

        GboardCandidateEmojiRuntime.reorderCandidatesForStrip(holderView, candidates);

        assertEquals(3, candidates.size());
        assertEquals("funny", candidates.get(0).a.toString());
        assertEquals(0, candidates.get(0).l);
        assertEquals("fun", candidates.get(1).a.toString());
        assertEquals(1, candidates.get(1).l);
        assertEquals("runny", candidates.get(2).a.toString());
        assertEquals(2, candidates.get(2).l);
    }

    @Test
    public void testReorderCandidatesForStrip_allEmojis_untouched() {
        TestHolderView holderView = new TestHolderView();
        java.util.List<TestCandidate> candidates = new java.util.ArrayList<>();
        candidates.add(new TestCandidate("😂", 0));
        candidates.add(new TestCandidate("🤣", 1));

        GboardCandidateEmojiRuntime.reorderCandidatesForStrip(holderView, candidates);

        assertEquals(2, candidates.size());
        assertEquals("😂", candidates.get(0).a.toString());
        assertEquals("🤣", candidates.get(1).a.toString());
    }

    @Test
    public void testProtectedDictionaryWordClearsAutoCorrectionOnSuggestions() {
        TestHolderView holderView = new TestHolderView();
        GboardCandidateEmojiRuntime.registerProtectedWordForTest("ig");

        java.util.List<TestCandidate> candidates = new java.util.ArrayList<>();
        candidates.add(new TestCandidate("ig", 0, false));
        candidates.add(new TestCandidate("if", 1, true));

        GboardCandidateEmojiRuntime.reorderCandidatesForStrip(holderView, candidates);

        assertEquals(2, candidates.size());
        assertEquals("ig", candidates.get(0).a.toString());
        assertFalse(candidates.get(0).g);

        assertEquals("if", candidates.get(1).a.toString());
        assertFalse(candidates.get(1).g);
    }

    @Test
    public void testUnprotectedWordPreservesAutoCorrection() {
        TestHolderView holderView = new TestHolderView();

        java.util.List<TestCandidate> candidates = new java.util.ArrayList<>();
        candidates.add(new TestCandidate("teh", 0, false));
        candidates.add(new TestCandidate("the", 1, true));

        GboardCandidateEmojiRuntime.reorderCandidatesForStrip(holderView, candidates);

        assertEquals(2, candidates.size());
        assertEquals("teh", candidates.get(0).a.toString());
        assertFalse(candidates.get(0).g);

        assertEquals("the", candidates.get(1).a.toString());
        assertTrue(candidates.get(1).g);
    }
}
