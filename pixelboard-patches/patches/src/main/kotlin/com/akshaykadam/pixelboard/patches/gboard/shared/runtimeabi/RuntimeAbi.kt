package com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi

internal enum class RuntimeCallId(internal val encodedAbi: String) {
    PIXELBOARD_SIGNING_MATCHES_CURRENT_SIGNER("Lcom/akshaykadam/pixelboard/extension/signing/PixelBoardSigning;->matchesCurrentSigner(Landroid/content/Context;Ljava/lang/String;)Z"),

    ADVANCED_VOICE_RUNTIME_AFTER_FLAG_VALUE("Lcom/akshaykadam/pixelboard/extension/advancedvoice/GboardAdvancedVoice1803Runtime;->afterFlagValue(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
    ADVANCED_VOICE_RUNTIME_AFTER_1803_NATIVE_SPLIT_READINESS("Lcom/akshaykadam/pixelboard/extension/advancedvoice/GboardAdvancedVoice1803Runtime;->after1803NativeSplitReadiness(Z)Z"),
    LANGUAGE_DOWNLOAD_GUARD_SHOULD_SKIP("Lcom/akshaykadam/pixelboard/extension/advancedvoice/GboardLanguageDownloadGuard;->shouldSkip(Ljava/lang/String;Ljava/lang/Object;)Z"),
    ADVANCED_VOICE_RUNTIME_AFTER_MDD_PROVIDER_CONSTRUCTED("Lcom/akshaykadam/pixelboard/extension/advancedvoice/GboardAdvancedVoice1803Runtime;->afterMddProviderConstructed(Ljava/lang/Object;)V"),
    ADVANCED_VOICE_RUNTIME_BEFORE_FORMATTER_CONSTRUCTED("Lcom/akshaykadam/pixelboard/extension/advancedvoice/GboardAdvancedVoice1803Runtime;->beforeFormatterConstructed(Ljava/util/Locale;Ljava/lang/Object;Z)Z"),
    ADVANCED_VOICE_RUNTIME_INCLUDE_EXACT_ZH_TW_SUPPORTED_LOCALE("Lcom/akshaykadam/pixelboard/extension/advancedvoice/GboardAdvancedVoice1803Runtime;->includeExactZhTwSupportedLocale(Ljava/lang/Object;)Ljava/lang/Object;"),
    ADVANCED_VOICE_RUNTIME_SEED_APPLICATION_CONTEXT("Lcom/akshaykadam/pixelboard/extension/advancedvoice/GboardAdvancedVoice1803Runtime;->seedApplicationContext(Landroid/content/Context;)V"),
    RAMBLER_RUNTIME_ENTER_DEFAULT_SELECTION_SUPPRESSION("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRambler1803OfficialSelectionRuntime;->enterDefaultSelectionSuppression()V"),
    RAMBLER_RUNTIME_ENTER_VOICE_SETTINGS_SCOPE("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRambler1803OfficialSelectionRuntime;->enterVoiceSettingsScope()V"),
    RAMBLER_RUNTIME_EXIT_DEFAULT_SELECTION_SUPPRESSION("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRambler1803OfficialSelectionRuntime;->exitDefaultSelectionSuppression()V"),
    RAMBLER_RUNTIME_EXIT_VOICE_SETTINGS_SCOPE("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRambler1803OfficialSelectionRuntime;->exitVoiceSettingsScope()V"),
    RAMBLER_RUNTIME_UPDATE_OFFICIAL_SELECTION("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRambler1803OfficialSelectionRuntime;->updateOfficialSelection(Z)V"),
    RAMBLER_RUNTIME_SHOULD_ENABLE_AGENTIC_DICTATION("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRambler1803OfficialSelectionRuntime;->shouldEnableAgenticDictation()Z"),
    AI_WRITING_TOOLS_RUNTIME_APPLY_OVERRIDDEN_FLAG_VALUE("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsRuntime;->applyOverriddenFlagValue(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
    AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_RESOLVE_CURRENT_HANDLER_TYPE("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsHandlerTagRuntime;->resolveCurrentHandlerType(I)I"),
    AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_TRACK_HANDLER_TAG_UPDATE("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsHandlerTagRuntime;->trackHandlerTagUpdate(Ljava/lang/Class;Ljava/lang/String;)V"),
    AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_SHOULD_PRESERVE_EVER_PROVISIONED("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsHandlerTagRuntime;->shouldPreserveHandlerEverProvisioned()Z"),
    AI_WRITING_TOOLS_VOICE_COMMAND_RUNTIME_APPLY_GEN_AI_INIT_CLIENT_TYPE("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsVoiceCommandRuntime;->applyGenAiInitClientType(Ljava/lang/Object;Z)Z"),
    AI_WRITING_TOOLS_VOICE_COMMAND_RUNTIME_APPLY_SMART_EDIT_INIT_CLIENT_TYPE("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsVoiceCommandRuntime;->applySmartEditInitClientType(Ljava/lang/Object;Z)Z"),
    AI_WRITING_TOOLS_VOICE_COMMAND_RUNTIME_BEGIN_GEN_AI_REFRESH("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsVoiceCommandRuntime;->beginGenAiRefresh(Ljava/lang/Object;)V"),
    AI_WRITING_TOOLS_VOICE_COMMAND_RUNTIME_FINISH_GEN_AI_REFRESH("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsVoiceCommandRuntime;->finishGenAiRefresh(Ljava/lang/Object;)V"),
    AI_WRITING_TOOLS_VOICE_COMMAND_RUNTIME_OBSERVE_GEN_AI_REFRESH_CLIENT_TYPE("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsVoiceCommandRuntime;->observeGenAiRefreshClientType(Ljava/lang/Object;Ljava/lang/Object;)V"),
    AI_WRITING_TOOLS_VOICE_COMMAND_RUNTIME_REMEMBER_GEN_AI_INIT_CALL("Lcom/akshaykadam/pixelboard/extension/writingtools/GboardAiWritingToolsVoiceCommandRuntime;->rememberGenAiInitCall(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)V"),
    CANDIDATE_EMOJI_RUNTIME_ADJUST_CANDIDATE_PAINT("Lcom/akshaykadam/pixelboard/extension/emoji/GboardCandidateEmojiRuntime;->adjustCandidatePaint(Landroid/widget/TextView;Landroid/text/TextPaint;)V"),
    CANDIDATE_EMOJI_RUNTIME_REORDER_CANDIDATES("Lcom/akshaykadam/pixelboard/extension/emoji/GboardCandidateEmojiRuntime;->reorderCandidatesForStrip(Ljava/lang/Object;Ljava/util/List;)Ljava/util/List;"),
    CANDIDATE_EMOJI_RUNTIME_ON_CANDIDATE_SELECTED("Lcom/akshaykadam/pixelboard/extension/emoji/GboardCandidateEmojiRuntime;->onCandidateSelected(Landroid/content/Context;Ljava/lang/Object;Z)V"),
    EMOJI_SEARCH_RUNTIME_BUNDLED_SEARCH_DATA("Lcom/akshaykadam/pixelboard/extension/emoji/GboardEmojiSearchRuntime;->bundledSearchData(Landroid/content/Context;)Ljava/io/File;"),
    CLIPBOARD_SYNC_RUNTIME_SYNC_ON_START_INPUT_VIEW("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardClipboardSyncRuntime;->syncOnStartInputView(Ljava/lang/Object;Ljava/lang/String;)V"),
    SCREENSHOT_CLIPBOARD_START_WATCHING("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardScreenshotClipboardRuntime;->startWatching(Landroid/content/Context;Landroid/database/ContentObserver;)V"),
    SCREENSHOT_CLIPBOARD_STOP_WATCHING("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardScreenshotClipboardRuntime;->stopWatching(Landroid/database/ContentObserver;)V"),
    SCREENSHOT_CLIPBOARD_SHOULD_IMPORT("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardScreenshotClipboardRuntime;->shouldImport(Landroid/content/Context;Landroid/net/Uri;Ljava/lang/String;)Z"),
    FEATURES_MENU_ACCESSIBILITY_ON_INFLATE("Lcom/akshaykadam/pixelboard/extension/accessibility/GboardFeaturesMenuAccessibilityRuntime;->onAccessPointsPanelInflated(Landroid/view/View;)V"),
    FEATURES_MENU_ACCESSIBILITY_ON_VISIBILITY_CHANGED("Lcom/akshaykadam/pixelboard/extension/accessibility/GboardFeaturesMenuAccessibilityRuntime;->onAccessPointsPanelVisibilityChanged(Landroid/view/View;)V"),
    CLIPBOARD_HISTORY_RUNTIME_CONFIGURE_SLIDER("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardClipboardHistoryRuntime;->configureClipboardHistorySlider(Ljava/lang/Object;Landroid/content/Context;)V"),
    CLIPBOARD_CLEAR_RUNTIME_CONFIGURE("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardClipboardClearRuntime;->configure(Ljava/lang/String;)V"),
    CLIPBOARD_CLEAR_RUNTIME_ON_ACTIVATED("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardClipboardClearRuntime;->onClipboardActivated(Ljava/lang/Object;Landroid/view/View;)V"),
    CLIPBOARD_CLEAR_RUNTIME_ON_VIEW_STATE_CHANGED("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardClipboardClearRuntime;->onClipboardViewStateChanged(Ljava/lang/Object;I)V"),
    CLIPBOARD_CLEAR_RUNTIME_ON_DATA_UPDATED("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardClipboardClearRuntime;->onClipboardDataUpdated(Ljava/lang/Object;)V"),
    CLIPBOARD_RETENTION_TEXT_RUNTIME_RESOLVE_TEXT("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardClipboardRetentionTextRuntime;->resolveText(I)I"),
    CLIPBOARD_RETENTION_TEXT_RUNTIME_APPLY_INTRO_CARD_TEXT("Lcom/akshaykadam/pixelboard/extension/clipboard/GboardClipboardRetentionTextRuntime;->applyIntroCardText(Landroid/view/View;)V"),
    RAMBLER_DICTATION_RUNTIME_FILTER_VOICE_TEXT("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->filterVoiceText(Ljava/lang/Object;Ljava/lang/Object;)V"),
    RAMBLER_DICTATION_RUNTIME_APPLY_PREFERENCES("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerDictationRuntime;->applyDictationPreferences(Ljava/lang/Object;Landroid/os/Bundle;)Landroid/os/Bundle;"),
    RAMBLER_VOICE_SCRIPT_NORMALIZE_PRIMARY("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerVoiceScriptRuntime;->normalizePrimaryLanguageTag(Ljava/lang/Object;)Ljava/lang/Object;"),
    RAMBLER_VOICE_SCRIPT_NORMALIZE_SUPPORTED_STANDARD("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerVoiceScriptRuntime;->normalizeSupportedStandardLanguageTag(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
    RAMBLER_VOICE_SCRIPT_FILTER_SECONDARY("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerVoiceScriptRuntime;->filterSecondaryLanguageTags(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;)Ljava/util/Collection;"),
    RAMBLER_VOICE_SCRIPT_RESOLVE_HINGLISH_RULE("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerVoiceScriptRuntime;->resolveHinglishOverrideRule(Ljava/lang/String;)Ljava/lang/String;"),
    RAMBLER_VOICE_SCRIPT_BUILD_USER_PREFERENCES("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerVoiceScriptRuntime;->buildUserPreferences(Landroid/content/Context;Ljava/lang/Object;Ljava/util/List;Ljava/lang/Object;)Ljava/util/List;"),
    RAMBLER_VOICE_SCRIPT_QUALIFY_S3_PRIMARY("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerVoiceScriptRuntime;->qualifyS3PrimaryLanguageTag(Ljava/lang/Object;Z)Ljava/lang/Object;"),
    RAMBLER_MINIMIZE_KEY_RUNTIME_PLACE_MINIMIZE_KEY("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerMinimizeKeyRuntime;->placeMinimizeKey()I"),
    RAMBLER_MINIMIZE_KEY_RUNTIME_CLEAR_MINIMIZE_KEY("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerMinimizeKeyRuntime;->clearMinimizeKey()I"),
    RAMBLER_MINIMIZE_KEY_RUNTIME_REVEAL_MINIMIZE_KEY("Lcom/akshaykadam/pixelboard/extension/rambler/GboardRamblerMinimizeKeyRuntime;->revealMinimizeKey(Landroid/view/ViewGroup;)V"),
    KEYBOARD_RUNTIME_SANITIZE_KEY_LABEL("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardKeyboardRuntime;->sanitizeKeyLabel(Ljava/lang/CharSequence;)Ljava/lang/CharSequence;"),
    KEYBOARD_RUNTIME_PERFORM_HAPTIC_FEEDBACK("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardKeyboardRuntime;->performHapticFeedback(Landroid/view/View;I)Z"),
    KEYBOARD_RUNTIME_NEXT_SELECTION_CASE_FOR_KEY_EVENT("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardKeyboardRuntime;->nextSelectionCaseForKeyEvent(ILjava/lang/Object;ILjava/lang/CharSequence;)Ljava/lang/String;"),
    KEYBOARD_RUNTIME_SHOULD_SHOW_KEY_POPUP("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardKeyboardRuntime;->shouldShowKeyPopup(ZLjava/lang/Object;ZI)Z"),
    KEYBOARD_RUNTIME_IS_PRESS_POPUP_BLOCKED("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardKeyboardRuntime;->isPressPopupBlocked(ZLjava/lang/Object;)Z"),
    EXPRESSIVE_LOOK_RUNTIME_ON_KEYBOARD_VIEW("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardExpressiveLookRuntime;->onKeyboardView(Landroid/view/View;)V"),
    EXPRESSIVE_LOOK_RUNTIME_ON_COMPANION_WIDGET("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardExpressiveLookRuntime;->onCompanionWidget(Landroid/view/View;)V"),
    EXPRESSIVE_LOOK_RUNTIME_ON_SOFT_KEY_PRESSED("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardExpressiveLookRuntime;->onSoftKeyPressed(Landroid/view/View;Z)V"),
    EXPRESSIVE_LOOK_RUNTIME_ON_POPUP_VIEW("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardExpressiveLookRuntime;->onPopupView(Landroid/view/View;)V"),
    KEYBOARD_APPEARANCE_ON_LAYOUT("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardKeyboardAppearanceRuntime;->onKeyboardLayout(Landroid/view/View;)V"),
    KEYBOARD_APPEARANCE_ADJUST_INSETS("Lcom/akshaykadam/pixelboard/extension/keyboard/GboardKeyboardAppearanceRuntime;->adjustKeyboardInsets(Landroid/inputmethodservice/InputMethodService;Landroid/inputmethodservice/InputMethodService\$Insets;)V"),
    LANGUAGE_CYCLE_RUNTIME_NEXT_ENTRY("Lcom/akshaykadam/pixelboard/extension/language/GboardLanguageCycleRuntime;->nextEntry(Ljava/lang/Object;Ljava/lang/Object;Z)Ljava/lang/Object;"),
    PHENOTYPE_RUNTIME_APPLY_BASELINE_FLAG_VALUE("Lcom/akshaykadam/pixelboard/extension/phenotype/GboardPhenotypeRuntime;->applyBaselineFlagValue(Ljava/lang/Object;Ljava/lang/Object;)Ljava/lang/Object;"),
    SHARE_PIXELBOARD_APK("Lcom/akshaykadam/pixelboard/extension/settings/GboardPatchesSettingsProvider;->sharePixelBoardApk(Landroid/content/Context;)V"),
    TRANSLATE_CLIPBOARD_SET_EDITOR("Lcom/akshaykadam/pixelboard/extension/translate/GboardTranslateClipboardRuntime;->setEditorInfo(Ljava/lang/Object;Landroid/view/inputmethod/EditorInfo;)V"),
    TRANSLATE_CLIPBOARD_ON_OPEN("Lcom/akshaykadam/pixelboard/extension/translate/GboardTranslateClipboardRuntime;->onOpen(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)V"),
    TRANSLATE_CLIPBOARD_ON_CLOSE("Lcom/akshaykadam/pixelboard/extension/translate/GboardTranslateClipboardRuntime;->onClose(Ljava/lang/Object;)V"),
    TRANSLATE_CLIPBOARD_PREVIEW("Lcom/akshaykadam/pixelboard/extension/translate/GboardTranslateClipboardRuntime;->previewReceiver(Ljava/lang/Object;Ljava/lang/CharSequence;)Ljava/lang/Object;"),
    TRANSLATE_CLIPBOARD_SUPPRESS_COMMIT("Lcom/akshaykadam/pixelboard/extension/translate/GboardTranslateClipboardRuntime;->commitReceiver(Ljava/lang/Object;)Ljava/lang/Object;"),
    TRANSLATE_RUNTIME_TRANSLATE_IF_NEEDED("Lcom/akshaykadam/pixelboard/extension/translate/GboardTranslateRuntime;->translateIfNeeded(Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/Object;Ljava/lang/String;)Z"),
    EMOJI_RUNTIME_RESOLVE_USE_CACHE("Lcom/akshaykadam/pixelboard/extension/emoji/GboardEmojiRuntime;->resolveUseCache(Z)Z"),
    EMOJI_RUNTIME_RESOLVE_SHARES_QUERY("Lcom/akshaykadam/pixelboard/extension/emoji/GboardEmojiRuntime;->resolveEmojiSharesQuery(Ljava/lang/String;)Ljava/lang/String;"),
    EMOJI_RUNTIME_RESOLVE_CATEGORY_TITLE("Lcom/akshaykadam/pixelboard/extension/emoji/GboardEmojiRuntime;->resolveCategoryTitle(Ljava/lang/String;)Ljava/lang/String;"),
    CUSTOM_THEME_ON_ACTIVITY_RESULT("Lcom/akshaykadam/pixelboard/extension/themes/GboardCustomThemeRuntime;->onActivityResult(Ljava/lang/Object;IILandroid/content/Intent;)Z"),
    CUSTOM_THEME_FILTER_MY_THEMES_RECENTS("Lcom/akshaykadam/pixelboard/extension/themes/GboardCustomThemeRuntime;->filterMyThemesRecents(Ljava/util/List;)Ljava/util/List;"),
    CUSTOM_THEME_ON_BIND_CARD("Lcom/akshaykadam/pixelboard/extension/themes/GboardCustomThemeRuntime;->onBindAddOrImportCard(Ljava/lang/Object;Landroid/view/View;)V"),
    CUSTOM_THEME_ON_IMPORT_CLICKED("Lcom/akshaykadam/pixelboard/extension/themes/GboardCustomThemeRuntime;->onImportTileClicked(Ljava/lang/Object;Ljava/lang/Object;)Z"),
    CUSTOM_THEME_SYNC_SECTION("Lcom/akshaykadam/pixelboard/extension/themes/GboardCustomThemeRuntime;->syncCustomThemeSection(Landroid/content/Context;Ljava/lang/Object;)V"),
    OCR_ON_EXTENSION_OPEN("Lcom/akshaykadam/pixelboard/extension/ocr/GboardOcrRuntime;->onOcrExtensionOpen(Landroid/content/Context;Ljava/lang/Object;)V"),
    OCR_REGISTER_TYPES("Lcom/akshaykadam/pixelboard/extension/ocr/GboardOcrRuntime;->registerOcrTypes(Ljava/lang/Class;Ljava/lang/Class;Ljava/lang/Class;Ljava/lang/Class;Ljava/lang/Class;)V"),
    OCR_WRAP_RECOGNIZER("Lcom/akshaykadam/pixelboard/extension/ocr/GboardOcrRuntime;->wrapRecognizer(Ljava/lang/Object;)Ljava/lang/Object;"),
    OCR_ON_CAPTURE_INPUT("Lcom/akshaykadam/pixelboard/extension/ocr/GboardOcrRuntime;->onCaptureInput(Ljava/lang/Object;Ljava/lang/Object;)V"),
    OCR_ON_CAPTURE_SUCCESS_LISTENER("Lcom/akshaykadam/pixelboard/extension/ocr/GboardOcrRuntime;->onCaptureSuccessListener(Ljava/lang/Object;Ljava/lang/Object;)V"),
    OCR_UI_ON_KEYBOARD_ACTIVATED("Lcom/akshaykadam/pixelboard/extension/ocr/GboardOcrUiRuntime;->onKeyboardActivated(Ljava/lang/Object;)V"),
    OCR_UI_ON_KEYBOARD_DEACTIVATED("Lcom/akshaykadam/pixelboard/extension/ocr/GboardOcrUiRuntime;->onKeyboardDeactivated(Ljava/lang/Object;)V"),
}

internal data class RuntimeAbi(
    val owner: String,
    val name: String,
    val parameters: List<String>,
    val returnType: String,
    val isStatic: Boolean,
) {
    val descriptor: String
        get() = parameters.joinToString(prefix = "(", postfix = ")$returnType", separator = "")

    val reference: String
        get() = "$owner->$name$descriptor"

    companion object {
        fun decode(encoded: String): RuntimeAbi {
            val owner = encoded.substringBefore("->")
            val method = encoded.substringAfter("->")
            val name = method.substringBefore('(')
            val parametersDescriptor = method.substringAfter('(').substringBefore(')')
            return RuntimeAbi(
                owner = owner,
                name = name,
                parameters = decodeTypes(parametersDescriptor),
                returnType = method.substringAfter(')'),
                isStatic = true,
            )
        }

        private fun decodeTypes(descriptor: String): List<String> = buildList {
            var index = 0
            while (index < descriptor.length) {
                val start = index
                while (descriptor[index] == '[') index++
                if (descriptor[index] == 'L') {
                    index = descriptor.indexOf(';', index) + 1
                    require(index > 0) { "Malformed object type in runtime ABI: $descriptor" }
                } else {
                    index++
                }
                add(descriptor.substring(start, index))
            }
        }
    }
}

internal object RuntimeAbiCatalog {
    private val abiByCall = RuntimeCallId.entries.associateWith { call ->
        RuntimeAbi.decode(call.encodedAbi)
    }

    fun abi(call: RuntimeCallId): RuntimeAbi = abiByCall.getValue(call)
}
