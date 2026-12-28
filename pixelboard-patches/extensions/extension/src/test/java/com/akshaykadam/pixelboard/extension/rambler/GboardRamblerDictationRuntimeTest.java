/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.extension.rambler;

import android.text.InputType;
import android.view.inputmethod.EditorInfo;

import org.junit.Assert;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

import java.util.Collections;
import java.util.List;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 34)
public final class GboardRamblerDictationRuntimeTest {

    public static class FakeDiff {
        public int b;
        public String c; // prefix
        public String d; // to_replace
        public String e; // suffix
    }

    public static class FakeAction {
        public int b; // has_bits
        public int c; // intent
        public String d; // full_transcript
        public FakeDiff e; // rewrite diff proto
    }

    public static class FakeSpan {
        public String c; // committed text
        public FakeAction j; // action
    }

    public static class FakeProto {
        public List<FakeSpan> b;
    }

    public static class FakeSurroundingText {
        private final String textBefore;
        private final String selectedText;
        private final String textAfter;

        public FakeSurroundingText(String textBefore, String selectedText, String textAfter) {
            this.textBefore = textBefore;
            this.selectedText = selectedText;
            this.textAfter = textAfter;
        }

        public CharSequence n() {
            return textBefore;
        }

        public CharSequence l() {
            return selectedText;
        }

        public CharSequence m() {
            return textAfter;
        }
    }

    public static class FakeExtension {
        public FakeSurroundingText i;
        public android.view.inputmethod.EditorInfo g;

        public FakeExtension(String textBefore, String selectedText, String textAfter) {
            this.i = new FakeSurroundingText(textBefore, selectedText, textAfter);
        }

        public FakeExtension(String textBefore, String selectedText, String textAfter, String packageName) {
            this.i = new FakeSurroundingText(textBefore, selectedText, textAfter);
            if (packageName != null) {
                this.g = new android.view.inputmethod.EditorInfo();
                this.g.packageName = packageName;
            }
        }
    }

    @Test
    public void filtersAiPromptAnswerRestoringVerbatimTranscript() {
        FakeAction action = new FakeAction();
        action.c = 4; // INTENT_COMPOSE
        action.d = "What is the capital of France?";

        FakeSpan span = new FakeSpan();
        span.c = "Paris is the capital of France.";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(proto);

        Assert.assertEquals("What is the capital of France?", span.c);
        Assert.assertEquals(0, action.c);
    }

    @Test
    public void preservesNormalDictationVerbatimWhenFieldEmpty() {
        FakeAction action = new FakeAction();
        action.c = 0; // DEFAULT_INTENT_DICTATION
        action.d = "Hello world";

        FakeSpan span = new FakeSpan();
        span.c = "Hello world";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        FakeExtension ext = new FakeExtension("", "", "");
        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertEquals("Hello world", span.c);
        Assert.assertEquals(0, action.c);
    }

    @Test
    public void test1_repeatedPhraseIsAppendedRatherThanDropped() {
        // User previously dictated "Тридцать восемь попугаев пошли купаться в море. Ни один не выплыл."
        String existing = "Тридцать восемь попугаев пошли купаться в море. Ни один не выплыл.";
        FakeExtension ext = new FakeExtension(existing, "", "");

        // User speaks the exact same sentence into the mic:
        FakeAction action = new FakeAction();
        action.c = 0; // DEFAULT_INTENT_DICTATION
        action.d = existing;

        FakeSpan span = new FakeSpan();
        // Server deduped with context and sent span.c equal to existing:
        span.c = existing;
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        // Committed span must be the spoken phrase without duplicating textBefore (Issue #166):
        Assert.assertEquals(existing, span.c);
        Assert.assertEquals(0, action.c);
    }

