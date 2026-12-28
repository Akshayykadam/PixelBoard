/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.patches.gboard.features.rambler

import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrNull
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.indexOfFirstMoveResultAfter
import com.akshaykadam.pixelboard.patches.gboard.shared.invokeRegisters
import com.akshaykadam.pixelboard.patches.gboard.shared.isFieldReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private val s3RequestMutatorTarget = GboardMethodTarget(
    classType = "Lknv;",
    name = "a",
    parameterTypes = listOf("Laaeg;"),
    returnType = "V",
)

private val s3RequestMutatorTarget18610 = GboardMethodTarget("Loaw;", "a", listOf("Ladrd;"), "V")

private val unfilteredActiveLanguageLookups = mapOf(
    "Lvki;->aN(Landroid/content/Context;Ltlp;)Lskw;" to "Lvki;->aL(Landroid/content/Context;)Lskw;",
    "Lvkl;->aN(Landroid/content/Context;Ltlr;)Lsky;" to "Lvkl;->aL(Landroid/content/Context;)Lsky;",
    "Lyky;->bT(Landroid/content/Context;Lwmr;)Lvma;" to "Lyky;->bS(Landroid/content/Context;)Lvma;",
)

internal val gboardRamblerLocaleScriptFixPatch = bytecodePatch(
    description = "Use the selected language and native script for Rambler dictation and normalize Indic transliteration layouts in voice typing.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        findVoiceImeSessionParamsMethod()?.patchVoiceImeSessionParams(this)
        findJetsonLiteHinglishRuleMethods().forEach { it.patchHinglishOverrideRule() }
        findMutableMethodOrNull(s3RequestMutatorTarget)?.patchS3PrimaryLanguage(
            "Lkmy;", "Lrzf;", "Lzxh;->h(Lrzf;)Laalx;",
        )
        findMutableMethodOrNull(s3RequestMutatorTarget18610)?.patchS3PrimaryLanguage(
            "Loaa;", "Lvma;", "Ladfo;->h(Lvma;)Ladyu;",
        )
        findMutableMethodOrNull(GboardMethodTarget("Lkup;", "a", listOf("Laaxb;"), "V"))?.patchS3PrimaryLanguage(
            "Lktt;", "Lskw;", "Laakf;->h(Lskw;)Labjc;",
        )
        findMutableMethodOrNull(GboardMethodTarget("Lkur;", "a", listOf("Laaxd;"), "V"))?.patchS3PrimaryLanguage(
            "Lktv;", "Lsky;", "Laaki;->h(Lsky;)Labjf;",
        )
    }
}

private fun MutableMethod.patchS3PrimaryLanguage(
    sessionType: String,
    languageType: String,
    serializeLocale: String,
) {
    val implementation = implementation ?: return
    val instructions = implementation.instructions
    val call = RuntimeCallId.RAMBLER_VOICE_SCRIPT_QUALIFY_S3_PRIMARY
    if (instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) return

    val encodeIndex = instructions.indexOfFirst { it.isMethodReference(serializeLocale) }
    val encoder = instructions.getOrNull(encodeIndex) ?: return
    val tagRegister = encoder.invokeRegisters(serializeLocale)?.singleOrNull() ?: return
    val primary = instructions.subList(0, encodeIndex).lastOrNull {
        it.isFieldReference("$sessionType->b:$languageType") &&
            (it as? TwoRegisterInstruction)?.registerA == tagRegister
    } as? TwoRegisterInstruction ?: return
    val result = instructions.getOrNull(encodeIndex + 1) as? OneRegisterInstruction ?: return
    if (!result.isOpcode("MOVE_RESULT_OBJECT") || result.registerA > 15 ||
        primary.registerB > 15 || tagRegister != primary.registerA || result.registerA == tagRegister
    ) return

    // Replace the existing branch target so every primary-locale path reaches the hook.
    val tag = "v$tagRegister"
    val temporary = "v${result.registerA}"
    replaceInstruction(encodeIndex, "iget-boolean $temporary, v${primary.registerB}, $sessionType->n:Z")
    addInstructions(
        encodeIndex + 1,
        """
            ${RuntimeCallEmitter.invoke(call, "$tag, $temporary")}
            move-result-object $tag
            check-cast $tag, $languageType
            invoke-static {$tag}, $serializeLocale
        """.trimIndent(),
    )
}

