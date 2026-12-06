package com.akshaykadam.pixelboard.patches.gboard.shared

import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val SHARING_SEND_DIALOG_LOG = "Sharing link send dialog shown from %s"

internal val gboardSharePixelBoardApkPatch = bytecodePatch(
    description = "Redirect Gboard keyboard menu share action to direct PixelBoard APK sharing in release APK builds.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        if (!java.lang.Boolean.getBoolean("pixelboard.includeUpdater")) {
            return@execute
        }

        val shareClass = mutableClassDefByOrNull { classDef ->
            classDef.methods.any { method ->
                method.name == "run" &&
                    method.parameterTypes.isEmpty() &&
                    method.returnType == "V" &&
                    method.implementation?.instructions?.any { instruction ->
                        instruction.isReference(SHARING_SEND_DIALOG_LOG)
                    } == true
            }
        } ?: return@execute

        val runMethod = shareClass.methods.firstOrNull { method ->
            method.name == "run" &&
                method.parameterTypes.isEmpty() &&
                method.returnType == "V" &&
                method.implementation?.instructions?.any { instruction ->
                    instruction.isReference(SHARING_SEND_DIALOG_LOG)
                } == true
        } ?: return@execute

        val implementation = runMethod.implementation ?: return@execute
        if (implementation.registerCount < 1) return@execute
        val instructions = implementation.instructions
        if (instructions.any { it.isReference("sharePixelBoardApk") }) return@execute

        val contextGetter = instructions.firstNotNullOfOrNull { instruction ->
            if (instruction.opcode != Opcode.INVOKE_STATIC) return@firstNotNullOfOrNull null
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                ?: return@firstNotNullOfOrNull null
            if (ref.parameterTypes.isEmpty() && ref.returnType == "Landroid/content/Context;") {
                "${ref.definingClass}->${ref.name}()Landroid/content/Context;"
            } else {
                null
            }
        } ?: return@execute

        val firstInstruction = instructions.firstOrNull() ?: return@execute
        val runtimeCall = RuntimeCallEmitter.invoke(RuntimeCallId.SHARE_PIXELBOARD_APK, "v0")
        runMethod.addInstructionsWithLabels(
            0,
            """
                invoke-static {}, $contextGetter
                move-result-object v0
                if-eqz v0, :stock_share
                $runtimeCall
                return-void
            """.trimIndent(),
            ExternalLabel("stock_share", firstInstruction),
        )
    }
}
