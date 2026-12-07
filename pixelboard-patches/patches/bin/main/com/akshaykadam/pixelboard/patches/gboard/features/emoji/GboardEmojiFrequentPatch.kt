/**
 * PixelBoard - Gboard Enhancement Mod
 *
 * Maintained and customized by Akshay Kadam (@Akshayykadam)
 * Repository: https://github.com/Akshayykadam/PixelBoard
 * Licensed under the GNU General Public License v3.0 (GPLv3)
 */
package com.akshaykadam.pixelboard.patches.gboard.features.emoji

import com.akshaykadam.pixelboard.patches.gboard.shared.findMethodByStringConstants
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val RECENT_EMOJI_SHARES_SQL =
    "SELECT emoji, MAX(last_event_millis) as last_shared_timestamp " +
        "FROM emoji_shares GROUP BY emoji ORDER BY last_shared_timestamp DESC LIMIT ?"
private const val RECENT_EMOJI_ERROR_MSG = "Failed to get recent emoji"

internal val gboardEmojiFrequentPatch = bytecodePatch(
    description = "Restore Frequently Used Emojis sorting for EmojiSharesHistory in Gboard 18.8.3+.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val sharesHistoryQueryMethod = findMethodByStringConstants(
            RECENT_EMOJI_SHARES_SQL,
            RECENT_EMOJI_ERROR_MSG,
        ) ?: return@execute
        sharesHistoryQueryMethod.hookFrequentEmojiSorting()

        val sharesHistoryClass = sharesHistoryQueryMethod.definingClass
        val recentProviderClass = mutableClassDefByOrNull { classDef ->
            classDef.methods.any { method ->
                method.returnType == "Ljava/lang/String;" && method.parameterTypes.isEmpty()
            } && classDef.methods.any { method ->
                method.name == "f" &&
                    method.parameterTypes == listOf("Ljava/lang/String;") &&
                    method.returnType == "V"
            } && classDef.methods.any { method ->
                method.implementation?.instructions?.any { instruction ->
                    val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
                    ref != null && ref.definingClass == sharesHistoryClass &&
                        ref.parameterTypes == listOf("J")
                } == true
            }
        }
        recentProviderClass?.methods?.firstOrNull { method ->
            method.name == "d" &&
                method.parameterTypes.isEmpty() &&
                method.returnType == "Ljava/lang/String;"
        }?.hookFrequentEmojiTitle()
    }
}

private fun MutableMethod.hookFrequentEmojiTitle() {
    val instructions = implementation?.instructions ?: return
    val call = RuntimeCallId.EMOJI_RUNTIME_RESOLVE_CATEGORY_TITLE
    val callRef = RuntimeAbiCatalog.abi(call).reference
    if (instructions.any { it.isMethodReference(callRef) }) {
        return
    }
    val returnIdx = instructions.indexOfLast { it.isOpcode("RETURN_OBJECT") }
    if (returnIdx < 0) return
    val returnReg = (instructions[returnIdx] as? OneRegisterInstruction)?.registerA ?: return
    if (returnReg >= 16) return
    addInstructions(
        returnIdx,
        """
            ${RuntimeCallEmitter.invoke(call, "v$returnReg")}
            move-result-object v$returnReg
        """.trimIndent(),
    )
}

private fun MutableMethod.hookFrequentEmojiSorting() {
    val instructions = implementation?.instructions ?: return
    val cacheCall = RuntimeCallId.EMOJI_RUNTIME_RESOLVE_USE_CACHE
    val queryCall = RuntimeCallId.EMOJI_RUNTIME_RESOLVE_SHARES_QUERY
    val cacheRef = RuntimeAbiCatalog.abi(cacheCall).reference
    val queryRef = RuntimeAbiCatalog.abi(queryCall).reference
    if (instructions.any { it.isMethodReference(cacheRef) || it.isMethodReference(queryRef) }) {
        return
    }

    val sqlIdx = instructions.indexOfFirst { instruction ->
        ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string ==
            RECENT_EMOJI_SHARES_SQL
    }
    if (sqlIdx < 0) return

    val sqlReg = (instructions[sqlIdx] as? OneRegisterInstruction)?.registerA ?: return
    if (sqlReg >= 16) return

    val ifEqzIdx = (sqlIdx - 1 downTo 1).firstOrNull { index ->
        instructions[index].isOpcode("IF_EQZ") && instructions[index - 1].isOpcode("MOVE_RESULT")
    } ?: return

    val cacheHitReg = (instructions[ifEqzIdx - 1] as? OneRegisterInstruction)?.registerA ?: return
    if (cacheHitReg >= 16) return

    // Patch from highest index to lowest so earlier indices stay valid.
    addInstructions(
        sqlIdx + 1,
        """
            ${RuntimeCallEmitter.invoke(queryCall, "v$sqlReg")}
            move-result-object v$sqlReg
        """.trimIndent(),
    )
    addInstructions(
        ifEqzIdx,
        """
            ${RuntimeCallEmitter.invoke(cacheCall, "v$cacheHitReg")}
            move-result v$cacheHitReg
        """.trimIndent(),
    )
}
