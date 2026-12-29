/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.patches.gboard.shared

import com.akshaykadam.pixelboard.patches.shared.ResourcePatchContext
import com.akshaykadam.pixelboard.patches.shared.resourcePatch
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_18610_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1883_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1884_RELEASE
import org.w3c.dom.Attr
import org.w3c.dom.Document
import org.w3c.dom.Element

import com.akshaykadam.pixelboard.patches.gboard.features.emoji.gboardCandidateEmojiVibrancyPatch
import com.akshaykadam.pixelboard.patches.gboard.features.emoji.gboardEmojiFrequentPatch
import com.akshaykadam.pixelboard.patches.gboard.features.emoji.gboardEmojiSearchFallbackPatch
import com.akshaykadam.pixelboard.patches.gboard.features.clipboard.gboardClipboardClearBytecodePatch
import com.akshaykadam.pixelboard.patches.gboard.features.clipboard.gboardClipboardSyncPatch
import com.akshaykadam.pixelboard.patches.gboard.features.clipboard.gboardClipboardHistorySliderPatch
import com.akshaykadam.pixelboard.patches.gboard.features.clipboard.gboardClipboardRecentLimitPatch
import com.akshaykadam.pixelboard.patches.gboard.features.clipboard.gboardClipboardTextLimitPatch
import com.akshaykadam.pixelboard.patches.gboard.features.clipboard.addPinTips
import com.akshaykadam.pixelboard.patches.gboard.features.clipboard.gboardClipboardRetentionTextPatch
import com.akshaykadam.pixelboard.patches.gboard.features.clipboard.gboardClipboardDefaultRetentionPatch
import com.akshaykadam.pixelboard.patches.gboard.features.spellchecker.gboardSpellCheckerChipsPatch
import com.akshaykadam.pixelboard.patches.gboard.features.accessibility.gboardFeaturesMenuAccessibilityPatch
import com.akshaykadam.pixelboard.patches.gboard.features.rambler.gboardRamblerDictationPromptFixPatch
import com.akshaykadam.pixelboard.patches.gboard.features.rambler.gboardRamblerLocaleScriptFixPatch
import com.akshaykadam.pixelboard.patches.gboard.features.rambler.gboardRamblerMinimizeKeyPatch
import com.akshaykadam.pixelboard.patches.gboard.features.keyboard.gboardExpressiveLookPatch
import com.akshaykadam.pixelboard.patches.gboard.features.keyboard.gboardKeyboardSymbolKeyLabelPatch
import com.akshaykadam.pixelboard.patches.gboard.features.keyboard.gboardKeyboardHapticPatch
import com.akshaykadam.pixelboard.patches.gboard.features.keyboard.gboardKeyboardSelectionCapsPatch
import com.akshaykadam.pixelboard.patches.gboard.features.keyboard.gboardKeyboardPopupGuardPatch
import com.akshaykadam.pixelboard.patches.gboard.features.launchericon.gboardLauncherIconVisibilityPatch
import com.akshaykadam.pixelboard.patches.gboard.features.language.gboardLanguageCycleDedupePatch
import com.akshaykadam.pixelboard.patches.gboard.features.phenotype.gboardPhenotypeBaselinePatch
import com.akshaykadam.pixelboard.patches.gboard.features.translate.gboardTranslateLimitPatch
import com.akshaykadam.pixelboard.patches.gboard.features.themes.gboardCustomThemePatch
import com.akshaykadam.pixelboard.patches.gboard.features.undo.gboardUndoUnlimitedPatch
import com.akshaykadam.pixelboard.patches.gboard.features.ocr.gboardMultilingualOcrBytecodePatch
import com.akshaykadam.pixelboard.patches.gboard.features.ocr.gboardMultilingualOcrResourcePatch

internal val gboardPatchesSettingsPatch = resourcePatch(
    description = "Add Patches entry to the bottom of Gboard settings."
) {
    compatibleWith(COMPATIBILITY_GBOARD)

    dependsOn(
        gboardPatchesExtensionCarrierPatch,
        gboardCandidateEmojiVibrancyPatch,
        gboardEmojiFrequentPatch,
        gboardEmojiSearchFallbackPatch,
        gboardClipboardClearBytecodePatch,
        gboardClipboardSyncPatch,
        gboardClipboardHistorySliderPatch,
        gboardClipboardRecentLimitPatch,
        gboardClipboardTextLimitPatch,
        gboardClipboardRetentionTextPatch,
        gboardClipboardDefaultRetentionPatch,
        gboardSpellCheckerChipsPatch,
        gboardFeaturesMenuAccessibilityPatch,
        gboardRamblerDictationPromptFixPatch,
        gboardRamblerLocaleScriptFixPatch,
        gboardRamblerMinimizeKeyPatch,
        gboardKeyboardSymbolKeyLabelPatch,
        gboardKeyboardHapticPatch,
        gboardKeyboardSelectionCapsPatch,
        gboardKeyboardPopupGuardPatch,
        gboardExpressiveLookPatch,
        gboardLauncherIconVisibilityPatch,
        gboardLanguageCycleDedupePatch,
        gboardPhenotypeBaselinePatch,
        gboardSharePixelBoardApkPatch,
        gboardTranslateLimitPatch,
        gboardCustomThemePatch,
        gboardUndoUnlimitedPatch,
        gboardMultilingualOcrBytecodePatch,
        gboardMultilingualOcrResourcePatch,
    )

    finalize {
        applyPatchesSettingsPatch(
            includeUpdater = java.lang.Boolean.getBoolean("pixelboard.includeUpdater"),
        )
    }
}

