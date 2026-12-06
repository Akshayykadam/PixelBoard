package com.akshaykadam.pixelboard.patches.gboard.features.clipboard

import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.MutableClass
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.akshaykadam.pixelboard.patches.shared.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val CLIPBOARD_KEYBOARD_TYPE =
    "Lcom/google/android/apps/inputmethod/libs/clipboard/ClipboardKeyboard;"

private const val CLEAR_UNPINNED_VECTOR_XML =
    """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="?android:attr/colorControlNormal">
    <path
        android:fillColor="@android:color/white"
        android:pathData="M16,11h-1V3c0,-1.1 -0.9,-2 -2,-2h-2C9.9,1 9,1.9 9,3v8H8c-2.76,0 -5,2.24 -5,5v7h18v-7C21,13.24 18.76,11 16,11zM11,3h2v8h-2V3zM19,21h-2v-3c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1v3h-2v-3c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1v3H9v-3c0,-0.55 -0.45,-1 -1,-1s-1,0.45 -1,1v3H5v-5c0,-1.65 1.35,-3 3,-3h8c1.65,0 3,1.35 3,3V21z" />
</vector>
"""

private const val CLEAR_ALL_VECTOR_XML =
    """<vector xmlns:android="http://schemas.android.com/apk/res/android"
    android:width="24dp"
    android:height="24dp"
    android:viewportWidth="24"
    android:viewportHeight="24"
    android:tint="?android:attr/colorControlNormal">
    <path
        android:fillColor="@android:color/white"
        android:pathData="M14.12,10.47L12,12.59L9.87,10.47L8.46,11.88L10.59,14L8.47,16.12L9.88,17.53L12,15.41L14.12,17.53L15.53,16.12L13.41,14L15.53,11.88L14.12,10.47zM15.5,4l-1,-1h-5l-1,1H5v2h14V4H15.5zM6,19c0,1.1 0.9,2 2,2h8c1.1,0 2,-0.9 2,-2V7H6v12zM8,9h8v10H8V9z" />
</vector>
"""

private val gboardClipboardClearResourcePatch = resourcePatch(
    description = "Bundle icon drawables for clipboard header clear actions.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)

    execute {
        val unpinnedFile = get("res/drawable/ic_pixelboard_clipboard_clear_unpinned.xml", false)
        unpinnedFile.parentFile?.mkdirs()
        unpinnedFile.writeText(CLEAR_UNPINNED_VECTOR_XML)

        val clearAllFile = get("res/drawable/ic_pixelboard_clipboard_clear_all.xml", false)
        clearAllFile.parentFile?.mkdirs()
        clearAllFile.writeText(CLEAR_ALL_VECTOR_XML)
    }
}

internal val gboardClipboardClearBytecodePatch = bytecodePatch(
    description = "Add icon-only Clear Unpinned and Clear All buttons to the clipboard header bar.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(
        gboardPatchesExtensionCarrierPatch,
        gboardClipboardClearResourcePatch,
    )

    execute {
        val keyboardClass = mutableClassDefByOrNull(CLIPBOARD_KEYBOARD_TYPE) ?: return@execute

        val activateMethod = keyboardClass.methods.firstOrNull { method ->
            method.name == "e" &&
                method.parameterTypes == listOf("Landroid/view/inputmethod/EditorInfo;", "Ljava/lang/Object;") &&
                method.returnType == "V"
        } ?: return@execute

        val setViewStateMethod = keyboardClass.methods.firstOrNull { method ->
            method.containsString("state are not defined in ClipboardStateType")
        } ?: return@execute

        val deleteItemsMethod = findDeleteItemsMethod(keyboardClass) ?: return@execute
        val adapterField = findAdapterField(keyboardClass, deleteItemsMethod) ?: return@execute
        val adapterClass = mutableClassDefByOrNull(adapterField.type) ?: return@execute
        val itemsField = adapterClass.fields.firstOrNull { field ->
            field.type == "Ljava/util/List;"
        } ?: return@execute
        val itemType = findItemType(keyboardClass, deleteItemsMethod) ?: return@execute
        val itemClass = mutableClassDefByOrNull(itemType) ?: return@execute
        val idField = itemClass.fields.firstOrNull { field ->
            field.type == "J"
        } ?: return@execute
        val isPinnedMethodName = findIsPinnedMethodName(keyboardClass, itemType) ?: return@execute
        val notifyDataSetChangedMethod = findNotifyDataSetChangedMethod(adapterClass) ?: return@execute
        val updateSectionHeadersMethod = adapterClass.methods.firstOrNull { method ->
            method.parameterTypes == listOf("Z") && method.returnType == "V"
        }
        val adapterKeyboardField = adapterClass.fields.firstOrNull { field ->
            field.type == CLIPBOARD_KEYBOARD_TYPE
        }

        val configSpec = listOf(
            adapterField.name,
            itemsField.name,
            idField.name,
            isPinnedMethodName,
            deleteItemsMethod.name,
            notifyDataSetChangedMethod.name,
        ).joinToString("|")

        hookClipboardStaticInit(keyboardClass, configSpec)
        hookClipboardActivate(activateMethod)
        hookClipboardViewState(setViewStateMethod)
        if (updateSectionHeadersMethod != null && adapterKeyboardField != null) {
            hookAdapterDataUpdated(updateSectionHeadersMethod, adapterClass.type, adapterKeyboardField.name)
        }
    }
}

