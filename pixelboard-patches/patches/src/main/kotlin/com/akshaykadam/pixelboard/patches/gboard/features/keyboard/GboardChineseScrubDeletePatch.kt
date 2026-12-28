package com.akshaykadam.pixelboard.patches.gboard.features.keyboard

import com.akshaykadam.pixelboard.patches.gboard.shared.addFieldIfMissing
import com.akshaykadam.pixelboard.patches.gboard.shared.addHelperMethodIfMissing
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrThrow
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1883_RELEASE
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.addInstruction
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.resourcePatch
import com.android.tools.smali.dexlib2.AccessFlags
import org.w3c.dom.Element

private const val CHINESE_IME =
    "Lcom/google/android/apps/inputmethod/libs/chinese/ime/AsyncChineseProcessorBasedIme;"
private const val ABSTRACT_IME = "Lcom/google/android/libraries/inputmethod/ime/AbstractIme;"
private const val ASYNC_IME = "Lcom/google/android/libraries/inputmethod/ime/async/AbstractAsyncIme;"
private const val SCRUB_HANDLER = "Lpcm;"
private const val HANDLER_FIELD = "pixelboardScrubDelete"
private const val IS_COMPOSING = "pixelboardIsComposingForScrub"
private const val HANDLE_SCRUB = "pixelboardHandleScrubDelete"
private const val RESET_SCRUB = "pixelboardResetScrubDelete"

