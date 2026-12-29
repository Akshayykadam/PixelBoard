package com.akshaykadam.pixelboard.patches.gboard.features.ocr

import com.akshaykadam.pixelboard.patches.gboard.shared.addHelperMethodIfMissing
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.hasStringConstants
import com.akshaykadam.pixelboard.patches.gboard.shared.invokeRegisters
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.BytecodePatchContext
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.MutableClass
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.ResourcePatchContext
import com.akshaykadam.pixelboard.patches.shared.addInstructions
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.akshaykadam.pixelboard.patches.shared.replaceInstruction
import com.akshaykadam.pixelboard.patches.shared.resourcePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference

private const val DUPLICATE_TASK_EXCEPTION_MSG =
    "DuplicateTaskCompletionException can only be created from completed Task."
private const val VISION_TEXT_PROCESSOR_TAG =
    "com/google/android/apps/inputmethod/libs/search/ocr/VisionTextProcessor"
private const val OCR_CAPTURE_EXTENSION_TAG =
    "com/google/android/apps/inputmethod/libs/search/ocr/OcrCaptureExtension"
private const val OCR_CAPTURE_KEYBOARD_PEER_TAG =
    "com/google/android/apps/inputmethod/libs/search/ocr/OcrCaptureKeyboardPeer"
private const val FAIL_TO_GET_RECOGNIZER_MSG = "Fail to get TextRecognizer."
private const val PLAY_SERVICES_MLKIT_TAG = "play-services-mlkit-text-recognition"
private const val LAST_FRAME_UNINITIALIZED_MSG = "The last frame bitmap isn't initialized."

private const val DESUGARED_OPTIONAL_TYPE = "Lj$/util/Optional;"
private const val CONTEXT_TYPE = "Landroid/content/Context;"
private const val IME_DEF_TYPE = "Lcom/google/android/libraries/inputmethod/metadata/ImeDef;"
private const val EDITOR_INFO_TYPE = "Landroid/view/inputmethod/EditorInfo;"
private const val TEXT_RECOGNIZER_INTERFACE = "Lcom/google/mlkit/vision/text/TextRecognizer;"
private const val WRAP_RECOGNIZER_HELPER_NAME = "pixelboardWrapOcrRecognizer"

private val TEXT_CTOR_PARAMS = listOf("Ljava/util/List;")
private val ELEMENT_CTOR_PARAMS = listOf(
    "Ljava/lang/String;",
    "Landroid/graphics/Rect;",
    "Ljava/util/List;",
    "Ljava/lang/String;",
)
private val BLOCK_CTOR_PARAMS = ELEMENT_CTOR_PARAMS + "Ljava/util/List;"
private val LINE_CTOR_PARAMS = BLOCK_CTOR_PARAMS + "F"

private val ONNX_NATIVE_LIBRARIES = listOf(
    "libonnxruntime.so",
    "libonnxruntime4j_jni.so",
)

private object OcrResourceLoader

internal data class OcrModelClasses(
    val taskImplType: String,
    val textType: String,
    val blockType: String,
    val lineType: String,
    val elementType: String,
)

internal val gboardMultilingualOcrBytecodePatch = bytecodePatch(
    description = "Hook Gboard OCR recognizer creation, lifecycle, and capture pipeline for multilingual OCR.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        applyMultilingualOcrHooks(this)
    }
}

internal val gboardMultilingualOcrResourcePatch = resourcePatch(
    description = "Bundle ONNX Runtime arm64-v8a native libraries for offline PP-OCRv5.",
) {
    compatibleWith(COMPATIBILITY_GBOARD)
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        copyOnnxRuntimeNativeLibraries(this)
    }
}

private fun copyOnnxRuntimeNativeLibraries(context: ResourcePatchContext) = with(context) {
    val classLoader = OcrResourceLoader::class.java.classLoader
    ONNX_NATIVE_LIBRARIES.forEach { fileName ->
        val bundledPath = "native/arm64-v8a/$fileName"
        val stream = classLoader.getResourceAsStream(bundledPath)
            ?: error("Missing bundled ONNX Runtime native library: $bundledPath")
        val targetFile = get("lib/arm64-v8a/$fileName", false)
        targetFile.parentFile?.mkdirs()
        stream.use { input ->
            targetFile.outputStream().use { output ->
                input.copyTo(output)
            }
        }
    }
}