context(context: ResourcePatchContext)
private fun applyPatchesSettingsPatch(includeUpdater: Boolean) = with(context) {
    try {
        val sparkleFile = get("res/drawable/ic_gemini_sparkle.xml", false)
        sparkleFile.parentFile?.mkdirs()
        sparkleFile.writeText(
            """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="?android:attr/colorControlNormal">
    <path
        android:fillColor="@android:color/white"
        android:pathData="M12,2C12,7.52 16.48,12 22,12C16.48,12 12,16.48 12,22C12,16.48 7.52,12 2,12C7.52,12 12,7.52 12,2Z" />
</vector>
"""
        )
        val importThemeIconFile = get("res/drawable/ic_pixelboard_import_theme.xml", false)
        importThemeIconFile.parentFile?.mkdirs()
        importThemeIconFile.writeText(
            """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24">
    <path
        android:fillColor="@android:color/white"
        android:pathData="M18,15v3H6v-3H4v3c0,1.1 0.9,2 2,2h12c1.1,0 2,-0.9 2,-2v-3H18zM17,11l-1.41,-1.41L13,12.17V4h-2v8.17L8.41,9.59L7,11l5,5L17,11z" />
</vector>
"""
        )
        if (includeUpdater) {
            val updatesIconFile = get("res/drawable/ic_pixelboard_updates.xml", false)
            updatesIconFile.parentFile?.mkdirs()
            updatesIconFile.writeText(
                """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="?android:attr/colorControlNormal">
    <path
        android:fillColor="@android:color/white"
        android:pathData="M17,1.01L7,1c-1.1,0 -2,0.9 -2,2v18c0,1.1 0.9,2 2,2h10c1.1,0 2,-0.9 2,-2V3c0,-1.1 -0.9,-1.99 -2,-1.99zM17,19H7V5h10v14zm-1,-6h-3V8h-2v5H8l4,4 4,-4z" />
</vector>
"""
            )
            val shareIconFile = get("res/drawable/ic_pixelboard_share.xml", false)
            shareIconFile.parentFile?.mkdirs()
            shareIconFile.writeText(
                """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="?android:attr/colorControlNormal">
    <path
        android:fillColor="@android:color/white"
        android:pathData="M18,16.08c-0.76,0 -1.44,0.3 -1.96,0.77L8.91,12.7c0.05,-0.23 0.09,-0.46 0.09,-0.7s-0.04,-0.47 -0.09,-0.7l7.05,-4.11c0.54,0.5 1.25,0.81 2.04,0.81 1.66,0 3,-1.34 3,-3s-1.34,-3 -3,-3 -3,1.34 -3,3c0,0.24 0.04,0.47 0.09,0.7L8.04,9.81C7.5,9.31 6.79,9 6,9c-1.66,0 -3,1.34 -3,3s1.34,3 3,3c0.79,0 1.5,-0.31 2.04,-0.81l7.12,4.16c-0.05,0.21 -0.08,0.43 -0.08,0.65 0,1.61 1.31,2.92 2.92,2.92s2.92,-1.31 2.92,-2.92 -1.31,-2.92 -2.92,-2.92z" />
</vector>
"""
            )
        }
    } catch (_: Throwable) {
    }

    val settingsStringValues = document("res/values/strings.xml").use { stringsDocument ->
        enableSimplifiedExpressionKeyboard(stringsDocument)
        readGboardSettingsStringValues(stringsDocument)
    }
    document("AndroidManifest.xml").use { manifestDocument ->
        document(GBOARD_SETTINGS_XML_PATHS[0]).use { settingsDocument ->
            document(GBOARD_SETTINGS_XML_PATHS[1]).use { legacySettingsDocument ->
                applyGboardPatchesSettings(
                    manifestDocument = manifestDocument,
                    settingsDocuments = listOf(settingsDocument, legacySettingsDocument),
                    iconOverride = "@drawable/ic_gemini_sparkle",
                    stringValues = settingsStringValues,
                    includeUpdater = includeUpdater,
                )
            }
        }
    }
    applySpellCheckerXmlOverride()
    applyEmojiSuggestionXmlOverride(settingsStringValues)
    applyClipboardXmlOverride(settingsStringValues)
    applyPreferencesXmlOverrides(settingsStringValues)
    applyPixelboardStringsOverride(includeUpdater)
}

