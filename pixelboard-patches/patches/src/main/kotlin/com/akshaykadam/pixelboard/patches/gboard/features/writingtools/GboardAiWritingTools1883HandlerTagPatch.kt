package com.akshaykadam.pixelboard.patches.gboard.features.writingtools

import com.akshaykadam.pixelboard.patches.gboard.shared.VerifiedTransformationPlan
import com.akshaykadam.pixelboard.patches.gboard.shared.VerifiedTransformationState
import com.akshaykadam.pixelboard.patches.gboard.shared.applyVerified
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.MutableClass
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val PROOFREAD_MODEL_PROVISIONED_TAG = "ProofreadModelProvisionedTag"
private const val CURRENT_HANDLER_MODEL_PROVISIONED_TAG = "CurrentHandlerModelProvisionedTag"
private const val HANDLER_EVER_PROVISIONED_TAG = "HandlerEverProvisionedTag"
private const val EVER_PROVISIONED_PREF_KEY = "genai_handler_ever_provisioned"

private data class ModelTagTargets(
    val proofreadModelTagClass: MutableClass,
    val getCurrentHandlerTypeMethod: MutableMethod,
    val updateModelTagsMethod: MutableMethod,
    val postTagMethod: MethodReference,
    val isTagPostedMethod: MethodReference,
    val clearTagMethod: MethodReference,
    val currentHandlerProvisionedField: FieldReference,
    val handlerEverProvisionedField: FieldReference,
)

internal val gboardAiWritingTools1883HandlerTagPatch = bytecodePatch(
    description = "Restore server-backed Writing Tools handler readiness and ever-provisioned tags in Gboard 18.8.3+.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val targets = resolveModelTagTargets() ?: return@execute
        patchGetCurrentHandlerType(targets.getCurrentHandlerTypeMethod)
        patchUpdateModelTags(targets)
        patchEverProvisionedUpdater(targets)
    }
}

context(context: BytecodePatchContext)
private fun resolveModelTagTargets(): ModelTagTargets? {
    val proofreadModelTagClass = context.mutableClassDefByOrNull { classDef ->
        classDef.hasStringConstants(
            PROOFREAD_MODEL_PROVISIONED_TAG,
            CURRENT_HANDLER_MODEL_PROVISIONED_TAG,
            HANDLER_EVER_PROVISIONED_TAG,
        )
    } ?: return null

    val clinitMethod = proofreadModelTagClass.methods.firstOrNull { it.name == "<clinit>" }
        ?: error("Missing <clinit> on ${proofreadModelTagClass.type}")
    val getCurrentHandlerTypeMethod = proofreadModelTagClass.methods.firstOrNull { method ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.isEmpty() &&
            method.returnType == "I"
    } ?: error("Missing getCurrentHandlerType()I on ${proofreadModelTagClass.type}")
    val updateModelTagsMethod = proofreadModelTagClass.methods.firstOrNull { method ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.name != "<clinit>" &&
            method.parameterTypes.isEmpty() &&
            method.returnType == "V" &&
            method.callsMethod(getCurrentHandlerTypeMethod)
    } ?: error("Missing updateModelTags()V on ${proofreadModelTagClass.type}")

    val postTagMethod = resolvePostTagMethod(clinitMethod)
    val tagType = postTagMethod.parameterTypes.single().toString()
    val notificationHelperClass = postTagMethod.definingClass

    val isTagPostedMethod = resolveIsTagPostedMethod(
        updateModelTagsMethod = updateModelTagsMethod,
        notificationHelperClass = notificationHelperClass,
        tagType = tagType,
        postTagMethod = postTagMethod,
    )
    val clearTagMethod = resolveClearTagMethod(
        updateModelTagsMethod = updateModelTagsMethod,
        notificationHelperClass = notificationHelperClass,
        tagType = tagType,
        postTagMethod = postTagMethod,
        isTagPostedMethod = isTagPostedMethod,
    )

    val currentHandlerProvisionedField = resolveRegisteredTagField(
        clinitMethod = clinitMethod,
        ownerType = proofreadModelTagClass.type,
        tagType = tagType,
        tagName = CURRENT_HANDLER_MODEL_PROVISIONED_TAG,
    )
    val handlerEverProvisionedField = resolveRegisteredTagField(
        clinitMethod = clinitMethod,
        ownerType = proofreadModelTagClass.type,
        tagType = tagType,
        tagName = HANDLER_EVER_PROVISIONED_TAG,
    )

    return ModelTagTargets(
        proofreadModelTagClass = proofreadModelTagClass,
        getCurrentHandlerTypeMethod = getCurrentHandlerTypeMethod,
        updateModelTagsMethod = updateModelTagsMethod,
        postTagMethod = postTagMethod,
        isTagPostedMethod = isTagPostedMethod,
        clearTagMethod = clearTagMethod,
        currentHandlerProvisionedField = currentHandlerProvisionedField,
        handlerEverProvisionedField = handlerEverProvisionedField,
    )
}