    @Test
    public void test2_similarPhraseDoesNotOverwritePrecedingText() {
        // User has in editor: "Я протестую, ваша честь, — сказал прокурор."
        String existing = "Я протестую, ваша честь, — сказал прокурор.";
        FakeExtension ext = new FakeExtension(existing, "", "");

        // User speaks: "Я протестую, ваша честь, — сказал адвокат."
        String spoken = "Я протестую, ваша честь, — сказал адвокат.";
        FakeAction action = new FakeAction();
        action.b = 0x10;
        action.c = 3; // Server mistook speech for INTENT_REWRITE
        action.d = spoken;

        FakeDiff diff = new FakeDiff();
        diff.c = "Я протестую, ваша честь, — сказал ";
        diff.d = "прокурор.";
        diff.e = "";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = spoken;
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        // Diff must be rewritten as a pure-append diff preserving preceding text, intent reset to dictation (0), and span committed:
        Assert.assertNotNull(action.e);
        Assert.assertEquals(existing + " " + spoken, ((FakeDiff) action.e).c);
        Assert.assertEquals("", ((FakeDiff) action.e).d);
        Assert.assertEquals("", ((FakeDiff) action.e).e);
        Assert.assertEquals(0, action.c);
        Assert.assertEquals(0x10, action.b & 0x10);

        Assert.assertEquals(spoken, span.c);
    }

    @Test
    public void doesNotDuplicatePreExistingPastedTextFromClipboard() {
        // User pasted clipboard text: "Order #98721 - shipped via FedEx"
        String clipboardText = "Order #98721 - shipped via FedEx";
        FakeExtension ext = new FakeExtension(clipboardText, "", "");

        // User speaks new dictation phrase:
        String spoken = "Please verify delivery date";
        FakeAction action = new FakeAction();
        action.c = 0; // DEFAULT_INTENT_DICTATION
        action.d = spoken;

        FakeSpan span = new FakeSpan();
        span.c = spoken;
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        // Committed span must only be the newly spoken phrase, NEVER prepending clipboardText:
        Assert.assertEquals("Please verify delivery date", span.c);
        Assert.assertEquals(0, action.c);
    }

    @Test
    public void preservesContextualRewriteVoiceCommand() {
        FakeExtension ext = new FakeExtension("Hello world", "", "");

        FakeAction action = new FakeAction();
        action.c = 3; // INTENT_REWRITE (e.g. "Translate to Bengali")
        action.d = "Translate to Bengali";

        FakeDiff diff = new FakeDiff();
        diff.c = "";
        diff.d = "Hello world";
        diff.e = "";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "আজ আমি দেরি করব";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        // Committed text, diff, and rewrite intent must be preserved for genuine commands:
        Assert.assertEquals("আজ আমি দেরি করব", span.c);
        Assert.assertEquals(3, action.c);
        Assert.assertNotNull(action.e);
    }

    @Test
    public void preservesMakeItAllCapsVoiceCommand() {
        FakeExtension ext = new FakeExtension("this is a test", "", "");

        FakeAction action = new FakeAction();
        action.c = 3; // INTENT_REWRITE
        action.d = "make it all caps";

        FakeDiff diff = new FakeDiff();
        diff.c = "";
        diff.d = "this is a test";
        diff.e = "";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "THIS IS A TEST";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertEquals("THIS IS A TEST", span.c);
        Assert.assertEquals(3, action.c);
        Assert.assertNotNull(action.e);
    }

    @Test
    public void preservesVoiceEditCommands() {
        FakeAction action = new FakeAction();
        action.c = 1; // INTENT_EDIT (e.g. "delete that")
        action.d = "delete that";

        FakeSpan span = new FakeSpan();
        span.c = "";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(proto);

        Assert.assertEquals("", span.c);
        Assert.assertEquals(1, action.c);
    }

    @Test
    public void preservesVoiceUndoCommands() {
        FakeAction action = new FakeAction();
        action.c = 2; // INTENT_EDIT_HISTORY (e.g. "undo")
        action.d = "undo";

        FakeSpan span = new FakeSpan();
        span.c = "";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(proto);

        Assert.assertEquals("", span.c);
        Assert.assertEquals(2, action.c);
    }