private fun BytecodePatchContext.mutableClassDefByOrNull(type: String): MutableClass? =
    try {
        mutableClassDefBy(type)
    } catch (_: Throwable) {
        null
    }

private fun MutableMethod.containsString(needle: String): Boolean =
    implementation?.instructions?.any { instruction ->
        instruction.opcode == Opcode.CONST_STRING &&
            ((instruction as? ReferenceInstruction)?.reference as? StringReference)?.string == needle
    } == true

private fun findDeleteItemsMethod(keyboardClass: MutableClass): MutableMethod? =
    keyboardClass.methods.firstOrNull { method ->
        val instructions = method.implementation?.instructions ?: return@firstOrNull false
        method.parameterTypes == listOf("Landroid/util/SparseArray;", "Z") &&
            method.returnType == "V" &&
            instructions.any { instruction ->
                instruction.isOpcode("INVOKE_INTERFACE") &&
                    ((instruction as? ReferenceInstruction)?.reference as? MethodReference)?.let { ref ->
                        ref.name == "z" &&
                            ref.parameterTypes == listOf("Ljava/util/Collection;") &&
                            ref.returnType == "V"
                    } == true
            }
    }

private fun findAdapterField(keyboardClass: MutableClass, deleteMethod: MutableMethod): com.android.tools.smali.dexlib2.iface.Field? {
    val adapterFields = keyboardClass.fields.associateBy { it.name }
    val instructions = deleteMethod.implementation?.instructions ?: return null
    for (instruction in instructions) {
        if (!instruction.isOpcode("IGET_OBJECT")) continue
        val ref = (instruction as? ReferenceInstruction)?.reference as? FieldReference ?: continue
        if (ref.definingClass == keyboardClass.type) {
            val field = adapterFields[ref.name]
            if (field != null && !field.type.startsWith("Landroid/") && !field.type.startsWith("Ljava/")) {
                return field
            }
        }
    }
    return null
}

private fun findItemType(keyboardClass: MutableClass, deleteMethod: MutableMethod): String? {
    val firstCall = deleteMethod.implementation?.instructions?.firstOrNull { instruction ->
        instruction.isOpcode("INVOKE_STATIC") &&
            ((instruction as? ReferenceInstruction)?.reference as? MethodReference)?.let { ref ->
                ref.definingClass == keyboardClass.type &&
                    ref.parameterTypes == listOf("Landroid/util/SparseArray;") &&
                    ref.returnType == "Ljava/util/List;"
            } == true
    } as? ReferenceInstruction ?: return null

    val sparseValuesMethod = keyboardClass.methods.firstOrNull { method ->
        method.name == (firstCall.reference as MethodReference).name &&
            method.parameterTypes == listOf("Landroid/util/SparseArray;") &&
            method.returnType == "Ljava/util/List;"
    } ?: return null

    val checkCast = sparseValuesMethod.implementation?.instructions?.firstOrNull { instruction ->
        instruction.opcode == Opcode.CHECK_CAST
    } as? ReferenceInstruction ?: return null

    return (checkCast.reference as? TypeReference)?.type
}

private fun findIsPinnedMethodName(keyboardClass: MutableClass, itemType: String): String? {
    val togglePinMethod = keyboardClass.methods.firstOrNull { method ->
        val instructions = method.implementation?.instructions ?: return@firstOrNull false
        method.parameterTypes == listOf("Z") &&
            method.returnType == "V" &&
            instructions.any { it.isOpcode("CHECK_CAST") && ((it as? ReferenceInstruction)?.reference as? TypeReference)?.type == itemType }
    } ?: return null

    val pinCheckRef = togglePinMethod.implementation?.instructions?.firstOrNull { instruction ->
        instruction.isOpcode("INVOKE_VIRTUAL") &&
            ((instruction as? ReferenceInstruction)?.reference as? MethodReference)?.let { ref ->
                ref.definingClass == itemType &&
                    ref.parameterTypes.isEmpty() &&
                    ref.returnType == "Z"
            } == true
    } as? ReferenceInstruction ?: return null

    return (pinCheckRef.reference as? MethodReference)?.name
}

private fun BytecodePatchContext.findNotifyDataSetChangedMethod(adapterClass: MutableClass): MethodReference? {
    val superType = adapterClass.superclass ?: return null
    val adapterBaseClass = mutableClassDefByOrNull(superType) ?: return null
    for (method in adapterBaseClass.methods) {
        if (method.parameterTypes.isNotEmpty() || method.returnType != "V") continue
        val instructions = method.implementation?.instructions ?: continue
        if (instructions.size != 3) continue
        if (!instructions[0].isOpcode("IGET_OBJECT")) continue
        if (!instructions[1].isOpcode("INVOKE_VIRTUAL")) continue
        if (instructions[2].opcode != Opcode.RETURN_VOID) continue
        val invoked = (instructions[1] as? ReferenceInstruction)?.reference as? MethodReference ?: continue
        if (invoked.parameterTypes.isEmpty() && invoked.returnType == "V") {
            return method
        }
    }
    return null
}

