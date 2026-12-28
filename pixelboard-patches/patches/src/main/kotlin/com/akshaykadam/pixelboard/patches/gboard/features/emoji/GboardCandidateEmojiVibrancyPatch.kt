package com.akshaykadam.pixelboard.patches.gboard.features.emoji

import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrNull
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction

private val autoCenterScaleTextViewOnDrawTarget = GboardMethodTarget(
    classType = "Lcom/google/android/libraries/inputmethod/widgets/text/AutoCenterScaleTextView;",
    name = "onDraw",
    parameterTypes = listOf("Landroid/graphics/Canvas;"),
    returnType = "V",
)

private const val LATIN_FIXED_COUNT_CANDIDATES_HOLDER_VIEW_TYPE =
    "Lcom/google/android/apps/inputmethod/latin/keyboard/widget/LatinFixedCountCandidatesHolderView;"

private const val ABSTRACT_IME_TYPE = "Lcom/google/android/libraries/inputmethod/ime/AbstractIme;"

private val latinImeCandidateSelectionTarget = GboardMethodTarget(
    classType = "Lcom/google/android/apps/inputmethod/libs/latin5/LatinIme;",
    name = "t",
    parameterTypes = listOf("Loqn;", "Z"),
    returnType = "V",
)

private val latinImeCandidateSelectionTarget18610 = GboardMethodTarget(
    latinImeCandidateSelectionTarget.ownerDescriptor, "t", listOf("Lsdn;", "Z"), "V",
)

internal val gboardCandidateEmojiVibrancyPatch = bytecodePatch(
    description = "Ensure candidate strip emojis render with full opacity and vibrant colors, and position emoji suggestions on the right side of the candidate strip.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        // 1. TextPaint vibrancy hook
        findMutableMethodOrNull(autoCenterScaleTextViewOnDrawTarget)?.let { method ->
            val implementation = method.implementation ?: return@let
            val instructions = implementation.instructions
            val call = RuntimeCallId.CANDIDATE_EMOJI_RUNTIME_ADJUST_CANDIDATE_PAINT
            if (!instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) {
                val setColorIndex = instructions.indexOfFirst { instruction ->
                    instruction.isMethodReference("Landroid/text/TextPaint;->setColor(I)V") ||
                        instruction.isMethodReference("Landroid/graphics/Paint;->setColor(I)V")
                }
                if (setColorIndex != -1) {
                    val setColorInstruction = instructions[setColorIndex]
                    val paintReg = if (setColorInstruction is FiveRegisterInstruction) {
                        "v${setColorInstruction.registerC}"
                    } else {
                        "v0"
                    }
                    method.addInstructions(
                        setColorIndex + 1,
                        RuntimeCallEmitter.invoke(call, "p0, $paintReg")
                    )
                }
            }
        }

        // 2. Candidate strip layout hook: position suggested emojis on the right side (slot 2)
        val holderClass = mutableClassDefByOrNull(LATIN_FIXED_COUNT_CANDIDATES_HOLDER_VIEW_TYPE)
        val appendMethod = holderClass?.methods?.firstOrNull { method ->
            method.parameterTypes == listOf("Ljava/util/List;", "Ljava/util/ArrayList;") &&
                method.returnType == "V"
        }
        if (appendMethod != null) {
            val call = RuntimeCallId.CANDIDATE_EMOJI_RUNTIME_REORDER_CANDIDATES
            val instructions = appendMethod.implementation?.instructions
            if (instructions != null && !instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) {
                appendMethod.addInstructions(
                    0,
                    """
                        ${RuntimeCallEmitter.invoke(call, "p0 .. p1")}
                        move-result-object p1
                    """.trimIndent()
                )
            }
        }

        // Learn from Gboard's selection callback so its suggestion views keep their touch handlers.
        val candidateTargets = listOf(
            GboardMethodTarget(latinImeCandidateSelectionTarget.ownerDescriptor, "t", listOf("Lozp;", "Z"), "V"),
            GboardMethodTarget(latinImeCandidateSelectionTarget.ownerDescriptor, "t", listOf("Lozm;", "Z"), "V"),
            latinImeCandidateSelectionTarget18610,
            latinImeCandidateSelectionTarget,
        )
        candidateTargets.firstNotNullOfOrNull { findMutableMethodOrNull(it) }?.let { method ->
            val implementation = method.implementation ?: return@let
            val instructions = implementation.instructions
            val call = RuntimeCallId.CANDIDATE_EMOJI_RUNTIME_ON_CANDIDATE_SELECTED
            if (instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) return@let
            val selectIndex = instructions.indexOfFirst {
                it.isMethodReference("$ABSTRACT_IME_TYPE->u(${method.parameterTypes.first()}ZZ)V")
            }
            // The selection wrapper has one local, which is free once the native call returns.
            if (implementation.registerCount != 4 || selectIndex < 0 ||
                instructions.getOrNull(selectIndex + 1)?.opcode != Opcode.RETURN_VOID
            ) return@let
            val contextFieldName = mutableClassDefByOrNull(ABSTRACT_IME_TYPE)
                ?.instanceFields
                ?.firstOrNull { it.type == "Landroid/content/Context;" }
                ?.name
                ?: return@let

            method.addInstructions(
                selectIndex + 1,
                """
                    iget-object v0, p0, $ABSTRACT_IME_TYPE->$contextFieldName:Landroid/content/Context;
                    ${RuntimeCallEmitter.invoke(call, "v0, p1, p2")}
                """.trimIndent()
            )
        }
    }
}