    @Test
    public void preservesNormalDictationWithExistingPrefixAndDelta() {
        String existing = "Hello ";
        FakeExtension ext = new FakeExtension(existing, "", "");

        FakeAction action = new FakeAction();
        action.c = 0; // DEFAULT_INTENT_DICTATION
        action.d = "world";

        FakeSpan span = new FakeSpan();
        // Server already sent textBefore + delta:
        span.c = "Hello world";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertEquals("world", span.c);
        Assert.assertEquals("Hello world", action.e.c);
        Assert.assertEquals("", action.e.d);
        Assert.assertEquals(0, action.c);
    }

    @Test
    public void appendsNewSpeechOnceWhenRestartedSessionEchoesEarlierTextTwice() {
        FakeAction action = new FakeAction();
        action.d = "Test 2";
        FakeSpan span = new FakeSpan();
        span.c = "Test 1 Test 2Test 1";
        span.j = action;
        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(
                new FakeExtension1883("Test 1", "", " after"), proto);

        Assert.assertEquals("Test 2", span.c);
        Assert.assertEquals("Test 1 Test 2", action.e.c);
        Assert.assertEquals("", action.e.d);
        Assert.assertEquals(" after", action.e.e);
    }

    @Test
    public void removesTrailingEchoEvenWhenTheEarlierTextIsNotAtTheStartOfTheResult() {
        FakeAction action = new FakeAction();
        action.d = "Test two.";
        FakeSpan span = dictation("Test two. Test one.", action);

        GboardRamblerDictationRuntime.filterVoiceText(
                new FakeExtension1883("Test one.", "", ""), result(span));

        Assert.assertEquals("Test two.", span.c);
        assertAppend(action, "Test one. Test two.", "");
    }

    @Test
    public void preventsAPlainDictationDiffFromOverwritingUnpunctuatedText() {
        FakeAction action = new FakeAction();
        action.b = 0x10;
        action.d = "brand new words";
        action.e = new FakeDiff();
        action.e.c = "";
        action.e.d = "brand new words";
        action.e.e = "";
        FakeSpan span = dictation("Brand new words.", action);

        GboardRamblerDictationRuntime.filterVoiceText(
                new FakeExtension1883("Unfinished draft", "", ""), result(span));

        Assert.assertEquals("Brand new words.", span.c);
        assertAppend(action, "Unfinished draft Brand new words.", "");
    }

    @Test
    public void insertsFirstResultInAnEmptySearchFieldUsingTheNativeAppendPath() {
        FakeExtension1883 extension = new FakeExtension1883("", "", "");
        extension.h = new EditorInfo();
        extension.h.inputType = InputType.TYPE_CLASS_TEXT;
        extension.h.imeOptions = EditorInfo.IME_ACTION_SEARCH;
        FakeAction action = new FakeAction();
        action.d = "Paulo";
        FakeSpan span = dictation("Paulo", action);

        GboardRamblerDictationRuntime.filterVoiceText(extension, result(span));

        Assert.assertEquals("Paulo", span.c);
        assertAppend(action, "Paulo", "");
    }

    @Test
    public void preservesLiveEditorTextAfterTheCursorMovesDuringDictation() {
        FakeExtension1883 extension = new FakeExtension1883("Stale context", "", "");
        extension.operator = new FakeEditorOperator("Current text", "", " still here");
        FakeAction action = new FakeAction();
        action.d = "new words";
        FakeSpan span = dictation("New words.", action);

        GboardRamblerDictationRuntime.filterVoiceText(extension, result(span));

        Assert.assertEquals("New words.", span.c);
        assertAppend(action, "Current text New words.", " still here");
    }

    @Test
    public void excludesTheEchoOfTheSessionSnapshotFromTheLiveEditor() {
        FakeExtension1883 extension = new FakeExtension1883("Stale context.", "", "");
        extension.operator = new FakeEditorOperator("Current text.", "", " still here");
        FakeAction action = new FakeAction();
        action.d = "new words";
        FakeSpan span = dictation("Stale context. New words.", action);

        GboardRamblerDictationRuntime.filterVoiceText(extension, result(span));

        Assert.assertEquals("New words.", span.c);
        assertAppend(action, "Current text. New words.", " still here");
    }