internal interface OcrDexLookup {
    fun findClass(predicate: (ClassDef) -> Boolean): ClassDef?
    fun classByType(type: String): ClassDef?
    fun findMutableClass(predicate: (ClassDef) -> Boolean): MutableClass?
}

private class PatchContextOcrLookup(
    private val context: BytecodePatchContext,
) : OcrDexLookup {
    override fun findClass(predicate: (ClassDef) -> Boolean): ClassDef? =
        context.classDefByOrNull(predicate)

    override fun classByType(type: String): ClassDef? =
        context.classDefByOrNull(type)

    override fun findMutableClass(predicate: (ClassDef) -> Boolean): MutableClass? =
        context.mutableClassDefByOrNull(predicate)
}

private fun applyMultilingualOcrHooks(context: BytecodePatchContext) {
    applyMultilingualOcrHooks(PatchContextOcrLookup(context))
}

internal fun applyMultilingualOcrHooks(lookup: OcrDexLookup) {
    val processor = lookup.findClass { hasClinitString(it, VISION_TEXT_PROCESSOR_TAG) }
    val moduleClass = lookup.findMutableClass {
        findTextRecognizerModuleMethodIn(it.methods) != null
    }
    val extensionClass = lookup.findMutableClass { hasClinitString(it, OCR_CAPTURE_EXTENSION_TAG) }
    val peerClass = lookup.findMutableClass { hasClinitString(it, OCR_CAPTURE_KEYBOARD_PEER_TAG) }
    val clickClass = lookup.findMutableClass {
        findShutterCaptureClickMethodIn(it.methods) != null
    }

    if (processor == null &&
        moduleClass == null &&
        extensionClass == null &&
        peerClass == null &&
        clickClass == null
    ) {
        return
    }

    val taskImpl = lookup.findClass { isTaskImplClass(it) }
        ?: error("OCR patch failed: TaskImpl class not found")
    val requiredProcessor = processor
        ?: error("OCR patch failed: VisionTextProcessor class not found")
    val modelClasses = discoverOcrModelClasses(taskImpl, requiredProcessor, lookup::classByType)
        ?: error("OCR patch failed: unable to resolve ML Kit Text/Block/Line/Element model hierarchy")

    val requiredModuleClass = moduleClass
        ?: error("OCR patch failed: TextRecognizerModule class not found")
    val moduleMethod = findTextRecognizerModuleMethod(requiredModuleClass)
        ?: error("OCR patch failed: TextRecognizerModule provider method not found")
    check(patchTextRecognizerModule(requiredModuleClass, moduleMethod, modelClasses)) {
        "OCR patch failed: unable to patch TextRecognizerModule ${requiredModuleClass.type}->${moduleMethod.name}"
    }

    val requiredExtensionClass = extensionClass
        ?: error("OCR patch failed: OcrCaptureExtension class not found")
    val openMethod = findOcrCaptureExtensionOpenMethod(requiredExtensionClass)
        ?: error("OCR patch failed: OcrCaptureExtension open method not found")
    check(patchOcrCaptureExtensionOpen(openMethod)) {
        "OCR patch failed: unable to patch OcrCaptureExtension ${requiredExtensionClass.type}->${openMethod.name}"
    }

    val requiredPeerClass = peerClass
        ?: error("OCR patch failed: OcrCaptureKeyboardPeer class not found")
    val activationMethod = findOcrKeyboardPeerActivationMethod(requiredPeerClass)
        ?: error("OCR patch failed: OcrCaptureKeyboardPeer activation method not found")
    check(patchOcrKeyboardPeerActivation(activationMethod)) {
        "OCR patch failed: unable to patch OcrCaptureKeyboardPeer activation ${requiredPeerClass.type}->${activationMethod.name}"
    }

    val deactivationMethod = findOcrKeyboardPeerDeactivationMethod(requiredPeerClass, activationMethod)
        ?: error("OCR patch failed: OcrCaptureKeyboardPeer deactivation method not found")
    check(patchOcrKeyboardPeerDeactivation(deactivationMethod)) {
        "OCR patch failed: unable to patch OcrCaptureKeyboardPeer deactivation ${requiredPeerClass.type}->${deactivationMethod.name}"
    }

    val requiredClickClass = clickClass
        ?: error("OCR patch failed: shutter capture OnClickListener class not found")
    val clickMethod = findShutterCaptureClickMethod(requiredClickClass)
        ?: error("OCR patch failed: shutter capture onClick method not found")
    check(patchShutterCaptureListener(clickMethod, requiredPeerClass.type)) {
        "OCR patch failed: unable to patch shutter capture listener ${requiredClickClass.type}->${clickMethod.name}"
    }
}

