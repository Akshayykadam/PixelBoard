package com.akshaykadam.pixelboard.patches.gboard.features.themes

import com.akshaykadam.pixelboard.patches.shared.MutableClass
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.addInstruction
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val RECENT_THEME_UTIL_LOG_TAG =
    "com/google/android/apps/inputmethod/libs/theme/themeitem/RecentThemeUtil"
private const val RECENT_THEME_PREF_KEY = "recent_theme_spec_json_array"
private const val THEME_PACKAGE_MANAGER_LOG_TAG =
    "com/google/android/libraries/inputmethod/theme/inflater/ThemePackageManager"
private const val CUSTOM_THEME_FILES_PREFIX = "files:pixelboard_theme_"
private const val THEME_LISTING_PEER_LOG_TAG =
    "com/google/android/apps/inputmethod/libs/theme/listing/ThemeListingFragmentPeer"
private const val THEME_LISTING_FRAGMENT_CLASS =
    "Lcom/google/android/apps/inputmethod/libs/theme/listing/ThemeListingFragment;"
private const val CUSTOM_THEME_MANAGER_CLASS =
    "Lcom/akshaykadam/pixelboard/extension/themes/GboardCustomThemeManager;"
private const val CUSTOM_THEME_RUNTIME_CLASS =
    "Lcom/akshaykadam/pixelboard/extension/themes/GboardCustomThemeRuntime;"

internal val gboardCustomThemePatch = bytecodePatch(
    description = "Integrate custom theme import and browsing directly inside Gboard's native Theme section.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        wirePreferencesSingleton()
        wireCustomThemeDeletionSupport()
        wireNativeThemeListingUi()
    }
}

context(context: com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext)
private fun wirePreferencesSingleton() = with(context) {
    val recentThemeUtil = mutableClassDefByOrNull { classDef ->
        val hasLogTag = classDef.methods.any { method ->
            method.implementation?.instructions?.any { instruction ->
                instruction.isOpcode("CONST_STRING") &&
                    ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
                    RECENT_THEME_UTIL_LOG_TAG
            } == true
        }
        val hasPrefKey = classDef.methods.any { method ->
            method.implementation?.instructions?.any { instruction ->
                instruction.isOpcode("CONST_STRING") &&
                    ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
                    RECENT_THEME_PREF_KEY
            } == true
        }
        val hasReadMethod = classDef.methods.any { method ->
            AccessFlags.STATIC.isSet(method.accessFlags) &&
                method.parameterTypes.map { it.toString() } == listOf("Landroid/content/Context;", "Z") &&
                method.returnType == "Ljava/util/List;"
        }
        hasLogTag && hasPrefKey && hasReadMethod
    } ?: error("Missing RecentThemeUtil")

    val readRecentMethod = recentThemeUtil.methods.firstOrNull { method ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.map { it.toString() } == listOf("Landroid/content/Context;", "Z") &&
            method.returnType == "Ljava/util/List;"
    } ?: error("Missing readRecentMethod in RecentThemeUtil")

    val writeRecentMethod = recentThemeUtil.methods.firstOrNull { method ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.map { it.toString() } ==
            listOf("Landroid/content/Context;", "Ljava/util/List;") &&
            method.returnType == "V" &&
            method.implementation?.instructions?.any { instruction ->
                instruction.isOpcode("CONST_STRING") &&
                    ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
                    RECENT_THEME_PREF_KEY
            } == true
    } ?: error("Missing writeRecentMethod in RecentThemeUtil")

    val readInstructions = readRecentMethod.implementation?.instructions
        ?: error("Missing readRecentMethod instructions")
    val writeInstructions = writeRecentMethod.implementation?.instructions
        ?: error("Missing writeRecentMethod instructions")

    val getPrefsRef = readInstructions.firstNotNullOfOrNull { instruction ->
        if (!instruction.isOpcode("INVOKE_STATIC")) return@firstNotNullOfOrNull null
        val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstNotNullOfOrNull null
        if (ref.parameterTypes.map { it.toString() } == listOf("Landroid/content/Context;") &&
            ref.returnType == ref.definingClass
        ) {
            ref
        } else {
            null
        }
    } ?: error("Missing getPrefsRef in RecentThemeUtil")

    val getStringRef = readInstructions.firstNotNullOfOrNull { instruction ->
        if (!instruction.isOpcode("INVOKE_VIRTUAL")) return@firstNotNullOfOrNull null
        val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstNotNullOfOrNull null
        if (ref.parameterTypes.map { it.toString() } ==
            listOf("Ljava/lang/String;", "Ljava/lang/String;") &&
            ref.returnType == "Ljava/lang/String;"
        ) {
            ref
        } else {
            null
        }
    } ?: error("Missing getStringRef in RecentThemeUtil")

    val setStringRef = writeInstructions.firstNotNullOfOrNull { instruction ->
        if (!instruction.isOpcode("INVOKE_VIRTUAL")) return@firstNotNullOfOrNull null
        val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstNotNullOfOrNull null
        if (ref.definingClass == getStringRef.definingClass &&
            ref.parameterTypes.map { it.toString() } ==
            listOf("Ljava/lang/String;", "Ljava/lang/String;") &&
            ref.returnType == "V"
        ) {
            ref
        } else {
            null
        }
    } ?: error("Missing setStringRef in RecentThemeUtil")

    val managerClass = mutableClassDefByOrNull(CUSTOM_THEME_MANAGER_CLASS)
        ?: error("Missing GboardCustomThemeManager")
    val readPrefMethod = managerClass.methods.firstOrNull { it.name == "readGboardPref" }
        ?: return@with
    val writePrefMethod = managerClass.methods.firstOrNull { it.name == "writeGboardPref" }
        ?: return@with

    val readAnchor = readPrefMethod.implementation?.instructions?.firstOrNull() ?: return@with
    if (!readPrefMethod.implementation!!.instructions.any {
            (it as? ReferenceInstruction)?.reference?.toString() == getPrefsRef.toString()
        }
    ) {
        readPrefMethod.addInstructionsWithLabels(
            0,
            """
                if-eqz p0, :pixelboard_pref_null
                invoke-static {p0}, $getPrefsRef
                move-result-object p0
                invoke-virtual {p0, p1, p2}, $getStringRef
                move-result-object p0
                return-object p0
            """.trimIndent(),
            ExternalLabel("pixelboard_pref_null", readAnchor),
        )
    }

    val writeAnchor = writePrefMethod.implementation?.instructions?.firstOrNull() ?: return@with
    if (!writePrefMethod.implementation!!.instructions.any {
            (it as? ReferenceInstruction)?.reference?.toString() == getPrefsRef.toString()
        }
    ) {
        writePrefMethod.addInstructionsWithLabels(
            0,
            """
                if-eqz p0, :pixelboard_pref_null
                invoke-static {p0}, $getPrefsRef
                move-result-object p0
                invoke-virtual {p0, p1, p2}, $setStringRef
            """.trimIndent(),
            ExternalLabel("pixelboard_pref_null", writeAnchor),
        )
    }
}