internal fun applyGboardPatchesSettings(
    manifestDocument: Document,
    settingsDocuments: List<Document>,
    iconOverride: String? = null,
    stringValues: Map<String, String> = emptyMap(),
    includeUpdater: Boolean = false,
) {
    require(settingsDocuments.size == GBOARD_SETTINGS_XML_PATHS.size) {
        "Expected both Gboard settings documents"
    }

    applyPixelboardBranding(manifestDocument, settingsDocuments)

    val manifest = manifestDocument.documentElement
    val application = manifest.childElements("application").firstOrNull()
        ?: error("Could not find application element in AndroidManifest.xml")
    val packageName = manifest.getAttribute("package")

    ensureManifestUsesPermission(manifestDocument, manifest, "android.permission.CAMERA")
    ensureManifestUsesPermission(manifestDocument, manifest, "android.permission.READ_MEDIA_IMAGES")
    ensureManifestUsesPermission(manifestDocument, manifest, "android.permission.READ_EXTERNAL_STORAGE")
    if (includeUpdater) {
        ensureManifestUsesPermission(manifestDocument, manifest, "android.permission.REQUEST_INSTALL_PACKAGES")
    }

    val activity = application.childElements("activity").firstOrNull {
        it.getAttributeNS(ANDROID_NS, "name") == GBOARD_PATCHES_SETTINGS_ACTIVITY_CLASS ||
            it.getAttribute("android:name") == GBOARD_PATCHES_SETTINGS_ACTIVITY_CLASS
    } ?: manifestDocument.createElement("activity").also { createdActivity ->
        application.appendChild(createdActivity)
    }

    activity.setAndroidAttribute("name", GBOARD_PATCHES_SETTINGS_ACTIVITY_CLASS)
    activity.setAndroidAttribute("exported", "false")
    val settingsActivity = application.childElements("activity").firstOrNull {
        it.getAttributeNS(ANDROID_NS, "name") == GBOARD_SETTINGS_ACTIVITY_CLASS ||
            it.getAttribute("android:name") == GBOARD_SETTINGS_ACTIVITY_CLASS
    }
    val settingsTheme = settingsActivity?.let {
        it.getAttributeNS(ANDROID_NS, "theme").takeIf { t -> t.isNotBlank() }
            ?: it.getAttribute("android:theme").takeIf { t -> t.isNotBlank() }
    }
    if (!settingsTheme.isNullOrBlank()) {
        activity.setAndroidAttribute("theme", settingsTheme)
    }

    val customThemesActivity = application.childElements("activity").firstOrNull {
        it.getAttributeNS(ANDROID_NS, "name") == GBOARD_CUSTOM_THEMES_ACTIVITY_CLASS ||
            it.getAttribute("android:name") == GBOARD_CUSTOM_THEMES_ACTIVITY_CLASS
    } ?: manifestDocument.createElement("activity").also { createdActivity ->
        application.appendChild(createdActivity)
    }
    customThemesActivity.setAndroidAttribute("name", GBOARD_CUSTOM_THEMES_ACTIVITY_CLASS)
    customThemesActivity.setAndroidAttribute("exported", "true")
    if (!settingsTheme.isNullOrBlank()) {
        customThemesActivity.setAndroidAttribute("theme", settingsTheme)
    }
    val hasViewFilter = customThemesActivity.childElements("intent-filter").any { filter ->
        filter.childElements("action").any {
            it.androidAttribute("name") == "android.intent.action.VIEW"
        }
    }
    if (!hasViewFilter) {
        val intentFilter = manifestDocument.createElement("intent-filter")
        val action = manifestDocument.createElement("action")
        action.setAndroidAttribute("name", "android.intent.action.VIEW")
        val catDefault = manifestDocument.createElement("category")
        catDefault.setAndroidAttribute("name", "android.intent.category.DEFAULT")
        val catBrowsable = manifestDocument.createElement("category")
        catBrowsable.setAndroidAttribute("name", "android.intent.category.BROWSABLE")
        val dataScheme = manifestDocument.createElement("data")
        dataScheme.setAndroidAttribute("scheme", "content")
        dataScheme.setAndroidAttribute("mimeType", "*/*")
        dataScheme.setAndroidAttribute("pathPattern", ".*\\.pack")
        intentFilter.appendChild(action)
        intentFilter.appendChild(catDefault)
        intentFilter.appendChild(catBrowsable)
        intentFilter.appendChild(dataScheme)
        customThemesActivity.appendChild(intentFilter)
    }

    val provider = application.childElements("provider").firstOrNull {
        it.getAttributeNS(ANDROID_NS, "name") == GBOARD_PATCHES_SETTINGS_PROVIDER_CLASS ||
            it.getAttribute("android:name") == GBOARD_PATCHES_SETTINGS_PROVIDER_CLASS
    } ?: manifestDocument.createElement("provider").also { createdProvider ->
        application.appendChild(createdProvider)
    }

    provider.setAndroidAttribute("name", GBOARD_PATCHES_SETTINGS_PROVIDER_CLASS)
    provider.setAndroidAttribute(
        "authorities",
        packageName + GBOARD_PATCHES_SETTINGS_PROVIDER_AUTHORITY_SUFFIX,
    )
    provider.setAndroidAttribute("exported", "false")
    provider.setAndroidAttribute("grantUriPermissions", "true")

    settingsDocuments.forEach { document ->
        val root = document.documentElement
        val candidateEntries = root.childElements().flatMap { parent ->
            if (parent.tagName == "androidx.preference.PreferenceCategory") {
                parent.childElements()
            } else {
                sequenceOf(parent)
            }
        }.toList()
        val footerPreference = root.childElements().firstOrNull {
            it.tagName == "com.android.settingslib.widget.FooterPreference"
        }
        val targetCategory = root.childElements("androidx.preference.PreferenceCategory").lastOrNull()
        val rateUsPreference = candidateEntries.firstOrNull {
            it.tagName == RATE_US_PREFERENCE_TAG
        }
        val iconValue = iconOverride ?: rateUsPreference?.androidAttribute("icon")

        // Resolve the preference keys because resource IDs move between Gboard versions.
        candidateEntries.forEach { entry ->
            val key = resolveGboardSettingsKey(entry.androidAttribute("key"), stringValues)
            if (entry.tagName == RATE_US_PREFERENCE_TAG || key in HIDDEN_SETTINGS_KEYS) {
                entry.parentNode?.removeChild(entry)
            }
        }
        // Custom themes import and browsing live directly inside Gboard's Theme section.
        candidateEntries.firstOrNull {
            it.androidAttribute("key") == CUSTOM_THEMES_ENTRY_KEY
        }?.let { legacyCustomThemesEntry ->
            legacyCustomThemesEntry.parentNode?.removeChild(legacyCustomThemesEntry)
        }

        val existingEntry = candidateEntries.firstOrNull {
            it.androidAttribute("key") == PATCHES_SETTINGS_ENTRY_KEY
        }
        val patchesEntry = existingEntry?.takeIf { it.tagName == HEADER_PREFERENCE_TAG }
            ?: document.createElement(HEADER_PREFERENCE_TAG).also { createdPreference ->
                if (existingEntry != null) {
                    existingEntry.parentNode.replaceChild(createdPreference, existingEntry)
                } else if (targetCategory != null) {
                    targetCategory.appendChild(createdPreference)
                } else if (footerPreference != null) {
                    root.insertBefore(createdPreference, footerPreference)
                } else {
                    root.appendChild(createdPreference)
                }
            }

        patchesEntry.setAndroidAttribute("persistent", "false")
        patchesEntry.setAndroidAttribute("title", PATCHES_SETTINGS_ENTRY_TITLE)
        patchesEntry.setAndroidAttribute("selectable", "true")
        patchesEntry.setAndroidAttribute("key", PATCHES_SETTINGS_ENTRY_KEY)
        patchesEntry.removeAndroidAttribute("summary")
        if (!iconValue.isNullOrBlank()) {
            patchesEntry.setAndroidAttribute("icon", iconValue)
        }

        val intent = patchesEntry.childElements("intent").firstOrNull()
            ?: document.createElement("intent").also { createdIntent ->
                patchesEntry.appendChild(createdIntent)
            }
        intent.setAndroidAttribute("action", "android.intent.action.MAIN")
        intent.setAndroidAttribute("targetPackage", packageName)
        intent.setAndroidAttribute("targetClass", GBOARD_PATCHES_SETTINGS_ACTIVITY_CLASS)

        val targetParent = targetCategory ?: root
        if (patchesEntry.parentNode != targetParent) {
            targetParent.insertBefore(patchesEntry, if (targetCategory == null) footerPreference else null)
        }

        val existingUpdatesEntry = candidateEntries.firstOrNull {
            it.androidAttribute("key") == UPDATES_SETTINGS_ENTRY_KEY
        }
        val existingShareEntry = candidateEntries.firstOrNull {
            it.androidAttribute("key") == SHARE_SETTINGS_ENTRY_KEY
        }
        if (!includeUpdater) {
            existingUpdatesEntry?.let { it.parentNode.removeChild(it) }
            existingShareEntry?.let { it.parentNode.removeChild(it) }
            return@forEach
        }
        val updatesEntry = existingUpdatesEntry?.takeIf { it.tagName == HEADER_PREFERENCE_TAG }
            ?: document.createElement(HEADER_PREFERENCE_TAG).also {
                existingUpdatesEntry?.let { entry -> entry.parentNode.removeChild(entry) }
            }

        updatesEntry.setAndroidAttribute("persistent", "false")
        updatesEntry.setAndroidAttribute("title", UPDATES_SETTINGS_ENTRY_TITLE)
        updatesEntry.setAndroidAttribute("selectable", "true")
        updatesEntry.setAndroidAttribute("key", UPDATES_SETTINGS_ENTRY_KEY)
        updatesEntry.removeAndroidAttribute("summary")
        updatesEntry.setAndroidAttribute("icon", "@drawable/ic_pixelboard_updates")

        val updatesIntent = updatesEntry.childElements("intent").firstOrNull()
            ?: document.createElement("intent").also { createdIntent ->
                updatesEntry.appendChild(createdIntent)
            }
        updatesIntent.setAndroidAttribute("action", "com.akshaykadam.pixelboard.action.UPDATES")
        updatesIntent.setAndroidAttribute("targetPackage", packageName)
        updatesIntent.setAndroidAttribute("targetClass", GBOARD_PATCHES_SETTINGS_ACTIVITY_CLASS)

        if (patchesEntry.nextSibling != updatesEntry) {
            targetParent.insertBefore(updatesEntry, patchesEntry.nextSibling)
        }

        val shareEntry = existingShareEntry?.takeIf { it.tagName == HEADER_PREFERENCE_TAG }
            ?: document.createElement(HEADER_PREFERENCE_TAG).also {
                existingShareEntry?.let { entry -> entry.parentNode.removeChild(entry) }
            }

        shareEntry.setAndroidAttribute("persistent", "false")
        shareEntry.setAndroidAttribute("title", SHARE_SETTINGS_ENTRY_TITLE)
        shareEntry.setAndroidAttribute("selectable", "true")
        shareEntry.setAndroidAttribute("key", SHARE_SETTINGS_ENTRY_KEY)
        shareEntry.removeAndroidAttribute("summary")
        shareEntry.setAndroidAttribute("icon", "@drawable/ic_pixelboard_share")

        val shareIntent = shareEntry.childElements("intent").firstOrNull()
            ?: document.createElement("intent").also { createdIntent ->
                shareEntry.appendChild(createdIntent)
            }
        shareIntent.setAndroidAttribute("action", "com.akshaykadam.pixelboard.action.SHARE")
        shareIntent.setAndroidAttribute("targetPackage", packageName)
        shareIntent.setAndroidAttribute("targetClass", GBOARD_PATCHES_SETTINGS_ACTIVITY_CLASS)

        if (updatesEntry.nextSibling != shareEntry) {
            targetParent.insertBefore(shareEntry, updatesEntry.nextSibling)
        }
    }
}