private fun BytecodePatchContext.findVoiceImeSessionParamsMethod(): MutableMethod? {
    val owner = classDefByOrNull { classDef ->
        classDef.methods.any { method ->
            method.parameterTypes == listOf("Landroid/view/inputmethod/EditorInfo;", "Ljava/lang/Object;") &&
                method.containsString("VoiceImeUtils.java") &&
                method.containsString("getSessionParams") &&
                method.containsString("user_preferences")
        }
    } ?: return null
    return mutableClassDefBy(owner).methods.firstOrNull { method ->
        method.parameterTypes == listOf("Landroid/view/inputmethod/EditorInfo;", "Ljava/lang/Object;") &&
            method.containsString("getSessionParams") &&
            method.containsString("user_preferences")
    }
}

private fun BytecodePatchContext.findJetsonLiteHinglishRuleMethods(): List<MutableMethod> {
    val owner = classDefByOrNull { classDef ->
        classDef.methods.any { method ->
            method.containsString("{HINGLISH_OVERRIDE_RULE}") &&
                method.containsStringContaining("Hinglish Override:")
        }
    } ?: return emptyList()
    return mutableClassDefBy(owner).methods.filter { method ->
        method.containsString("{HINGLISH_OVERRIDE_RULE}") &&
            method.containsStringContaining("Hinglish Override:")
    }
}