private fun resolvePostTagMethod(clinitMethod: MutableMethod): MethodReference {
    val instructions = clinitMethod.implementation?.instructions
        ?: error("Missing implementation on <clinit>")
    return instructions.asReversed().firstNotNullOfOrNull { instruction ->
        if (!instruction.isOpcode("INVOKE_STATIC")) return@firstNotNullOfOrNull null
        val reference = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstNotNullOfOrNull null
        if (reference.parameterTypes.size == 1 && reference.returnType == "Z") {
            reference
        } else {
            null
        }
    } ?: error("Could not resolve postTag(tag)Z method in ${clinitMethod.definingClass}-><clinit>")
}

private fun resolveIsTagPostedMethod(
    updateModelTagsMethod: MutableMethod,
    notificationHelperClass: String,
    tagType: String,
    postTagMethod: MethodReference,
): MethodReference {
    val instructions = updateModelTagsMethod.implementation?.instructions
        ?: error("Missing implementation on updateModelTags")
    for (index in 0 until instructions.lastIndex) {
        val instruction = instructions[index]
        if (!instruction.isOpcode("INVOKE_STATIC")) continue
        val reference = (instruction as? ReferenceInstruction)?.reference as? MethodReference ?: continue
        if (reference.definingClass == notificationHelperClass &&
            reference.parameterTypes.map { it.toString() } == listOf(tagType) &&
            reference.returnType == "Z" &&
            reference.toString() != postTagMethod.toString() &&
            instructions[index + 1].isOpcode("MOVE_RESULT")
        ) {
            return reference
        }
    }
    error("Could not resolve isTagPosted(tag)Z method in ${updateModelTagsMethod.definingClass}")
}

private fun resolveClearTagMethod(
    updateModelTagsMethod: MutableMethod,
    notificationHelperClass: String,
    tagType: String,
    postTagMethod: MethodReference,
    isTagPostedMethod: MethodReference,
): MethodReference {
    val instructions = updateModelTagsMethod.implementation?.instructions
        ?: error("Missing implementation on updateModelTags")
    return instructions.firstNotNullOfOrNull { instruction ->
        if (!instruction.isOpcode("INVOKE_STATIC")) return@firstNotNullOfOrNull null
        val reference = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            ?: return@firstNotNullOfOrNull null
        if (reference.definingClass == notificationHelperClass &&
            reference.parameterTypes.map { it.toString() } == listOf(tagType) &&
            reference.returnType == "Z" &&
            reference.toString() != postTagMethod.toString() &&
            reference.toString() != isTagPostedMethod.toString()
        ) {
            reference
        } else {
            null
        }
    } ?: error("Could not resolve clearTag(tag)Z method in ${updateModelTagsMethod.definingClass}")
}

private fun resolveRegisteredTagField(
    clinitMethod: MutableMethod,
    ownerType: String,
    tagType: String,
    tagName: String,
): FieldReference {
    val instructions = clinitMethod.implementation?.instructions
        ?: error("Missing implementation on <clinit>")
    val stringIndex = instructions.indexOfFirst { instruction ->
        instruction.isOpcode("CONST_STRING") &&
            ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string == tagName
    }
    check(stringIndex >= 0) { "Missing tag literal '$tagName' in ${clinitMethod.definingClass}" }

    val stringReg = (instructions[stringIndex] as OneRegisterInstruction).registerA
    for (registerIndex in (stringIndex + 1) until instructions.size) {
        val instruction = instructions[registerIndex]
        if (!instruction.isOpcode("INVOKE_STATIC")) continue
        val methodRef = (instruction as? ReferenceInstruction)?.reference as? MethodReference ?: continue
        if (methodRef.parameterTypes.map { it.toString() } != listOf("Ljava/lang/String;", tagType)) continue
        val invokeRegs = instruction.invokeStaticRegisters() ?: continue
        if (invokeRegs.size != 2 || invokeRegs[0] != stringReg) continue
        val tagReg = invokeRegs[1]
        for (backIndex in (registerIndex - 1) downTo 0) {
            val backInstruction = instructions[backIndex]
            val fieldRef = (backInstruction as? ReferenceInstruction)?.reference as? FieldReference
            if (fieldRef != null &&
                fieldRef.definingClass == ownerType &&
                fieldRef.type == tagType &&
                (backInstruction.isOpcode("SPUT_OBJECT") || backInstruction.isOpcode("SGET_OBJECT")) &&
                (backInstruction as? OneRegisterInstruction)?.registerA == tagReg
            ) {
                return fieldRef
            }
        }
    }
    error("Could not resolve tag field for '$tagName' on $ownerType")
}

