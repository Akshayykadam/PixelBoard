/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.patches.gboard.features.undo

import com.akshaykadam.pixelboard.patches.gboard.shared.findMethodByStringConstants
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.WideLiteralInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val UNDO_OFFER_TRACE_NAME = "UndoStack.offer"
private const val MONOTONIC_CHUNK_ASSERT_MSG = "Chunk ID must be monotonically incremental"
private const val UNDO_BUFFER_CHAR_CAP = 0x10000L

internal val gboardUndoUnlimitedPatch = bytecodePatch(
    description = "Remove chunk count and 65,536-character history caps from Gboard's Undo stack.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)

    execute {
        val offerMethod = findMethodByStringConstants(
            UNDO_OFFER_TRACE_NAME,
            MONOTONIC_CHUNK_ASSERT_MSG,
        ) ?: return@execute
        bypassUndoEvictionLoops(offerMethod)
    }
}

private fun bypassUndoEvictionLoops(method: MutableMethod) {
    val instructions = method.implementation?.instructions ?: return

    val monotonicIdx = instructions.indexOfFirst { instruction ->
        ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
            MONOTONIC_CHUNK_ASSERT_MSG
    }
    if (monotonicIdx < 0) return

    val addLastIdx = (monotonicIdx + 1 until minOf(instructions.size, monotonicIdx + 30))
        .firstOrNull { index ->
            val instruction = instructions[index]
            if (!instruction.isOpcode("INVOKE_VIRTUAL")) return@firstOrNull false
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                ?: return@firstOrNull false
            ref.name == "addLast" &&
                ref.parameterTypes.map { it.toString() } == listOf("Ljava/lang/Object;") &&
                ref.returnType == "V"
        } ?: return

    val nextInstruction = instructions.getOrNull(addLastIdx + 1) ?: return
    if (nextInstruction.isOpcode("GOTO") || nextInstruction.isOpcode("GOTO_16") ||
        nextInstruction.isOpcode("GOTO_32")
    ) {
        return
    }

    val charCapIdx = (addLastIdx + 1 until instructions.size).firstOrNull { index ->
        val instruction = instructions[index]
        when (instruction) {
            is NarrowLiteralInstruction -> instruction.narrowLiteral.toLong() == UNDO_BUFFER_CHAR_CAP
            is WideLiteralInstruction -> instruction.wideLiteral == UNDO_BUFFER_CHAR_CAP
            else -> false
        }
    } ?: return

    val lastRemoveFirstIdx = (charCapIdx + 1 until instructions.size)
        .takeWhile { index -> index < charCapIdx + 60 }
        .lastOrNull { index ->
            val instruction = instructions[index]
            if (!instruction.isOpcode("INVOKE_VIRTUAL")) return@lastOrNull false
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                ?: return@lastOrNull false
            ref.name == "removeFirst" &&
                ref.parameterTypes.isEmpty() &&
                ref.returnType == "Ljava/lang/Object;"
        } ?: return

    val postEvictIdx = (lastRemoveFirstIdx + 1 until minOf(instructions.size - 2, lastRemoveFirstIdx + 20))
        .firstOrNull { index ->
            val iget = instructions[index]
            val addLit = instructions[index + 1]
            val valueOf = instructions[index + 2]
            if (!iget.isOpcode("IGET") || !addLit.isOpcode("ADD_INT_LIT8") ||
                !valueOf.isOpcode("INVOKE_STATIC")
            ) {
                return@firstOrNull false
            }
            val fieldRef = (iget as? ReferenceInstruction)?.reference as? FieldReference
                ?: return@firstOrNull false
            val lit = (addLit as? NarrowLiteralInstruction)?.narrowLiteral ?: return@firstOrNull false
            val sizeReg = (iget as? TwoRegisterInstruction)?.registerA ?: return@firstOrNull false
            val methodRef = (valueOf as? ReferenceInstruction)?.reference as? MethodReference
                ?: return@firstOrNull false

            fieldRef.type == "I" &&
                lit == -1 &&
                (addLit as? TwoRegisterInstruction)?.registerB == sizeReg &&
                methodRef.toString() == "Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;"
        } ?: return

    method.addInstructionsWithLabels(
        addLastIdx + 1,
        "goto :pixelboard_undo_post_evict",
        ExternalLabel("pixelboard_undo_post_evict", instructions[postEvictIdx]),
    )
}