internal fun readGboardSettingsStringValues(stringsDocument: Document): Map<String, String> =
    stringsDocument.documentElement.childElements("string").associate { string ->
        string.getAttribute("name") to string.textContent.trim()
    }

internal fun enableSimplifiedExpressionKeyboard(stringsDocument: Document) {
    stringsDocument.documentElement.childElements("string").forEach { string ->
        if (string.textContent.trim() == "enable_simplified_expression_keyboard=false") {
            string.textContent = "enable_simplified_expression_keyboard=true"
        }
    }
}

private fun resolveGboardSettingsKey(
    value: String?,
    stringValues: Map<String, String>,
): String? {
    var resolved = value ?: return null
    val visited = mutableSetOf<String>()
    while (resolved.startsWith("@string/")) {
        val resourceName = resolved.removePrefix("@string/")
        if (!visited.add(resourceName)) return null
        resolved = stringValues[resourceName] ?: return null
    }
    return resolved
}

internal fun applyPixelboardBranding(
    manifestDocument: Document,
    settingsDocuments: List<Document>,
) {
    val manifest = manifestDocument.documentElement
    val application = manifest.childElements("application").firstOrNull() ?: return

    val launcherActivity = application.childElements("activity").firstOrNull {
        it.androidAttribute("name") == "com.google.android.libraries.inputmethod.launcher.LauncherActivity"
    }
    // Android can show an App info icon when a manifest-enabled launcher activity is disabled.
    // PixelBoard enables the activity at runtime according to the saved preference.
    launcherActivity?.setAndroidAttribute("enabled", "false")

    val settingsActivity = application.childElements("activity").firstOrNull {
        it.androidAttribute("name") == GBOARD_SETTINGS_ACTIVITY_CLASS
    }
    settingsActivity?.setAndroidAttribute("label", PIXELBOARD_SETTINGS_TITLE)

    val spellCheckerService = application.childElements("service").firstOrNull {
        it.androidAttribute("name") == GBOARD_SPELL_CHECKER_SERVICE_CLASS
    }
    spellCheckerService?.setAndroidAttribute("label", PIXELBOARD_SPELL_CHECKER_LABEL)

    val spellCheckerActivity = application.childElements("activity").firstOrNull {
        it.androidAttribute("name") == GBOARD_SPELL_CHECKER_SETTINGS_ACTIVITY_CLASS
    }
    spellCheckerActivity?.setAndroidAttribute("label", PIXELBOARD_SPELL_CHECKER_SETTINGS_LABEL)

    settingsDocuments.forEach { document ->
        document.documentElement.setAndroidAttribute("title", PIXELBOARD_SETTINGS_TITLE)
    }
}