private fun patchGetCurrentHandlerType(method: MutableMethod) {
    val runtimeCallRef = RuntimeAbiCatalog.abi(
        RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_RESOLVE_CURRENT_HANDLER_TYPE,
    ).reference
    method.applyVerified(
        VerifiedTransformationPlan(
            targetName = "18.8.3 ProofreadModelTag.getCurrentHandlerType",
            classify = { target ->
                val instructions = target.implementation?.instructions
                    ?: return@VerifiedTransformationPlan VerifiedTransformationState.MALFORMED
                val returnIndices = instructions.indices.filter { instructions[it].opcode == Opcode.RETURN }
                if (returnIndices.isEmpty()) {
                    return@VerifiedTransformationPlan VerifiedTransformationState.MALFORMED
                }
                val patchedCount = returnIndices.count { returnIdx ->
                    returnIdx >= 2 &&
                        instructions[returnIdx - 1].isOpcode("MOVE_RESULT") &&
                        instructions[returnIdx - 2].isMethodReference(runtimeCallRef)
                }
                when (patchedCount) {
                    0 -> VerifiedTransformationState.STOCK
                    returnIndices.size -> VerifiedTransformationState.PATCHED
                    else -> VerifiedTransformationState.MALFORMED
                }
            },
            mutate = { target ->
                val instructions = target.implementation!!.instructions
                val returnIndices = instructions.indices
                    .filter { instructions[it].opcode == Opcode.RETURN }
                    .sortedDescending()
                for (returnIdx in returnIndices) {
                    val retReg = (instructions[returnIdx] as OneRegisterInstruction).registerA
                    val registerExpr = "v$retReg"
                    target.addInstructions(
                        returnIdx + 1,
                        """
                            move-result $registerExpr
                            return $registerExpr
                        """.trimIndent(),
                    )
                    target.replaceInstruction(
                        returnIdx,
                        RuntimeCallEmitter.invoke(
                            RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_RESOLVE_CURRENT_HANDLER_TYPE,
                            registerExpr,
                        ),
                    )
                }
                target
            },
        ),
    )
}

