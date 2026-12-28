package com.akshaykadam.pixelboard.patches.gboard.features.rambler

import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrThrow
import com.akshaykadam.pixelboard.patches.gboard.shared.isFieldReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isInvoke
import com.akshaykadam.pixelboard.patches.gboard.shared.isRegisterOperation
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_18610_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1883_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1884_RELEASE
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch

private val editsPrompt = GboardMethodTarget("Lisp;", "a", listOf("I", "Ljava/lang/Runnable;"), "V")
private val editsPromptLimit = GboardMethodTarget(
    "Lirs;", "apply", listOf("Ljava/lang/Object;"), "Ljava/lang/Object;",
)

internal val gboardRamblerEditsPromptPatch = bytecodePatch(
    description = "Enable Rambler’s stock Edits prompt in supported Gboard versions.",
) {
    execute {
        if (packageMetadata.versionName == GBOARD_1884_RELEASE) {
            val prompt = findMutableMethodOrThrow(GboardMethodTarget("Lfje;", "a", listOf("I", "Ljava/lang/Runnable;"), "V"))
            val limit = findMutableMethodOrThrow(GboardMethodTarget(
                "Lfhy;", "apply", listOf("Ljava/lang/Object;"), "Ljava/lang/Object;",
            ))
            val versionResult = prompt.findEditsFlagResult(
                "Lndh;->am:Lomj;", "intValue()I", "MOVE_RESULT", 8, "Lomj;",
            )
            val limitResult = limit.findEditsFlagResult(
                "Lndh;->an:Lomj;", "longValue()J", "MOVE_RESULT_WIDE", 9, "Lomj;",
            )
            prompt.allowShortDrafts("Lpfj;", "Lpgr;")
            prompt.enablePromptVersion(versionResult)
            limit.allowPromptImpressions(limitResult)
            return@execute
        }
        if (packageMetadata.versionName == GBOARD_1883_RELEASE) {
            val prompt = findMutableMethodOrThrow(GboardMethodTarget("Lfjc;", "a", listOf("I", "Ljava/lang/Runnable;"), "V"))
            val limit = findMutableMethodOrThrow(GboardMethodTarget(
                "Lfhw;", "apply", listOf("Ljava/lang/Object;"), "Ljava/lang/Object;",
            ))
            val versionResult = prompt.findEditsFlagResult(
                "Lndf;->am:Lomh;", "intValue()I", "MOVE_RESULT", 8, "Lomh;",
            )
            val limitResult = limit.findEditsFlagResult(
                "Lndf;->an:Lomh;", "longValue()J", "MOVE_RESULT_WIDE", 9, "Lomh;",
            )
            prompt.allowShortDrafts("Lpfg;", "Lpgo;")
            prompt.enablePromptVersion(versionResult)
            limit.allowPromptImpressions(limitResult)
            return@execute
        }
        if (packageMetadata.versionName != GBOARD_18610_RELEASE) return@execute

        val prompt = findMutableMethodOrThrow(editsPrompt)
        val limit = findMutableMethodOrThrow(editsPromptLimit)
        val versionResult = prompt.findEditsFlagResult(
            "Lqhr;->al:Lrqg;", "intValue()I", "MOVE_RESULT", 8,
        )
        val limitResult = limit.findEditsFlagResult(
            "Lqhr;->am:Lrqg;", "longValue()J", "MOVE_RESULT_WIDE", 9,
        )

        prompt.allowShortDrafts()
        prompt.enablePromptVersion(versionResult)
        limit.allowPromptImpressions(limitResult)
    }
}

private fun MutableMethod.enablePromptVersion(versionResult: Int) {
    // Use version 2 so users updating from earlier builds get a fresh 5-impression counter.
    addInstructions(
        versionResult + 1,
        """
            const/4 v1, 0x2
            invoke-static {v0, v1}, Ljava/lang/Math;->max(II)I
            move-result v0
        """.trimIndent(),
    )
}

private fun MutableMethod.allowPromptImpressions(limitResult: Int) {
    // Allow up to 5 impressions instead of forcing the prompt to show forever.
    val resultIndex = limitResult + 3
    check(implementation!!.instructions[resultIndex].isInvoke(
        "INVOKE_STATIC", "Ljava/lang/Boolean;->valueOf(Z)Ljava/lang/Boolean;", 7,
    )) { "Could not identify Rambler Edits impression result" }
    addInstructions(
        limitResult + 1,
        """
            const-wide/16 v2, 0x5
            invoke-static {v0, v1, v2, v3}, Ljava/lang/Math;->max(JJ)J
            move-result-wide v0
        """.trimIndent(),
    )
}

private fun MutableMethod.allowShortDrafts(contextProvider: String = "Lsji;", editorContext: String = "Lskr;") {
    val instructions = checkNotNull(implementation).instructions
    val contextRead = instructions.indices.single { index ->
        instructions[index].isInvoke("INVOKE_INTERFACE", "${contextProvider}->m(III)$editorContext", 2, 3, 3, 4) &&
            instructions[index + 1].isRegisterOperation("MOVE_RESULT_OBJECT", 2) &&
            instructions[index + 2].isRegisterOperation("IF_EQZ", 2)
    }
    val contextCheck = (contextRead + 3 until instructions.lastIndex).single { index ->
        instructions[index - 1].isRegisterOperation("ADD_INT_2ADDR", 3, 2) &&
            instructions[index].isRegisterOperation("IF_GT", 3, 1) &&
            instructions[index + 1].isInvoke("INVOKE_INTERFACE", "Ljava/lang/Runnable;->run()V", 7)
    }
    // The surrounding text includes the selection. Keep Gboard's null-context fallback.
    addInstructionsWithLabels(
        contextRead + 2,
        """
            const/4 v1, 0x0
            if-eqz v2, :missing_context
            iget-object v3, v2, ${editorContext}->b:Ljava/lang/CharSequence;
            invoke-interface {v3}, Ljava/lang/CharSequence;->length()I
            move-result v3
            goto :compare_length
        """.trimIndent(),
        ExternalLabel("missing_context", instructions[contextRead + 2]),
        ExternalLabel("compare_length", instructions[contextCheck]),
    )
}

private fun MutableMethod.findEditsFlagResult(
    flagField: String,
    unboxMethod: String,
    moveResultOpcode: String,
    registerCount: Int,
    flagType: String = "Lrqg;",
): Int {
    val body = checkNotNull(implementation)
    check(body.registerCount == registerCount) { "Unexpected Rambler Edits register count in $definingClass->$name" }
    val instructions = body.instructions
    val loadIndex = (0 until instructions.size - 6).singleOrNull { index ->
        instructions[index].isRegisterOperation("SGET_OBJECT", 0) &&
            instructions[index].isFieldReference(flagField) &&
            instructions[index + 1].isInvoke("INVOKE_INTERFACE", "${flagType}->g()Ljava/lang/Object;", 0) &&
            instructions[index + 4].isInvoke("INVOKE_VIRTUAL", "Ljava/lang/Long;->$unboxMethod", 0) &&
            instructions[index + 5].isRegisterOperation(moveResultOpcode, 0) &&
            if (moveResultOpcode == "MOVE_RESULT") {
                instructions[index + 6].isRegisterOperation("IGET_BOOLEAN", 1, 5) &&
                    instructions[index + 6].isFieldReference("${definingClass}->g:Z")
            } else {
                instructions[index + 6].isRegisterOperation("CMP_LONG", 7, 7, 0)
            }
    } ?: error("Could not identify Rambler Edits flag read for $flagField")
    return loadIndex + 5
}