context(context: ResourcePatchContext)
internal fun applySpellCheckerXmlOverride() = with(context) {
    try {
        document(GBOARD_SPELL_CHECKER_XML_PATH).use { document ->
            val root = document.documentElement ?: return@use
            val currentLabel = root.androidAttribute("label")
            // Android's SpellCheckerInfo requires android:label in spell_checker.xml to be a resource ID reference (@string/...).
            // If it is a string literal (or missing), ensure it points to @string/string_0x7f140d61.
            // If it is already a resource reference, keep it so TypedArray.getResourceId() succeeds.
            if (currentLabel == null || !currentLabel.startsWith("@string/")) {
                val labelId = when (packageMetadata.versionName) {
                    GBOARD_1883_RELEASE, GBOARD_1884_RELEASE -> "d79"
                    GBOARD_18610_RELEASE -> "d56"
                    else -> "d61"
                }
                root.setAndroidAttribute("label", "@string/string_0x7f140$labelId")
            }
        }
    } catch (_: Throwable) {
    }
}

context(context: ResourcePatchContext)
internal fun applyEmojiSuggestionXmlOverride(stringValues: Map<String, String>) = with(context) {
    try {
        document("res/xml/setting_expression.xml").use { doc ->
            val switches = doc.getElementsByTagName("SwitchPreferenceCompat")
            for (i in 0 until switches.length) {
                val element = switches.item(i) as? Element ?: continue
                when (resolveGboardSettingsKey(element.androidAttribute("key"), stringValues)) {
                    "pref_key_enable_emoji_suggestion" -> element.setAndroidAttribute("defaultValue", "true")
                    "enable_fast_access_bar", "enable_emojify" -> {
                        element.setAndroidAttribute("defaultValue", "true")
                        element.childElements("extra").toList().forEach { element.removeChild(it) }
                    }
                }
            }
        }
    } catch (_: Throwable) {
    }
}

context(context: ResourcePatchContext)
internal fun applyClipboardXmlOverride(stringValues: Map<String, String>) = with(context) {
    try {
        document("res/xml/setting_clipboard.xml").use { doc ->
            val switches = doc.getElementsByTagName("SwitchPreferenceCompat")
            for (i in 0 until switches.length) {
                val element = switches.item(i) as? Element ?: continue
                val key = resolveGboardSettingsKey(element.androidAttribute("key"), stringValues)
                if (key == "enable_screenshot_in_clipboard" || key == "pref_key_enable_clipboard") {
                    element.setAndroidAttribute("defaultValue", "true")
                }
            }
        }
    } catch (_: Throwable) {
    }
}

