package com.akshaykadam.pixelboard.patches.gboard.features.emoji

import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrNull
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isFieldReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.addInstruction
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private val emojiDataFileTarget = GboardMethodTarget(
    classType = "Lghz;",
    name = "d",
    parameterTypes = listOf("Z", "Ljava/util/Locale;", "Lgia;"),
    returnType = "Ljava/io/File;",
)

private val emojiSearchReadyTarget = GboardMethodTarget(
    classType = "Liyx;",
    name = "f",
    parameterTypes = emptyList(),
    returnType = "Z",
)

internal val gboardEmojiSearchFallbackPatch = bytecodePatch(
    description = "Use the bundled English emoji search dictionary when the active locale has no search data.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val dataMethod = findMutableMethodOrNull(emojiDataFileTarget) ?: return@execute
        val readyMethod = findMutableMethodOrNull(emojiSearchReadyTarget) ?: return@execute
        val dataImplementation = dataMethod.implementation ?: return@execute
        val readyImplementation = readyMethod.implementation ?: return@execute
        val dataInstructions = dataImplementation.instructions
        val readyInstructions = readyImplementation.instructions
        val call = RuntimeCallId.EMOJI_SEARCH_RUNTIME_BUNDLED_SEARCH_DATA
        if (dataInstructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) return@execute

        val failureLogIndex = dataInstructions.indexOfFirst {
            ((it as? ReferenceInstruction)?.reference as? StringReference)?.string ==
                "requested file: status=failed, locale=%s, type=%s"
        }
        val failureIndex = failureLogIndex - 1
        val logger = "Lghz;->l:Lnti;"
        val requestIndex = readyInstructions.indexOfFirst { it.isMethodReference(emojiDataFileTarget.reference) }
        val readyReturn = readyInstructions.getOrNull(requestIndex + 1)
        if (dataImplementation.registerCount != 13 ||
            dataInstructions.getOrNull(failureIndex)?.isFieldReference(logger) != true ||
            readyImplementation.registerCount != 5 || requestIndex < 0 || readyReturn?.opcode != Opcode.RETURN
        ) return@execute

        // Only the search dictionary falls back. Shortcut dictionaries keep their native lookup.
        dataMethod.replaceInstruction(failureIndex, "sget-object v0, Lgia;->a:Lgia;")
        dataMethod.addInstruction(failureIndex + 1, "iget-object p0, p0, $logger")
        val stockFailure = dataImplementation.instructions[failureIndex + 1]
        dataMethod.addInstructionsWithLabels(
            failureIndex + 1,
            """
                if-ne p3, v0, :missing_data
                iget-object v0, p0, Lghz;->e:Landroid/app/Application;
                ${RuntimeCallEmitter.invoke(call, "v0")}
                move-result-object v1
                if-eqz v1, :missing_data
                return-object v1
            """.trimIndent(),
            ExternalLabel("missing_data", stockFailure),
        )

        // The picker must count the file returned by the fallback as ready for search.
        readyMethod.addInstructionsWithLabels(
            requestIndex + 1,
            """
                move-result-object v2
                if-eqz v2, :return_ready
                const/4 v1, 0x1
            """.trimIndent(),
            ExternalLabel("return_ready", readyReturn),
        )
    }
}