private fun MutableMethod.patchVoiceImeSessionParams(patchContext: BytecodePatchContext) {
    val normalizeCall = RuntimeCallId.RAMBLER_VOICE_SCRIPT_NORMALIZE_PRIMARY
    val filterSecondaryCall = RuntimeCallId.RAMBLER_VOICE_SCRIPT_FILTER_SECONDARY
    val buildUserPrefsCall = RuntimeCallId.RAMBLER_VOICE_SCRIPT_BUILD_USER_PREFERENCES
    val normalizeRef = RuntimeAbiCatalog.abi(normalizeCall).reference
    val filterRef = RuntimeAbiCatalog.abi(filterSecondaryCall).reference
    val buildUserPrefsRef = RuntimeAbiCatalog.abi(buildUserPrefsCall).reference

    val implementation = implementation ?: return
    val instructions = implementation.instructions
    // getSessionParams(EditorInfo, Object) receives the session type in its last argument.
    val sessionReg = implementation.registerCount - 1
    if (sessionReg > 15) return
    if (instructions.any {
            it.isMethodReference(normalizeRef) ||
                it.isMethodReference(filterRef) ||
                it.isMethodReference(buildUserPrefsRef)
        }
    ) {
        return
    }

    // 1. Locate `iput-object vSec, vBuilder, Lkmw;->b:Ljava/util/Collection;`
    val secondaryPutIndex = instructions.indexOfFirst { inst ->
        inst.isOpcode("IPUT_OBJECT") &&
            ((inst as? ReferenceInstruction)?.reference as? FieldReference)?.type == "Ljava/util/Collection;"
    }
    if (secondaryPutIndex <= 0) return
    val secondaryPutField = (instructions[secondaryPutIndex] as? ReferenceInstruction)?.reference as? FieldReference
        ?: return
    val sessionBuilderType = secondaryPutField.definingClass
    val secondaryPut = instructions[secondaryPutIndex] as? TwoRegisterInstruction ?: return
    val secReg = secondaryPut.registerA
    if (secReg > 15) return

    // 2. Locate primary LanguageTag lookup: `invoke-static {vCtx, vFilter}, Luya;->aV(Context, Lszw;)Lrzf;`
    //    which precedes `secondaryPutIndex`, returns a non-List class, and takes (Context, <filter>).
    val primaryPut = instructions.subList(0, secondaryPutIndex).lastOrNull { inst ->
        inst.isOpcode("IPUT_OBJECT") &&
            ((inst as? ReferenceInstruction)?.reference as? FieldReference)?.type?.startsWith("L") == true &&
            ((inst as? ReferenceInstruction)?.reference as? FieldReference)?.type != "Ljava/util/Collection;"
    }
    val primaryTagType = ((primaryPut as? ReferenceInstruction)?.reference as? FieldReference)?.type
        ?: return

    val primaryLookupIndex = (0 until secondaryPutIndex).firstOrNull { idx ->
        val inst = instructions[idx]
        if (!inst.isOpcode("INVOKE_STATIC")) return@firstOrNull false
        val methodRef = (inst as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstOrNull false
        methodRef.returnType == primaryTagType &&
            methodRef.parameterTypes.size == 2 &&
            methodRef.parameterTypes[0] == "Landroid/content/Context;"
    } ?: return
    val contextReg = (instructions[primaryLookupIndex] as? FiveRegisterInstruction)?.registerC ?: return
    if (contextReg > 15) return

    val moveResultIndex = indexOfFirstMoveResultAfter(primaryLookupIndex)
    if (moveResultIndex <= primaryLookupIndex || moveResultIndex >= secondaryPutIndex) return
    val primaryReg = (instructions[moveResultIndex] as? OneRegisterInstruction)?.registerA ?: return
    if (primaryReg > 15) return
    val primaryLookup = (instructions[primaryLookupIndex] as ReferenceInstruction).reference as MethodReference
    val primaryLookupRegisters = instructions[primaryLookupIndex].invokeRegisters(primaryLookup.toString()) ?: return
    val activeLookup = unfilteredActiveLanguageLookups[primaryLookup.toString()]
    // Native session building branches here on the Jetson flag, ahead of secondary locale lookup.
    val ramblerBranch = instructions.getOrNull(moveResultIndex + 1)
        ?.takeIf { it.isOpcode("IF_EQZ") } as? OneRegisterInstruction

    // 3. Locate `Lkmw;.j:(Lwhe;)V` after secondaryPutIndex and `Lwhe;.o:(Ljava/util/Collection;)Lwhe;`
    var copyOfMethodRef: MethodReference? = null
    val userPrefsSetterIndex = (secondaryPutIndex + 1 until instructions.size).firstOrNull { idx ->
        val inst = instructions[idx]
        if (!inst.isOpcode("INVOKE_VIRTUAL")) return@firstOrNull false
        val methodRef = (inst as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstOrNull false
        if (methodRef.definingClass != sessionBuilderType ||
            methodRef.returnType != "V" ||
            methodRef.parameterTypes.size != 1
        ) {
            return@firstOrNull false
        }
        val paramType = methodRef.parameterTypes[0].toString()
        if (!paramType.startsWith("L")) return@firstOrNull false
        val listClass = patchContext.classDefByOrNull(paramType) ?: return@firstOrNull false
        val copyOf = listClass.methods.firstOrNull { m ->
            AccessFlags.STATIC.isSet(m.accessFlags) &&
                m.parameterTypes == listOf("Ljava/util/Collection;") &&
                m.returnType == paramType
        }
        if (copyOf != null) {
            copyOfMethodRef = copyOf
            true
        } else {
            false
        }
    }
    val userPrefsReg = (userPrefsSetterIndex?.let { instructions[it] } as? FiveRegisterInstruction)?.registerD
    val resolvedCopyOf = copyOfMethodRef

    // Insert in descending instruction order: userPreferences enrichment -> secondary filter -> primary normalize.
    if (userPrefsSetterIndex != null && userPrefsReg != null && userPrefsReg <= 15 && resolvedCopyOf != null) {
        addInstructionsWithLabels(
            userPrefsSetterIndex,
            """
                ${RuntimeCallEmitter.invoke(buildUserPrefsCall, "v$contextReg, v$primaryReg, v$userPrefsReg, v$sessionReg")}
                move-result-object v$secReg
                if-eqz v$secReg, :skip_indic_user_prefs
                invoke-static {v$secReg}, $resolvedCopyOf
                move-result-object v$userPrefsReg
                :skip_indic_user_prefs
                nop
            """.trimIndent(),
        )
    }

    addInstructions(
        secondaryPutIndex,
        """
            ${RuntimeCallEmitter.invoke(filterSecondaryCall, "v$primaryReg, v$secReg, v$sessionReg")}
            move-result-object v$secReg
        """.trimIndent(),
    )

    // The filtered lookup can substitute English before our normalizer sees the active layout.
    // Rambler keeps the active layout, while Standard tests only its supported native locale.
    val normalize =
        """
            ${RuntimeCallEmitter.invoke(normalizeCall, "v$primaryReg")}
            move-result-object v$primaryReg
            check-cast v$primaryReg, $primaryTagType
        """.trimIndent()
    if (activeLookup == null || ramblerBranch == null) {
        addInstructions(moveResultIndex + 1, normalize)
        return
    }
    val stockRegisters = primaryLookupRegisters.joinToString(", ") { "v$it" }
    val filterReg = primaryLookupRegisters[1]
    addInstructionsWithLabels(
        moveResultIndex + 1,
        """
            invoke-static {v$contextReg}, $activeLookup
            move-result-object v$primaryReg
            if-nez v${ramblerBranch.registerA}, :accept_active_primary
            ${RuntimeCallEmitter.invoke(RuntimeCallId.RAMBLER_VOICE_SCRIPT_NORMALIZE_SUPPORTED_STANDARD, "v$primaryReg, v$filterReg")}
            move-result-object v$primaryReg
            check-cast v$primaryReg, $primaryTagType
            :accept_active_primary
            if-nez v$primaryReg, :normalize_primary
            invoke-static {$stockRegisters}, $primaryLookup
            move-result-object v$primaryReg
            :normalize_primary
            $normalize
        """.trimIndent(),
    )
}

private fun MutableMethod.patchHinglishOverrideRule() {
    val resolveCall = RuntimeCallId.RAMBLER_VOICE_SCRIPT_RESOLVE_HINGLISH_RULE
    val resolveRef = RuntimeAbiCatalog.abi(resolveCall).reference
    val instructions = implementation?.instructions ?: return
    if (instructions.any { it.isMethodReference(resolveRef) }) return

    val targetIndex = instructions.indexOfFirst { inst ->
        inst.isOpcode("CONST_STRING") &&
            ((inst as? ReferenceInstruction)?.reference?.toString()?.contains("Hinglish Override:") == true)
    }
    if (targetIndex < 0) return

    val reg = (instructions[targetIndex] as? OneRegisterInstruction)?.registerA ?: return
    if (reg > 15) return

    addInstructions(
        targetIndex + 1,
        """
            ${RuntimeCallEmitter.invoke(resolveCall, "v$reg")}
            move-result-object v$reg
        """.trimIndent(),
    )
}

private fun com.android.tools.smali.dexlib2.iface.Method.containsString(value: String): Boolean =
    implementation?.instructions?.any { inst ->
        inst.isOpcode("CONST_STRING") &&
            (inst as? ReferenceInstruction)?.reference?.toString() == value
    } == true

private fun com.android.tools.smali.dexlib2.iface.Method.containsStringContaining(substring: String): Boolean =
    implementation?.instructions?.any { inst ->
        inst.isOpcode("CONST_STRING") &&
            ((inst as? ReferenceInstruction)?.reference?.toString()?.contains(substring) == true)
    } == true