internal fun findTaskImplClass(classes: Iterable<ClassDef>): ClassDef? =
    classes.firstOrNull(::isTaskImplClass)

internal fun findVisionTextProcessorClass(classes: Iterable<ClassDef>): ClassDef? =
    classes.firstOrNull { hasClinitString(it, VISION_TEXT_PROCESSOR_TAG) }

internal fun discoverOcrModelClasses(
    classes: Iterable<ClassDef>,
    resolveClass: (String) -> ClassDef?,
): OcrModelClasses? {
    val taskImpl = findTaskImplClass(classes) ?: return null
    val processor = findVisionTextProcessorClass(classes) ?: return null
    return discoverOcrModelClasses(taskImpl, processor, resolveClass)
}

private fun discoverOcrModelClasses(
    taskImpl: ClassDef,
    processor: ClassDef,
    resolveClass: (String) -> ClassDef?,
): OcrModelClasses? {
    val processorInit = processor.methods.singleOrNull { method ->
        method.name == "<init>" && method.parameterTypes.size == 1 && method.returnType == "V"
    } ?: return null
    val textType = processorInit.parameterTypes.single().toString()
    val textClass = resolveClass(textType) ?: return null
    if (!textClass.hasConstructorWithParams(TEXT_CTOR_PARAMS)) return null

    val candidateTypes = linkedSetOf<String>()
    val instructions = processorInit.implementation?.instructions ?: return null
    instructions.forEach { instruction ->
        if (instruction.isOpcode("CHECK_CAST")) {
            val typeName = ((instruction as? ReferenceInstruction)?.reference as? TypeReference)?.type
            if (typeName != null) candidateTypes.add(typeName)
        }
    }
    instructions.forEach { instruction ->
        when (val ref = (instruction as? ReferenceInstruction)?.reference) {
            is TypeReference -> candidateTypes.add(ref.type)
            is MethodReference -> candidateTypes.add(ref.definingClass)
            is FieldReference -> candidateTypes.add(ref.definingClass)
        }
    }

    var blockType: String? = null
    var lineType: String? = null
    var elementType: String? = null
    for (candidateType in candidateTypes) {
        if (!candidateType.startsWith("L") ||
            candidateType.startsWith("Ljava/") ||
            candidateType.startsWith("Landroid/")
        ) {
            continue
        }
        val candidateClass = resolveClass(candidateType) ?: continue
        if (blockType == null && candidateClass.hasConstructorWithParams(BLOCK_CTOR_PARAMS)) {
            blockType = candidateType
        }
        if (lineType == null && candidateClass.hasConstructorWithParams(LINE_CTOR_PARAMS)) {
            lineType = candidateType
        }
        if (elementType == null && candidateClass.hasConstructorWithParams(ELEMENT_CTOR_PARAMS)) {
            elementType = candidateType
        }
    }

    if (blockType == null || lineType == null || elementType == null) return null
    return OcrModelClasses(
        taskImplType = taskImpl.type,
        textType = textType,
        blockType = blockType,
        lineType = lineType,
        elementType = elementType,
    )
}

internal fun findTextRecognizerModuleMethod(owner: MutableClass): MutableMethod? =
    findTextRecognizerModuleMethodIn(owner.methods)

private fun <M : Method> findTextRecognizerModuleMethodIn(methods: Iterable<M>): M? =
    methods.firstOrNull { method ->
        method.returnType == DESUGARED_OPTIONAL_TYPE &&
            method.hasStringConstants(FAIL_TO_GET_RECOGNIZER_MSG, PLAY_SERVICES_MLKIT_TAG)
    }