    @Test
    public void neverInvokesLegacyAbortVoiceSessionWhenLookingUpTheEditor() {
        FakeExtension18610 extension = new FakeExtension18610();
        FakeAction action = new FakeAction();
        action.d = "new words";
        FakeSpan span = dictation("New words.", action);

        GboardRamblerDictationRuntime.filterVoiceText(extension, result(span));

        Assert.assertFalse(extension.aborted);
        assertAppend(action, "First take New words.", "");
    }

    @Test
    public void replacesAnIncorrectDiffSuffixWithLiveTextAfterTheCursor() {
        FakeAction action = new FakeAction();
        action.b = 0x10;
        action.d = "new words";
        action.e = new FakeDiff();
        action.e.c = "Current text";
        action.e.d = "";
        action.e.e = " here";
        FakeSpan span = dictation("New words.", action);

        GboardRamblerDictationRuntime.filterVoiceText(
                new FakeExtension1883("Current text", "", " stay here"), result(span));

        Assert.assertEquals("New words.", span.c);
        assertAppend(action, "Current text New words.", " stay here");
    }

    @Test
    public void keepsPunctuationWhenRamblerReturnsExistingTextAndSpokenText() {
        FakeAction action = new FakeAction();
        action.d = "are you ready";
        FakeSpan span = new FakeSpan();
        span.c = "Test 1 Are you ready?";
        span.j = action;
        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(
                new FakeExtension1883("Test 1", "", ""), proto);

        Assert.assertEquals("Are you ready?", span.c);
        Assert.assertEquals("Test 1 Are you ready?", action.e.c);
    }

    @Test
    public void preservesExplicitTranslationResultThatStartsWithExistingText() {
        FakeAction action = new FakeAction();
        action.c = 3;
        action.d = "translate in Indonesian";
        FakeSpan span = new FakeSpan();
        span.c = "Hello. Ayo bermain bersama.";
        span.j = action;
        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(
                new FakeExtension1883("Hello.", "", ""), proto);

        Assert.assertEquals(3, action.c);
        Assert.assertEquals("Hello. Ayo bermain bersama.", span.c);
        Assert.assertNull(action.e);
    }

    @Test
    public void preservesAnExplicitIndonesianTranslationCommandAfterTheDictatedText() {
        FakeAction action = new FakeAction();
        action.c = 3;
        action.d = "aku sedang bermain game, translate dalam bahasa inggris";
        action.e = new FakeDiff();
        action.e.c = "";
        action.e.d = "Aku sedang bermain game.";
        action.e.e = "";
        FakeDiff translationDiff = action.e;
        FakeSpan span = dictation("I am playing a game.", action);

        GboardRamblerDictationRuntime.filterVoiceText(
                new FakeExtension("Aku sedang bermain game.", "", "", "com.microsoft.office.outlook"),
                result(span));

        Assert.assertEquals(3, action.c);
        Assert.assertEquals("I am playing a game.", span.c);
        Assert.assertSame(translationDiff, action.e);
    }

    @Test
    public void preservesVoiceActionToPerformEditOnSentence_addExclamationPoint() {
        // User dictated a sentence: "Have a wonderful day"
        String existingSentence = "Have a wonderful day";
        FakeExtension ext = new FakeExtension(existingSentence, "", "");

        // User speaks action instruction: "add exclamation point"
        FakeAction action = new FakeAction();
        action.c = 3; // INTENT_REWRITE
        action.d = "add exclamation point";

        FakeDiff diff = new FakeDiff();
        diff.c = existingSentence;
        diff.d = "";
        diff.e = "";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "Have a wonderful day!";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        // Action diff and intent must be preserved, and sentence must NOT be duplicated:
        Assert.assertEquals(3, action.c);
        Assert.assertNotNull(action.e);
        Assert.assertEquals("Have a wonderful day!", span.c);
    }

    @Test
    public void preservesVoiceActionWithEditIntent_addExclamationPoint() {
        String existingSentence = "Have a wonderful day";
        FakeExtension ext = new FakeExtension(existingSentence, "", "");

        FakeAction action = new FakeAction();
        action.c = 1; // INTENT_EDIT
        action.d = "add exclamation point";

        FakeSpan span = new FakeSpan();
        span.c = "!";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertEquals(1, action.c);
        Assert.assertEquals("!", span.c);
    }