private fun hookClipboardStaticInit(keyboardClass: MutableClass, configSpec: String) {
    val clinit = keyboardClass.methods.firstOrNull { it.name == "<clinit>" } ?: return
    val implementation = clinit.implementation ?: return
    val call = RuntimeCallId.CLIPBOARD_CLEAR_RUNTIME_CONFIGURE
    if (implementation.instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) {
        return
    }
    val escapedSpec = configSpec.replace("\\", "\\\\").replace("\"", "\\\"")
    clinit.insertBeforeReturnVoid(
        listOf(
            "const-string v0, \"$escapedSpec\"",
            RuntimeCallEmitter.invoke(call, "v0"),
        ),
    )
}

private fun hookClipboardActivate(activateMethod: MutableMethod) {
    val implementation = activateMethod.implementation ?: return
    val instructions = implementation.instructions
    val call = RuntimeCallId.CLIPBOARD_CLEAR_RUNTIME_ON_ACTIVATED
    if (instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) {
        return
    }

    // In ClipboardKeyboard.e(EditorInfo, Object), locate the second eW(...)Landroid/view/View;
    // where the preceding sget-object fetches header view type 'a', then capture move-result-object.
    var headerResultIndex = -1
    var headerReg = -1
    for (i in 1 until instructions.size - 1) {
        val invoke = instructions[i]
        if (!invoke.isOpcode("INVOKE_VIRTUAL")) continue
        val methodRef = (invoke as? ReferenceInstruction)?.reference as? MethodReference ?: continue
        if (methodRef.name != "eW" || methodRef.returnType != "Landroid/view/View;") continue
        val sget = instructions[i - 1]
        val fieldRef = (sget as? ReferenceInstruction)?.reference as? FieldReference ?: continue
        if (fieldRef.name != "a") continue
        val moveResult = instructions[i + 1]
        if (!moveResult.isOpcode("MOVE_RESULT_OBJECT")) continue
        headerReg = (moveResult as? OneRegisterInstruction)?.registerA ?: continue
        headerResultIndex = i + 1
        break
    }
    if (headerResultIndex < 0 || headerReg < 0 || headerReg > 15) return

    // Keyboard.e copies p0 -> v0 in its prologue; locate that local alias so invoke-static stays <= v15.
    val selfAlias = instructions.firstOrNull { instruction ->
        instruction.opcode == Opcode.MOVE_OBJECT_FROM16 &&
            (instruction as? TwoRegisterInstruction)?.registerA in 0..15
    } as? TwoRegisterInstruction
    val selfReg = selfAlias?.registerA?.let { "v$it" } ?: "p0"

    activateMethod.addInstructions(
        headerResultIndex + 1,
        RuntimeCallEmitter.invoke(call, "$selfReg, v$headerReg"),
    )
}

private fun hookClipboardViewState(setViewStateMethod: MutableMethod) {
    val implementation = setViewStateMethod.implementation ?: return
    val call = RuntimeCallId.CLIPBOARD_CLEAR_RUNTIME_ON_VIEW_STATE_CHANGED
    if (implementation.instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) {
        return
    }
    setViewStateMethod.addInstructions(
        0,
        RuntimeCallEmitter.invoke(call, "p0, p1"),
    )
}

private fun hookAdapterDataUpdated(
    updateHeadersMethod: MutableMethod,
    adapterType: String,
    keyboardFieldName: String,
) {
    val implementation = updateHeadersMethod.implementation ?: return
    if (implementation.registerCount < 1) return
    val call = RuntimeCallId.CLIPBOARD_CLEAR_RUNTIME_ON_DATA_UPDATED
    if (implementation.instructions.any { it.isMethodReference(RuntimeAbiCatalog.abi(call).reference) }) {
        return
    }
    updateHeadersMethod.insertBeforeReturnVoid(
        listOf(
            "iget-object v0, p0, $adapterType->$keyboardFieldName:$CLIPBOARD_KEYBOARD_TYPE",
            RuntimeCallEmitter.invoke(call, "v0"),
        ),
    )
}

private fun MutableMethod.insertBeforeReturnVoid(lines: List<String>) {
    val instructions = implementation?.instructions ?: return
    val returnIndices = instructions.indices.filter { instructions[it].opcode == Opcode.RETURN_VOID }.asReversed()
    for (returnIndex in returnIndices) {
        // Replacing return-void with the first injected instruction keeps any branch label
        // targeting return-void attached to the injected block's entry.
        replaceInstruction(returnIndex, lines.first())
        addInstructions(returnIndex + 1, (lines.drop(1) + "return-void").joinToString("\n"))
    }
}
