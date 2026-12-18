package com.akshaykadam.pixelboard.patches.gboard.features.rambler

import com.akshaykadam.pixelboard.patches.gboard.shared.invokeRegisters
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.isReference
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private const val OF_SECONDS = "Lj\$/time/Duration;->ofSeconds(J)Lj\$/time/Duration;"
private const val TO_MINUTES = "Lj\$/time/Duration;->toMinutes()J"

/**
 * The session limit banner shows the cap in whole minutes, rounded down, so the 290 s cap
 * read "4-min limit". Round up instead by adding 59 s before Gboard converts it.
 */
internal val gboardRamblerLimitBannerPatch = bytecodePatch(
    description = "Show the Rambler session limit in minutes rounded up.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    execute {
        val isBanner = { m: Method ->
            val all = m.implementation?.instructions?.toList().orEmpty()
            all.any { it.isReference("onTimeoutApproaching: %s remaining") } &&
                all.any { it.isReference("agentic_dictation_session_limit_reminder") }
        }
        val owner = classDefByOrNull { c -> c.methods.any(isBanner) } ?: return@execute
        val method = mutableClassDefBy(owner).methods.first(isBanner)
        val ins = method.implementation!!.instructions.toList()
        // ofSeconds(seconds) whose Duration goes straight into toMinutes().
        val sites = ins.indices.filter { i ->
            val seconds = ins[i].invokeRegisters(OF_SECONDS) ?: return@filter false
            val duration = ins.getOrNull(i + 1)?.takeIf { it.isOpcode("MOVE_RESULT_OBJECT") }
            seconds.size == 2 && duration is OneRegisterInstruction &&
                ins.getOrNull(i + 2)?.invokeRegisters(TO_MINUTES) == listOf(duration.registerA)
        }
        val site = sites.singleOrNull() ?: return@execute
        val v = ins[site].invokeRegisters(OF_SECONDS)!!.first()
        if (v > 15) return@execute
        method.addInstructions(
            site,
            "long-to-int v$v, v$v\nadd-int/lit8 v$v, v$v, 0x3b\nint-to-long v$v, v$v",
        )
    }
}