internal fun patchTextRecognizerModule(
    owner: MutableClass,
    method: MutableMethod,
    types: OcrModelClasses,
): Boolean {
    val impl = method.implementation ?: return false
    val instructions = impl.instructions
    val registerRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_REGISTER_TYPES).reference
    val wrapRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_WRAP_RECOGNIZER).reference
    val helperRef = "${owner.type}->$WRAP_RECOGNIZER_HELPER_NAME(Ljava/lang/Object;)$DESUGARED_OPTIONAL_TYPE"

    if (instructions.any {
            it.isMethodReference(wrapRef) ||
                it.isMethodReference(registerRef) ||
                it.isMethodReference(helperRef)
        }
    ) {
        return true
    }

    val returnIndices = instructions.indices.filter { instructions[it].opcode == Opcode.RETURN_OBJECT }
    if (returnIndices.isEmpty()) return false

    val localCount = impl.registerCount - method.parameterWordCount()
    if (localCount < 0) return false

    val returnPlans = returnIndices.map { retIdx ->
        val retReg = (instructions[retIdx] as? OneRegisterInstruction)?.registerA ?: return false
        val freeLocals = (0 until minOf(16, localCount)).filter { it != retReg }.take(5)
        retIdx to (retReg to freeLocals)
    }
    val useHelper = returnPlans.any { (_, pair) ->
        val (retReg, freeLocals) = pair
        retReg !in 0..15 || freeLocals.size < 5
    }

    if (useHelper) {
        val helperBody = buildRegisterAndWrapLines(
            scratchRegisters = listOf("v0", "v1", "v2", "v3", "v4"),
            targetRegister = "p0",
            resultRegister = "v0",
            types = types,
        ) + "return-object v0"
        owner.addHelperMethodIfMissing(
            name = WRAP_RECOGNIZER_HELPER_NAME,
            parameterTypes = listOf("Ljava/lang/Object;"),
            returnType = DESUGARED_OPTIONAL_TYPE,
            accessFlags = AccessFlags.PRIVATE.value or AccessFlags.STATIC.value,
            registerCount = 6,
            body = helperBody.joinToString("\n"),
        )
        for ((retIdx, pair) in returnPlans.asReversed()) {
            val retReg = pair.first
            val invokeHelper = if (retReg <= 15) {
                "invoke-static {v$retReg}, $helperRef"
            } else {
                "invoke-static/range {v$retReg .. v$retReg}, $helperRef"
            }
            insertBeforeReturn(
                method = method,
                returnIndex = retIdx,
                injectedLines = listOf(invokeHelper, "move-result-object v$retReg"),
                preservedReturnLine = "return-object v$retReg",
            )
        }
        return true
    }

    for ((retIdx, pair) in returnPlans.asReversed()) {
        val (retReg, freeLocals) = pair
        val scratchNames = freeLocals.map { "v$it" }
        val retName = "v$retReg"
        val injectedLines = buildRegisterAndWrapLines(
            scratchRegisters = scratchNames,
            targetRegister = retName,
            resultRegister = retName,
            types = types,
        )
        insertBeforeReturn(
            method = method,
            returnIndex = retIdx,
            injectedLines = injectedLines,
            preservedReturnLine = "return-object $retName",
        )
    }
    return true
}

private fun buildRegisterAndWrapLines(
    scratchRegisters: List<String>,
    targetRegister: String,
    resultRegister: String,
    types: OcrModelClasses,
): List<String> = listOf(
    "const-class ${scratchRegisters[0]}, ${types.taskImplType}",
    "const-class ${scratchRegisters[1]}, ${types.textType}",
    "const-class ${scratchRegisters[2]}, ${types.blockType}",
    "const-class ${scratchRegisters[3]}, ${types.lineType}",
    "const-class ${scratchRegisters[4]}, ${types.elementType}",
    RuntimeCallEmitter.invoke(
        RuntimeCallId.OCR_REGISTER_TYPES,
        scratchRegisters.joinToString(", "),
    ),
    RuntimeCallEmitter.invoke(RuntimeCallId.OCR_WRAP_RECOGNIZER, targetRegister),
    "move-result-object $resultRegister",
    "check-cast $resultRegister, $DESUGARED_OPTIONAL_TYPE",
)