    @Test
    public void testIssue167_midSentenceEditWithCursorPlacedMidSentence_preservesDiff() {
        // User has: "I will meet you at the office tomorrow"
        // Cursor placed at "office", so textBefore is "I will meet you at the ", textAfter is " tomorrow"
        String textBefore = "I will meet you at the ";
        String textAfter = " tomorrow";
        FakeExtension ext = new FakeExtension(textBefore, "", textAfter);

        // User speaks: "station"
        FakeAction action = new FakeAction();
        action.c = 0; // DEFAULT_INTENT_DICTATION
        action.d = "station";

        FakeDiff diff = new FakeDiff();
        diff.c = "I will meet you at the ";
        diff.d = "office";
        diff.e = " tomorrow";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "station";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        // Diff must NOT be cleared, so Gboard can replace "office" with "station" in-place:
        Assert.assertNotNull(action.e);
        Assert.assertEquals("station", span.c);
    }

    @Test
    public void testIssue167_sentenceRespokeWithWordChanged_preservesDiff() {
        // User has: "I will meet you at the office tomorrow"
        String textBefore = "I will meet you at the office tomorrow";
        FakeExtension ext = new FakeExtension(textBefore, "", "");

        // User speaks: "I will meet you at the station tomorrow"
        String spoken = "I will meet you at the station tomorrow";
        FakeAction action = new FakeAction();
        action.c = 3; // INTENT_REWRITE
        action.d = spoken;

        FakeDiff diff = new FakeDiff();
        diff.c = "I will meet you at the ";
        diff.d = "office";
        diff.e = " tomorrow"; // Non-empty suffix!
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "station";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        // Non-empty diff.e means this is an in-place word edit, NOT an issue #134 echo:
        Assert.assertNotNull(action.e);
        Assert.assertEquals(3, action.c);
        Assert.assertEquals("station", span.c);
    }

    @Test
    public void testIssue167_selectedTextReplacement_preservesDiff() {
        String textBefore = "I will meet you at the ";
        String selected = "office";
        String textAfter = " tomorrow";
        FakeExtension ext = new FakeExtension(textBefore, selected, textAfter);

        FakeAction action = new FakeAction();
        action.c = 0;
        action.d = "station";

        FakeDiff diff = new FakeDiff();
        diff.c = "I will meet you at the ";
        diff.d = "office";
        diff.e = " tomorrow";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "station";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertNotNull(action.e);
        Assert.assertEquals("station", span.c);
    }

    @Test
    public void testIssue167_voiceCommandReplaceWord_preservesDiff() {
        FakeExtension ext = new FakeExtension("I will meet you at the office tomorrow", "", "");

        FakeAction action = new FakeAction();
        action.c = 3;
        action.d = "replace office with station";

        FakeDiff diff = new FakeDiff();
        diff.c = "I will meet you at the ";
        diff.d = "office";
        diff.e = " tomorrow";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "station";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertNotNull(action.e);
        Assert.assertEquals(3, action.c);
        Assert.assertEquals("station", span.c);
    }

    @Test
    public void clearsDiffAndCommitsVerbatimTranscriptForMicrosoftWord() {
        FakeExtension ext = new FakeExtension("Existing text in doc", "", "", "com.microsoft.office.word");

        FakeAction action = new FakeAction();
        action.b = 0x10;
        action.c = 3;
        action.d = "dictated speech";

        FakeDiff diff = new FakeDiff();
        diff.c = "Existing ";
        diff.d = "text";
        diff.e = "";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "Existing dictated speech in doc";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        // In Word, diff must be rewritten as a pure-append diff so formatting & existing text stay intact.
        Assert.assertNotNull(action.e);
        Assert.assertEquals("Existing text in doc dictated speech", ((FakeDiff) action.e).c);
        Assert.assertEquals("", ((FakeDiff) action.e).d);
        Assert.assertEquals("", ((FakeDiff) action.e).e);
        Assert.assertEquals(0x10, action.b & 0x10);
        Assert.assertEquals(0, action.c);
        Assert.assertEquals("dictated speech", span.c);
    }

