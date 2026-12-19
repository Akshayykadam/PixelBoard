/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.patches.gboard.features.translate

import com.akshaykadam.pixelboard.patches.gboard.shared.findMethodByStringConstants
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.hasStringConstants
import com.akshaykadam.pixelboard.patches.gboard.shared.invokeRegisters
import com.akshaykadam.pixelboard.patches.gboard.shared.isLiteralWrite
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val TRANSLATE_KEYBOARD_TYPE =
    "Lcom/google/android/apps/inputmethod/libs/translate/TranslateKeyboard;"
private const val EDIT_TEXT_ON_KEYBOARD_TYPE =
    "Lcom/google/android/libraries/inputmethod/widgets/EditTextOnKeyboard;"
private const val GET_INPUT_TYPE_METHOD = "$EDIT_TEXT_ON_KEYBOARD_TYPE->getInputType()I"
private const val SET_INPUT_TYPE_METHOD = "$EDIT_TEXT_ON_KEYBOARD_TYPE->setInputType(I)V"
private const val SET_FILTERS_METHOD =
    "Landroid/widget/TextView;->setFilters([Landroid/text/InputFilter;)V"
private const val QUERY_IGNORED_MSG = "Query ignored, length exceeds %d."
private const val THROTTLED_TRANSLATOR_TAG =
    "com/google/android/apps/inputmethod/libs/translate/ThrottledTranslator"
private const val CLOUD_TRANSLATOR_TAG =
    "com/google/android/apps/inputmethod/libs/translate/GoogleCloudTranslator"
private const val TRANSLATED_TEXT_JSON_KEY = "translatedText"
private const val STOCK_TRANSLATE_QUERY_LIMIT = 0x2000L

internal val gboardTranslateLimitPatch = bytecodePatch(
    description = "Remove character limits from Gboard's Google Translate input box, query handler, and chunk oversized requests.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        clearTranslateKeyboardMaxLength()
        removeTranslateExtensionQueryLimit()
        installChunkedTranslateHook()
    }
}

private fun BytecodePatchContext.clearTranslateKeyboardMaxLength() {
    val keyboardClass = mutableClassDefByOrNull { it.type == TRANSLATE_KEYBOARD_TYPE } ?: return
    val syncInputTypeMethod = keyboardClass.methods.firstOrNull { method ->
        if (method.parameterTypes.isNotEmpty() || method.returnType != "V") return@firstOrNull false
        val instructions = method.implementation?.instructions ?: return@firstOrNull false
        instructions.any { it.isMethodReference(GET_INPUT_TYPE_METHOD) } &&
            instructions.any { it.isMethodReference(SET_INPUT_TYPE_METHOD) }
    } ?: return

    val instructions = syncInputTypeMethod.implementation?.instructions ?: return
    if (instructions.any { it.isMethodReference(SET_FILTERS_METHOD) }) return

    val setInputTypeIdx = instructions.indexOfFirst { it.isMethodReference(SET_INPUT_TYPE_METHOD) }
    if (setInputTypeIdx < 0) return

    val regs = instructions[setInputTypeIdx].invokeRegisters(SET_INPUT_TYPE_METHOD) ?: return
    if (regs.size != 2) return
    val editTextReg = regs[0]
    val scratchReg = regs[1]
    if (editTextReg >= 16 || scratchReg >= 16) return

    syncInputTypeMethod.addInstructions(
        setInputTypeIdx + 1,
        """
            const/4 v$scratchReg, 0x0
            new-array v$scratchReg, v$scratchReg, [Landroid/text/InputFilter;
            invoke-virtual {v$editTextReg, v$scratchReg}, $SET_FILTERS_METHOD
        """.trimIndent(),
    )
}

private fun BytecodePatchContext.removeTranslateExtensionQueryLimit() {
    val translateMethod = findMethodByStringConstants(QUERY_IGNORED_MSG) ?: return
    val instructions = translateMethod.implementation?.instructions ?: return

    val queryIgnoredIdx = instructions.indexOfFirst { instruction ->
        ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
            QUERY_IGNORED_MSG
    }
    if (queryIgnoredIdx < 0) return

    val ifLeIdx = (maxOf(0, queryIgnoredIdx - 25) until queryIgnoredIdx)
        .lastOrNull { index -> instructions[index].isOpcode("IF_LE") }
        ?: return
    val limitReg = (instructions[ifLeIdx] as? TwoRegisterInstruction)?.registerB ?: return

    val constIdx = (maxOf(0, ifLeIdx - 25) until ifLeIdx).lastOrNull { index ->
        instructions[index].isLiteralWrite(limitReg, STOCK_TRANSLATE_QUERY_LIMIT)
    } ?: return

    translateMethod.replaceInstruction(constIdx, "const v$limitReg, 0x7fffffff")
}