context(context: com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext)
private fun wireCustomThemeDeletionSupport() = with(context) {
    val themePackageManager = mutableClassDefByOrNull { classDef ->
        classDef.methods.any { method ->
            method.implementation?.instructions?.any { instruction ->
                instruction.isOpcode("CONST_STRING") &&
                    ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
                    THEME_PACKAGE_MANAGER_LOG_TAG
            } == true
        }
    } ?: error("Missing ThemePackageManager")

    // Lrsp.h(String)Z checks if a theme file is user-deletable ("files:downloaded_theme_" / "files:user_theme_").
    // Allow "files:pixelboard_theme_" so ThemeDetailsFragment's Delete confirmation actually deletes the zip.
    val isDeletableFileThemeMethod = themePackageManager.methods.firstOrNull { method ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.map { it.toString() } == listOf("Ljava/lang/String;") &&
            method.returnType == "Z" &&
            method.implementation?.instructions?.any { insn ->
                insn.isOpcode("CONST_STRING") &&
                    ((insn as? ReferenceInstruction)?.reference as? StringReference)?.string ==
                    "files:user_theme_"
            } == true
    } ?: error("Missing isDeletableFileThemeMethod (h) in ThemePackageManager")

    val firstInsn = isDeletableFileThemeMethod.implementation!!.instructions.first()
    isDeletableFileThemeMethod.addInstructionsWithLabels(
        0,
        """
            if-eqz p0, :pixelboard_orig_deletable
            const-string v0, "$CUSTOM_THEME_FILES_PREFIX"
            invoke-virtual {p0, v0}, Ljava/lang/String;->startsWith(Ljava/lang/String;)Z
            move-result v0
            if-eqz v0, :pixelboard_orig_deletable
            const/4 v0, 0x1
            return v0
        """.trimIndent(),
        ExternalLabel("pixelboard_orig_deletable", firstInsn),
    )
}