private val chineseScrubDeleteBytecodePatch = bytecodePatch(
    description = "Use native swipe-left scrub deletion on Chinese Pinyin keyboards.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    execute {
        // The delegate, event and scrub-handler bindings below are specific to this build.
        if (packageMetadata.versionName != GBOARD_1883_RELEASE) return@execute
        val handleEvent = findMutableMethodOrThrow(CHINESE_IME, "p", "Z", listOf("Lojj;"))
        val originalEntry = checkNotNull(handleEvent.implementation).instructions.first()
        val ime = mutableClassDefBy(CHINESE_IME)
        val asyncIme = mutableClassDefBy(ASYNC_IME)
        check(asyncIme.fields.any { it.name == "e" && it.type == "Z" })
        ime.addFieldIfMissing(HANDLER_FIELD, SCRUB_HANDLER, AccessFlags.PRIVATE.value)
        ime.addHelperMethodIfMissing(
            RESET_SCRUB, emptyList(), "V", AccessFlags.PRIVATE.value, 2,
            """
                const/4 v0, 0x0
                iput-object v0, p0, $CHINESE_IME->$HANDLER_FIELD:$SCRUB_HANDLER
                return-void
            """,
        )
        findMutableMethodOrThrow(
            CHINESE_IME, "fK", "V", listOf("Landroid/view/inputmethod/EditorInfo;", "Z", "Lqge;"),
        ).addInstruction(0, "invoke-direct/range {p0 .. p0}, $CHINESE_IME->$RESET_SCRUB()V")
        asyncIme.addHelperMethodIfMissing(
            IS_COMPOSING, emptyList(), "Z",
            AccessFlags.PUBLIC.value or AccessFlags.FINAL.value, 2,
            """
                iget-boolean v0, p0, $ASYNC_IME->e:Z
                return v0
            """,
        )
        ime.addHelperMethodIfMissing(
            HANDLE_SCRUB, listOf("Lojj;"), "Z", AccessFlags.PRIVATE.value, 11,
            """
                invoke-virtual {p1}, Lojj;->a()I
                move-result v0
                const/16 v1, -10050
                if-eq v0, v1, :start
                const/16 v1, -10051
                if-eq v0, v1, :step
                const/16 v1, -10052
                if-eq v0, v1, :step
                const/16 v1, -10063
                if-ne v0, v1, :pass
                iget-object v2, p0, $CHINESE_IME->$HANDLER_FIELD:$SCRUB_HANDLER
                if-eqz v2, :pass
                const/4 v3, 0x0
                iput-object v3, p0, $CHINESE_IME->$HANDLER_FIELD:$SCRUB_HANDLER
                invoke-virtual {v2, v3}, $SCRUB_HANDLER->e(I)V
                invoke-virtual {v2}, $SCRUB_HANDLER->b()V
                goto :consume

                :start
                invoke-virtual {p0}, $ASYNC_IME->$IS_COMPOSING()Z
                move-result v2
                if-nez v2, :pass
                iget-object v2, p0, $ABSTRACT_IME->G:Lpac;
                new-instance v3, $SCRUB_HANDLER
                const/4 v4, 0x0
                invoke-direct {v3, v2, v4}, $SCRUB_HANDLER-><init>(Lpac;Z)V
                iput-object v3, p0, $CHINESE_IME->$HANDLER_FIELD:$SCRUB_HANDLER
                invoke-static {v4}, Ljava/lang/Integer;->valueOf(I)Ljava/lang/Integer;
                move-result-object v4
                new-instance v2, Lbmt;
                invoke-direct {v2, v4, v4}, Lbmt;-><init>(Ljava/lang/Object;Ljava/lang/Object;)V
                invoke-virtual {v3, v2}, $SCRUB_HANDLER->d(Lbmt;)V

                :step
                iget-object v2, p0, $CHINESE_IME->$HANDLER_FIELD:$SCRUB_HANDLER
                if-eqz v2, :pass
                const-class v3, Ljava/lang/Integer;
                invoke-virtual {p1, v3, v0}, Lojj;->h(Ljava/lang/Class;I)Ljava/lang/Object;
                move-result-object v3
                check-cast v3, Ljava/lang/Integer;
                const/4 v4, 0x0
                if-eqz v3, :check_finish
                invoke-virtual {v3}, Ljava/lang/Integer;->intValue()I
                move-result v4
                :check_finish
                const/16 v1, -10052
                if-eq v0, v1, :finish
                invoke-virtual {v2, v4}, $SCRUB_HANDLER->e(I)V
                goto :consume

                :finish
                const/4 v3, 0x0
                iput-object v3, p0, $CHINESE_IME->$HANDLER_FIELD:$SCRUB_HANDLER
                invoke-virtual {v2, v4}, $SCRUB_HANDLER->a(I)Ljava/lang/CharSequence;
                move-result-object v3
                invoke-static {v3}, Landroid/text/TextUtils;->isEmpty(Ljava/lang/CharSequence;)Z
                move-result v4
                if-nez v4, :consume
                iget-object v0, p0, $ABSTRACT_IME->G:Lpac;
                const/4 v1, 0x0
                const/4 v2, 0x0
                const-string v3, ""
                move-object v4, v3
                move-object v5, v3
                move-object v6, v3
                move-object v7, v3
                invoke-interface/range {v0 .. v7}, Lpac;->z(IILjava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;)V
                invoke-virtual {p0}, $CHINESE_IME->a()V
                :consume
                const/4 v0, 0x1
                return v0
                :pass
                const/4 v0, 0x0
                return v0
            """,
        )
        handleEvent.addInstructionsWithLabels(
            0,
            """
                invoke-direct/range {p0 .. p1}, $CHINESE_IME->$HANDLE_SCRUB(Lojj;)Z
                move-result v0
                if-eqz v0, :original
                return v0
            """.trimIndent(),
            ExternalLabel("original", originalEntry),
        )
    }
}

internal val gboardChineseScrubDeletePatch = resourcePatch(
    description = "Restore the scrub-delete motion handler in Chinese Pinyin layouts.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(chineseScrubDeleteBytecodePatch)
    execute {
        if (packageMetadata.versionName != GBOARD_1883_RELEASE) return@execute
        val layouts = listOf("4c8", "7f7", "7f8", "907")
        for (layout in layouts) {
            document("res/xml/xml_0x7f170$layout.xml").use { xml ->
                val views = xml.getElementsByTagName("view")
                val body = (0 until views.length).map { views.item(it) as Element }.single {
                    it.getAttribute("type") == "body" && it.getAttribute("override") == "motion_event_handler"
                }
                val handler = xml.createElement("motion_event_handler").apply {
                    setAttribute("class", ".motioneventhandler.scrubmove.ScrubDeleteMotionEventHandler")
                    setAttribute("preference_key", "@string/string_0x7f140969")
                    setAttribute("reverse_preference", "false")
                }
                val anchor = body.getElementsByTagName("motion_event_handler").item(0)
                if (layout == "4c8") {
                    body.insertBefore(handler, anchor)
                } else {
                    val pinyinOnly = xml.createElement("if").apply {
                        setAttribute("language", "zh-CN")
                        appendChild(handler)
                    }
                    body.insertBefore(pinyinOnly, anchor)
                }
            }
        }
    }
}