private fun patchUpdateModelTags(targets: ModelTagTargets) {
    val postRef = targets.postTagMethod.toString()
    val isPostedRef = targets.isTagPostedMethod.toString()
    val currentFieldRef = targets.currentHandlerProvisionedField.toString()
    val everFieldRef = targets.handlerEverProvisionedField.toString()
    val trackUpdateCall = RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_TRACK_HANDLER_TAG_UPDATE
    val trackUpdateRef = RuntimeAbiCatalog.abi(trackUpdateCall).reference

    targets.updateModelTagsMethod.applyVerified(
        VerifiedTransformationPlan(
            targetName = "18.8.3 ProofreadModelTag.updateModelTags",
            classify = { target ->
                val implementation = target.implementation
                    ?: return@VerifiedTransformationPlan VerifiedTransformationState.MALFORMED
                if (implementation.registerCount < 2 || target.parameterTypes.isNotEmpty()) {
                    return@VerifiedTransformationPlan VerifiedTransformationState.MALFORMED
                }
                val instructions = implementation.instructions
                val tracksTagUpdate = instructions.getOrNull(2)?.isMethodReference(trackUpdateRef) == true
                val returnIndices = instructions.indices.filter { instructions[it].opcode == Opcode.RETURN_VOID }
                if (returnIndices.isEmpty()) {
                    return@VerifiedTransformationPlan VerifiedTransformationState.MALFORMED
                }
                val patchedCount = returnIndices.count { returnIdx ->
                    returnIdx >= 6 &&
                        instructions[returnIdx - 6].isOpcode("SGET_OBJECT") &&
                        ((instructions[returnIdx - 6] as? ReferenceInstruction)?.reference?.toString() == currentFieldRef) &&
                        instructions[returnIdx - 5].isMethodReference(isPostedRef) &&
                        instructions[returnIdx - 4].isOpcode("MOVE_RESULT") &&
                        instructions[returnIdx - 3].isOpcode("IF_EQZ") &&
                        instructions[returnIdx - 2].isOpcode("SGET_OBJECT") &&
                        ((instructions[returnIdx - 2] as? ReferenceInstruction)?.reference?.toString() == everFieldRef) &&
                        instructions[returnIdx - 1].isMethodReference(postRef)
                }
                when (patchedCount) {
                    0 -> if (tracksTagUpdate) {
                        VerifiedTransformationState.MALFORMED
                    } else {
                        VerifiedTransformationState.STOCK
                    }
                    returnIndices.size -> if (tracksTagUpdate) {
                        VerifiedTransformationState.PATCHED
                    } else {
                        VerifiedTransformationState.MALFORMED
                    }
                    else -> VerifiedTransformationState.MALFORMED
                }
            },
            mutate = { target ->
                val implementation = target.implementation!!
                val returnIndices = implementation.instructions.indices
                    .filter { implementation.instructions[it].opcode == Opcode.RETURN_VOID }
                    .sortedDescending()
                for (returnIdx in returnIndices) {
                    target.addInstructions(returnIdx + 1, "return-void")
                    val newReturnInstruction = implementation.instructions[returnIdx + 1]
                    target.replaceInstruction(returnIdx, "sget-object v0, $currentFieldRef")
                    target.addInstructionsWithLabels(
                        returnIdx + 1,
                        """
                            invoke-static {v0}, $isPostedRef
                            move-result v0
                            if-eqz v0, :pixelboard_skip_ever_provisioned
                            sget-object v0, $everFieldRef
                            invoke-static {v0}, $postRef
                        """.trimIndent(),
                        ExternalLabel("pixelboard_skip_ever_provisioned", newReturnInstruction),
                    )
                }
                target.addInstructions(
                    0,
                    """
                        const-class v0, ${target.definingClass}
                        const-string v1, "${target.name}"
                        ${RuntimeCallEmitter.invoke(RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_TRACK_HANDLER_TAG_UPDATE, "v0, v1")}
                    """.trimIndent(),
                )
                target
            },
        ),
    )
}

context(context: BytecodePatchContext)
private fun patchEverProvisionedUpdater(targets: ModelTagTargets) {
    val everFieldRef = targets.handlerEverProvisionedField.toString()
    val updaterClass = context.mutableClassDefByOrNull { classDef ->
        classDef.hasStringConstants(EVER_PROVISIONED_PREF_KEY) &&
            classDef.referencesField(everFieldRef)
    } ?: return

    val clearRef = targets.clearTagMethod.toString()
    val postRef = targets.postTagMethod.toString()
    val preserveCallRef = RuntimeAbiCatalog.abi(
        RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_SHOULD_PRESERVE_EVER_PROVISIONED,
    ).reference

    updaterClass.methods.forEach { method ->
        val initialSites = findEverProvisionedClearSites(method, clearRef, everFieldRef)
        if (initialSites.isEmpty()) return@forEach

        method.applyVerified(
            VerifiedTransformationPlan(
                targetName = "18.8.3 GenAiHandlerStateUpdaterModule.${method.name}",
                classify = { target ->
                    val instructions = target.implementation?.instructions
                        ?: return@VerifiedTransformationPlan VerifiedTransformationState.MALFORMED
                    val sites = findEverProvisionedClearSites(target, clearRef, everFieldRef)
                    if (sites.isEmpty()) {
                        return@VerifiedTransformationPlan VerifiedTransformationState.MALFORMED
                    }
                    val patchedCount = sites.count { site ->
                        val hasMoveResult = instructions.getOrNull(site + 1)?.isOpcode("MOVE_RESULT") == true
                        val preserveCallIdx = site - if (hasMoveResult) 8 else 7
                        preserveCallIdx >= 0 && instructions[preserveCallIdx].isMethodReference(preserveCallRef)
                    }
                    when (patchedCount) {
                        0 -> VerifiedTransformationState.STOCK
                        sites.size -> VerifiedTransformationState.PATCHED
                        else -> VerifiedTransformationState.MALFORMED
                    }
                },
                mutate = { target ->
                    val implementation = target.implementation!!
                    val sites = findEverProvisionedClearSites(target, clearRef, everFieldRef)
                        .sortedDescending()
                    for (callIdx in sites) {
                        val instructions = implementation.instructions
                        val tagReg = instructions[callIdx].invokeStaticRegisters()!!.single()
                        val nextInstruction = instructions.getOrNull(callIdx + 1)
                        val hasMoveResult = nextInstruction?.isOpcode("MOVE_RESULT") == true
                        val moveResultLine = if (hasMoveResult) {
                            val resReg = (nextInstruction as OneRegisterInstruction).registerA
                            "move-result v$resReg\n"
                        } else {
                            ""
                        }
                        val afterIdx = if (hasMoveResult) callIdx + 2 else callIdx + 1
                        val afterInstruction = implementation.instructions[afterIdx]
                        target.addInstructionsWithLabels(
                            callIdx,
                            """
                                ${RuntimeCallEmitter.invoke(
                                RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_SHOULD_PRESERVE_EVER_PROVISIONED,
                                "",
                            )}
                                move-result v$tagReg
                                if-eqz v$tagReg, :pixelboard_do_clear_ever_provisioned
                                sget-object v$tagReg, $everFieldRef
                                ${invokeStaticSingleObject(tagReg, postRef)}
                                ${moveResultLine}goto :pixelboard_after_ever_provisioned
                                :pixelboard_do_clear_ever_provisioned
                                sget-object v$tagReg, $everFieldRef
                            """.trimIndent(),
                            ExternalLabel("pixelboard_after_ever_provisioned", afterInstruction),
                        )
                    }
                    target
                },
            ),
        )
    }
}

