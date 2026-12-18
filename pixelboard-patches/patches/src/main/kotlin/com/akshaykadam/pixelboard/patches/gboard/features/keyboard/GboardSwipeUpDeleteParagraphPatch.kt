package com.akshaykadam.pixelboard.patches.gboard.features.keyboard

import com.akshaykadam.pixelboard.patches.gboard.shared.addHelperMethodIfMissing
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrThrow
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1883_RELEASE
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.resourcePatch
import com.android.tools.smali.dexlib2.AccessFlags
import org.w3c.dom.Element

private const val DELETE_PARAGRAPH = -10199
private const val IME = "Lcom/google/android/libraries/inputmethod/ime/AbstractIme;"
private const val DELETE_HELPER = "pixelboardDeleteParagraph"
private const val SCRUB =
    "Lcom/google/android/libraries/inputmethod/motioneventhandler/scrubmove/ScrubMotionEventHandler;"

private val paragraphDeleteBytecodePatch = bytecodePatch(
    description = "Handle the swipe-up Delete action in text keyboards.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)
    execute {
        if (packageMetadata.versionName != GBOARD_1883_RELEASE) return@execute

        mutableClassDefBy(IME).addHelperMethodIfMissing(
            DELETE_HELPER, emptyList(), "V",
            AccessFlags.PROTECTED.value or AccessFlags.FINAL.value, 11,
            """
                iget-object v0, p0, $IME->G:Lpac;
                invoke-interface {v0}, Lpac;->j()V
                const/16 v1, 10000
                const/4 v2, 0x0
                invoke-interface {v0, v1, v1, v2}, Lpac;->gq(III)Lpgo;
                move-result-object v8
                if-eqz v8, :done
                iget-object v1, v8, Lpgo;->b:Ljava/lang/CharSequence;
                iget v2, v8, Lpgo;->c:I
                iget v3, v8, Lpgo;->d:I
                ${RuntimeCallEmitter.invoke(RuntimeCallId.PARAGRAPH_DELETE_RANGE, "v1, v2, v3")}
                move-result-object v8
                if-eqz v8, :done
                const/4 v9, 0x0
                aget v1, v8, v9
                const/4 v9, 0x1
                aget v2, v8, v9
                const-string v3, ""
                move-object v4, v3
                move-object v5, v3
                move-object v6, v3
                move-object v7, v3
                invoke-interface/range {v0 .. v7}, Lpac;->z(IILjava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;Ljava/lang/CharSequence;)V
                invoke-virtual {p0}, $IME->a()V
                :done
                return-void
            """,
        )

        for (type in listOf(
            "Lcom/google/android/apps/inputmethod/libs/latin5/LatinIme;",
            "Lcom/google/android/apps/inputmethod/libs/chinese/ime/AsyncChineseProcessorBasedIme;",
            "Lcom/google/android/apps/inputmethod/libs/handwriting/ime/HandwritingIme;",
        )) {
            val method = findMutableMethodOrThrow(type, "p", "Z", listOf("Lojj;"))
            val originalEntry = checkNotNull(method.implementation).instructions.first()
            method.addInstructionsWithLabels(
                0,
                """
                    invoke-virtual/range {p1 .. p1}, Lojj;->a()I
                    move-result v0
                    const/16 v1, $DELETE_PARAGRAPH
                    if-ne v0, v1, :original
                    invoke-virtual/range {p0 .. p0}, $IME->$DELETE_HELPER()V
                    const/4 v0, 0x1
                    return v0
                """.trimIndent(),
                ExternalLabel("original", originalEntry),
            )
        }

        val scrub = findMutableMethodOrThrow(SCRUB, "c", "Z", listOf("I", "F", "F"))
        val originalCheck = checkNotNull(scrub.implementation).instructions.first()
        scrub.addInstructionsWithLabels(
            0,
            """
                iget-object v0, p0, $SCRUB->f:Lqmp;
                iget v0, v0, Lqmp;->a:I
                const/16 v1, 67
                if-ne v0, v1, :original
                iget-object v0, p0, $SCRUB->h:Landroid/graphics/Rect;
                iget v0, v0, Landroid/graphics/Rect;->top:I
                int-to-float v0, v0
                sub-float/2addr v0, p3
                const/4 v1, 0x0
                cmpl-float v1, v0, v1
                if-lez v1, :original
                iget v1, p0, $SCRUB->j:F
                sub-float/2addr v1, p2
                cmpl-float v0, v0, v1
                if-lez v0, :original
                const/4 v0, 0x0
                return v0
            """.trimIndent(),
            ExternalLabel("original", originalCheck),
        )
    }
}

internal val gboardSwipeUpDeleteParagraphPatch = resourcePatch(
    description = "Show a native-style Delete paragraph prompt when swiping up on Delete.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(paragraphDeleteBytecodePatch)
    execute {
        if (packageMetadata.versionName != GBOARD_1883_RELEASE) return@execute
        val layouts = listOf("0efe", "0f01", "0f0d", "0f10", "0f16", "0f1f", "1050", "1241")
        for (layout in layouts) {
            document("res/xml/xml_0x7f17$layout.xml").use { xml ->
                val softkeys = xml.getElementsByTagName("softkey")
                for (index in 0 until softkeys.length) {
                    val key = softkeys.item(index) as Element
                    val actions = (0 until key.childNodes.length)
                        .mapNotNull { key.childNodes.item(it) as? Element }
                        .filter { it.tagName == "action" }
                    if (actions.none { it.getAttribute("type") == "PRESS" && it.getAttribute("keycode") == "DEL" }) {
                        continue
                    }
                    if (actions.any { it.getAttribute("type") == "SLIDE_UP" }) continue
                    if (!key.hasAttribute("popup_timing")) key.setAttribute("popup_timing", "ON_GESTURE")
                    if (!key.hasAttribute("slide_sensitivity")) key.setAttribute("slide_sensitivity", "LESS")
                    val action = xml.createElement("action").apply {
                        setAttribute("type", "SLIDE_UP")
                        setAttribute("keycode", DELETE_PARAGRAPH.toString())
                        setAttribute("popup_layout", "@layout/layout_0x7f0e064e")
                    }
                    key.appendChild(xml.createElement("if").apply {
                        setAttribute("language", "zh|zh-CN|zh-TW|zh-HK")
                        appendChild((action.cloneNode(false) as Element).apply {
                            setAttribute("popup_label", "删除整段")
                        })
                    })
                    key.appendChild(xml.createElement("else").apply {
                        action.setAttribute("popup_label", "Delete paragraph")
                        appendChild(action)
                    })
                }
            }
        }
    }
}
