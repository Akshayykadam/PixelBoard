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

// Gboard 18.6.3: knt is NewS3Recognizer (l starts recognition), kmy its request (n: Rambler),
// aaqe the microphone stream, iho the network recognizer that reads it.
private val startRecognition1863 =
    GboardMethodTarget("Lknt;", "l", listOf("Lkmy;", "Lklw;", "Lkmq;"), "V")
private const val START_LISTENING_1863 =
    "Liho;->j(Ljava/io/InputStream;ILkje;Ljava/io/OutputStream;Ljava/io/OutputStream;)V"

internal val gboardRamblerRecordingPatch = bytecodePatch(
    description = "Save every Rambler recording while it is spoken.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val startMethod = findMutableMethodOrNull(startRecognition1863) ?: return@execute
        val instructions = startMethod.implementation?.instructions ?: return@execute
        val teeCall = RuntimeCallId.RAMBLER_RECORDINGS_TEE_MICROPHONE
        if (instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(teeCall).reference) }) {
            return@execute
        }
        val listenIndex = instructions.indexOfFirst {
            it.isInvoke("INVOKE_VIRTUAL_RANGE", START_LISTENING_1863, 11, 12, 13, 14, 15, 16)
        }
        if (listenIndex < 0) return@execute

        // v12 is the audio stream and v1 is this; v3 and v8 are free. Only the microphone of a
        // Rambler session is saved: a replayed stream is not an aaqe.
        startMethod.addInstructions(
            listenIndex,
            """
            iget-object v3, v1, Lknt;->d:Lkmy;
            iget-boolean v3, v3, Lkmy;->n:Z
            instance-of v8, v12, Laaqe;
            and-int/2addr v3, v8
            ${RuntimeCallEmitter.invoke(teeCall, "v12, v3")}
            move-result-object v12
            """.trimIndent(),
        )
    }
}
