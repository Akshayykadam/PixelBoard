package com.akshaykadam.pixelboard.patches.gboard.features.clipboard

import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrNull
import com.akshaykadam.pixelboard.patches.gboard.shared.isInvoke
import com.akshaykadam.pixelboard.patches.gboard.shared.isRegisterOperation
import com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_18610_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1883_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1884_RELEASE
import com.akshaykadam.pixelboard.patches.shared.addInstruction
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch

private const val CLIPBOARD_TEXT_LIMIT = 250_000
private const val CLIPBOARD_CARD_PREVIEW_LIMIT = 1_024

private val clipboardItemBuilderParameters = listOf(
    "Landroid/content/Context;",
    "Landroid/content/ClipData;",
    "Landroid/content/ClipDescription;",
    "Z",
)
private val clipboardItemBuilder = GboardMethodTarget("Lfok;", "b", clipboardItemBuilderParameters, "Lfmy;")
private val clipboardItemBuilder18610 = GboardMethodTarget("Ljbn;", "b", clipboardItemBuilderParameters, "Ljab;")
private val clipboardCardBinder = GboardMethodTarget("Lfob;", "p", listOf("Lks;", "I"), "V")
private val clipboardCardBinder18610 = GboardMethodTarget("Ljbe;", "p", listOf("Lks;", "I"), "V")

internal val gboardClipboardTextLimitPatch = bytecodePatch(
    description = "Keep up to 250,000 characters in each clipboard text entry.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)

    execute {
        val (builder, binder) = when (packageMetadata.versionName) {
            GBOARD_1884_RELEASE -> GboardMethodTarget("Lfsn;", "b", clipboardItemBuilderParameters, "Lfrb;") to
                GboardMethodTarget("Lfse;", "p", listOf("Lku;", "I"), "V")
            GBOARD_1883_RELEASE -> GboardMethodTarget("Lfsl;", "b", clipboardItemBuilderParameters, "Lfqz;") to
                GboardMethodTarget("Lfsc;", "p", listOf("Lku;", "I"), "V")
            GBOARD_18610_RELEASE -> clipboardItemBuilder18610 to clipboardCardBinder18610
            else -> clipboardItemBuilder to clipboardCardBinder
        }
        val method = findMutableMethodOrNull(builder) ?: return@execute
        val instructions = method.implementation?.instructions ?: return@execute
        val compareIndex = (2 until instructions.lastIndex).firstOrNull { index ->
            instructions[index - 2].isInvoke("INVOKE_INTERFACE", "Ljava/lang/CharSequence;->length()I", 6) &&
                instructions[index - 1].isRegisterOperation("MOVE_RESULT", 12) &&
                instructions[index].isRegisterOperation("IF_LE", 12, 8) &&
                instructions[index + 1].isInvoke(
                    "INVOKE_INTERFACE", "Ljava/lang/CharSequence;->subSequence(II)Ljava/lang/CharSequence;", 6, 5, 8,
                )
        } ?: return@execute

        method.addInstruction(compareIndex, "const v8, $CLIPBOARD_TEXT_LIMIT")
        limitClipboardCardPreview(binder, builder.returnType)
    }
}

private fun BytecodePatchContext.limitClipboardCardPreview(binder: GboardMethodTarget, clipboardItemType: String) {
    val method = findMutableMethodOrNull(binder) ?: return
    val implementation = method.implementation ?: return
    val is1883 = binder.ownerDescriptor == "Lfsc;" || binder.ownerDescriptor == "Lfse;"
    if (implementation.registerCount != if (is1883) 16 else 15) return
    val clip = if (is1883) 2 else 3
    val text = if (is1883) 14 else 13
    val instructions = implementation.instructions
    val textIndex = (0 until instructions.size - 5).firstOrNull { index ->
        instructions[index].isInvoke("INVOKE_VIRTUAL", "$clipboardItemType->i()Ljava/lang/String;", clip) &&
            instructions[index + 1].isRegisterOperation("MOVE_RESULT_OBJECT", text) &&
            instructions[index + 2].isInvoke(
                "INVOKE_STATIC", "Landroid/text/TextUtils;->isEmpty(Ljava/lang/CharSequence;)Z", text,
            ) &&
            instructions[index + 3].isRegisterOperation("MOVE_RESULT", 0) &&
            instructions[index + 4].isRegisterOperation("IF_NEZ", 0) &&
            instructions[index + 5].isInvoke("INVOKE_VIRTUAL", "$clipboardItemType->m()Z", clip)
    } ?: return

    // Bound the text handed to TextView. The card's click listener still holds the full clip item.
    method.addInstructions(
        textIndex + 5,
        """
            invoke-virtual {p1}, Ljava/lang/String;->length()I
            move-result v0
            const/16 v1, $CLIPBOARD_CARD_PREVIEW_LIMIT
            invoke-static {v0, v1}, Ljava/lang/Math;->min(II)I
            move-result v0
            invoke-virtual {p1, v7, v0}, Ljava/lang/String;->substring(II)Ljava/lang/String;
            move-result-object p1
        """.trimIndent(),
    )
}
