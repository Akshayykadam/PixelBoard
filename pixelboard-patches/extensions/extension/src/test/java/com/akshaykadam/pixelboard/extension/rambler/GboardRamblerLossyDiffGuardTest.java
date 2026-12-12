package com.akshaykadam.pixelboard.extension.rambler;

import org.junit.Assert;
import org.junit.Test;

public final class GboardRamblerLossyDiffGuardTest {

    public static final class FakeDiff {
        public String c = "";
        public String d;
        public String e = "";

        FakeDiff(String toReplace) {
            this.d = toReplace;
        }
    }

    private static final String BEFORE = "Hôm nay tôi đi chợ. Mua rau muống";
    private static final String CHUNK = "tôi đi chợ. Mua rau muống";

    @Test
    public void dropsDiffThatErasesEarlierTextWithoutReEmittingIt() {
        Assert.assertTrue(GboardRamblerDictationRuntime.shouldDropLossyDiff(
                new FakeDiff(CHUNK), "rồi về nhà nấu cơm", "rồi về nhà nấu cơm", BEFORE, "", "", 0));
    }

    @Test
    public void keepsDiffWhenReplacementContainsTheDeletedText() {
        Assert.assertFalse(GboardRamblerDictationRuntime.shouldDropLossyDiff(
                new FakeDiff(CHUNK), CHUNK + " và cá", CHUNK + " và cá", BEFORE, "", "", 0));
    }

    @Test
    public void keepsDiffWhenCursorIsMidText() {
        Assert.assertFalse(GboardRamblerDictationRuntime.shouldDropLossyDiff(
                new FakeDiff(CHUNK), "rồi về nhà", "rồi về nhà", BEFORE, "và nấu cơm", "", 0));
    }

    @Test
    public void keepsDiffForExplicitEditCommandsAndSelections() {
        Assert.assertFalse(GboardRamblerDictationRuntime.shouldDropLossyDiff(
                new FakeDiff(CHUNK), "", "delete the last sentence", BEFORE, "", "", 0));
        Assert.assertFalse(GboardRamblerDictationRuntime.shouldDropLossyDiff(
                new FakeDiff(CHUNK), "x", "x", BEFORE, "", "selected", 0));
        Assert.assertFalse(GboardRamblerDictationRuntime.shouldDropLossyDiff(
                new FakeDiff(CHUNK), "x", "x", BEFORE, "", "", 1));
    }

    @Test
    public void keepsSmallTailCorrections() {
        Assert.assertFalse(GboardRamblerDictationRuntime.shouldDropLossyDiff(
                new FakeDiff("rau muống"), "rau cải", "rau cải", BEFORE, "", "", 0));
    }
}