    public static class FakeSurroundingText1883 {
        private final CharSequence textBefore;
        private final CharSequence selectedText;
        private final CharSequence textAfter;

        FakeSurroundingText1883(CharSequence before, CharSequence selected, CharSequence after) {
            this.textBefore = before;
            this.selectedText = selected;
            this.textAfter = after;
        }

        public CharSequence o() {
            return textBefore;
        }

        public CharSequence m() {
            return selectedText;
        }

        public CharSequence n() {
            return textAfter;
        }
    }

    public static class FakeExtension1883 {
        public FakeSurroundingText1883 j;
        public EditorInfo h;
        private FakeEditorOperator operator;

        FakeExtension1883(CharSequence before, CharSequence selected, CharSequence after) {
            this.j = new FakeSurroundingText1883(before, selected, after);
        }

        public FakeEditorOperator w() {
            return operator;
        }
    }

    public static class FakeEditorOperator {
        private final FakeSurroundingText1883 surroundings;

        FakeEditorOperator(String before, String selected, String after) {
            surroundings = new FakeSurroundingText1883(before, selected, after);
        }

        public FakeSurroundingText1883 m(int beforeLimit, int afterLimit, int flags) {
            return surroundings;
        }

        public EditorInfo l() {
            return null;
        }
    }

    public static class FakeExtension18610 {
        private boolean aborted;

        public void w() {
            aborted = true;
        }

        public FakeEditorOperator v() {
            return new FakeEditorOperator("First take", "", "");
        }
    }

    private static FakeSpan dictation(String text, FakeAction action) {
        FakeSpan span = new FakeSpan();
        span.c = text;
        span.j = action;
        return span;
    }

