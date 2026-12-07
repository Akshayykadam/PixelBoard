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
import android.util.Log;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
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
    /**
     * Minimum number of letters/digits a diff must delete before the "lossy diff" guard
     * considers it destructive (about three short words). Smaller tail fixes still pass.
     */
    static final int LOSSY_DIFF_MIN_CHARS = 12;
    private static final Pattern INSTRUCTION_TAG_PATTERN =
            Pattern.compile("(?i)</?(user_instruction|custom_instruction)[^>]*>");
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

            if (extension != null) {
                try {
                    // 18.8.3 stores SurroundingText (Lpgo: o=before, m=selected, n=after) in
                    // field `j`, whereas 18.5.3/18.6.3 stored oxs (n=before, l=selected, m=after) in `i`.
                    String[] extracted = readSurroundingFromField(extension, "j");
                    if (extracted == null) {
                        extracted = readSurroundingFromField(extension, "i");
                    }
                    if (extracted != null) {
                        textBefore = extracted[0];
                        selectedText = extracted[1];
                        textAfter = extracted[2];
                    }

                    if (textBefore.isEmpty() && textAfter.isEmpty()) {
                        Object operator = invokeZeroArg(extension, "w");
                        if (operator == null) {
                            operator = invokeZeroArg(extension, "v");
                        }
                        if (operator != null) {
                            Method kMethod = findMethod(operator.getClass(), "K", int.class);
                            if (kMethod != null) {
                                Object beforeCs = kMethod.invoke(operator, 4000);
                                if (beforeCs != null) {
                                    textBefore = beforeCs.toString();
                                }
                            }
                            Method lOpMethod = findMethod(operator.getClass(), "L", int.class);
                            if (lOpMethod != null && textAfter.isEmpty()) {
                                Object afterCs = lOpMethod.invoke(operator, 4000);
                                if (afterCs != null) {
                                    textAfter = afterCs.toString();
                                }
                            }
                        }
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
                String lower = transcript != null ? transcript.trim().toLowerCase(Locale.ROOT) : "";
                boolean explicitCommand = intent == 1 || intent == 2
                        || (selectedText != null && !selectedText.trim().isEmpty())
                        || isEditCommand(lower) || isRewriteCommand(lower);

                String effectiveTranscript = stripExistingBeforePrefix(transcript, textBefore);
                String effectiveSpanText = stripExistingBeforePrefix(spanText, textBefore);
                boolean transcriptOnlyEchoedBefore = isTranscriptOnlyEchoingBefore(
                        effectiveTranscript, effectiveSpanText, textBefore);

                Log.i(TAG, "filterVoiceText intent=" + intent
                        + " verbatim=" + verbatimMode
                        + " beforeLen=" + textBefore.length()
                        + " spanLen=" + (spanText != null ? spanText.length() : 0)
                        + " transcriptLen=" + transcript.length()
                        + " echoedBefore=" + transcriptOnlyEchoedBefore);

                // In Verbatim Dictation Mode (Issue #193), always prefer the unedited full_transcript
                // when provided by S3/Lite unless the user issued an explicit edit/rewrite command.
                if (verbatimMode && !explicitCommand && !effectiveTranscript.isEmpty()
                        && !transcriptOnlyEchoedBefore
                        && (intent == 0 || intent == 3 || intent == 4 || intent == 5)) {
                    spanText = effectiveTranscript;
                    textSpanField.set(span, effectiveTranscript);
                    intentField.setInt(action, 0);
                    clearDiffField(action);
                    intent = 0;
                    continue;
                }

                // Restore verbatim transcript for INTENT_COMPOSE (4) where the backend
                // generated an AI prompt/question answer rather than transcribing speech.
                if (intent == 4) {
                    if (!effectiveTranscript.isEmpty() && !transcriptOnlyEchoedBefore) {
                        spanText = effectiveTranscript;
                        effectiveSpanText = effectiveTranscript;
                        textSpanField.set(span, effectiveTranscript);
                        intentField.setInt(action, 0);
                        clearDiffField(action);
                        intent = 0;
                        continue;
                    }
                }

                // Check whether an errant diff was generated (e.g. Issue #134 Test 2, where Rambler
                // mistook newly spoken text at the end of the document for an edit of preceding text).
                // In contrast, genuine mid-sentence edits (Issue #167, where cursor is placed mid-text
                // or diff has a suffix) and explicit voice commands must retain their diffs.
                // In Microsoft Word / Office (Issue #112), diff deletion desynchronizes the cursor to (0, 0),
                // so all diffs are treated as errant to commit verbatim speech text cleanly.
                boolean isWord = isWordOrOfficeApp(extension);
                boolean isErrantDiff = isWord || isErrantDictationDiff(
                        action, transcript, textBefore, textAfter, selectedText, intent);

                if (isErrantDiff) {
                    clearDiffField(action);
                    if (intent != 0 && intent != 5) {
                        intentField.setInt(action, 0);
                    }
                    String replacement = (!effectiveTranscript.isEmpty() && !transcriptOnlyEchoedBefore)
                            ? effectiveTranscript
                            : effectiveSpanText;
                    if (!replacement.isEmpty()) {
                        textSpanField.set(span, replacement);
                    }
                } else {
                    // Legitimate diff or normal dictation without an errant diff.
                    // If Rambler dropped spoken text or echoed textBefore during dictation when NO diff is present:
                    Field diffField = findField(action.getClass(), "e");
                    Object diff = diffField != null ? diffField.get(action) : null;
                    if (diff != null && shouldDropLossyDiff(
                            diff, effectiveSpanText, transcript, textBefore, textAfter,
                            selectedText, intent)) {
                        // Safety net (pause/resume bug): a kept diff would delete earlier dictated
                        // text without re-emitting it, so append the new speech instead.
                        Log.i(TAG, "dropping lossy diff; appending new speech instead");
                        clearDiffField(action);
                        if (intent != 0 && intent != 5) {
                            intentField.setInt(action, 0);
                        }
                        String appended = (!effectiveTranscript.isEmpty() && !transcriptOnlyEchoedBefore)
                                ? effectiveTranscript
                                : effectiveSpanText;
                        if (!appended.isEmpty()) {
                            textSpanField.set(span, appended);
                        }
                    } else if (diff == null) {
                        boolean transcriptStrippedBefore = !effectiveTranscript.equals(transcript);
                        boolean spanStrippedBefore = !effectiveSpanText.equals(spanText);
                        if (spanStrippedBefore && (transcriptStrippedBefore || intent == 3)) {
                            textSpanField.set(span, effectiveSpanText);
                            if (intent == 3) {
                                intentField.setInt(action, 0);
                            }
                        } else if ((intent == 0 || intent == 5)
                                && !effectiveTranscript.isEmpty()
                                && !transcriptOnlyEchoedBefore
                                && (spanText == null || spanText.isEmpty() || spanText.equals(textBefore))) {
                            textSpanField.set(span, effectiveTranscript);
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
            int intent) {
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
        if (selectedText != null && !selectedText.trim().isEmpty()) {
            return false;
        }

        // 2. If there is text after the cursor in the editor, the user placed the cursor
        // mid-sentence to edit or insert text (Issue #167).
        if (textAfter != null && !textAfter.trim().isEmpty()) {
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

        // 3. If the diff has a non-empty suffix, the text being replaced is surrounded
        // by following text — it is an in-place word edit (Issue #167).
        if (diffSuffix != null && !diffSuffix.trim().isEmpty()) {
            return false;
        }

        // 4. Intent 1 (INTENT_EDIT) and Intent 2 (INTENT_EDIT_HISTORY) are always genuine actions.
        if (intent == 1 || intent == 2) {
            return false;
        }

        // 5. If the transcript is an explicit edit or rewrite command, it is an intentional action.
        String lower = transcript != null ? transcript.trim().toLowerCase(Locale.ROOT) : "";
        if (isEditCommand(lower) || isRewriteCommand(lower)) {
            return false;
        }

        // 6. Check if diff is trying to replace the tail of textBefore when the user is dictating
        // at the end of the field (Issue #134, Test 2).
        // In Issue #134:
        // textBefore ended with diffToReplace (e.g. "прокурор."), diffPrefix was preceding words,
        // diffSuffix is empty, and transcript starts with diffPrefix followed by new words.
        if (!diffPrefix.isEmpty() && diffPrefix.length() >= 4) {
            String normTranscript = normalizeForComparison(transcript);
            String normPrefix = normalizeForComparison(diffPrefix);
            if (!normPrefix.isEmpty() && normTranscript.startsWith(normPrefix)) {
                if (textBefore != null && !textBefore.isEmpty()) {
                    String trimmedBefore = textBefore.trim();
                    if (!diffToReplace.isEmpty() && trimmedBefore.endsWith(diffToReplace.trim())) {
                        return true;
                    }
                    if ((diffPrefix + diffToReplace).trim().equals(trimmedBefore)) {
                        return true;
                    }
                }
                if (!diffToReplace.isEmpty()) {
                    return true;
                }
            }
        } else if (!diffToReplace.isEmpty() && textBefore != null && !textBefore.trim().isEmpty()) {
            String normToReplace = normalizeForComparison(diffToReplace);
            String normBefore = normalizeForComparison(textBefore);
            if (!normToReplace.isEmpty() && normToReplace.equals(normBefore)) {
                return true;
            }
        }

        return false;
    }

    /**
     * True when a diff that survived {@link #isErrantDictationDiff} would still erase earlier
     * text: the user is plainly appending (no selection, nothing after the cursor, no edit or
     * rewrite command, no suffix), the diff deletes a sizeable chunk that really is in the
     * field, and the replacement text does not contain that chunk again.
     */
    static boolean shouldDropLossyDiff(
            Object diff,
            String newText,
            String transcript,
            String textBefore,
            String textAfter,
            String selectedText,
            int intent) {
        if (diff == null || intent == 1 || intent == 2) {
            return false;
        }
        if (selectedText != null && !selectedText.trim().isEmpty()) {
            return false;
        }
        if (textAfter != null && !textAfter.trim().isEmpty()) {
            return false;
        }
        if (textBefore == null || textBefore.trim().isEmpty()) {
            return false;
        }
        String lower = transcript != null ? transcript.trim().toLowerCase(Locale.ROOT) : "";
        if (isEditCommand(lower) || isRewriteCommand(lower)) {
            return false;
        }
        String suffix = readDiffString(diff, "e");
        if (!suffix.trim().isEmpty()) {
            return false;
        }
        String normReplace = normalizeForComparison(readDiffString(diff, "d"));
        if (normReplace.length() < LOSSY_DIFF_MIN_CHARS) {
            return false;
        }
        if (!normalizeForComparison(textBefore).contains(normReplace)) {
            return false;
        }
        return !normalizeForComparison(newText).contains(normReplace);
    }

    private static String readDiffString(Object diff, String fieldName) {
        try {
            Field f = findField(diff.getClass(), fieldName);
            if (f != null) {
                f.setAccessible(true);
                Object v = f.get(diff);
                if (v instanceof String) {
                    return (String) v;
                }
            }
        } catch (Throwable ignored) {
        }
        return "";
    }

    private static boolean isEditCommand(String lower) {
        if (lower.startsWith("delete") || lower.startsWith("clear") || lower.startsWith("erase")
                || lower.startsWith("remove") || lower.startsWith("scratch that")
                || lower.startsWith("undo") || lower.startsWith("redo") || lower.startsWith("revert")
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
        if (lower.startsWith("translate") || lower.startsWith("переведи")
                || lower.startsWith("traduire") || lower.startsWith("traducir") || lower.startsWith("übersetz")) {
            return true;
        }
        if (lower.startsWith("make it") || lower.startsWith("make this") || lower.startsWith("сделай")) {
            return true;
        }
        if (lower.startsWith("capitalize") || lower.startsWith("uppercase") || lower.startsWith("lowercase")
                || lower.startsWith("all caps")) {
            return true;
        }
        if (lower.startsWith("fix grammar") || lower.startsWith("fix spelling") || lower.startsWith("proofread")
                || lower.startsWith("check grammar") || lower.startsWith("исправь ошибки")
                || lower.startsWith("исправь грамматику") || lower.startsWith("проверь грамматику")) {
            return true;
        }
        if (lower.startsWith("rewrite") || lower.startsWith("rephrase") || lower.startsWith("paraphrase")
                || lower.startsWith("перефразируй") || lower.startsWith("перепиши")) {
            return true;
        }
        if (lower.startsWith("replace ") || lower.startsWith("change ")
                || lower.startsWith("замени ") || lower.startsWith("поменяй ")) {
            return true;
        }
        return false;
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
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = Character.toLowerCase(s.charAt(i));
            if (Character.isLetterOrDigit(c)) {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static boolean isWordOrOfficeApp(Object extension) {
        if (extension == null) {
            return false;
        }
        try {
            String targetPackage = null;
            for (String fieldName : new String[] {"p", "h", "P", "g", "m", "N"}) {
                Field f = findField(extension.getClass(), fieldName);
                if (f != null) {
                    Object editorInfo = f.get(extension);
                    if (editorInfo instanceof android.view.inputmethod.EditorInfo) {
                        targetPackage = ((android.view.inputmethod.EditorInfo) editorInfo).packageName;
                        if (targetPackage != null && !targetPackage.isEmpty()) {
                            break;
                        }
                    }
                }
            }
            if (targetPackage == null || targetPackage.isEmpty()) {
                Object operator = invokeZeroArg(extension, "w");
                if (operator == null) {
                    operator = invokeZeroArg(extension, "v");
                }
                if (operator != null) {
                    Method lMethod = findMethod(operator.getClass(), "l");
                    if (lMethod != null) {
                        Object editorInfo = lMethod.invoke(operator);
                        if (editorInfo instanceof android.view.inputmethod.EditorInfo) {
                            targetPackage = ((android.view.inputmethod.EditorInfo) editorInfo).packageName;
                        }
                    }
                }
            }
            if (targetPackage != null) {
                String lower = targetPackage.toLowerCase(Locale.ROOT);
                return lower.contains("office.word") || lower.contains("officehub") || lower.startsWith("com.microsoft.office");
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static String[] readSurroundingFromField(Object extension, String fieldName) {
        try {
            Field f = findField(extension.getClass(), fieldName);
            Object surrounding = f != null ? f.get(extension) : null;
            if (surrounding == null) {
                return null;
            }
            Class<?> cls = surrounding.getClass();
            Method oMethod = findMethod(cls, "o");
            if (oMethod != null && CharSequence.class.isAssignableFrom(oMethod.getReturnType())) {
                Object before = oMethod.invoke(surrounding);
                Object selected = invokeCharSequence(surrounding, "m");
                Object after = invokeCharSequence(surrounding, "n");
                return new String[] {
                        before != null ? before.toString() : "",
                        selected != null ? selected.toString() : "",
                        after != null ? after.toString() : ""
                };
            }
            Method nMethod = findMethod(cls, "n");
            Method lMethod = findMethod(cls, "l");
            if (nMethod != null && lMethod != null) {
                Object before = nMethod.invoke(surrounding);
                Object selected = lMethod.invoke(surrounding);
                Object after = invokeCharSequence(surrounding, "m");
                return new String[] {
                        before != null ? before.toString() : "",
                        selected != null ? selected.toString() : "",
                        after != null ? after.toString() : ""
                };
            }
        } catch (Throwable ignored) {
        }
        return null;
    }

    private static Object invokeZeroArg(Object target, String methodName) {
        try {
            Method m = findMethod(target.getClass(), methodName);
            return m != null ? m.invoke(target) : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static Object invokeCharSequence(Object target, String methodName) {
        Object result = invokeZeroArg(target, methodName);
        return result instanceof CharSequence ? result : null;
    }

    static String stripExistingBeforePrefix(String candidate, String textBefore) {
        if (candidate == null || candidate.isEmpty() || textBefore == null) {
            return candidate == null ? "" : candidate;
        }
        String trimmedBefore = textBefore.trim();
        if (trimmedBefore.isEmpty()) {
            return candidate;
        }
        String trimmedCandidate = candidate.trim();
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

    private static Context resolveExtensionContext(Object extension) {
        if (extension == null) {
            return null;
        }
        try {
            Object agContext = invokeZeroArg(extension, "ag");
            if (agContext instanceof Context) {
                return (Context) agContext;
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
