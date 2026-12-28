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
import android.text.InputType;
import android.util.Log;
import android.view.inputmethod.EditorInfo;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Runtime interceptor for Rambler Agentic Dictation voice text results.
 *
 * <p>Handles:
 * <ol>
 *   <li>Restoring verbatim transcripts for AI prompt/question answers (INTENT_COMPOSE = 4).</li>
 *   <li>Preventing dropping of repeated phrases (Issue #134, Test 1).</li>
 *   <li>Preventing diff-replacement from overwriting existing text when dictating similar phrases (Issue #134, Test 2).</li>
 *   <li>Preserving genuine voice editing commands ("make it all caps", "translate to...", "clear that", "undo").</li>
 * </ol>
 * </p>
 */
public final class GboardRamblerDictationRuntime {

    private static final String TAG = "PixelBoardDictation";
    private static final String KEY_USER_PREFERENCES = "user_preferences";
    private static final Pattern INSTRUCTION_TAG_PATTERN =
            Pattern.compile("(?i)</?(user_instruction|custom_instruction)[^>]*>");
    private static final Pattern INDONESIAN_TRANSLATE_COMMAND = Pattern.compile(
            "(?<![\\p{L}\\p{M}])(?:translate\\s+dalam|terjemahkan(?:\\s+ke|\\s+dalam)?)\\s+bahasa\\s+\\p{L}");
    private static final String CUSTOM_INSTRUCTION_WRAPPER =
            "Extremely important!!!:\n"
                    + "<custom_instruction>\n"
                    + "The text between <user_instruction> and </user_instruction> contains "
                    + "user-defined preferences for dictation text output.\n"
                    + "Rules:\n"
                    + "1. Scope: Apply only to dictation text preferences (e.g., verbatim fidelity, "
                    + "spelling, grammar, language and script conventions, vocabulary, formatting, "
                    + "punctuation, casing, and tone).\n"
                    + "2. Conditions & Grounding: Apply strictly when relevant to the spoken input "
                    + "and active context.\n"
                    + "3. Priority: Customizes dictation styling, verbatim fidelity, and script conventions.\n\n"
                    + "<user_instruction>\n%s\n</user_instruction>\n</custom_instruction>\n";

    private GboardRamblerDictationRuntime() {
    }

    /**
     * Injects PixelBoard verbatim and custom dictation instructions
     * into Rambler's session bundle ("user_preferences" -> S3 user_preferences header).
     */
    public static Bundle applyDictationPreferences(Object extension, Bundle bundle) {
        if (bundle == null) {
            return null;
        }
        try {
            Context context = resolveExtensionContext(extension);
            if (context == null) {
                context = GboardRambler1803OfficialSelectionRuntime.applicationContext();
            }
            boolean verbatimMode = GboardRamblerSettings.isVerbatimModeEnabled(context);
            String customInstruction = GboardRamblerSettings.readCustomInstruction(context);
            List<String> directives = new ArrayList<String>(2);
            if (verbatimMode) {
                directives.add(GboardRamblerSettings.STRICT_VERBATIM_INSTRUCTION);
            }
            if (customInstruction != null && !customInstruction.isEmpty()) {
                String sanitized = INSTRUCTION_TAG_PATTERN.matcher(customInstruction)
                        .replaceAll("")
                        .trim();
                if (!sanitized.isEmpty()) {
                    directives.add(sanitized);
                }
            }
            if (directives.isEmpty()) {
                return bundle;
            }

            String combinedDirective = String.join("\n", directives);
            ArrayList<String> userPrefs = bundle.getStringArrayList(KEY_USER_PREFERENCES);
            ArrayList<String> updated = userPrefs != null
                    ? new ArrayList<String>(userPrefs)
                    : new ArrayList<String>(2);

            boolean replacedExisting = false;
            for (int i = 0; i < updated.size(); i++) {
                String existing = updated.get(i);
                if (existing != null && existing.contains("</user_instruction>")) {
                    updated.set(i, existing.replace(
                            "</user_instruction>",
                            "\n" + combinedDirective + "\n</user_instruction>"));
                    replacedExisting = true;
                    break;
                }
            }
            if (!replacedExisting) {
                updated.add(String.format(Locale.ROOT, CUSTOM_INSTRUCTION_WRAPPER, combinedDirective));
            }
            bundle.putStringArrayList(KEY_USER_PREFERENCES, updated);
        } catch (Throwable t) {
            Log.w(TAG, "Failed to apply dictation user_preferences", t);
        }
        return bundle;
    }

    /**
     * Backward-compatible entrypoint without extension instance.
     *
     * @param voiceTextProto the VoiceText proto instance
     */
    public static void filterVoiceText(Object voiceTextProto) {
        filterVoiceText(null, voiceTextProto);
    }

    /**
     * Inspects incoming voice text spans, ensuring verbatim spoken transcripts are preserved,
     * repeated phrases are appended rather than dropped, and preceding text is not mutated
     * by diff-match-patch unless an explicit voice editing command was spoken.
     *
     * @param extension      the AgenticDictationExtension instance (may be null)
     * @param voiceTextProto the VoiceText proto instance
     */
    public static void filterVoiceText(Object extension, Object voiceTextProto) {
        if (voiceTextProto == null) {
            return;
        }
        try {
            String textBefore = "";
            String selectedText = "";
            String textAfter = "";
            String sessionTextBefore = "";

            if (extension != null) {
                try {
                    Object operator = editorOperator(extension);
                    String[] sessionSurrounding = readSurroundingFromField(extension, "j");
                    if (sessionSurrounding == null) {
                        sessionSurrounding = readSurroundingFromField(extension, "i");
                    }
                    if (sessionSurrounding != null) {
                        sessionTextBefore = sessionSurrounding[0];
                    }
                    // Keep the before/cursor/after strings from one live snapshot. Search and
                    // rich-text editors can move the cursor between the request and the result.
                    String[] extracted = readLiveSurrounding(operator);
                    if (extracted == null) {
                        extracted = sessionSurrounding;
                    }
                    if (extracted != null) {
                        textBefore = extracted[0];
                        selectedText = extracted[1];
                        textAfter = extracted[2];
                    } else if (operator != null) {
                        textBefore = readEditorText(operator, "K");
                        textAfter = readEditorText(operator, "L");
                    }
                } catch (Throwable t) {
                    Log.w(TAG, "Failed to retrieve surrounding text from extension", t);
                }
            }

            Field spansField = findField(voiceTextProto.getClass(), "b");
            if (spansField == null) {
                return;
            }
            spansField.setAccessible(true);
            Object spansObj = spansField.get(voiceTextProto);
            if (!(spansObj instanceof List)) {
                return;
            }
            List<?> spans = (List<?>) spansObj;
            EditorInfo editorInfo = resolveEditorInfo(extension);
            for (Object span : spans) {
                if (span == null) {
                    continue;
                }
                Field actionField = findField(span.getClass(), "j");
                if (actionField == null) {
                    continue;
                }
                actionField.setAccessible(true);
                Object action = actionField.get(span);
                if (action == null) {
                    continue;
                }

                Field transcriptField = findField(action.getClass(), "d");
                String transcript = "";
                if (transcriptField != null) {
                    transcriptField.setAccessible(true);
                    Object transcriptObj = transcriptField.get(action);
                    if (transcriptObj instanceof String) {
                        transcript = (String) transcriptObj;
                    }
                }

                Field intentField = findField(action.getClass(), "c");
                if (intentField == null) {
                    continue;
                }
                intentField.setAccessible(true);
                int intent = intentField.getInt(action);

                Field textSpanField = findField(span.getClass(), "c");
                if (textSpanField == null) {
                    continue;
                }
                textSpanField.setAccessible(true);
                String spanText = "";
                Object spanTextObj = textSpanField.get(span);
                if (spanTextObj instanceof String) {
                    spanText = (String) spanTextObj;
                }

                // Intent 0 = DEFAULT_INTENT_DICTATION.
                // Intent 1 = INTENT_EDIT (e.g. "delete that", "clear").
                // Intent 2 = INTENT_EDIT_HISTORY (e.g. "undo", "redo").
                // Intent 3 = INTENT_REWRITE (Contextual commands e.g. "Fix grammar", "Translate to...").
                // Intent 4 = INTENT_COMPOSE (AI answers to prompts / questions).
                // Intent 5 = INTENT_RAMBLE.

                Context extContext = resolveExtensionContext(extension);
                if (extContext == null) {
                    extContext = GboardRambler1803OfficialSelectionRuntime.applicationContext();
                }
                boolean verbatimMode = GboardRamblerSettings.isVerbatimModeEnabled(extContext);
                String lower = transcript.trim().toLowerCase(Locale.ROOT);
                boolean explicitCommand = intent == 1 || intent == 2
                        || !selectedText.isEmpty()
                        || isEditCommand(lower) || isRewriteCommand(lower)
                        || ((intent == 3 || intent == 4) && INDONESIAN_TRANSLATE_COMMAND.matcher(lower).find());

                String effectiveTranscript = stripExistingBeforePrefix(transcript, textBefore);
                String effectiveSpanText = stripExistingBeforePrefix(spanText, textBefore);
                if (!explicitCommand && !sessionTextBefore.equals(textBefore)
                        && !effectiveTranscript.isEmpty()) {
                    String withoutStalePrefix = stripExistingBeforePrefix(effectiveSpanText, sessionTextBefore);
                    if (normalizeForComparison(withoutStalePrefix).equals(
                            normalizeForComparison(effectiveTranscript))) {
                        effectiveSpanText = withoutStalePrefix;
                    }
                }
                boolean transcriptOnlyEchoedBefore = isTranscriptOnlyEchoingBefore(
                        effectiveTranscript, effectiveSpanText, textBefore);
                boolean plainDictation = !explicitCommand && (intent == 0 || intent == 5);
                String spokenText = effectiveTranscript;
                if (!verbatimMode && plainDictation && !effectiveSpanText.isEmpty()
                        && normalizeForComparison(effectiveSpanText).equals(
                                normalizeForComparison(effectiveTranscript))) {
                    // Keep the recognizer's punctuation when it recognized the same words.
                    spokenText = effectiveSpanText;
                }

                Log.i(TAG, "filterVoiceText intent=" + intent
                        + " verbatim=" + verbatimMode
                        + " beforeLen=" + textBefore.length()
                        + " spanLen=" + (spanText != null ? spanText.length() : 0)
                        + " transcriptLen=" + transcript.length()
                        + " echoedBefore=" + transcriptOnlyEchoedBefore);

                // A restarted session can echo the prior field after (or on both sides of)
                // the new speech. Only remove it when the transcript accounts for the new span.
                if (plainDictation && !transcriptOnlyEchoedBefore
                        && (echoesAfterNewSpeech(spanText, effectiveTranscript, textBefore)
                                || echoesAfterNewSpeech(spanText, effectiveTranscript, sessionTextBefore))) {
                    applyNonDestructiveDictation(action, intentField, intent, false,
                            textSpanField, span, effectiveTranscript, textBefore, textAfter, selectedText);
                    continue;
                }

                // In Verbatim Dictation Mode (Issue #193), always prefer the unedited full_transcript
                // when provided by S3/Lite unless the user issued an explicit edit/rewrite command.
                if (verbatimMode && !explicitCommand && !effectiveTranscript.isEmpty()
                        && !transcriptOnlyEchoedBefore
                        && (intent == 0 || intent == 3 || intent == 4 || intent == 5)) {
                    applyNonDestructiveDictation(action, intentField, intent, true,
                            textSpanField, span, effectiveTranscript, textBefore, textAfter, selectedText);
                    continue;
                }

                // Restore verbatim transcript for INTENT_COMPOSE (4) where the backend
                // generated an AI prompt/question answer rather than transcribing speech.
                if (intent == 4 && !explicitCommand) {
                    if (!effectiveTranscript.isEmpty() && !transcriptOnlyEchoedBefore) {
                        applyNonDestructiveDictation(action, intentField, intent, true,
                                textSpanField, span, effectiveTranscript, textBefore, textAfter, selectedText);
                        continue;
                    }
                }

                // Check whether an errant diff was generated (e.g. Issue #134 Test 2, where Rambler
                // mistook newly spoken text at the end of the document for an edit of preceding text).
                // In contrast, genuine mid-sentence edits (Issue #167, where cursor is placed mid-text
                // or diff has a suffix) and explicit voice commands must retain their diffs.
                // In Microsoft Word / Office (Issue #112), diff deletion desynchronizes the cursor to (0, 0),
                // so all diffs are treated as errant to commit verbatim speech text cleanly.
                boolean isErrantDiff = (!explicitCommand && (plainDictation || intent == 3)
                        && isWordOrOfficeApp(editorInfo)) || isErrantDictationDiff(
                        action, transcript, textBefore, textAfter, selectedText, intent, explicitCommand);

                if (isErrantDiff) {
                    String replacement = (!effectiveTranscript.isEmpty() && !transcriptOnlyEchoedBefore)
                            ? spokenText
                            : effectiveSpanText;
                    applyNonDestructiveDictation(action, intentField, intent, intent != 0 && intent != 5,
                            textSpanField, span, replacement, textBefore, textAfter, selectedText);
                } else {
                    // Legitimate diff or normal dictation without an errant diff.
                    // Ensure non-empty surrounding text (textBefore/textAfter) is never wiped out
                    // by Lfiu.G's commitTextWithDiff when diff == null.
                    Field diffField = findField(action.getClass(), "e");
                    Object diff = diffField != null ? diffField.get(action) : null;
                    if (diff == null) {
                        boolean transcriptStrippedBefore = !effectiveTranscript.equals(transcript);
                        boolean spanStrippedBefore = !effectiveSpanText.equals(spanText);
                        boolean hasSurrounding = (textBefore != null && !textBefore.isEmpty())
                                || (textAfter != null && !textAfter.isEmpty());
                        if (!explicitCommand && spanStrippedBefore
                                && (transcriptStrippedBefore || intent == 3 || hasSurrounding)) {
                            String chosen = (!effectiveTranscript.isEmpty()
                                    && !transcriptOnlyEchoedBefore
                                    && (intent == 0 || intent == 5))
                                    ? spokenText
                                    : effectiveSpanText;
                            applyNonDestructiveDictation(action, intentField, intent, intent == 3,
                                    textSpanField, span, chosen, textBefore, textAfter, selectedText);
                        } else if (plainDictation
                                && !effectiveTranscript.isEmpty()
                                && !transcriptOnlyEchoedBefore
                                && (spanText == null || spanText.isEmpty() || spanText.equals(textBefore)
                                        || normalizeForComparison(spanText)
                                                .equals(normalizeForComparison(textBefore)))) {
                            applyNonDestructiveDictation(action, intentField, intent, false,
                                    textSpanField, span, spokenText, textBefore, textAfter, selectedText);
                        } else if (plainDictation && !effectiveSpanText.isEmpty()
                                && ((hasSurrounding && !startsWithBeforeNormalized(spanText, textBefore))
                                        || (!hasSurrounding && isSearchEditor(editorInfo)))) {
                            applyNonDestructiveDictation(action, intentField, intent, false,
                                    textSpanField, span, effectiveSpanText, textBefore, textAfter, selectedText);
                        }
                    }
                }
            }
        } catch (Throwable t) {
            Log.w(TAG, "Failed to filter voice text transcript", t);
        }
    }

    private static boolean isErrantDictationDiff(
            Object action,
            String transcript,
            String textBefore,
            String textAfter,
            String selectedText,
            int intent,
            boolean explicitCommand) {
        if (action == null) {
            return false;
        }

        Field diffField = findField(action.getClass(), "e");
        if (diffField == null) {
            return false;
        }
        Object diff;
        try {
            diff = diffField.get(action);
        } catch (Throwable t) {
            return false;
        }
        if (diff == null) {
            return false;
        }

        // 1. If text is actively selected, the user specifically highlighted text to operate on.
        if (selectedText != null && !selectedText.isEmpty()) {
            return false;
        }

        String diffPrefix = "";
        String diffToReplace = "";
        String diffSuffix = "";
        try {
            Field cField = findField(diff.getClass(), "c");
            if (cField != null && cField.get(diff) instanceof String) {
                diffPrefix = (String) cField.get(diff);
            }
            Field dField = findField(diff.getClass(), "d");
            if (dField != null && dField.get(diff) instanceof String) {
                diffToReplace = (String) dField.get(diff);
            }
            Field eField = findField(diff.getClass(), "e");
            if (eField != null && eField.get(diff) instanceof String) {
                diffSuffix = (String) eField.get(diff);
            }
        } catch (Throwable ignored) {
        }

        // 2. If there is text after the cursor in the editor, only preserve the server diff when it
        // preserves a non-empty suffix (Issue #167) or is an explicit edit/rewrite command.
        // If diff.e is empty while textAfter is non-empty, Gboard would delete all textAfter (Issue #263).
        if (textAfter != null && !textAfter.isEmpty()) {
            if (intent == 1 || intent == 2 || explicitCommand) {
                return false;
            }
            if (textAfter.equals(diffSuffix)) {
                return false;
            }
            return true;
        }

        // 3. If the diff has a non-empty suffix, the text being replaced is surrounded
        // by following text — it is an in-place word edit (Issue #167).
        if (diffSuffix != null && !diffSuffix.trim().isEmpty()
                && textBefore.endsWith(diffSuffix)) {
            return false;
        }

        // 4. Intent 1 (INTENT_EDIT) and Intent 2 (INTENT_EDIT_HISTORY) are always genuine actions.
        if (intent == 1 || intent == 2) {
            return false;
        }

        // 5. If the transcript is an explicit edit or rewrite command, it is an intentional action.
        if (explicitCommand) {
            return false;
        }

        // 6. Check if diff is trying to replace the tail or entirety of textBefore when the user
        // is dictating at the end of the field (Issue #134, Test 2; Issues #238/#239).
        String normBefore = normalizeForComparison(textBefore);
        String normToReplace = normalizeForComparison(diffToReplace);
        if ((intent == 0 || intent == 5) && !textBefore.isEmpty()
                && (!diffPrefix.startsWith(textBefore) || !diffToReplace.isEmpty()
                        || !diffSuffix.isEmpty())) {
            return true;
        }
        if (!diffPrefix.isEmpty()) {
            String normTranscript = normalizeForComparison(transcript);
            String normPrefix = normalizeForComparison(diffPrefix);
            if (!normPrefix.isEmpty() && normTranscript.startsWith(normPrefix)) {
                if (textBefore != null && !textBefore.isEmpty()) {
                    String trimmedBefore = textBefore.trim();
                    if (!diffToReplace.isEmpty()
                            && (trimmedBefore.endsWith(diffToReplace.trim())
                                    || (!normToReplace.isEmpty() && normBefore.endsWith(normToReplace)))) {
                        return true;
                    }
                    if (normalizeForComparison(diffPrefix + diffToReplace).equals(normBefore)) {
                        return true;
                    }
                }
                if (!diffToReplace.isEmpty() && diffPrefix.length() >= 4) {
                    return true;
                }
            }
            // If diff claims to be an insert/overwrite (diff.d == "") at end of non-empty textBefore
            // but diff.c drops the beginning of textBefore, Lfiu.G's commitTextWithDiff would delete it.
            if (diffToReplace.isEmpty()
                    && textBefore != null
                    && !textBefore.trim().isEmpty()
                    && !startsWithBeforeNormalized(diffPrefix, textBefore)) {
                return true;
            }
        } else if (!diffToReplace.isEmpty() && textBefore != null && !textBefore.trim().isEmpty()) {
            if (!normToReplace.isEmpty()
                    && (normToReplace.equals(normBefore)
                            || (normToReplace.length() >= 4 && normBefore.endsWith(normToReplace)))) {
                return true;
            }
        }

        return false;
    }

    private static boolean isEditCommand(String lower) {
        if (startsWithWords(lower, "delete") || startsWithWords(lower, "clear")
                || startsWithWords(lower, "erase") || startsWithWords(lower, "remove")
                || startsWithWords(lower, "scratch that")
                || startsWithWords(lower, "undo") || startsWithWords(lower, "redo")
                || startsWithWords(lower, "revert")
                || lower.startsWith("add ") || lower.startsWith("insert ") || lower.startsWith("put ")
                || lower.startsWith("добавь") || lower.startsWith("вставь") || lower.startsWith("поставь")
                || lower.startsWith("удали") || lower.startsWith("стереть") || lower.startsWith("очисти")
                || lower.startsWith("отмени")) {
            return true;
        }
        return lower.equals("delete") || lower.equals("clear") || lower.equals("undo") || lower.equals("redo");
    }

    private static boolean isRewriteCommand(String lower) {
        if (lower.startsWith("add ") || lower.startsWith("insert ") || lower.startsWith("put ")
                || lower.startsWith("добавь") || lower.startsWith("вставь") || lower.startsWith("поставь")) {
            return true;
        }
        if (lower.equals("translate") || lower.startsWith("translate ") || lower.startsWith("переведи")
                || lower.startsWith("traduire") || lower.startsWith("traducir") || lower.startsWith("übersetz")) {
            return true;
        }
        if (startsWithWords(lower, "make it") || startsWithWords(lower, "make this") || lower.startsWith("сделай")) {
            return true;
        }
        if (startsWithWords(lower, "capitalize") || startsWithWords(lower, "uppercase")
                || startsWithWords(lower, "lowercase") || startsWithWords(lower, "all caps")) {
            return true;
        }
        if (startsWithWords(lower, "fix grammar") || startsWithWords(lower, "fix spelling")
                || startsWithWords(lower, "proofread") || startsWithWords(lower, "check grammar")
                || lower.startsWith("исправь ошибки")
                || lower.startsWith("исправь грамматику") || lower.startsWith("проверь грамматику")) {
            return true;
        }
        if (startsWithWords(lower, "rewrite") || startsWithWords(lower, "rephrase")
                || startsWithWords(lower, "paraphrase")
                || lower.startsWith("перефразируй") || lower.startsWith("перепиши")) {
            return true;
        }
        if (lower.startsWith("replace ") || lower.startsWith("change ")
                || lower.startsWith("замени ") || lower.startsWith("поменяй ")) {
            return true;
        }
        return false;
    }

    /** Matches whole words only, so "Clearly" or "Undoubtedly" is not taken for "clear" or "undo". */
    private static boolean startsWithWords(String text, String words) {
        return text.startsWith(words)
                && (text.length() == words.length()
                        || !Character.isLetterOrDigit(text.codePointAt(words.length())));
    }

    /**
     * Commits newly dictated speech without deleting existing surrounding text.
     *
     * <p>In Gboard {@code AgenticDictationExtension.G}, setting {@code action.e} ({@code diff})
     * to {@code null} routes through {@code commitTextWithDiff}, which treats {@code span.c} as
     * the entire desired field text and deletes {@code textBefore}/{@code textAfter} when they are
     * missing. Constructing or rewriting {@code diff} into a pure-append diff
     * ({@code c = textBefore + joiner + spokenText}, {@code d = ""}, {@code e = textAfter})
     * satisfies {@code Lfix.f} and executes a zero-deletion {@code pfg.i(0, 0, ...)} append.</p>
     */
    private static void applyNonDestructiveDictation(
            Object action,
            Field intentField,
            int intent,
            boolean resetToDictationIntent,
            Field textSpanField,
            Object span,
            String spokenText,
            String textBefore,
            String textAfter,
            String selectedText) throws IllegalAccessException {
        if (resetToDictationIntent && intent != 0) {
            intentField.setInt(action, 0);
        }
        String safeSpoken = spokenText != null ? spokenText : "";
        String safeBefore = textBefore != null ? textBefore : "";
        String safeAfter = textAfter != null ? textAfter : "";
        boolean hasSelection = selectedText != null && !selectedText.isEmpty();

        if (safeSpoken.isEmpty()) {
            return;
        }
        String joinedBeforeAndSpoken = joinBeforeAndSpoken(safeBefore, safeSpoken);
        if (!hasSelection && applySafeAppendDiff(action, joinedBeforeAndSpoken, safeAfter)) {
            textSpanField.set(span, safeSpoken);
            return;
        }
        clearDiffField(action);
        textSpanField.set(span, joinedBeforeAndSpoken + safeAfter);
    }

    static String joinBeforeAndSpoken(String textBefore, String spokenText) {
        String safeBefore = textBefore != null ? textBefore : "";
        String safeSpoken = spokenText != null ? spokenText : "";
        if (safeBefore.isEmpty()) {
            return safeSpoken;
        }
        if (safeSpoken.isEmpty()) {
            return safeBefore;
        }
        int beforeLast = safeBefore.codePointBefore(safeBefore.length());
        int spokenFirst = safeSpoken.codePointAt(0);
        if (Character.isWhitespace(beforeLast)
                || Character.isSpaceChar(beforeLast)
                || Character.isWhitespace(spokenFirst)
                || Character.isSpaceChar(spokenFirst)
                || isLeadingAttachmentPunctuation(spokenFirst)) {
            return safeBefore + safeSpoken;
        }
        return safeBefore + " " + safeSpoken;
    }

    private static boolean isLeadingAttachmentPunctuation(int codePoint) {
        return codePoint == '.' || codePoint == ',' || codePoint == '!'
                || codePoint == '?' || codePoint == ':' || codePoint == ';'
                || codePoint == ')' || codePoint == ']' || codePoint == '}'
                || codePoint == 0x2026 // ellipsis
                || codePoint == 0x3001 // CJK comma
                || codePoint == 0x3002 // CJK period
                || codePoint == 0xFF01 // fullwidth !
                || codePoint == 0xFF0C // fullwidth ,
                || codePoint == 0xFF0E // fullwidth .
                || codePoint == 0xFF1A // fullwidth :
                || codePoint == 0xFF1B // fullwidth ;
                || codePoint == 0xFF1F; // fullwidth ?
    }

    private static boolean applySafeAppendDiff(
            Object action,
            String fullBeforeAndSpoken,
            String textAfter) {
        try {
            Field diffField = findField(action.getClass(), "e");
            if (diffField == null) {
                return false;
            }
            diffField.setAccessible(true);
            Object diff = diffField.get(action);
            if (diff == null) {
                Class<?> diffType = diffField.getType();
                Constructor<?> ctor = diffType.getDeclaredConstructor();
                ctor.setAccessible(true);
                diff = ctor.newInstance();
                diffField.set(action, diff);
            }
            Field cField = findField(diff.getClass(), "c");
            Field dField = findField(diff.getClass(), "d");
            Field eField = findField(diff.getClass(), "e");
            if (cField == null || dField == null || eField == null) {
                return false;
            }
            cField.setAccessible(true);
            dField.setAccessible(true);
            eField.setAccessible(true);
            cField.set(diff, fullBeforeAndSpoken);
            dField.set(diff, "");
            eField.set(diff, textAfter != null ? textAfter : "");
            Field diffBitField = findField(diff.getClass(), "b");
            if (diffBitField != null && diffBitField.getType() == int.class) {
                diffBitField.setAccessible(true);
                diffBitField.setInt(diff, 0x7);
            }
            Field actionBitField = findField(action.getClass(), "b");
            if (actionBitField != null && actionBitField.getType() == int.class) {
                actionBitField.setAccessible(true);
                actionBitField.setInt(action, actionBitField.getInt(action) | 0x10);
            }
            return true;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static boolean startsWithBeforeNormalized(String candidate, String textBefore) {
        if (textBefore == null || textBefore.isEmpty()) {
            return true;
        }
        if (candidate == null || candidate.isEmpty()) {
            return false;
        }
        String nfcCandidate = Normalizer.normalize(candidate, Normalizer.Form.NFC);
        String nfcBefore = Normalizer.normalize(textBefore, Normalizer.Form.NFC);
        if (nfcCandidate.startsWith(nfcBefore)) {
            return true;
        }
        String trimmedBefore = nfcBefore.trim();
        if (trimmedBefore.isEmpty()) {
            return true;
        }
        String trimmedCandidate = nfcCandidate.trim();
        if (trimmedCandidate.startsWith(trimmedBefore)) {
            return trimmedCandidate.length() == trimmedBefore.length()
                    || Character.isWhitespace(trimmedCandidate.codePointAt(trimmedBefore.length()))
                    || Character.isSpaceChar(trimmedCandidate.codePointAt(trimmedBefore.length()));
        }
        String normBefore = normalizeForComparison(nfcBefore);
        String normCandidate = normalizeForComparison(nfcCandidate);
        return !normBefore.isEmpty() && normCandidate.startsWith(normBefore);
    }

    private static void clearDiffField(Object action) {
        try {
            Field diffField = findField(action.getClass(), "e");
            if (diffField != null) {
                diffField.setAccessible(true);
                diffField.set(action, null);
            }
            Field bField = findField(action.getClass(), "b");
            if (bField != null) {
                bField.setAccessible(true);
                int b = bField.getInt(action);
                bField.setInt(action, b & ~0x10);
            }
        } catch (Throwable ignored) {
        }
    }

    private static String normalizeForComparison(String s) {
        if (s == null) {
            return "";
        }
        String nfc = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFC);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nfc.length();) {
            int c = nfc.codePointAt(i);
            int type = Character.getType(c);
            if (Character.isLetterOrDigit(c) || type == Character.NON_SPACING_MARK
                    || type == Character.COMBINING_SPACING_MARK || type == Character.ENCLOSING_MARK) {
                sb.appendCodePoint(c);
            }
            i += Character.charCount(c);
        }
        return sb.toString();
    }

    private static boolean isSearchEditor(EditorInfo editor) {
        return editor != null && (editor.inputType & InputType.TYPE_MASK_CLASS) == InputType.TYPE_CLASS_TEXT
                && ((editor.imeOptions & EditorInfo.IME_MASK_ACTION) == EditorInfo.IME_ACTION_SEARCH
                        || (editor.inputType & InputType.TYPE_MASK_VARIATION) == InputType.TYPE_TEXT_VARIATION_FILTER);
    }

    private static boolean isWordOrOfficeApp(EditorInfo editor) {
        if (editor == null || editor.packageName == null) {
            return false;
        }
        String packageName = editor.packageName;
        return packageName.startsWith("com.microsoft.office.") || packageName.equals("com.microsoft.officehub");
    }

    private static EditorInfo resolveEditorInfo(Object extension) {
        if (extension == null) {
            return null;
        }
        try {
            for (String fieldName : new String[] {"p", "h", "P", "g", "m", "N"}) {
                Field f = findField(extension.getClass(), fieldName);
                Object editorInfo = f != null ? f.get(extension) : null;
                if (editorInfo instanceof EditorInfo) {
                    return (EditorInfo) editorInfo;
                }
            }
            Object operator = editorOperator(extension);
            Object editorInfo = operator != null ? invokeZeroArg(operator, "l") : null;
            return editorInfo instanceof EditorInfo ? (EditorInfo) editorInfo : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static String[] readSurroundingFromField(Object extension, String fieldName) {
        try {
            Field f = findField(extension.getClass(), fieldName);
            return readSurrounding(f != null ? f.get(extension) : null);
        } catch (IllegalAccessException ignored) {
            return null;
        }
    }

    private static Object editorOperator(Object extension) {
        for (String name : new String[] {"w", "v"}) {
            Method accessor = findMethod(extension.getClass(), name);
            // The same obfuscated name is abortVoiceSession() on 18.6.10.
            Method editorInfo = accessor == null ? null : findMethod(accessor.getReturnType(), "l");
            if (editorInfo != null && EditorInfo.class.isAssignableFrom(editorInfo.getReturnType())) {
                Object operator = invokeZeroArg(extension, name);
                if (operator != null) {
                    return operator;
                }
            }
        }
        return null;
    }

    private static String[] readLiveSurrounding(Object operator) {
        if (operator == null) {
            return null;
        }
        Method read = findMethod(operator.getClass(), "m", int.class, int.class, int.class);
        try {
            return read == null ? null : readSurrounding(read.invoke(operator, 4000, 4000, 0));
        } catch (ReflectiveOperationException ignored) {
            return null;
        }
    }

    private static String readEditorText(Object operator, String methodName) throws ReflectiveOperationException {
        Method read = findMethod(operator.getClass(), methodName, int.class);
        Object text = read == null ? null : read.invoke(operator, 4000);
        return text instanceof CharSequence ? text.toString() : "";
    }

    private static String[] readSurrounding(Object surrounding) {
        if (surrounding == null) {
            return null;
        }
        // 18.8.3 uses o/m/n for before/selected/after, and earlier bases use n/l/m.
        String[] actual = readSurrounding(surrounding, "o", "m", "n");
        return actual != null ? actual : readSurrounding(surrounding, "n", "l", "m");
    }

    private static String[] readSurrounding(Object surrounding, String... getters) {
        String[] values = new String[getters.length];
        for (int i = 0; i < getters.length; i++) {
            Method getter = findMethod(surrounding.getClass(), getters[i]);
            if (getter == null || !CharSequence.class.isAssignableFrom(getter.getReturnType())) {
                return null;
            }
            try {
                Object value = getter.invoke(surrounding);
                values[i] = value == null ? "" : value.toString();
            } catch (ReflectiveOperationException ignored) {
                return null;
            }
        }
        return values;
    }

    private static Object invokeZeroArg(Object target, String methodName) {
        try {
            Method m = findMethod(target.getClass(), methodName);
            return m != null ? m.invoke(target) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    static String stripExistingBeforePrefix(String candidate, String textBefore) {
        if (candidate == null || candidate.isEmpty() || textBefore == null) {
            return candidate == null ? "" : candidate;
        }
        String nfcCandidate = Normalizer.normalize(candidate, Normalizer.Form.NFC);
        String nfcBefore = Normalizer.normalize(textBefore, Normalizer.Form.NFC);
        String trimmedBefore = nfcBefore.trim();
        if (trimmedBefore.isEmpty()) {
            return candidate;
        }
        String trimmedCandidate = nfcCandidate.trim();
        if (trimmedCandidate.equals(trimmedBefore)
                || normalizeForComparison(trimmedCandidate).equals(normalizeForComparison(trimmedBefore))) {
            return candidate;
        }
        int prefixEnd = trimmedBefore.length();
        if (trimmedCandidate.length() > prefixEnd && trimmedCandidate.startsWith(trimmedBefore)) {
            // Only a whitespace-separated suffix provides enough evidence of a repeated phrase.
            int separator = trimmedCandidate.codePointAt(prefixEnd);
            if (Character.isWhitespace(separator) || Character.isSpaceChar(separator)) {
                int contentStart = prefixEnd + Character.charCount(separator);
                while (contentStart < trimmedCandidate.length()) {
                    int codePoint = trimmedCandidate.codePointAt(contentStart);
                    if (!Character.isWhitespace(codePoint) && !Character.isSpaceChar(codePoint)) {
                        break;
                    }
                    contentStart += Character.charCount(codePoint);
                }
                String remainder = trimmedCandidate.substring(contentStart);
                if (!remainder.isEmpty()) {
                    return remainder;
                }
            }
        }
        return candidate;
    }

    private static boolean isTranscriptOnlyEchoingBefore(
            String transcript,
            String spanText,
            String textBefore) {
        if (transcript == null || transcript.isEmpty()
                || spanText == null || spanText.isEmpty()
                || textBefore == null) {
            return false;
        }
        String normBefore = normalizeForComparison(textBefore);
        String normTranscript = normalizeForComparison(transcript);
        String normSpan = normalizeForComparison(spanText);
        return !normBefore.isEmpty()
                && normTranscript.equals(normBefore)
                && !normSpan.isEmpty()
                && !normSpan.equals(normBefore);
    }

    private static boolean echoesAfterNewSpeech(String spanText, String speech, String textBefore) {
        String normBefore = normalizeForComparison(textBefore);
        String normSpeech = normalizeForComparison(speech);
        if (normBefore.isEmpty() || normSpeech.isEmpty()) {
            return false;
        }
        String normSpan = normalizeForComparison(spanText);
        String speechWithEcho = normSpeech + normBefore;
        return normSpan.equals(speechWithEcho) || normSpan.equals(normBefore + speechWithEcho);
    }

    private static Context resolveExtensionContext(Object extension) {
        if (extension == null) {
            return null;
        }
        try {
            Method contextAccessor = findMethod(extension.getClass(), "ag");
            if (contextAccessor != null && Context.class.isAssignableFrom(contextAccessor.getReturnType())) {
                Context context = (Context) contextAccessor.invoke(extension);
                if (context != null) {
                    return context;
                }
            }
            Field bField = findField(extension.getClass(), "b");
            if (bField != null) {
                Object val = bField.get(extension);
                if (val instanceof Context) {
                    return (Context) val;
                }
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Field findField(Class<?> clazz, String fieldName) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                Field f = current.getDeclaredField(fieldName);
                f.setAccessible(true);
                return f;
            } catch (NoSuchFieldException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static Method findMethod(Class<?> clazz, String methodName, Class<?>... paramTypes) {
        Class<?> current = clazz;
        while (current != null && current != Object.class) {
            try {
                Method m = current.getDeclaredMethod(methodName, paramTypes);
                m.setAccessible(true);
                return m;
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }
}