    private static FakeProto result(FakeSpan span) {
        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);
        return proto;
    }

    private static void assertAppend(FakeAction action, String afterInsertion, String textAfter) {
        Assert.assertNotNull(action.e);
        Assert.assertEquals(afterInsertion, action.e.c);
        Assert.assertEquals("", action.e.d);
        Assert.assertEquals(textAfter, action.e.e);
        Assert.assertEquals(0x10, action.b & 0x10);
    }

    @Test
    public void test1883SurroundingTextFieldJExtractsTextAndClearsErrantDiff() {
        FakeExtension1883 ext = new FakeExtension1883(
                "Mi je boltoy te type hotoy na ata clearly?", "", "");

        FakeAction action = new FakeAction();
        action.b = 0x10;
        action.c = 3;
        action.d = "new words";

        FakeDiff diff = new FakeDiff();
        diff.c = "";
        diff.d = "Mi je boltoy te type hotoy na ata clearly?";
        diff.e = "";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "new words";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertNotNull(action.e);
        FakeDiff updatedDiff = (FakeDiff) action.e;
        Assert.assertEquals("Mi je boltoy te type hotoy na ata clearly? new words", updatedDiff.c);
        Assert.assertEquals("", updatedDiff.d);
        Assert.assertEquals("", updatedDiff.e);
        Assert.assertEquals(0x10, action.b & 0x10);
        Assert.assertEquals(0, action.c);
        Assert.assertEquals("new words", span.c);
    }

    @Test
    public void stripsEchoedBeforePrefixFollowedByNewWords() {
        String existing = "Mi je boltoy te type hotoy na ata clearly?";
        FakeExtension1883 ext = new FakeExtension1883(existing + " ", "", "");

        FakeAction action = new FakeAction();
        action.c = 3;
        action.d = existing + " Ani ata navin vakya";

        FakeSpan span = new FakeSpan();
        span.c = existing + " Ani ata navin vakya";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertNotNull(action.e);
        FakeDiff updatedDiff = (FakeDiff) action.e;
        Assert.assertEquals(existing + " Ani ata navin vakya", updatedDiff.c);
        Assert.assertEquals("", updatedDiff.d);
        Assert.assertEquals("", updatedDiff.e);
        Assert.assertEquals("Ani ata navin vakya", span.c);
        Assert.assertEquals(0, action.c);
    }

    @Test
    public void preservesExistingFieldWhenDictationStopsWithNullDiffInWhatsApp() {
        String existing = "Hey are you free today?";
        FakeExtension1883 ext = new FakeExtension1883(existing, "", "");
        ext.h = new android.view.inputmethod.EditorInfo();
        ext.h.packageName = "com.whatsapp";

        FakeAction action = new FakeAction();
        action.c = 0;
        action.d = "Let's meet at five.";
        action.e = null;

        FakeSpan span = new FakeSpan();
        span.c = "Let's meet at five.";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertNotNull(action.e);
        FakeDiff updatedDiff = (FakeDiff) action.e;
        Assert.assertEquals("Hey are you free today? Let's meet at five.", updatedDiff.c);
        Assert.assertEquals("", updatedDiff.d);
        Assert.assertEquals("", updatedDiff.e);
        Assert.assertEquals(0x10, action.b & 0x10);
        Assert.assertEquals("Let's meet at five.", span.c);
    }

    @Test
    public void preservesPreviouslyDictatedVietnameseTextOnMicReconnectAndNfdEcho() {
        String nfcExisting = "Xin chào bạn, hôm nay trời đẹp quá";
        String nfdEcho = "Xin cha\u0300o ba\u0323n, ho\u0302m nay tro\u031b\u0300i \u0111e\u0323p qua\u0301";
        FakeExtension1883 ext = new FakeExtension1883(nfcExisting, "", "");

        FakeAction action = new FakeAction();
        action.b = 0x10;
        action.c = 3;
        action.d = nfdEcho + " đúng không";

        FakeDiff diff = new FakeDiff();
        diff.c = "";
        diff.d = nfdEcho;
        diff.e = "";
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "đúng không";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertNotNull(action.e);
        Assert.assertEquals(nfcExisting + " đúng không", diff.c);
        Assert.assertEquals("", diff.d);
        Assert.assertEquals("", diff.e);
        Assert.assertEquals(0, action.c);
        Assert.assertEquals("đúng không", span.c);
    }

    @Test
    public void preservesWordsThatOnlyStartWithThePreviousText() {
        Assert.assertEquals("there is more",
                GboardRamblerDictationRuntime.stripExistingBeforePrefix("there is more", "the"));
        Assert.assertEquals("café today",
                GboardRamblerDictationRuntime.stripExistingBeforePrefix("café today", "cafe"));
        Assert.assertEquals("can't wait",
                GboardRamblerDictationRuntime.stripExistingBeforePrefix("can't wait", "can"));
        Assert.assertEquals("next line",
                GboardRamblerDictationRuntime.stripExistingBeforePrefix("the next line", "the"));
        Assert.assertEquals("next line",
                GboardRamblerDictationRuntime.stripExistingBeforePrefix("the\u00a0next line", "the"));
    }

    @Test
    public void keepsDistinctSpanWhenTranscriptOnlyEchoesBefore() {
        String existing = "Mi je boltoy te type hotoy na ata clearly?";
        FakeExtension1883 ext = new FakeExtension1883(existing, "", "");

        FakeAction action = new FakeAction();
        action.c = 3;
        action.d = existing;

        FakeSpan span = new FakeSpan();
        span.c = "freshly spoken sentence";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertEquals("freshly spoken sentence", span.c);
    }

    @Test
    public void testIssue263_midParagraphDictationWithEmptyDiffSuffix_preservesTextAfter() {
        String textBefore = "Good day,\n\n";
        String textAfter = "\n\nKind regards";
        FakeExtension1883 ext = new FakeExtension1883(textBefore, "", textAfter);

        FakeAction action = new FakeAction();
        action.c = 0; // DEFAULT_INTENT_DICTATION
        action.d = "Please find attached the report.";

        FakeDiff diff = new FakeDiff();
        diff.c = "Good day,\n\nPlease find attached the report.";
        diff.d = "";
        diff.e = ""; // Server omitted textAfter!
        action.e = diff;

        FakeSpan span = new FakeSpan();
        span.c = "Please find attached the report.";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertNotNull(action.e);
        Assert.assertEquals("Good day,\n\nPlease find attached the report.", diff.c);
        Assert.assertEquals("", diff.d);
        Assert.assertEquals("\n\nKind regards", diff.e);
    }

    @Test
    public void testIssue263_midParagraphDictationWithNullDiffAndEchoedBefore_preservesTextAfter() {
        String textBefore = "Good day,\n\n";
        String textAfter = "\n\nKind regards";
        FakeExtension1883 ext = new FakeExtension1883(textBefore, "", textAfter);

        FakeAction action = new FakeAction();
        action.c = 0; // DEFAULT_INTENT_DICTATION
        action.d = "Please find attached the report.";
        action.e = null;

        FakeSpan span = new FakeSpan();
        span.c = "Good day,\n\nPlease find attached the report.";
        span.j = action;

        FakeProto proto = new FakeProto();
        proto.b = Collections.singletonList(span);

        GboardRamblerDictationRuntime.filterVoiceText(ext, proto);

        Assert.assertNotNull(action.e);
        Assert.assertTrue(action.e instanceof FakeDiff);
        FakeDiff diff = (FakeDiff) action.e;
        Assert.assertEquals("Good day,\n\nPlease find attached the report.", diff.c);
        Assert.assertEquals("", diff.d);
        Assert.assertEquals("\n\nKind regards", diff.e);
    }

    @Test
    public void appendsDictationWhoseFirstWordOnlyStartsLikeACommand() {
        String existing = "See you tomorrow";
        for (String speech : new String[] {
                "Clearly that works", "Undoubtedly the best", "Removed the old file",
                "Deleted it already", "Make items easy to find", "Rewriting it took a day"}) {
            FakeAction action = new FakeAction();
            action.c = 0; // DEFAULT_INTENT_DICTATION
            action.d = speech;
            action.e = new FakeDiff();
            action.e.c = "";
            action.e.d = existing;
            action.e.e = "";
            FakeSpan span = dictation(speech, action);

            GboardRamblerDictationRuntime.filterVoiceText(
                    new FakeExtension1883(existing, "", ""), result(span));

            assertAppend(action, existing + " " + speech, "");
            Assert.assertEquals(speech, span.c);
        }
    }

    @Test
    public void keepsTextAfterTheCursorWhenTheFirstWordOnlyStartsLikeACommand() {
        String speech = "Clearly the report is late.";
        FakeAction action = new FakeAction();
        action.c = 0; // DEFAULT_INTENT_DICTATION
        action.d = speech;
        action.e = new FakeDiff();
        action.e.c = "Good day,\n\n" + speech;
        action.e.d = "";
        action.e.e = ""; // Server omitted textAfter
        FakeSpan span = dictation(speech, action);

        GboardRamblerDictationRuntime.filterVoiceText(
                new FakeExtension1883("Good day,\n\n", "", "\n\nKind regards"), result(span));

        assertAppend(action, "Good day,\n\n" + speech, "\n\nKind regards");
    }

    @Test
    public void stillRecognizesCommandWordsFollowedByPunctuationOrMoreWords() {
        String existing = "See you tomorrow";
        for (String command : new String[] {
                "Clear", "Undo.", "Delete, please", "Remove the last word", "Make it shorter", "Rewrite this"}) {
            FakeAction action = new FakeAction();
            action.c = 3; // INTENT_REWRITE
            action.d = command;
            action.e = new FakeDiff();
            action.e.c = "";
            action.e.d = existing;
            action.e.e = "";
            FakeSpan span = dictation("Edited", action);

            GboardRamblerDictationRuntime.filterVoiceText(
                    new FakeExtension1883(existing, "", ""), result(span));

            Assert.assertEquals(command, 3, action.c);
            Assert.assertEquals(command, existing, action.e.d);
            Assert.assertEquals(command, "Edited", span.c);
        }
    }

    @Test
    public void handlesNullOrMalformedGracefully() {
        GboardRamblerDictationRuntime.filterVoiceText(null);
        GboardRamblerDictationRuntime.filterVoiceText("not_a_proto");
        GboardRamblerDictationRuntime.filterVoiceText(null, null);
        GboardRamblerDictationRuntime.filterVoiceText("not_an_ext", "not_a_proto");
    }
}
