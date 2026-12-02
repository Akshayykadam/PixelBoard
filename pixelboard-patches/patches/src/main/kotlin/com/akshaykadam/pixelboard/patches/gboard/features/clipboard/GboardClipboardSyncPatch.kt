package com.akshaykadam.pixelboard.patches.gboard.features.clipboard

import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_18610_RELEASE
import com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrNull
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isFieldReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference

private val clipboardOnStartInputViewTargets = listOf(
    GboardMethodTarget(
        classType = "Lfrc;",
        name = "ft",
        parameterTypes = listOf(
            "Lpev;",
            "Landroid/view/inputmethod/EditorInfo;",
            "Z",
            "Ljava/util/Map;",
            "Lohr;",
        ),
        returnType = "Z",
    ),
    GboardMethodTarget(
        classType = "Lfml;",
        name = "ft",
        parameterTypes = listOf(
            "Loyg;",
            "Landroid/view/inputmethod/EditorInfo;",
            "Z",
            "Ljava/util/Map;",
            "Lobf;",
        ),
        returnType = "Z",
    ),
)

internal val gboardClipboardSyncPatch = bytecodePatch(
    description = "Synchronize clipboard history on input view start and import newly published screenshots promptly.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        installScreenshotClipboardObserver()
        val method = clipboardOnStartInputViewTargets.firstNotNullOfOrNull { findMutableMethodOrNull(it) } ?: return@execute
        val implementation = method.implementation ?: return@execute
        val instructions = implementation.instructions
        val call = RuntimeCallId.CLIPBOARD_SYNC_RUNTIME_SYNC_ON_START_INPUT_VIEW
        if (instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) {
            return@execute
        }

        val igetFIndex = instructions.indexOfFirst { instruction ->
            instruction.isFieldReference("Lfrc;->f:Lfqx;") ||
                instruction.isFieldReference("Lfml;->f:Lfmg;") ||
                (instruction.opcode == Opcode.IGET_OBJECT &&
                    ((instruction as? ReferenceInstruction)?.reference as? FieldReference)?.name == "f")
        }
        if (igetFIndex == -1) return@execute

        val igetInstruction = instructions[igetFIndex]
        val handlerReg = if (igetInstruction is TwoRegisterInstruction) {
            "v${igetInstruction.registerA}"
        } else {
            "p4"
        }

        method.addInstructions(
            igetFIndex + 1,
            RuntimeCallEmitter.invoke(call, handlerReg)
        )
    }
}

private fun BytecodePatchContext.installScreenshotClipboardObserver() {
    val is18610 = packageMetadata.versionName == GBOARD_18610_RELEASE
    val handler = if (is18610) "Ljbn;" else "Lfok;"
    val importerOwner = if (is18610) "Lipj;" else "Lfch;"
    val stopReceiver = if (is18610) 5 else 4
    val importScratch = if (is18610) "v2" else "v1"
    val observerField = "$handler->p:Landroid/database/ContentObserver;"
    val contextField = "$handler->c:Landroid/content/Context;"
    val startMethod = findMutableMethodOrNull(GboardMethodTarget(handler, "q", listOf("Z"), "V")) ?: return
    val stopMethod = findMutableMethodOrNull(GboardMethodTarget(handler, "n", emptyList(), "V")) ?: return
    val importMethod = findMutableMethodOrNull(
        GboardMethodTarget(importerOwner, "call", emptyList(), "Ljava/lang/Object;"),
    ) ?: return

    val start = startMethod.implementation ?: return
    val stop = stopMethod.implementation ?: return
    val importer = importMethod.implementation ?: return
    if (start.registerCount != 8 || stop.registerCount != stopReceiver + 1 || importer.registerCount != 14) return

    val startIndex = start.instructions.indexOfFirst {
        it.isFieldReference(observerField) && it.opcode == Opcode.IPUT_OBJECT &&
            (it as? TwoRegisterInstruction)?.registerA == 7 && it.registerB == 6
    }
    val stopIndex = stop.instructions.indexOfFirst {
        it.isFieldReference(observerField) && it.opcode == Opcode.IPUT_OBJECT &&
            (it as? TwoRegisterInstruction)?.registerA == 1 && it.registerB == stopReceiver
    }
    val importIndex = importer.instructions.indexOfFirst {
        it.isFieldReference("$handler->q:Ljava/lang/String;") && it.opcode == Opcode.IPUT_OBJECT &&
            (it as? TwoRegisterInstruction)?.registerA == 13 && it.registerB == 0
    }
    if (startIndex < 0 || stopIndex < 0 || importIndex < 1) return
    val existingGuard = importer.instructions[importIndex - 1] as? BuilderOffsetInstruction ?: return
    if (existingGuard.opcode != Opcode.IF_NEZ) return
    val skipImport = importer.instructions.getOrNull(existingGuard.target.location.index) ?: return
    if (skipImport.opcode != Opcode.RETURN_OBJECT) return

    val startCall = RuntimeCallId.SCREENSHOT_CLIPBOARD_START_WATCHING
    if (start.instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(startCall).reference) }) return
    startMethod.addInstructions(
        startIndex + 1,
        """
            iget-object v2, p0, $contextField
            ${RuntimeCallEmitter.invoke(startCall, "v2, p1")}
        """.trimIndent(),
    )
    stopMethod.addInstructions(
        stopIndex + 1,
        RuntimeCallEmitter.invoke(RuntimeCallId.SCREENSHOT_CLIPBOARD_STOP_WATCHING, "v0"),
    )
    importMethod.addInstructionsWithLabels(
        importIndex,
        """
            iget-object $importScratch, v0, $contextField
            ${RuntimeCallEmitter.invoke(RuntimeCallId.SCREENSHOT_CLIPBOARD_SHOULD_IMPORT, "$importScratch, v4, p0")}
            move-result $importScratch
            if-eqz $importScratch, :pixelboard_skip_screenshot
        """.trimIndent(),
        ExternalLabel("pixelboard_skip_screenshot", skipImport),
    )
}