context(context: ResourcePatchContext)
private fun applyPreferencesXmlOverrides(stringValues: Map<String, String>) = with(context) {
    try {
        document("res/xml/setting_preferences.xml").use { doc ->
            applyLauncherIconDefaultValue(doc, stringValues)
            keepTrackpadPreferenceVisible(doc, stringValues)
        }
    } catch (_: Throwable) {
    }
}

internal fun applyLauncherIconDefaultValue(
    doc: Document,
    stringValues: Map<String, String>,
) {
    val switches = doc.getElementsByTagName("SwitchPreferenceCompat")
    for (i in 0 until switches.length) {
        val element = switches.item(i) as? Element ?: continue
        if (resolveGboardSettingsKey(element.androidAttribute("key"), stringValues) == "show_launcher_icon") {
            element.setAndroidAttribute("defaultValue", "true")
        }
    }
}

internal fun keepTrackpadPreferenceVisible(
    document: Document,
    stringValues: Map<String, String>,
) {
    val switches = document.getElementsByTagName("SwitchPreferenceCompat")
    for (i in 0 until switches.length) {
        val switch = switches.item(i) as? Element ?: continue
        val key = resolveGboardSettingsKey(switch.androidAttribute("key"), stringValues)
        if (key != "enable_free_cursor_by_long_press_space") continue

        // Gboard normally hides the switch if Free Cursor is off. Keep it reachable
        // so the same preference can switch between native glide and the trackpad.
        switch.childElements("extra")
            .filter {
                it.androidAttribute("name") == "hide_if_flag_is_false" &&
                    resolveGboardSettingsKey(it.androidAttribute("value"), stringValues) == "free_cursor=false"
            }
            .forEach { switch.removeChild(it) }
        switch.removeAndroidAttribute("summary")
        switch.setAndroidAttribute("defaultValue", "true")
    }
}

context(context: ResourcePatchContext)
internal fun applyPixelboardStringsOverride(includeUpdater: Boolean = false) = with(context) {
    val resDir = try {
        this.get("res")
    } catch (_: Throwable) {
        return@with
    }
    if (!resDir.exists() || !resDir.isDirectory) return@with

    val stringFiles = resDir.walkTopDown()
        .filter { it.isFile && it.name == "strings.xml" }
        .toList()

    val version = packageMetadata.versionName
    val (spellCheckerStringNames, spellCheckerSettingsStringNames, settingsStringNames) = when (version) {
        GBOARD_1883_RELEASE, GBOARD_1884_RELEASE -> Triple(setOf("string_0x7f140d79"), setOf("string_0x7f140d83"), setOf("string_0x7f140cb4"))
        GBOARD_18610_RELEASE -> Triple(setOf("string_0x7f140d56"), setOf("string_0x7f140d60"), setOf("string_0x7f140c92"))
        else -> Triple(
            setOf("string_0x7f140d61", "string_0x7f140d5e"),
            setOf("string_0x7f140d6b", "string_0x7f140d68"),
            setOf("string_0x7f140c9a"),
        )
    }

    for (file in stringFiles) {
        var text = file.readText()
        var modified = false

        val withPinTips = addPinTips(text, file.parentFile.name, version)
        if (withPinTips != text) {
            text = withPinTips
            modified = true
        }

        for (name in spellCheckerStringNames) {
            val regex = Regex("""<string name="$name">.*?</string>""")
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, """<string name="$name">$PIXELBOARD_SPELL_CHECKER_LABEL</string>""")
                modified = true
            }
        }
        for (name in spellCheckerSettingsStringNames) {
            val regex = Regex("""<string name="$name">.*?</string>""")
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, """<string name="$name">$PIXELBOARD_SPELL_CHECKER_SETTINGS_LABEL</string>""")
                modified = true
            }
        }
        for (name in settingsStringNames) {
            val regex = Regex("""<string name="$name">.*?</string>""")
            if (regex.containsMatchIn(text)) {
                text = regex.replace(text, """<string name="$name">$PIXELBOARD_SETTINGS_TITLE</string>""")
                modified = true
            }
        }

        if (text.contains(">Gboard settings<")) {
            text = text.replace(">Gboard settings<", ">$PIXELBOARD_SETTINGS_TITLE<")
            modified = true
        }
        if (text.contains(">Gboard spell checker<")) {
            text = text.replace(">Gboard spell checker<", ">$PIXELBOARD_SPELL_CHECKER_LABEL<")
            modified = true
        }
        if (text.contains(">Gboard spellchecker<")) {
            text = text.replace(">Gboard spellchecker<", ">$PIXELBOARD_SPELL_CHECKER_LABEL<")
            modified = true
        }
        if (text.contains(">Gboard spell checker settings<")) {
            text = text.replace(">Gboard spell checker settings<", ">$PIXELBOARD_SPELL_CHECKER_SETTINGS_LABEL<")
            modified = true
        }
        if (text.contains(">Gboard spellchecker settings<")) {
            text = text.replace(">Gboard spellchecker settings<", ">$PIXELBOARD_SPELL_CHECKER_SETTINGS_LABEL<")
            modified = true
        }

        val parentDirName = file.parentFile?.name ?: ""
        val lang = if (parentDirName == "values") "en" else {
            parentDirName.removePrefix("values-").split("-", "_").firstOrNull()?.lowercase() ?: "en"
        }
        val localizedTitle = SETTINGS_TITLE_TRANSLATIONS[lang] ?: "Advanced settings"
        if (!text.contains("name=\"pixelboard_patches_settings_title\"")) {
            val endResourcesIndex = text.lastIndexOf("</resources>")
            if (endResourcesIndex >= 0) {
                text = text.substring(0, endResourcesIndex) +
                    "    <string name=\"pixelboard_patches_settings_title\">$localizedTitle</string>\n" +
                    text.substring(endResourcesIndex)
                modified = true
            }
        }

        val localizedShareTitle = SHARE_TITLE_TRANSLATIONS[lang] ?: "Share PixelBoard"
        if (!text.contains("name=\"pixelboard_custom_themes_title\"")) {
            val localizedCustomThemesTitle = CUSTOM_THEMES_TITLE_TRANSLATIONS[lang] ?: "Custom themes"
            val endResourcesIndex = text.lastIndexOf("</resources>")
            if (endResourcesIndex >= 0) {
                text = text.substring(0, endResourcesIndex) +
                    "    <string name=\"pixelboard_custom_themes_title\">$localizedCustomThemesTitle</string>\n" +
                    text.substring(endResourcesIndex)
                modified = true
            }
        }

        if (includeUpdater && text.contains(">Share Gboard<")) {
            text = text.replace(">Share Gboard<", ">$localizedShareTitle<")
            modified = true
        }

        if (includeUpdater && !text.contains("name=\"pixelboard_patches_updates_title\"")) {
            val localizedUpdatesTitle = UPDATES_TITLE_TRANSLATIONS[lang] ?: "PixelBoard updates"
            val endResourcesIndex = text.lastIndexOf("</resources>")
            if (endResourcesIndex >= 0) {
                text = text.substring(0, endResourcesIndex) +
                    "    <string name=\"pixelboard_patches_updates_title\">$localizedUpdatesTitle</string>\n" +
                    text.substring(endResourcesIndex)
                modified = true
            }
        }

        if (includeUpdater && !text.contains("name=\"pixelboard_patches_share_title\"")) {
            val endResourcesIndex = text.lastIndexOf("</resources>")
            if (endResourcesIndex >= 0) {
                text = text.substring(0, endResourcesIndex) +
                    "    <string name=\"pixelboard_patches_share_title\">$localizedShareTitle</string>\n" +
                    text.substring(endResourcesIndex)
                modified = true
            }
        }

        if (modified) {
            file.writeText(text)
        }
    }
}