internal fun findOcrCaptureExtensionOpenMethod(owner: MutableClass): MutableMethod? =
    owner.methods.firstOrNull { method ->
        if (method.name == "<init>" || method.name == "<clinit>") return@firstOrNull false
        if (AccessFlags.SYNTHETIC.isSet(method.accessFlags) ||
            AccessFlags.STATIC.isSet(method.accessFlags)
        ) {
            return@firstOrNull false
        }
        if (method.returnType != "V") return@firstOrNull false
        val instructions = method.implementation?.instructions ?: return@firstOrNull false
        if (instructions.size <= 1) return@firstOrNull false
        val paramStrings = method.parameterTypes.map { it.toString() }
        CONTEXT_TYPE in paramStrings && IME_DEF_TYPE in paramStrings
    }

internal fun patchOcrCaptureExtensionOpen(method: MutableMethod): Boolean {
    val impl = method.implementation ?: return false
    val instructions = impl.instructions
    val openRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_ON_EXTENSION_OPEN).reference
    if (instructions.any { it.isMethodReference(openRef) }) return true

    val paramSlots = method.parameterRegisterSlots()
    val paramStrings = method.parameterTypes.map { it.toString() }
    val ctxIndex = paramStrings.indexOf(CONTEXT_TYPE)
    val imeIndex = paramStrings.indexOf(IME_DEF_TYPE)
    if (ctxIndex < 0 || imeIndex < 0 || ctxIndex >= paramSlots.size || imeIndex >= paramSlots.size) {
        return false
    }

    val ctxReg = paramSlots[ctxIndex]
    val imeReg = paramSlots[imeIndex]
    val localCount = impl.registerCount - method.parameterWordCount()
    if (localCount < 0) return false

    val snippet = when {
        ctxReg in 0..15 && imeReg in 0..15 ->
            RuntimeCallEmitter.invoke(RuntimeCallId.OCR_ON_EXTENSION_OPEN, "v$ctxReg, v$imeReg")
        localCount >= 2 -> listOf(
            "move-object/from16 v0, v$ctxReg",
            "move-object/from16 v1, v$imeReg",
            RuntimeCallEmitter.invoke(RuntimeCallId.OCR_ON_EXTENSION_OPEN, "v0, v1"),
        ).joinToString("\n")
        else -> return false
    }
    method.addInstructions(0, snippet)
    return true
}

internal fun findOcrKeyboardPeerActivationMethod(peerClass: MutableClass): MutableMethod? =
    peerClass.methods.singleOrNull { method ->
        method.name != "<init>" &&
            method.name != "<clinit>" &&
            !AccessFlags.STATIC.isSet(method.accessFlags) &&
            !AccessFlags.SYNTHETIC.isSet(method.accessFlags) &&
            method.returnType == "V" &&
            method.parameterTypes.map { it.toString() } == listOf(EDITOR_INFO_TYPE, "Ljava/lang/Object;")
    }

internal fun findOcrKeyboardPeerDeactivationMethod(
    peerClass: MutableClass,
    activationMethod: Method,
): MutableMethod? {
    val activeFlagNames = activationMethod.implementation?.instructions
        ?.filter { it.isOpcode("IPUT_BOOLEAN") }
        ?.mapNotNull { (it as? ReferenceInstruction)?.reference as? FieldReference }
        ?.filter { it.definingClass == peerClass.type && it.type == "Z" }
        ?.map { it.name }
        ?.distinct()
        ?: return null
    if (activeFlagNames.isEmpty()) return null

    return peerClass.methods.singleOrNull { method ->
        method.name != "<init>" &&
            method.name != "<clinit>" &&
            !AccessFlags.STATIC.isSet(method.accessFlags) &&
            !AccessFlags.SYNTHETIC.isSet(method.accessFlags) &&
            method.parameterTypes.isEmpty() &&
            method.returnType == "V" &&
            method.implementation?.instructions?.any { instruction ->
                instruction.isOpcode("IPUT_BOOLEAN") &&
                    ((instruction as? ReferenceInstruction)?.reference as? FieldReference)?.let { ref ->
                        ref.definingClass == peerClass.type &&
                            ref.type == "Z" &&
                            ref.name in activeFlagNames
                    } == true
            } == true
    }
}