private fun BytecodePatchContext.installChunkedTranslateHook() {
    val throttledClass = mutableClassDefByOrNull { classDef ->
        classDef.methods.any { method -> method.hasStringConstants(THROTTLED_TRANSLATOR_TAG) }
    } ?: return

    val futureMethod = throttledClass.methods.firstOrNull { method ->
        AccessFlags.ABSTRACT.isSet(method.accessFlags) &&
            method.parameterTypes.size == 1 &&
            method.returnType != "V"
    } ?: return
    val reqType = futureMethod.parameterTypes.single().toString()
    val futureMethodDesc = "${throttledClass.type}->${futureMethod.name}($reqType)${futureMethod.returnType}"

    val executeMethod = throttledClass.methods.firstOrNull { method ->
        !AccessFlags.ABSTRACT.isSet(method.accessFlags) &&
            method.parameterTypes.size == 2 &&
            method.parameterTypes[0].toString() == reqType &&
            method.returnType == "V" &&
            method.implementation?.instructions?.any { it.isMethodReference(futureMethodDesc) } == true
    } ?: return
    val executeImpl = executeMethod.implementation ?: return
    val instructions = executeImpl.instructions
    val firstInstruction = instructions.firstOrNull() ?: return
    if (executeImpl.registerCount < 4) return
    if (instructions.any {
            ((it as? ReferenceInstruction)?.reference as? MethodReference)?.definingClass ==
                "Lcom/akshaykadam/pixelboard/extension/translate/GboardTranslateRuntime;"
        }
    ) {
        return
    }

    val callbackType = executeMethod.parameterTypes[1].toString()
    val callbackClass = mutableClassDefByOrNull { it.type == callbackType } ?: return
    val callbackMethod = callbackClass.methods.singleOrNull {
        it.parameterTypes.size == 1 && it.returnType == "V"
    } ?: return
    val resultType = callbackMethod.parameterTypes.single().toString()

    val reqClass = mutableClassDefByOrNull { it.type == reqType } ?: return
    val reqToString = reqClass.methods.firstOrNull {
        it.name == "toString" && it.parameterTypes.isEmpty() && it.returnType == "Ljava/lang/String;"
    } ?: return
    val reqQueryFieldName = reqToString.implementation?.instructions?.firstNotNullOfOrNull { instruction ->
        if (!instruction.isOpcode("IGET_OBJECT")) return@firstNotNullOfOrNull null
        val fieldRef = (instruction as? ReferenceInstruction)?.reference as? FieldReference
            ?: return@firstNotNullOfOrNull null
        if (fieldRef.definingClass == reqType && fieldRef.type == "Ljava/lang/String;") {
            fieldRef.name
        } else {
            null
        }
    } ?: return
    val reqBuilderType = reqClass.methods.singleOrNull {
        it.name == "<init>" && it.parameterTypes.size == 1
    }?.parameterTypes?.single()?.toString() ?: return

    val resultClass = mutableClassDefByOrNull { it.type == resultType } ?: return
    val resultStatusFieldName = resultClass.fields.singleOrNull { it.type == "I" }?.name ?: return
    val (resultTextFieldName, resultLangsFieldName) =
        resolveResultFieldsFromCloudTranslator(resultType) ?: return

    val metadataSpec = listOf(
        futureMethod.name,
        reqQueryFieldName,
        descriptorToBinaryName(reqBuilderType),
        callbackMethod.name,
        descriptorToBinaryName(resultType),
        resultStatusFieldName,
        resultTextFieldName,
        resultLangsFieldName,
    ).joinToString("|")

    val runtimeCall = RuntimeCallEmitter.invoke(
        RuntimeCallId.TRANSLATE_RUNTIME_TRANSLATE_IF_NEEDED,
        "p0, p1, p2, v0",
    )
    executeMethod.addInstructionsWithLabels(
        0,
        """
            const-string v0, "$metadataSpec"
            $runtimeCall
            move-result v0
            if-eqz v0, :pixelboard_single_chunk
            return-void
        """.trimIndent(),
        ExternalLabel("pixelboard_single_chunk", firstInstruction),
    )
}

private fun BytecodePatchContext.resolveResultFieldsFromCloudTranslator(
    resultType: String,
): Pair<String, String>? {
    val parseMethod = findMethodByStringConstants(CLOUD_TRANSLATOR_TAG, TRANSLATED_TEXT_JSON_KEY)
        ?: return null
    val instructions = parseMethod.implementation?.instructions ?: return null
    val keyIdx = instructions.indexOfFirst { instruction ->
        ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
            TRANSLATED_TEXT_JSON_KEY
    }
    if (keyIdx < 0) return null

    val textPutIdx = (keyIdx + 1 until minOf(instructions.size, keyIdx + 40)).firstOrNull { index ->
        val instruction = instructions[index]
        if (!instruction.isOpcode("IPUT_OBJECT")) return@firstOrNull false
        val fieldRef = (instruction as? ReferenceInstruction)?.reference as? FieldReference
            ?: return@firstOrNull false
        fieldRef.definingClass == resultType && fieldRef.type == "Ljava/lang/Object;"
    } ?: return null
    val textFieldName =
        ((instructions[textPutIdx] as ReferenceInstruction).reference as FieldReference).name

    val langsGetIdx = (textPutIdx + 1 until minOf(instructions.size, textPutIdx + 10)).firstOrNull { index ->
        val instruction = instructions[index]
        if (!instruction.isOpcode("IGET_OBJECT")) return@firstOrNull false
        val fieldRef = (instruction as? ReferenceInstruction)?.reference as? FieldReference
            ?: return@firstOrNull false
        fieldRef.definingClass == resultType &&
            fieldRef.type == "Ljava/lang/Object;" &&
            fieldRef.name != textFieldName
    } ?: return null
    val langsFieldName =
        ((instructions[langsGetIdx] as ReferenceInstruction).reference as FieldReference).name

    return textFieldName to langsFieldName
}

private fun descriptorToBinaryName(descriptor: String): String =
    descriptor.removePrefix("L").removeSuffix(";").replace('/', '.')