private fun Element.findAndroidAttr(localName: String): Attr? =
    attributes?.asSequence()?.filterIsInstance<Attr>()?.firstOrNull { attribute ->
        (
            attribute.namespaceURI == ANDROID_NS &&
                attribute.localName == localName
            ) ||
            attribute.nodeName == "android:$localName" ||
            attribute.name == "android:$localName" ||
            attribute.localName == localName
    }

private fun Element.androidAttribute(localName: String): String? {
    val attr = findAndroidAttr(localName)
    if (attr != null && attr.value.isNotBlank()) {
        return attr.value
    }
    val namespaced = getAttributeNS(ANDROID_NS, localName)
    if (namespaced.isNotBlank()) {
        return namespaced
    }
    return getAttribute("android:$localName").takeIf { it.isNotBlank() }
}

private fun Element.removeAndroidAttribute(localName: String) {
    removeAttributeNS(ANDROID_NS, localName)
    removeAttribute("android:$localName")
}

internal fun Element.setAndroidAttribute(localName: String, value: String) {
    val attr = findAndroidAttr(localName)
    if (attr != null) {
        attr.value = value
    } else {
        try {
            setAttributeNS(ANDROID_NS, "android:$localName", value)
        } catch (_: Throwable) {
            setAttribute("android:$localName", value)
        }
    }
}

internal const val PIXELBOARD_SETTINGS_TITLE = "PixelBoard Settings"
internal const val PIXELBOARD_SPELL_CHECKER_LABEL = "PixelBoard Spell Checker"
internal const val PIXELBOARD_SPELL_CHECKER_SETTINGS_LABEL = "PixelBoard Spell Checker Settings"
internal const val GBOARD_SETTINGS_ACTIVITY_CLASS =
    "com.google.android.apps.inputmethod.latin.preference.SettingsActivity"
internal const val GBOARD_SPELL_CHECKER_SERVICE_CLASS =
    "com.android.inputmethod.latin.spellcheck.AndroidSpellCheckerService"
internal const val GBOARD_SPELL_CHECKER_SETTINGS_ACTIVITY_CLASS =
    "com.google.android.apps.inputmethod.latin.spelling.LatinSpellCheckerSettingsActivity"
internal const val GBOARD_SPELL_CHECKER_XML_PATH = "res/xml/spell_checker.xml"

internal const val GBOARD_PATCHES_SETTINGS_ACTIVITY_CLASS =
    "com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsActivity"
internal const val GBOARD_CUSTOM_THEMES_ACTIVITY_CLASS =
    "com.akshaykadam.pixelboard.extension.themes.GboardCustomThemesActivity"
internal const val GBOARD_PATCHES_SETTINGS_PROVIDER_CLASS =
    "com.akshaykadam.pixelboard.extension.settings.GboardPatchesSettingsProvider"
