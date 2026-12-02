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
import com.akshaykadam.pixelboard.patches.gboard.shared.isInvoke
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch

// Gboard 18.8.3: kun is NewS3Recognizer (o starts recognition, e holds its request), ktt the
// request (n: Rambler), abnj the microphone stream, iny the network recognizer that reads it.
private val startRecognition1883 =
    GboardMethodTarget("Lkun;", "o", listOf("Lktt;", "Lksl;", "Lktf;"), "V")
private const val START_LISTENING_1883 =
    "Liny;->p(Ljava/io/InputStream;ILkpp;Ljava/io/OutputStream;Ljava/io/OutputStream;)V"

internal val gboardRamblerRecordingPatch = bytecodePatch(
    description = "Save every Rambler recording while it is spoken.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val startMethod = findMutableMethodOrNull(startRecognition1883) ?: return@execute
        val instructions = startMethod.implementation?.instructions ?: return@execute
        val teeCall = RuntimeCallId.RAMBLER_RECORDINGS_TEE_MICROPHONE
        if (instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(teeCall).reference) }) {
            return@execute
        }
        val listenIndex = instructions.indexOfFirst {
            it.isInvoke("INVOKE_VIRTUAL_RANGE", START_LISTENING_1883, 11, 12, 13, 14, 15, 16)
        }
        if (listenIndex < 0) return@execute

        // v12 is the audio stream and v1 is this; v0 and v8 are dead until after the call. Only
        // the microphone of a Rambler session is saved: a replayed stream is not an abnj. The
        // stream kept in kun.n stays the raw abnj, so Gboard's own stop and close are unchanged.
        startMethod.addInstructions(
            listenIndex,
            """
            iget-object v0, v1, Lkun;->e:Lktt;
            iget-boolean v0, v0, Lktt;->n:Z
            instance-of v8, v12, Labnj;
            and-int/2addr v0, v8
            ${RuntimeCallEmitter.invoke(teeCall, "v12, v0")}
            move-result-object v12
            """.trimIndent(),
        )
    }
}