private fun findEverProvisionedClearSites(
    method: MutableMethod,
    clearRef: String,
    everFieldRef: String,
): List<Int> {
    val instructions = method.implementation?.instructions ?: return emptyList()
    return instructions.indices.filter { callIdx ->
        val callInstruction = instructions[callIdx]
        if (!callInstruction.isOpcode("INVOKE_STATIC") || !callInstruction.isMethodReference(clearRef)) {
            return@filter false
        }
        val regs = callInstruction.invokeStaticRegisters() ?: return@filter false
        if (regs.size != 1) return@filter false
        val tagReg = regs.single()
        for (backIdx in (callIdx - 1) downTo maxOf(0, callIdx - 6)) {
            val prev = instructions[backIdx]
            if (prev.isOpcode("SGET_OBJECT") &&
                (prev as? OneRegisterInstruction)?.registerA == tagReg
            ) {
                val fieldRef = (prev as? ReferenceInstruction)?.reference?.toString()
                return@filter fieldRef == everFieldRef
            }
            if ((prev as? OneRegisterInstruction)?.registerA == tagReg) {
                return@filter false
            }
        }
        false
    }
}

private fun invokeStaticSingleObject(register: Int, methodRef: String): String =
    if (register <= 15) {
        "invoke-static {v$register}, $methodRef"
    } else {
        "invoke-static/range {v$register .. v$register}, $methodRef"
    }

private fun ClassDef.hasStringConstants(vararg required: String): Boolean {
    val remaining = required.toMutableSet()
    for (method in methods) {
        val instructions = method.implementation?.instructions ?: continue
        for (instruction in instructions) {
            if (instruction.opcode != Opcode.CONST_STRING && instruction.opcode != Opcode.CONST_STRING_JUMBO) {
                continue
            }
            val value = ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string
                ?: continue
            remaining.remove(value)
            if (remaining.isEmpty()) return true
        }
    }
    return false
}

private fun ClassDef.referencesField(fieldDescriptor: String): Boolean =
    methods.any { method ->
        method.implementation?.instructions?.any { instruction ->
            ((instruction as? ReferenceInstruction)?.reference as? FieldReference)?.toString() == fieldDescriptor
        } == true
    }

private fun MutableMethod.callsMethod(target: MutableMethod): Boolean {
    val expected = "${target.definingClass}->${target.name}(${target.parameterTypes.joinToString("")})${target.returnType}"
    return implementation?.instructions?.any { it.isMethodReference(expected) } == true
}

private fun Instruction.invokeStaticRegisters(): List<Int>? {
    if (!isOpcode("INVOKE_STATIC")) return null
    return when (this) {
        is RegisterRangeInstruction -> (startRegister until startRegister + registerCount).toList()
        is FiveRegisterInstruction -> listOf(registerC, registerD, registerE, registerF, registerG)
            .take(registerCount)
        else -> null
    }
}