internal fun patchOcrKeyboardPeerActivation(method: MutableMethod): Boolean {
    if (AccessFlags.STATIC.isSet(method.accessFlags)) return false
    val impl = method.implementation ?: return false
    val instructions = impl.instructions
    val activatedRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_UI_ON_KEYBOARD_ACTIVATED).reference
    if (instructions.any { it.isMethodReference(activatedRef) }) return true

    val returnIndices = instructions.indices.filter { instructions[it].opcode == Opcode.RETURN_VOID }
    if (returnIndices.isEmpty()) return false

    val localCount = impl.registerCount - method.parameterWordCount()
    if (localCount < 0) return false
    val injectedLines = buildPeerThisCallLines(RuntimeCallId.OCR_UI_ON_KEYBOARD_ACTIVATED, localCount)

    returnIndices.asReversed().forEach { returnIndex ->
        insertBeforeReturn(
            method = method,
            returnIndex = returnIndex,
            injectedLines = injectedLines,
            preservedReturnLine = "return-void",
        )
    }
    return true
}

internal fun patchOcrKeyboardPeerDeactivation(method: MutableMethod): Boolean {
    if (AccessFlags.STATIC.isSet(method.accessFlags)) return false
    val impl = method.implementation ?: return false
    val instructions = impl.instructions
    val deactivatedRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_UI_ON_KEYBOARD_DEACTIVATED).reference
    if (instructions.any { it.isMethodReference(deactivatedRef) }) return true

    val localCount = impl.registerCount - method.parameterWordCount()
    if (localCount < 0) return false
    val snippet = buildPeerThisCallLines(RuntimeCallId.OCR_UI_ON_KEYBOARD_DEACTIVATED, localCount)
        .joinToString("\n")
    method.addInstructions(0, snippet)
    return true
}

private fun buildPeerThisCallLines(callId: RuntimeCallId, localCount: Int): List<String> =
    if (localCount <= 15) {
        listOf(RuntimeCallEmitter.invoke(callId, "p0"))
    } else {
        listOf(
            "move-object/from16 v0, p0",
            RuntimeCallEmitter.invoke(callId, "v0"),
        )
    }

internal fun findShutterCaptureClickMethod(classes: Iterable<MutableClass>): MutableMethod? =
    classes.firstNotNullOfOrNull(::findShutterCaptureClickMethod)

internal fun findShutterCaptureClickMethod(owner: MutableClass): MutableMethod? =
    findShutterCaptureClickMethodIn(owner.methods)

private fun <M : Method> findShutterCaptureClickMethodIn(methods: Iterable<M>): M? =
    methods.firstOrNull { method ->
        if (!method.hasStringConstants(LAST_FRAME_UNINITIALIZED_MSG)) return@firstOrNull false
        method.implementation?.instructions?.any(::isTextRecognizerProcessInvoke) == true
    }