internal const val GBOARD_PATCHES_SETTINGS_PROVIDER_AUTHORITY_SUFFIX = ".gboard_patches"
private const val CUSTOM_THEMES_ENTRY_KEY = "pixelboard_custom_themes_entry"
private const val PATCHES_SETTINGS_ENTRY_KEY = "gboard_patches_entry"
private const val PATCHES_SETTINGS_ENTRY_TITLE = "@string/pixelboard_patches_settings_title"
private const val UPDATES_SETTINGS_ENTRY_KEY = "pixelboard_updates_entry"
private const val UPDATES_SETTINGS_ENTRY_TITLE = "@string/pixelboard_patches_updates_title"
private const val SHARE_SETTINGS_ENTRY_KEY = "pixelboard_share_entry"
private const val SHARE_SETTINGS_ENTRY_TITLE = "@string/pixelboard_patches_share_title"
private val HIDDEN_SETTINGS_KEYS = setOf(
    "settings_header_rate_us",
    "settings_header_help_and_feedback",
    "settings_header_privacy",
    "settings_header_about",
    "settings_header_sharing",
)
private const val HEADER_PREFERENCE_TAG =
    "com.google.android.libraries.inputmethod.settings.widget.HeaderPreference"
private const val RATE_US_PREFERENCE_TAG =
    "com.google.android.libraries.inputmethod.rateus.RateUsPreference"
internal val GBOARD_SETTINGS_XML_PATHS = listOf(
    "res/xml/settings.xml",
    "res/xml/settings_legacy.xml",
)

private val SETTINGS_TITLE_TRANSLATIONS = mapOf(
    "en" to "Advanced settings",
    "es" to "Ajustes avanzados",
    "fr" to "Paramètres avancés",
    "de" to "Erweiterte Einstellungen",
    "it" to "Impostazioni avanzate",
    "pt" to "Configurações avançadas",
    "ru" to "Расширенные настройки",
    "hi" to "उन्नत सेटिंग्स",
    "ja" to "詳細設定",
    "ko" to "고급 설정",
    "zh" to "高级设置",
    "ar" to "الإعدادات المتقدمة",
    "in" to "Setelan lanjutan",
    "id" to "Setelan lanjutan",
    "tr" to "Gelişmiş ayarlar",
    "vi" to "Cài đặt nâng cao",
    "pl" to "Ustawienia zaawansowane",
    "nl" to "Geavanceerde instellingen",
    "th" to "การตั้งค่าขั้นสูง",
    "uk" to "Розширені налаштування",
)

private val UPDATES_TITLE_TRANSLATIONS = mapOf(
    "en" to "PixelBoard updates",
    "es" to "Actualizaciones de PixelBoard",
    "fr" to "Mises à jour de PixelBoard",
    "de" to "PixelBoard-Updates",
    "it" to "Aggiornamenti PixelBoard",
    "pt" to "Atualizações do PixelBoard",
    "ru" to "Обновления PixelBoard",
    "hi" to "PixelBoard अपडेट",
    "ja" to "PixelBoardのアップデート",
    "ko" to "PixelBoard 업데이트",
    "zh" to "PixelBoard 更新",
    "ar" to "تحديثات PixelBoard",
    "in" to "Pembaruan PixelBoard",
    "id" to "Pembaruan PixelBoard",
    "tr" to "PixelBoard güncellemeleri",
    "vi" to "Cập nhật PixelBoard",
    "pl" to "Aktualizacje PixelBoard",
    "nl" to "PixelBoard-updates",
    "th" to "อัปเดต PixelBoard",
    "uk" to "Оновлення PixelBoard",
)

private val SHARE_TITLE_TRANSLATIONS = mapOf(
    "en" to "Share PixelBoard",
    "es" to "Compartir PixelBoard",
    "fr" to "Partager PixelBoard",
    "de" to "PixelBoard teilen",
    "it" to "Condividi PixelBoard",
    "pt" to "Compartilhar PixelBoard",
    "ru" to "Поделиться PixelBoard",
    "hi" to "PixelBoard साझा करें",
    "ja" to "PixelBoard を共有",
    "ko" to "PixelBoard 공유",
    "zh" to "分享 PixelBoard",
    "ar" to "مشاركة PixelBoard",
    "in" to "Bagikan PixelBoard",
    "id" to "Bagikan PixelBoard",
    "tr" to "PixelBoard\\'u paylaş",
    "vi" to "Chia sẻ PixelBoard",
    "pl" to "Udostępnij PixelBoard",
    "nl" to "PixelBoard delen",
    "th" to "แชร์ PixelBoard",
    "uk" to "Поділитися PixelBoard",
)

private val CUSTOM_THEMES_TITLE_TRANSLATIONS = mapOf(
    "en" to "Custom themes",
    "es" to "Temas personalizados",
    "fr" to "Thèmes personnalisés",
    "de" to "Benutzerdefinierte Designs",
    "it" to "Temi personalizzati",
    "pt" to "Temas personalizados",
    "ru" to "Пользовательские темы",
    "hi" to "कस्टम थीम",
    "ja" to "カスタムテーマ",
    "ko" to "맞춤 테마",
    "zh" to "自定义主题",
    "ar" to "السمات المخصصة",
    "in" to "Tema kustom",
    "id" to "Tema kustom",
    "tr" to "Özel temalar",
    "vi" to "Giao diện tùy chỉnh",
    "pl" to "Własne motywy",
    "nl" to "Aangepaste thema\\'s",
    "th" to "ธีมที่กำหนดเอง",
    "uk" to "Користувацькі теми",
)
