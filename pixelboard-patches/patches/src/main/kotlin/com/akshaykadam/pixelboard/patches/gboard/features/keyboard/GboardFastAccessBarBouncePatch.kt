package com.akshaykadam.pixelboard.patches.gboard.features.keyboard

import com.akshaykadam.pixelboard.patches.gboard.shared.addHelperMethodIfMissing
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrThrow
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1883_RELEASE
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstruction
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction

private const val MANAGER = "Lokc;"
private const val WRAPPER = "Loki;"
private const val PEER = "Ljlh;"
private const val RECYCLER = "Lcom/google/android/libraries/inputmethod/recyclerview/BindingRecyclerView;"
private const val DEACTIVATE = "pixelboardDeactivateEmojiRow"
private const val SEED = "pixelboardSeedEmojiRow"

internal val gboardFastAccessBarBouncePatch = bytecodePatch(
    description = "Keep the Fast Access Emoji Row from changing IME height after opening.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)
    execute {
        if (packageMetadata.versionName != GBOARD_1883_RELEASE) return@execute

        val manager = mutableClassDefBy(MANAGER)
        manager.addHelperMethodIfMissing(
            DEACTIVATE, listOf(WRAPPER), "V", AccessFlags.PRIVATE.value, 5,
            """
                iget-object v0, p1, $WRAPPER->f:Ljava/lang/Class;
                ${RuntimeCallEmitter.invoke(RuntimeCallId.FAST_ACCESS_BAR_IS_EXTENSION_CLASS, "v0")}
                move-result v0
                if-eqz v0, :normal
                iget-boolean v1, p0, $MANAGER->s:Z
                const/4 v0, 0x1
                iput-boolean v0, p0, $MANAGER->s:Z
                invoke-virtual {p1}, $WRAPPER->S()V
                iput-boolean v1, p0, $MANAGER->s:Z
                return-void
                :normal
                invoke-virtual {p1}, $WRAPPER->S()V
                return-void
                move-exception v2
                iput-boolean v1, p0, $MANAGER->s:Z
                throw v2
            """,
        )
        val implementation = checkNotNull(manager.methods.single { it.name == DEACTIVATE }.implementation)
        implementation.addCatch(
            implementation.newLabelForIndex(7),
            implementation.newLabelForIndex(8),
            implementation.newLabelForIndex(12),
        )
        for (name in listOf("j", "n")) {
            val method = findMutableMethodOrThrow(MANAGER, name, "V", emptyList())
            val index = method.referenceIndex("$WRAPPER->S()V")
            val methodBody = checkNotNull(method.implementation)
            val call = methodBody.instructions[index] as FiveRegisterInstruction
            val receiver = methodBody.registerCount - 1
            method.replaceInstruction(index, "invoke-direct {v$receiver, v${call.registerC}}, $MANAGER->$DEACTIVATE($WRAPPER)V")
        }

        findMutableMethodOrThrow("Ljkw;", "G", "V", listOf("Landroid/view/View;")).addInstructions(
            0,
            "invoke-virtual/range {p0 .. p0}, Ljkw;->H()V\nreturn-void",
        )

        val deactivate = findMutableMethodOrThrow(PEER, "h", "V", emptyList())
        val detach = checkNotNull(deactivate.implementation).instructions.withIndex().single { (_, instruction) ->
            val reference = (instruction as? ReferenceInstruction)?.reference?.toString().orEmpty()
            reference.startsWith("Landroid/support/v7/widget/RecyclerView;->af(") && reference.endsWith(")V")
        }
        deactivate.replaceInstruction(detach.index, "nop")

        mutableClassDefBy(PEER).addHelperMethodIfMissing(
            SEED, listOf("Ljava/util/List;"), "V", AccessFlags.PRIVATE.value, 4,
            """
                iget-object v0, p0, $PEER->d:$RECYCLER
                invoke-virtual {v0}, $RECYCLER->a()Lreh;
                move-result-object v0
                if-nez v0, :done
                iget-object v0, p0, $PEER->k:Lwyx;
                ${RuntimeCallEmitter.invoke(RuntimeCallId.FAST_ACCESS_BAR_SELECT_COLD_START_SEED, "v0, p1")}
                move-result-object v0
                if-eqz v0, :done
                invoke-virtual {p0, v0}, $PEER->j(Ljava/util/List;)V
                :done
                return-void
            """,
        )
        val activate = findMutableMethodOrThrow(
            PEER, "g", "V", listOf("Landroid/view/inputmethod/EditorInfo;", "Ljava/lang/Object;"),
        )
        val defaults = activate.referenceIndex("Ljko;->b(Ljava/lang/String;)Lwyx;")
        val instructions = checkNotNull(activate.implementation).instructions
        val defaultList = (instructions[defaults + 1] as OneRegisterInstruction).registerA
        // The prologue copies the receiver to v0 since this method has more than 16 registers.
        activate.addInstruction(defaults + 2, "invoke-direct {v0, v$defaultList}, $PEER->$SEED(Ljava/util/List;)V")
    }
}

private fun MutableMethod.referenceIndex(descriptor: String): Int =
    checkNotNull(implementation).instructions.withIndex().single { (_, instruction) ->
        (instruction as? ReferenceInstruction)?.reference?.toString() == descriptor
    }.index