internal fun patchShutterCaptureListener(
    method: MutableMethod,
    peerType: String,
): Boolean {
    val impl = method.implementation ?: return false
    val instructions = impl.instructions
    val inputRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_ON_CAPTURE_INPUT).reference
    val successRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_ON_CAPTURE_SUCCESS_LISTENER).reference
    if (instructions.any { it.isMethodReference(inputRef) || it.isMethodReference(successRef) }) {
        return true
    }

    val recognizeIdx = instructions.indexOfFirst(::isTextRecognizerProcessInvoke)
    if (recognizeIdx < 0) return false

    val recognizeMethodRef =
        ((instructions[recognizeIdx] as ReferenceInstruction).reference as MethodReference).toString()
    val recognizeRegs = instructions[recognizeIdx].invokeRegisters(recognizeMethodRef) ?: return false
    if (recognizeRegs.size != 2) return false
    val inputImageReg = recognizeRegs[1]

    val searchEnd = minOf(instructions.size, recognizeIdx + 25)
    val successInitIdx = (recognizeIdx + 1 until searchEnd).firstOrNull { index ->
        val insn = instructions[index]
        if (!insn.isOpcode("INVOKE_DIRECT")) return@firstOrNull false
        val ref = (insn as? ReferenceInstruction)?.reference as? MethodReference ?: return@firstOrNull false
        ref.name == "<init>" &&
            ref.returnType == "V" &&
            ref.parameterTypes.map { it.toString() } == listOf(peerType)
    } ?: return false

    val successMethodRef =
        ((instructions[successInitIdx] as ReferenceInstruction).reference as MethodReference).toString()
    val successRegs = instructions[successInitIdx].invokeRegisters(successMethodRef) ?: return false
    if (successRegs.size != 2) return false
    val successReg = successRegs[0]
    val peerReg = successRegs[1]

    if (listOf(peerReg, inputImageReg, successReg).any { it !in 0..15 }) return false

    for (index in recognizeIdx until successInitIdx) {
        if (instructions[index].writesRegister(peerReg)) return false
    }

    // Insert at higher index first so recognizeIdx stays valid.
    method.addInstructions(
        successInitIdx + 1,
        RuntimeCallEmitter.invoke(
            RuntimeCallId.OCR_ON_CAPTURE_SUCCESS_LISTENER,
            "v$peerReg, v$successReg",
        ),
    )
    method.addInstructions(
        recognizeIdx,
        RuntimeCallEmitter.invoke(
            RuntimeCallId.OCR_ON_CAPTURE_INPUT,
            "v$peerReg, v$inputImageReg",
        ),
    )
    return true
}

private fun insertBeforeReturn(
    method: MutableMethod,
    returnIndex: Int,
    injectedLines: List<String>,
    preservedReturnLine: String,
) {
    // Replacing the return instruction preserves branch targets and try/catch boundaries at its start.
    method.replaceInstruction(returnIndex, injectedLines.first())
    method.addInstructions(
        returnIndex + 1,
        (injectedLines.drop(1) + preservedReturnLine).joinToString("\n"),
    )
}

private fun isTextRecognizerProcessInvoke(instruction: Instruction): Boolean {
    if (!instruction.isOpcode("INVOKE_INTERFACE")) return false
    val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference ?: return false
    return ref.definingClass == TEXT_RECOGNIZER_INTERFACE &&
        ref.parameterTypes.size == 1 &&
        ref.returnType != "V"
}

private fun isTaskImplClass(classDef: ClassDef): Boolean =
    classDef.hasConstructorWithParams(emptyList()) &&
        classDef.methods.any { method -> method.hasStringConstants(DUPLICATE_TASK_EXCEPTION_MSG) }

private fun hasClinitString(classDef: ClassDef, text: String): Boolean =
    classDef.methods.any { method ->
        method.name == "<clinit>" && method.hasStringConstants(text)
    }

private fun ClassDef.hasConstructorWithParams(expectedParams: List<String>): Boolean =
    methods.any { method ->
        method.name == "<init>" &&
            method.returnType == "V" &&
            method.parameterTypes.map { it.toString() } == expectedParams
    }

private fun MutableMethod.parameterWordCount(): Int {
    val receiverWords = if (AccessFlags.STATIC.isSet(accessFlags)) 0 else 1
    return receiverWords + parameterTypes.sumOf { type ->
        val desc = type.toString()
        if (desc == "J" || desc == "D") 2 else 1
    }
}

private fun MutableMethod.parameterRegisterSlots(): List<Int> {
    val impl = implementation ?: return emptyList()
    val localCount = impl.registerCount - parameterWordCount()
    if (localCount < 0) return emptyList()
    var slot = localCount + if (AccessFlags.STATIC.isSet(accessFlags)) 0 else 1
    return parameterTypes.map { type ->
        val reg = slot
        val desc = type.toString()
        slot += if (desc == "J" || desc == "D") 2 else 1
        reg
    }
}

private fun Instruction.writesRegister(register: Int): Boolean {
    if (!opcode.setsRegister()) return false
    val dest = (this as? OneRegisterInstruction)?.registerA ?: return false
    if (dest == register) return true
    return opcode.setsWideRegister() && dest + 1 == register
}