context(context: com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext)
private fun wireNativeThemeListingUi() = with(context) {
    val fragmentClass = mutableClassDefByOrNull(THEME_LISTING_FRAGMENT_CLASS)
        ?: error("Missing ThemeListingFragment")
    val onActivityResultMethod = fragmentClass.methods.firstOrNull { method ->
        method.parameterTypes.map { it.toString() } ==
            listOf("I", "I", "Landroid/content/Intent;") &&
            method.returnType == "V"
    } ?: error("Missing onActivityResult (X) in ThemeListingFragment")

    val fragmentPeerField = onActivityResultMethod.implementation?.instructions
        ?.filter { it.isOpcode("IGET_OBJECT") }
        ?.mapNotNull { (it as? ReferenceInstruction)?.reference as? FieldReference }
        ?.firstOrNull { it.definingClass == THEME_LISTING_FRAGMENT_CLASS }
        ?: error("Missing peer field in ThemeListingFragment.onActivityResult")

    val peerClass = mutableClassDefByOrNull(fragmentPeerField.type)
        ?: error("Missing ThemeListingFragmentPeer ${fragmentPeerField.type}")

    val runtimeClass = mutableClassDefByOrNull(CUSTOM_THEME_RUNTIME_CLASS)
        ?: error("Missing GboardCustomThemeRuntime")

    val peerType = peerClass.type

    val peerContextField = peerClass.fields.firstOrNull {
        !AccessFlags.STATIC.isSet(it.accessFlags) && it.type == "Landroid/content/Context;"
    } ?: error("Missing Context field on ThemeListingFragmentPeer")

    // ThemeListingFragmentPeer.d() -> itemAdapter
    val buildMyThemesMethod = peerClass.methods.firstOrNull { method ->
        !AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.isEmpty() &&
            method.returnType.startsWith("L") &&
            method.returnType != "V" &&
            !method.returnType.startsWith("Ljava/") &&
            method.implementation?.instructions?.any {
                (it as? ReferenceInstruction)?.reference?.let { ref ->
                    ref is MethodReference && ref.name == "getString" &&
                        ref.definingClass == "Landroid/content/Context;"
                } == true
            } == true
    } ?: error("Missing buildMyThemesMethod (d) in ThemeListingFragmentPeer")

    val itemAdapterType = buildMyThemesMethod.returnType
    val itemAdapterClass = mutableClassDefByOrNull(itemAdapterType)
        ?: error("Missing itemAdapter class $itemAdapterType")
    val itemAdapterInitMethod = itemAdapterClass.methods.firstOrNull { method ->
        method.name == "<init>" &&
            method.parameterTypes.map { it.toString() } ==
            listOf("I", "Ljava/util/List;", peerType)
    } ?: error("Missing constructor on $itemAdapterType")

    // ThemeListingFragmentPeer.g(String, int, ThemeItemSpec) -> openDetailsMethod
    val openDetailsMethod = peerClass.methods.firstOrNull { method ->
        !AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.returnType == "V" &&
            method.parameterTypes.size == 3 &&
            method.parameterTypes[0].toString() == "Ljava/lang/String;" &&
            method.parameterTypes[1].toString() == "I" &&
            method.parameterTypes[2].toString().startsWith("L")
    } ?: error("Missing openDetailsMethod (g) in ThemeListingFragmentPeer")
    val themeSpecType = openDetailsMethod.parameterTypes[2].toString()
    val themeSpecClass = mutableClassDefByOrNull(themeSpecType)
        ?: error("Missing ThemeItemSpec class $themeSpecType")

    // Lkih.d(Context, String) -> Lkih & Lkih.l() -> String
    val createFileSpecMethod = themeSpecClass.methods.firstOrNull { method ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.map { it.toString() } ==
            listOf("Landroid/content/Context;", "Ljava/lang/String;") &&
            method.returnType == themeSpecType
    } ?: error("Missing createFileSpecMethod (d) in $themeSpecType")

    val getThemeSpecIdMethod = themeSpecClass.methods.firstOrNull { method ->
        AccessFlags.PUBLIC.isSet(method.accessFlags) &&
            !AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.isEmpty() &&
            method.returnType == "Ljava/lang/String;" &&
            method.name != "toString"
    } ?: error("Missing getThemeSpecIdMethod (l) in $themeSpecType")

    // ThemeListingFragmentPeer.n() -> updateAdapters
    val refreshAdaptersMethod = peerClass.methods.firstOrNull { method ->
        !AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.isEmpty() &&
            method.returnType == "V" &&
            method.implementation?.instructions?.any { insn ->
                (insn as? ReferenceInstruction)?.reference?.let { ref ->
                    ref is MethodReference &&
                        ref.definingClass == peerType &&
                        ref.name == buildMyThemesMethod.name &&
                        ref.parameterTypes.isEmpty() &&
                        ref.returnType == itemAdapterType
                } == true
            } == true
    } ?: error("Missing updateAdapters (n) in ThemeListingFragmentPeer")

    // ThemeListingFragment populateCategories method & CategoryAdapter (Lkht)
    val populateCategoriesMethod = fragmentClass.methods.firstOrNull { method ->
        method.implementation?.instructions?.any { insn ->
            (insn as? ReferenceInstruction)?.reference?.let { ref ->
                ref is MethodReference &&
                    ref.definingClass == peerType &&
                    ref.name == buildMyThemesMethod.name &&
                    ref.returnType == itemAdapterType
            } == true
        } == true
    } ?: error("Missing populateCategories method in ThemeListingFragment")

    val populateInsns = populateCategoriesMethod.implementation!!.instructions.toList()
    val buildCallIdx = populateInsns.indexOfFirst { insn ->
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference ?: return@indexOfFirst false
        ref.definingClass == peerType && ref.name == buildMyThemesMethod.name
    }
    val addSectionRef = (buildCallIdx + 1 until populateInsns.size).firstNotNullOfOrNull { idx ->
        val ref = (populateInsns[idx] as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstNotNullOfOrNull null
        if (ref.parameterTypes.map { it.toString() } ==
            listOf("Ljava/lang/String;", itemAdapterType, peerType) &&
            ref.returnType == "V"
        ) {
            ref
        } else {
            null
        }
    } ?: error("Missing addSection (B) call in ThemeListingFragment")

    val categoryAdapterType = addSectionRef.definingClass
    val categoryAdapterClass = mutableClassDefByOrNull(categoryAdapterType)
        ?: error("Missing CategoryAdapter class $categoryAdapterType")
    val categoryAdapterField = peerClass.fields.firstOrNull {
        !AccessFlags.STATIC.isSet(it.accessFlags) && it.type == categoryAdapterType
    } ?: error("Missing CategoryAdapter field on ThemeListingFragmentPeer")

    val addSectionMethod = categoryAdapterClass.methods.firstOrNull { method ->
        method.name == addSectionRef.name &&
            method.parameterTypes.map { it.toString() } ==
            listOf("Ljava/lang/String;", itemAdapterType, peerType)
    } ?: error("Missing addSection (B) method in $categoryAdapterType")

    val categoryListFields = addSectionMethod.implementation!!.instructions
        .filter { it.isOpcode("IGET_OBJECT") }
        .mapNotNull { (it as? ReferenceInstruction)?.reference as? FieldReference }
        .filter { it.definingClass == categoryAdapterType && it.type == "Ljava/util/List;" }
        .distinctBy { it.name }
    if (categoryListFields.size < 3) {
        error("Expected 3 List fields in $categoryAdapterType.${addSectionMethod.name}, found ${categoryListFields.size}")
    }
    val categoryTitlesFieldRef = categoryListFields[0]
    val categoryAdaptersFieldRef = categoryListFields[1]
    val categoryPeersFieldRef = categoryListFields[2]

    // Ensure package-private / private Gboard theme classes & members are accessible from extension package
    peerClass.makePublic()
    categoryAdapterClass.makePublic()
    itemAdapterClass.makePublic()
    themeSpecClass.makePublic()
    categoryListFields.forEach { fieldRef ->
        categoryAdapterClass.fields.firstOrNull { it.name == fieldRef.name }?.let { f ->
            f.accessFlags = (f.accessFlags and AccessFlags.PRIVATE.value.inv() and AccessFlags.PROTECTED.value.inv()) or AccessFlags.PUBLIC.value
        }
    }

    // RecyclerView.Adapter.notifyDataSetChanged() (public final ()V on superclass of CategoryAdapter)
    val recyclerAdapterClass = categoryAdapterClass.superclass?.let { mutableClassDefByOrNull(it) }
        ?: error("Missing RecyclerView.Adapter superclass for $categoryAdapterType")
    val notifyDataSetChangedMethod = recyclerAdapterClass.methods.firstOrNull { method ->
        AccessFlags.PUBLIC.isSet(method.accessFlags) &&
            AccessFlags.FINAL.isSet(method.accessFlags) &&
            !AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.isEmpty() &&
            method.returnType == "V" &&
            method.implementation?.instructions?.count { it.isOpcode("INVOKE_VIRTUAL") } == 1
    } ?: error("Missing notifyDataSetChanged (gO) on ${recyclerAdapterClass.type}")

    // AddThemeItem (Lkhp) & UserThemeItem (Lkho) from buildMyThemesMethod (Lkhk.d)
    val dInsns = buildMyThemesMethod.implementation!!.instructions.toList()
    val addTileNewIdx = dInsns.indexOfFirst { insn ->
        if (!insn.isOpcode("NEW_INSTANCE")) return@indexOfFirst false
        val typeRef = (insn as? ReferenceInstruction)?.reference as? TypeReference ?: return@indexOfFirst false
        val typeStr = typeRef.type
        if (typeStr == "Ljava/util/ArrayList;" || !typeStr.startsWith("L")) return@indexOfFirst false
        val cls = classDefByOrNull(typeStr) ?: return@indexOfFirst false
        cls.methods.any { m ->
            m.name == "<init>" && m.parameterTypes.map { it.toString() } == listOf("Ljava/lang/String;")
        }
    }
    if (addTileNewIdx < 0) error("Missing AddThemeItem in buildMyThemesMethod")
    val addTileType = ((dInsns[addTileNewIdx] as ReferenceInstruction).reference as TypeReference).type
    val addTileClass = mutableClassDefByOrNull(addTileType)
        ?: error("Missing AddThemeItem class $addTileType")
    val addTileInitMethod = addTileClass.methods.first { m ->
        m.name == "<init>" && m.parameterTypes.map { it.toString() } == listOf("Ljava/lang/String;")
    }
    val addTileLabelMethod = addTileClass.methods.firstOrNull { m ->
        !AccessFlags.STATIC.isSet(m.accessFlags) &&
            m.parameterTypes.isEmpty() &&
            m.returnType == "Ljava/lang/String;" &&
            m.name != "toString"
    } ?: error("Missing label getter (b) on AddThemeItem $addTileType")
    val addTileBindMethod = addTileClass.methods.firstOrNull { m ->
        !AccessFlags.STATIC.isSet(m.accessFlags) &&
            m.returnType == "V" &&
            m.parameterTypes.size == 2 &&
            m.parameterTypes[0].toString() == "Landroid/view/View;"
    } ?: error("Missing bindView (c) on AddThemeItem $addTileType")
    val addTileClickMethod = addTileClass.methods.firstOrNull { m ->
        !AccessFlags.STATIC.isSet(m.accessFlags) &&
            m.returnType == "V" &&
            m.parameterTypes.map { it.toString() } == listOf(peerType, itemAdapterType, "I")
    } ?: error("Missing onClick (f) on AddThemeItem $addTileType")

    // Fragment host field (t:Lnyp) and startActivityForResult (x) from addTileClickMethod
    val clickInsns = addTileClickMethod.implementation!!.instructions.toList()
    val launchForResultIdx = clickInsns.indexOfFirst { insn ->
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference ?: return@indexOfFirst false
        ref.parameterTypes.map { it.toString() } ==
            listOf("Landroid/content/Intent;", "I", "Landroid/os/Bundle;") &&
            ref.returnType == "V"
    }
    if (launchForResultIdx < 0) error("Missing launchForResult call in AddThemeItem.onClick")
    val launchForResultRef = (clickInsns[launchForResultIdx] as ReferenceInstruction).reference as MethodReference
    val fragmentHostFieldRef = (launchForResultIdx - 1 downTo 0).firstNotNullOfOrNull { idx ->
        val ref = (clickInsns[idx] as? ReferenceInstruction)?.reference as? FieldReference
            ?: return@firstNotNullOfOrNull null
        if (ref.definingClass == peerType && ref.type == launchForResultRef.definingClass) ref else null
    } ?: error("Missing fragmentHost field on ThemeListingFragmentPeer")

    // UserThemeItem (Lkho) constructed with (String, ThemeItemSpec)
    val userThemeItemType = dInsns.firstNotNullOfOrNull { insn ->
        if (!insn.isOpcode("INVOKE_DIRECT")) return@firstNotNullOfOrNull null
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstNotNullOfOrNull null
        if (ref.name == "<init>" &&
            ref.parameterTypes.map { it.toString() } == listOf("Ljava/lang/String;", themeSpecType)
        ) {
            ref.definingClass
        } else {
            null
        }
    } ?: error("Missing UserThemeItem (<init>(String, $themeSpecType)) in buildMyThemesMethod")
    val userThemeItemClass = mutableClassDefByOrNull(userThemeItemType)
        ?: error("Missing UserThemeItem class $userThemeItemType")
    val userThemeItemInitMethod = userThemeItemClass.methods.first { m ->
        m.name == "<init>" &&
            m.parameterTypes.map { it.toString() } == listOf("Ljava/lang/String;", themeSpecType)
    }

    // Resolve Default category title resId (0x7f1411c9) & injection index after Default in populateCategoriesMethod
    val defaultSectionInitIdx = populateInsns.indices.firstOrNull { idx ->
        val ref = (populateInsns[idx] as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstOrNull false
        if (ref.definingClass != itemAdapterType || ref.name != "<init>") return@firstOrNull false
        val catReg = (populateInsns[idx] as? Instruction35c)?.registerD ?: return@firstOrNull false
        (idx - 1 downTo maxOf(0, idx - 12)).any { prevIdx ->
            val prev = populateInsns[prevIdx]
            prev.isOpcode("CONST") &&
                (prev as? OneRegisterInstruction)?.registerA == catReg &&
                (prev as? com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction)
                    ?.narrowLiteral == 7
        } || (idx - 1 downTo maxOf(0, idx - 12)).any { prevIdx ->
            val prev = populateInsns[prevIdx]
            prev.isOpcode("CONST_4") &&
                (prev as? OneRegisterInstruction)?.registerA == catReg &&
                (prev as? com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction)
                    ?.narrowLiteral == 7
        }
    } ?: error("Missing Default section init (type 7) in ThemeListingFragment")

    val defaultTitleResId = (buildCallIdx + 1 until defaultSectionInitIdx)
        .firstNotNullOfOrNull { idx ->
            val insn = populateInsns[idx]
            val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
            if (ref != null && ref.definingClass == "Landroid/content/Context;" && ref.name == "getString") {
                val resReg = (insn as? Instruction35c)?.registerD
                (idx - 1 downTo maxOf(0, idx - 6)).firstNotNullOfOrNull { k ->
                    val c = populateInsns[k]
                    if ((c.isOpcode("CONST") || c.isOpcode("CONST_HIGH16")) &&
                        (c as? OneRegisterInstruction)?.registerA == resReg
                    ) {
                        (c as? com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction)
                            ?.narrowLiteral
                    } else {
                        null
                    }
                }
            } else {
                null
            }
        } ?: error("Missing Default category title resource ID in ThemeListingFragment")

    val defaultAddSectionIdx = (defaultSectionInitIdx + 1 until minOf(populateInsns.size, defaultSectionInitIdx + 10))
        .firstOrNull { idx ->
            val ref = (populateInsns[idx] as? ReferenceInstruction)?.reference as? MethodReference
            ref?.definingClass == categoryAdapterType && ref.name == addSectionMethod.name
        } ?: error("Missing Default addSection call in ThemeListingFragment")

    addTileClass.makePublic()
    addTileInitMethod.makePublic()
    userThemeItemClass.makePublic()
    userThemeItemInitMethod.makePublic()

    // ---- 1. Wire bridge stubs on GboardCustomThemeRuntime ----
    wireRuntimeStubs(
        runtimeClass = runtimeClass,
        peerType = peerType,
        peerContextField = peerContextField,
        categoryAdapterType = categoryAdapterType,
        categoryAdapterField = categoryAdapterField,
        defaultTitleResId = defaultTitleResId,
        fragmentHostFieldRef = fragmentHostFieldRef,
        launchForResultRef = launchForResultRef,
        refreshAdaptersMethod = refreshAdaptersMethod,
        openDetailsMethod = openDetailsMethod,
        themeSpecType = themeSpecType,
        addTileType = addTileType,
        addTileInitMethod = addTileInitMethod,
        addTileLabelMethod = addTileLabelMethod,
        userThemeItemType = userThemeItemType,
        userThemeItemInitMethod = userThemeItemInitMethod,
        createFileSpecMethod = createFileSpecMethod,
        getThemeSpecIdMethod = getThemeSpecIdMethod,
        itemAdapterType = itemAdapterType,
        itemAdapterInitMethod = itemAdapterInitMethod,
        categoryTitlesFieldRef = categoryTitlesFieldRef,
        categoryAdaptersFieldRef = categoryAdaptersFieldRef,
        categoryPeersFieldRef = categoryPeersFieldRef,
        notifyDataSetChangedMethod = notifyDataSetChangedMethod,
    )

    // ---- 2. Hook ThemeListingFragment.onActivityResult (X) ----
    val activityResultFirstInsn = onActivityResultMethod.implementation!!.instructions.first()
    onActivityResultMethod.addInstructionsWithLabels(
        0,
        """
            iget-object v0, p0, $fragmentPeerField
            ${RuntimeCallEmitter.invoke(RuntimeCallId.CUSTOM_THEME_ON_ACTIVITY_RESULT, "v0, p1, p2, p3")}
            move-result v0
            if-eqz v0, :pixelboard_orig_activity_result
            return-void
        """.trimIndent(),
        ExternalLabel("pixelboard_orig_activity_result", activityResultFirstInsn),
    )

    // ---- 3. Hook ThemeListingFragmentPeer.d() to filter custom themes out of My themes recents ----
    val recentGetIdx = dInsns.indexOfFirst { insn ->
        if (!insn.isOpcode("INVOKE_STATIC")) return@indexOfFirst false
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference ?: return@indexOfFirst false
        ref.parameterTypes.map { it.toString() } == listOf("Landroid/content/Context;", "Z") &&
            ref.returnType == "Ljava/util/List;"
    }
    if (recentGetIdx < 0) error("Missing RecentThemeUtil.getRecentThemes in buildMyThemesMethod")
    val recentMoveIdx = (recentGetIdx + 1 until minOf(dInsns.size, recentGetIdx + 4)).firstOrNull { idx ->
        dInsns[idx].isOpcode("MOVE_RESULT_OBJECT")
    } ?: error("Missing move-result-object after RecentThemeUtil.getRecentThemes")
    val recentReg = (dInsns[recentMoveIdx] as OneRegisterInstruction).registerA
    val regStr = regName(buildMyThemesMethod, recentReg)
    buildMyThemesMethod.addInstructions(
        recentMoveIdx + 1,
        """
            ${RuntimeCallEmitter.invoke(RuntimeCallId.CUSTOM_THEME_FILTER_MY_THEMES_RECENTS, regStr)}
            move-result-object $regStr
        """.trimIndent(),
    )

    // ---- 4. Hook AddThemeItem.c(View, State) at index 0 (before p0 is overwritten) to set crisp import icon ----
    addTileBindMethod.addInstruction(
        0,
        RuntimeCallEmitter.invoke(RuntimeCallId.CUSTOM_THEME_ON_BIND_CARD, "p0, p1"),
    )

    // ---- 5. Hook AddThemeItem.f(Peer, Adapter, int) to open picker when Import tile tapped ----
    val clickFirstInsn = addTileClickMethod.implementation!!.instructions.first()
    addTileClickMethod.addInstructionsWithLabels(
        0,
        """
            ${RuntimeCallEmitter.invoke(RuntimeCallId.CUSTOM_THEME_ON_IMPORT_CLICKED, "p0, p1")}
            move-result v0
            if-eqz v0, :pixelboard_orig_add_click
            return-void
        """.trimIndent(),
        ExternalLabel("pixelboard_orig_add_click", clickFirstInsn),
    )

    // ---- 6. Hook ThemeListingFragment after Default (:cond_2 + 1) to insert Custom themes if present ----
    // The instruction at defaultAddSectionIdx + 1 is the :cond_2 merge point reached both when
    // Default was added and when Lkvl.G() skipped Default. Inserting at defaultAddSectionIdx + 2
    // runs on both paths without shifting the :cond_2 branch target.
    val peerRegInPopulate = (populateInsns[buildCallIdx] as Instruction35c).registerC
    val ctxRegInPopulate = (populateInsns[defaultSectionInitIdx] as Instruction35c).registerD.let {
        // Better: read Context register from the defaultTitle getString call right before Default
        (defaultSectionInitIdx - 1 downTo maxOf(0, defaultSectionInitIdx - 35))
            .firstNotNullOf { idx ->
                val ref = (populateInsns[idx] as? ReferenceInstruction)?.reference as? MethodReference
                if (ref?.definingClass == "Landroid/content/Context;" && ref.name == "getString") {
                    (populateInsns[idx] as Instruction35c).registerC
                } else {
                    null
                }
            }
    }
    populateCategoriesMethod.addInstruction(
        defaultAddSectionIdx + 2,
        RuntimeCallEmitter.invoke(
            RuntimeCallId.CUSTOM_THEME_SYNC_SECTION,
            "${regName(populateCategoriesMethod, ctxRegInPopulate)}, ${regName(populateCategoriesMethod, peerRegInPopulate)}",
        ),
    )

    // ---- 7. Hook ThemeListingFragmentPeer.n() (updateAdapters) after My themes update ----
    val nInsns = refreshAdaptersMethod.implementation!!.instructions.toList()
    val nCtxIdx = nInsns.indexOfFirst { insn ->
        val ref = (insn as? ReferenceInstruction)?.reference as? FieldReference
        ref?.definingClass == peerType && ref.type == "Landroid/content/Context;"
    }
    val nCtxReg = (nInsns[nCtxIdx] as OneRegisterInstruction).registerA
    val nNotifyChangedIdx = nInsns.indexOfFirst { insn ->
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference
        ref != null && ref.parameterTypes.map { it.toString() } == listOf("I") && ref.returnType == "V"
    }
    if (nNotifyChangedIdx < 0) error("Missing notifyItemChanged in updateAdapters (n)")
    refreshAdaptersMethod.addInstruction(
        nNotifyChangedIdx + 1,
        RuntimeCallEmitter.invoke(
            RuntimeCallId.CUSTOM_THEME_SYNC_SECTION,
            "${regName(refreshAdaptersMethod, nCtxReg)}, p0",
        ),
    )
}

private fun MutableClass.makePublic() {
    accessFlags =
        (accessFlags and AccessFlags.PRIVATE.value.inv() and AccessFlags.PROTECTED.value.inv()) or
            AccessFlags.PUBLIC.value
}

private fun MutableMethod.makePublic() {
    accessFlags =
        (accessFlags and AccessFlags.PRIVATE.value.inv() and AccessFlags.PROTECTED.value.inv()) or
            AccessFlags.PUBLIC.value
}

private fun regName(method: MutableMethod, register: Int): String {
    val impl = method.implementation!!
    val paramRegs = method.parameterTypes.sumOf { if (it.toString() == "J" || it.toString() == "D") 2 else 1 } +
        if (AccessFlags.STATIC.isSet(method.accessFlags)) 0 else 1
    val locals = impl.registerCount - paramRegs
    return if (register >= locals) "p${register - locals}" else "v$register"
}

private fun wireRuntimeStubs(
    runtimeClass: MutableClass,
    peerType: String,
    peerContextField: FieldReference,
    categoryAdapterType: String,
    categoryAdapterField: FieldReference,
    defaultTitleResId: Int,
    fragmentHostFieldRef: FieldReference,
    launchForResultRef: MethodReference,
    refreshAdaptersMethod: MethodReference,
    openDetailsMethod: MethodReference,
    themeSpecType: String,
    addTileType: String,
    addTileInitMethod: MethodReference,
    addTileLabelMethod: MethodReference,
    userThemeItemType: String,
    userThemeItemInitMethod: MethodReference,
    createFileSpecMethod: MethodReference,
    getThemeSpecIdMethod: MethodReference,
    itemAdapterType: String,
    itemAdapterInitMethod: MethodReference,
    categoryTitlesFieldRef: FieldReference,
    categoryAdaptersFieldRef: FieldReference,
    categoryPeersFieldRef: FieldReference,
    notifyDataSetChangedMethod: MethodReference,
) {
    runtimeClass.methods.first { it.name == "getPeerContext" }.addInstructions(
        0,
        """
            check-cast p0, $peerType
            iget-object p0, p0, $peerContextField
            return-object p0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "getCategoryAdapter" }.addInstructions(
        0,
        """
            check-cast p0, $peerType
            iget-object p0, p0, $categoryAdapterField
            return-object p0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "getDefaultCategoryTitleResId" }.addInstructions(
        0,
        """
            const v0, $defaultTitleResId
            return v0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "launchActivityForResultFromPeer" }.addInstructions(
        0,
        """
            check-cast p0, $peerType
            iget-object p0, p0, $fragmentHostFieldRef
            invoke-virtual {p0, p1, p2, p3}, $launchForResultRef
            return-void
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "refreshPeerAdapters" }.addInstructions(
        0,
        """
            check-cast p0, $peerType
            invoke-virtual {p0}, $refreshAdaptersMethod
            return-void
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "openThemeDetailsPreview" }.addInstructions(
        0,
        """
            check-cast p0, $peerType
            check-cast p2, $themeSpecType
            invoke-virtual {p0, p1, p3, p2}, $openDetailsMethod
            return-void
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "createAddOrImportTile" }.addInstructions(
        0,
        """
            new-instance v0, $addTileType
            invoke-direct {v0, p0}, $addTileInitMethod
            return-object v0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "getAddTileLabel" }.addInstructions(
        0,
        """
            check-cast p0, $addTileType
            invoke-virtual {p0}, $addTileLabelMethod
            move-result-object p0
            return-object p0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "createCustomThemeItem" }.addInstructions(
        0,
        """
            check-cast p1, $themeSpecType
            new-instance v0, $userThemeItemType
            invoke-direct {v0, p0, p1}, $userThemeItemInitMethod
            return-object v0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "createThemeItemSpec" }.addInstructions(
        0,
        """
            invoke-static {p0, p1}, $createFileSpecMethod
            move-result-object v0
            return-object v0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "getThemeItemSpecId" }.addInstructions(
        0,
        """
            check-cast p0, $themeSpecType
            invoke-virtual {p0}, $getThemeSpecIdMethod
            move-result-object p0
            return-object p0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "createCategoryItemAdapter" }.addInstructions(
        0,
        """
            check-cast p2, $peerType
            new-instance v0, $itemAdapterType
            invoke-direct {v0, p0, p1, p2}, $itemAdapterInitMethod
            return-object v0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "getCategoryTitles" }.addInstructions(
        0,
        """
            check-cast p0, $categoryAdapterType
            iget-object p0, p0, $categoryTitlesFieldRef
            return-object p0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "getCategoryItemAdapters" }.addInstructions(
        0,
        """
            check-cast p0, $categoryAdapterType
            iget-object p0, p0, $categoryAdaptersFieldRef
            return-object p0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "getCategoryPeers" }.addInstructions(
        0,
        """
            check-cast p0, $categoryAdapterType
            iget-object p0, p0, $categoryPeersFieldRef
            return-object p0
        """.trimIndent(),
    )

    runtimeClass.methods.first { it.name == "notifyCategoryDataSetChanged" }.addInstructions(
        0,
        """
            check-cast p0, $categoryAdapterType
            invoke-virtual {p0}, $notifyDataSetChangedMethod
            return-void
        """.trimIndent(),
    )
}
