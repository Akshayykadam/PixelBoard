package com.akshaykadam.pixelboard.patches.gboard.features.ocr

import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import com.akshaykadam.pixelboard.patches.gboard.registry.GboardPublishedPatchCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.isMethodReference
import com.akshaykadam.pixelboard.patches.gboard.shared.isOpcode
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeAbiCatalog
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction22c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction3rc
import com.android.tools.smali.dexlib2.iface.ClassDef
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableFieldReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableStringReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardMultilingualOcrPatchSourceTest {
    @Test
    fun `patch source emits all seven OCR runtime calls via RuntimeCallEmitter without hardcoded obfuscated types`() {
        val patchSource = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "features/ocr/GboardMultilingualOcrPatch.kt",
        )
        val ocrCallIds = listOf(
            RuntimeCallId.OCR_ON_EXTENSION_OPEN,
            RuntimeCallId.OCR_REGISTER_TYPES,
            RuntimeCallId.OCR_WRAP_RECOGNIZER,
            RuntimeCallId.OCR_ON_CAPTURE_INPUT,
            RuntimeCallId.OCR_ON_CAPTURE_SUCCESS_LISTENER,
            RuntimeCallId.OCR_UI_ON_KEYBOARD_ACTIVATED,
            RuntimeCallId.OCR_UI_ON_KEYBOARD_DEACTIVATED,
        )
        ocrCallIds.forEach { callId ->
            assertTrue(
                "Missing RuntimeCallId.${callId.name} in GboardMultilingualOcrPatch.kt",
                patchSource.contains(callId.name),
            )
        }
        assertTrue(patchSource.contains("RuntimeCallEmitter.invoke("))
        assertTrue(patchSource.contains("libonnxruntime.so"))
        assertTrue(patchSource.contains("libonnxruntime4j_jni.so"))
        assertTrue(patchSource.contains("native/arm64-v8a/"))
        assertTrue(patchSource.contains("lib/arm64-v8a/"))

        val mppPath = System.getProperty("gboard.test.mpp")?.let(Path::of)
        if (mppPath != null && Files.isRegularFile(mppPath)) {
            ZipFile(mppPath.toFile()).use { zip ->
                assertNotNull(zip.getEntry("extensions/pixelboard-patches.rve"))
                assertNotNull(zip.getEntry("native/arm64-v8a/libonnxruntime.so"))
                assertNotNull(zip.getEntry("native/arm64-v8a/libonnxruntime4j_jni.so"))
                assertEquals(null, zip.getEntry("classes.jar"))
            }
        }

        val forbiddenObfuscatedLiterals = listOf(
            "Ljor;", "Ljok;", "Ljob;", "Ljov;", "Ljoe;", "Ljof;", "Lmgy;",
            "Laaqf;", "Laatv;", "Laatt;", "Laatu;",
        )
        forbiddenObfuscatedLiterals.forEach { literal ->
            assertFalse(
                "Hardcoded obfuscated type $literal must not appear in GboardMultilingualOcrPatch.kt",
                patchSource.contains(literal),
            )
        }
    }

    @Test
    fun `settings patch wires OCR bytecode and resource patches while published catalog remains at four patches`() {
        val settingsPatch = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "shared/GboardPatchesSettingsPatch.kt",
        )
        assertTrue(settingsPatch.contains("gboardMultilingualOcrBytecodePatch"))
        assertTrue(settingsPatch.contains("gboardMultilingualOcrResourcePatch"))
        assertEquals(4, GboardPublishedPatchCatalog.publishedRegistrations.size)
    }

    @Test
    fun `discovers ML Kit text hierarchy and TaskImpl structurally from synthetic dexlib2 classes`() {
        val classes = buildSyntheticMlKitAndVisionHierarchy()
        val classByType = classes.associateBy { it.type }

        val discovered = discoverOcrModelClasses(classes) { type -> classByType[type] }

        assertNotNull(discovered)
        assertEquals("Lfake/TaskImpl;", discovered!!.taskImplType)
        assertEquals("Lfake/MlText;", discovered.textType)
        assertEquals("Lfake/MlBlock;", discovered.blockType)
        assertEquals("Lfake/MlLine;", discovered.lineType)
        assertEquals("Lfake/MlElement;", discovered.elementType)
    }

    @Test
    fun `patches TextRecognizerModule inline when five free local registers exist and stays idempotent`() {
        val moduleClass = MutableClass(buildTextRecognizerModuleClass(registerCount = 8, returnReg = 7))
        val moduleMethod = findTextRecognizerModuleMethod(moduleClass)
        assertNotNull(moduleMethod)
        val types = OcrModelClasses(
            taskImplType = "Lfake/TaskImpl;",
            textType = "Lfake/MlText;",
            blockType = "Lfake/MlBlock;",
            lineType = "Lfake/MlLine;",
            elementType = "Lfake/MlElement;",
        )

        assertTrue(patchTextRecognizerModule(moduleClass, moduleMethod!!, types))
        assertTrue(patchTextRecognizerModule(moduleClass, moduleMethod, types))

        val insns = moduleMethod.implementation!!.instructions
        val registerRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_REGISTER_TYPES).reference
        val wrapRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_WRAP_RECOGNIZER).reference
        assertEquals(1, insns.count { it.isMethodReference(registerRef) })
        assertEquals(1, insns.count { it.isMethodReference(wrapRef) })
        assertAllInvokeRegistersFit35c(insns)

        val returnIdx = insns.indexOfLast { it.opcode == Opcode.RETURN_OBJECT }
        assertTrue(returnIdx >= 4)
        assertEquals(Opcode.CHECK_CAST, insns[returnIdx - 1].opcode)
        assertEquals(Opcode.MOVE_RESULT_OBJECT, insns[returnIdx - 2].opcode)
        assertTrue(insns[returnIdx - 3].isMethodReference(wrapRef))
        assertTrue(insns[returnIdx - 4].isMethodReference(registerRef))

        val constClassTypes = insns.filter { it.opcode == Opcode.CONST_CLASS }
            .map { ((it as ReferenceInstruction).reference).toString() }
        assertEquals(
            listOf(
                "Lfake/TaskImpl;",
                "Lfake/MlText;",
                "Lfake/MlBlock;",
                "Lfake/MlLine;",
                "Lfake/MlElement;",
            ),
            constClassTypes,
        )

        val branchTargets = insns.filterIsInstance<BuilderOffsetInstruction>()
            .map { it.target.location.index }
        assertFalse(
            "Branch must jump to injected wrapper sequence, not skip past it to return-object",
            branchTargets.contains(returnIdx),
        )
    }

    @Test
    fun `falls back to private helper on TextRecognizerModule when fewer than five locals or high return register exist`() {
        val lowLocalsClass = MutableClass(buildTextRecognizerModuleClass(registerCount = 2, returnReg = 0))
        val lowLocalsMethod = findTextRecognizerModuleMethod(lowLocalsClass)!!
        val types = OcrModelClasses(
            taskImplType = "Lfake/TaskImpl;",
            textType = "Lfake/MlText;",
            blockType = "Lfake/MlBlock;",
            lineType = "Lfake/MlLine;",
            elementType = "Lfake/MlElement;",
        )

        assertTrue(patchTextRecognizerModule(lowLocalsClass, lowLocalsMethod, types))
        assertTrue(patchTextRecognizerModule(lowLocalsClass, lowLocalsMethod, types))

        val registerRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_REGISTER_TYPES).reference
        val wrapRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_WRAP_RECOGNIZER).reference
        val helperMethods = lowLocalsClass.methods.filter { method ->
            method.implementation?.instructions?.any { it.isMethodReference(registerRef) } == true
        }
        assertEquals(1, helperMethods.size)
        val helper = helperMethods.single()
        assertEquals(6, helper.implementation!!.registerCount)
        assertTrue(helper.implementation!!.instructions.any { it.isMethodReference(wrapRef) })
        assertAllInvokeRegistersFit35c(helper.implementation!!.instructions)
        assertEquals(
            1,
            lowLocalsMethod.implementation!!.instructions.count {
                val ref = (it as? ReferenceInstruction)?.reference as? MethodReference
                ref?.definingClass == lowLocalsClass.type && ref.name == helper.name
            },
        )

        val highRegClass = MutableClass(buildTextRecognizerModuleClass(registerCount = 20, returnReg = 17))
        val highRegMethod = findTextRecognizerModuleMethod(highRegClass)!!
        assertTrue(patchTextRecognizerModule(highRegClass, highRegMethod, types))
        val highInsns = highRegMethod.implementation!!.instructions
        assertTrue(highInsns.any { it.opcode == Opcode.INVOKE_STATIC_RANGE })
        assertAllInvokeRegistersFit35c(highInsns)
    }

    @Test
    fun `matches non-synthetic OcrCaptureExtension open method accounting for wide parameters and stays idempotent`() {
        val extClass = MutableClass(buildOcrCaptureExtensionClass(localCount = 2, includeWideBeforeIme = true))
        val openMethod = findOcrCaptureExtensionOpenMethod(extClass)
        assertNotNull(openMethod)
        assertEquals("open", openMethod!!.name)

        assertTrue(patchOcrCaptureExtensionOpen(openMethod))
        assertTrue(patchOcrCaptureExtensionOpen(openMethod))

        val openRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_ON_EXTENSION_OPEN).reference
        val insns = openMethod.implementation!!.instructions
        assertEquals(1, insns.count { it.isMethodReference(openRef) })
        assertTrue(insns[0].isMethodReference(openRef))
        // locals=2, p0(this)=v2, p1(Context)=v3, p2..p3(J)=v4..v5, p4(ImeDef)=v6
        val invoke = insns[0] as FiveRegisterInstruction
        assertEquals(listOf(3, 6), listOf(invoke.registerC, invoke.registerD))
        assertAllInvokeRegistersFit35c(insns)
    }

    @Test
    fun `patches OcrCaptureKeyboardPeer activation and deactivation structurally and stays idempotent`() {
        val peerClass = MutableClass(buildOcrCaptureKeyboardPeerClass())
        val activateMethod = findOcrKeyboardPeerActivationMethod(peerClass)
        assertNotNull(activateMethod)
        val deactivateMethod = findOcrKeyboardPeerDeactivationMethod(peerClass, activateMethod!!)
        assertNotNull(deactivateMethod)
        assertEquals("deactivate", deactivateMethod!!.name)

        assertTrue(patchOcrKeyboardPeerActivation(activateMethod))
        assertTrue(patchOcrKeyboardPeerActivation(activateMethod))
        assertTrue(patchOcrKeyboardPeerDeactivation(deactivateMethod))
        assertTrue(patchOcrKeyboardPeerDeactivation(deactivateMethod))

        val activatedRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_UI_ON_KEYBOARD_ACTIVATED).reference
        val actInsns = activateMethod.implementation!!.instructions
        val returnVoidCount = actInsns.count { it.opcode == Opcode.RETURN_VOID }
        assertEquals(2, returnVoidCount)
        assertEquals(2, actInsns.count { it.isMethodReference(activatedRef) })
        actInsns.forEachIndexed { index, insn ->
            if (insn.opcode == Opcode.RETURN_VOID) {
                assertTrue(actInsns[index - 1].isMethodReference(activatedRef))
            }
        }
        assertAllInvokeRegistersFit35c(actInsns)

        val deactivatedRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_UI_ON_KEYBOARD_DEACTIVATED).reference
        val deactInsns = deactivateMethod.implementation!!.instructions
        assertEquals(1, deactInsns.count { it.isMethodReference(deactivatedRef) })
        assertTrue(deactInsns[0].isMethodReference(deactivatedRef))
        assertAllInvokeRegistersFit35c(deactInsns)
    }

    @Test
    fun `patches shutter capture click listener in descending order and rejects clobbered peer register`() {
        val clickClass = MutableClass(buildShutterClickListenerClass(clobberPeer = false))
        val clickMethod = findShutterCaptureClickMethod(listOf(clickClass))
        assertNotNull(clickMethod)

        assertTrue(patchShutterCaptureListener(clickMethod!!, "Lfake/Peer;"))
        assertTrue(patchShutterCaptureListener(clickMethod, "Lfake/Peer;"))

        val inputRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_ON_CAPTURE_INPUT).reference
        val successRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_ON_CAPTURE_SUCCESS_LISTENER).reference
        val insns = clickMethod.implementation!!.instructions
        assertEquals(1, insns.count { it.isMethodReference(inputRef) })
        assertEquals(1, insns.count { it.isMethodReference(successRef) })

        val inputIdx = insns.indexOfFirst { it.isMethodReference(inputRef) }
        val recognizeIdx = insns.indexOfFirst {
            it.isOpcode("INVOKE_INTERFACE") &&
                ((it as ReferenceInstruction).reference as MethodReference).definingClass ==
                "Lcom/google/mlkit/vision/text/TextRecognizer;"
        }
        val successInitIdx = insns.indexOfFirst {
            it.isOpcode("INVOKE_DIRECT") &&
                ((it as ReferenceInstruction).reference as MethodReference).parameterTypes ==
                listOf("Lfake/Peer;")
        }
        val successHookIdx = insns.indexOfFirst { it.isMethodReference(successRef) }

        assertEquals(recognizeIdx - 1, inputIdx)
        assertEquals(successInitIdx + 1, successHookIdx)
        val inputInvoke = insns[inputIdx] as FiveRegisterInstruction
        assertEquals(listOf(14, 2), listOf(inputInvoke.registerC, inputInvoke.registerD))
        val successInvoke = insns[successHookIdx] as FiveRegisterInstruction
        assertEquals(listOf(14, 2), listOf(successInvoke.registerC, successInvoke.registerD))
        assertAllInvokeRegistersFit35c(insns)

        val clobberedClass = MutableClass(buildShutterClickListenerClass(clobberPeer = true))
        val clobberedMethod = findShutterCaptureClickMethod(listOf(clobberedClass))!!
        assertFalse(patchShutterCaptureListener(clobberedMethod, "Lfake/Peer;"))
        assertEquals(
            0,
            clobberedMethod.implementation!!.instructions.count {
                it.isMethodReference(inputRef) || it.isMethodReference(successRef)
            },
        )
    }

    @Test
    fun `applyMultilingualOcrHooks patches complete OCR DEX, skips non-OCR DEX, and throws on partial OCR DEX`() {
        val nonOcrTaskOnly = listOf(buildSyntheticMlKitAndVisionHierarchy().first())
        applyMultilingualOcrHooks(InMemoryOcrDexLookup(nonOcrTaskOnly))

        val fullClasses = buildSyntheticMlKitAndVisionHierarchy() + listOf(
            MutableClass(buildTextRecognizerModuleClass(registerCount = 8, returnReg = 7)),
            MutableClass(buildOcrCaptureExtensionClass(localCount = 2, includeWideBeforeIme = false)),
            MutableClass(buildOcrCaptureKeyboardPeerClass()),
            MutableClass(buildShutterClickListenerClass(clobberPeer = false)),
        )
        applyMultilingualOcrHooks(InMemoryOcrDexLookup(fullClasses))
        applyMultilingualOcrHooks(InMemoryOcrDexLookup(fullClasses))

        val wrapRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_WRAP_RECOGNIZER).reference
        val openRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_ON_EXTENSION_OPEN).reference
        val activatedRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_UI_ON_KEYBOARD_ACTIVATED).reference
        val deactivatedRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_UI_ON_KEYBOARD_DEACTIVATED).reference
        val inputRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_ON_CAPTURE_INPUT).reference

        assertTrue(fullClasses.any { cls ->
            cls.methods.any { m -> m.implementation?.instructions?.any { it.isMethodReference(wrapRef) } == true }
        })
        assertTrue(fullClasses.any { cls ->
            cls.methods.any { m -> m.implementation?.instructions?.any { it.isMethodReference(openRef) } == true }
        })
        assertTrue(fullClasses.any { cls ->
            cls.methods.any { m -> m.implementation?.instructions?.any { it.isMethodReference(activatedRef) } == true }
        })
        assertTrue(fullClasses.any { cls ->
            cls.methods.any { m -> m.implementation?.instructions?.any { it.isMethodReference(deactivatedRef) } == true }
        })
        assertTrue(fullClasses.any { cls ->
            cls.methods.any { m -> m.implementation?.instructions?.any { it.isMethodReference(inputRef) } == true }
        })

        // Missing shutter capture OnClickListener fails instead of shipping a pill without capture hook.
        val missingClickDex = buildSyntheticMlKitAndVisionHierarchy() + listOf(
            MutableClass(buildTextRecognizerModuleClass(registerCount = 8, returnReg = 7)),
            MutableClass(buildOcrCaptureExtensionClass(localCount = 2, includeWideBeforeIme = false)),
            MutableClass(buildOcrCaptureKeyboardPeerClass()),
        )
        assertThrows(IllegalStateException::class.java) {
            applyMultilingualOcrHooks(InMemoryOcrDexLookup(missingClickDex))
        }

        // Missing TextRecognizerModule fails instead of hooking UI without recognizer wrapper.
        val missingModuleDex = buildSyntheticMlKitAndVisionHierarchy() + listOf(
            MutableClass(buildOcrCaptureExtensionClass(localCount = 2, includeWideBeforeIme = false)),
            MutableClass(buildOcrCaptureKeyboardPeerClass()),
            MutableClass(buildShutterClickListenerClass(clobberPeer = false)),
        )
        assertThrows(IllegalStateException::class.java) {
            applyMultilingualOcrHooks(InMemoryOcrDexLookup(missingModuleDex))
        }

        // Clobbered peer register causes patchShutterCaptureListener to return false -> fails loudly.
        val brokenShutterDex = buildSyntheticMlKitAndVisionHierarchy() + listOf(
            MutableClass(buildTextRecognizerModuleClass(registerCount = 8, returnReg = 7)),
            MutableClass(buildOcrCaptureExtensionClass(localCount = 2, includeWideBeforeIme = false)),
            MutableClass(buildOcrCaptureKeyboardPeerClass()),
            MutableClass(buildShutterClickListenerClass(clobberPeer = true)),
        )
        assertThrows(IllegalStateException::class.java) {
            applyMultilingualOcrHooks(InMemoryOcrDexLookup(brokenShutterDex))
        }
    }

    @Test
    fun `extension and peer matchers ignore constructors, static decoys, and non-void methods`() {
        val extClass = MutableClass(
            buildOcrCaptureExtensionClassWithDecoys(),
        )
        val openMethod = findOcrCaptureExtensionOpenMethod(extClass)
        assertNotNull(openMethod)
        assertEquals("open", openMethod!!.name)
        assertEquals("V", openMethod.returnType)

        val peerClass = MutableClass(buildOcrCaptureKeyboardPeerClassWithDecoys())
        val activateMethod = findOcrKeyboardPeerActivationMethod(peerClass)
        assertNotNull(activateMethod)
        assertEquals("activate", activateMethod!!.name)
        val deactivateMethod = findOcrKeyboardPeerDeactivationMethod(peerClass, activateMethod)
        assertNotNull(deactivateMethod)
        assertEquals("deactivate", deactivateMethod!!.name)
    }

    @Test
    fun `patches high-register OcrCaptureKeyboardPeer activation and deactivation via move-object-from16`() {
        val peerClass = MutableClass(buildOcrCaptureKeyboardPeerClass(localCount = 16))
        val activateMethod = findOcrKeyboardPeerActivationMethod(peerClass)!!
        val deactivateMethod = findOcrKeyboardPeerDeactivationMethod(peerClass, activateMethod)!!

        assertTrue(patchOcrKeyboardPeerActivation(activateMethod))
        assertTrue(patchOcrKeyboardPeerDeactivation(deactivateMethod))

        val activatedRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_UI_ON_KEYBOARD_ACTIVATED).reference
        val actInsns = activateMethod.implementation!!.instructions
        actInsns.forEachIndexed { index, insn ->
            if (insn.opcode == Opcode.RETURN_VOID) {
                assertTrue(actInsns[index - 1].isMethodReference(activatedRef))
                assertEquals(Opcode.MOVE_OBJECT_FROM16, actInsns[index - 2].opcode)
            }
        }
        assertAllInvokeRegistersFit35c(actInsns)

        val deactivatedRef = RuntimeAbiCatalog.abi(RuntimeCallId.OCR_UI_ON_KEYBOARD_DEACTIVATED).reference
        val deactInsns = deactivateMethod.implementation!!.instructions
        assertEquals(Opcode.MOVE_OBJECT_FROM16, deactInsns[0].opcode)
        assertTrue(deactInsns[1].isMethodReference(deactivatedRef))
        assertAllInvokeRegistersFit35c(deactInsns)
    }

    @Test
    fun `sanitize_apk_resources stores all native libraries uncompressed before 16KB zipalign`() {
        val sanitizer = Files.readString(
            repositoryRoot().parent.resolve("tools/sanitize_apk_resources.py"),
            StandardCharsets.UTF_8,
        ).replace("\r\n", "\n")

        assertTrue(sanitizer.contains("ZIP_STORED"))
        assertTrue(sanitizer.contains("ZipInfo("))
        assertTrue(sanitizer.contains("date_time=entry.date_time"))
        assertTrue(sanitizer.contains(".so"))
        assertTrue(sanitizer.contains("if entries_to_restore or"))
    }

    private fun assertAllInvokeRegistersFit35c(instructions: List<com.android.tools.smali.dexlib2.iface.instruction.Instruction>) {
        instructions.forEach { insn ->
            if (insn is FiveRegisterInstruction) {
                val regs = listOf(insn.registerC, insn.registerD, insn.registerE, insn.registerF, insn.registerG)
                    .take(insn.registerCount)
                assertTrue("35c registers $regs exceed 15", regs.all { it in 0..15 })
            } else if (insn is RegisterRangeInstruction) {
                assertTrue(insn.registerCount >= 1)
            }
        }
    }

    private fun buildSyntheticMlKitAndVisionHierarchy(): List<MutableClass> {
        val taskImpl = ImmutableClassDef(
            "Lfake/TaskImpl;",
            AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(
                ctor("Lfake/TaskImpl;", emptyList(), 1, 1),
                ImmutableMethod(
                    "Lfake/TaskImpl;",
                    "failCheck",
                    emptyList(),
                    "V",
                    AccessFlags.PRIVATE.value,
                    null,
                    null,
                    implWithStrings(1, 1, "DuplicateTaskCompletionException can only be created from completed Task."),
                ),
            ),
        )
        val textClass = ImmutableClassDef(
            "Lfake/MlText;",
            AccessFlags.PUBLIC.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(ctor("Lfake/MlText;", listOf("Ljava/util/List;"), 2, 2)),
        )
        val elementClass = ImmutableClassDef(
            "Lfake/MlElement;",
            AccessFlags.PUBLIC.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(
                ctor(
                    "Lfake/MlElement;",
                    listOf("Ljava/lang/String;", "Landroid/graphics/Rect;", "Ljava/util/List;", "Ljava/lang/String;"),
                    5,
                    5,
                ),
            ),
        )
        val blockClass = ImmutableClassDef(
            "Lfake/MlBlock;",
            AccessFlags.PUBLIC.value,
            "Lfake/MlElement;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(
                ctor(
                    "Lfake/MlBlock;",
                    listOf(
                        "Ljava/lang/String;",
                        "Landroid/graphics/Rect;",
                        "Ljava/util/List;",
                        "Ljava/lang/String;",
                        "Ljava/util/List;",
                    ),
                    6,
                    6,
                ),
            ),
        )
        val lineClass = ImmutableClassDef(
            "Lfake/MlLine;",
            AccessFlags.PUBLIC.value,
            "Lfake/MlElement;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(
                ctor(
                    "Lfake/MlLine;",
                    listOf(
                        "Ljava/lang/String;",
                        "Landroid/graphics/Rect;",
                        "Ljava/util/List;",
                        "Ljava/lang/String;",
                        "Ljava/util/List;",
                        "F",
                    ),
                    7,
                    7,
                ),
            ),
        )

        val processorInitImpl = MutableMethodImplementation(4).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            addInstruction(BuilderInstruction21c(Opcode.CHECK_CAST, 0, ImmutableTypeReference("Lfake/MlBlock;")))
            addInstruction(BuilderInstruction21c(Opcode.CHECK_CAST, 0, ImmutableTypeReference("Lfake/MlLine;")))
            addInstruction(BuilderInstruction21c(Opcode.CHECK_CAST, 0, ImmutableTypeReference("Lfake/MlElement;")))
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val processor = ImmutableClassDef(
            "Lfake/VisionProcessor;",
            AccessFlags.PUBLIC.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(
                ImmutableMethod(
                    "Lfake/VisionProcessor;",
                    "<clinit>",
                    emptyList(),
                    "V",
                    AccessFlags.STATIC.value or AccessFlags.CONSTRUCTOR.value,
                    null,
                    null,
                    implWithStrings(1, 0, "com/google/android/apps/inputmethod/libs/search/ocr/VisionTextProcessor"),
                ),
                ImmutableMethod(
                    "Lfake/VisionProcessor;",
                    "<init>",
                    listOf(ImmutableMethodParameter("Lfake/MlText;", null, null)),
                    "V",
                    AccessFlags.PUBLIC.value or AccessFlags.CONSTRUCTOR.value,
                    null,
                    null,
                    ImmutableMethodImplementation(4, processorInitImpl.instructions, null, null),
                ),
            ),
        )

        return listOf(taskImpl, textClass, elementClass, blockClass, lineClass, processor).map(::MutableClass)
    }

    private fun buildTextRecognizerModuleClass(registerCount: Int, returnReg: Int): ImmutableClassDef {
        val impl = MutableMethodImplementation(registerCount)
        impl.addInstruction(BuilderInstruction21c(Opcode.CONST_STRING, 0, ImmutableStringReference("play-services-mlkit-text-recognition")))
        impl.addInstruction(BuilderInstruction21c(Opcode.CONST_STRING, 0, ImmutableStringReference("Fail to get TextRecognizer.")))
        impl.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
        impl.addInstruction(BuilderInstruction11x(Opcode.RETURN_OBJECT, returnReg))
        val targetLabel = impl.newLabelForIndex(3)
        impl.addInstruction(3, BuilderInstruction21t(Opcode.IF_EQZ, 0, targetLabel))
        val method = ImmutableMethod(
            "Lfake/Module;",
            "provide",
            emptyList(),
            "Lj$/util/Optional;",
            AccessFlags.PUBLIC.value,
            null,
            null,
            ImmutableMethodImplementation(registerCount, impl.instructions, null, null),
        )
        return ImmutableClassDef(
            "Lfake/Module;",
            AccessFlags.PUBLIC.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(method),
        )
    }

    private fun buildOcrCaptureExtensionClass(localCount: Int, includeWideBeforeIme: Boolean): ImmutableClassDef {
        val paramTypes = if (includeWideBeforeIme) {
            listOf(
                "Landroid/content/Context;",
                "J",
                "Lcom/google/android/libraries/inputmethod/metadata/ImeDef;",
            )
        } else {
            listOf(
                "Landroid/content/Context;",
                "Ljava/lang/Object;",
                "Lcom/google/android/libraries/inputmethod/metadata/ImeDef;",
            )
        }
        val ins = 1 + paramTypes.sumOf { if (it == "J" || it == "D") 2 else 1 }
        val regs = localCount + ins
        val impl = MutableMethodImplementation(regs).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val syntheticBridge = ImmutableMethod(
            "Lfake/Extension;",
            "bridge",
            paramTypes.map { ImmutableMethodParameter(it, null, null) },
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.SYNTHETIC.value,
            null,
            null,
            ImmutableMethodImplementation(
                ins,
                listOf(BuilderInstruction10x(Opcode.RETURN_VOID)),
                null,
                null,
            ),
        )
        val openMethod = ImmutableMethod(
            "Lfake/Extension;",
            "open",
            paramTypes.map { ImmutableMethodParameter(it, null, null) },
            "V",
            AccessFlags.PUBLIC.value,
            null,
            null,
            ImmutableMethodImplementation(regs, impl.instructions, null, null),
        )
        val clinit = ImmutableMethod(
            "Lfake/Extension;",
            "<clinit>",
            emptyList(),
            "V",
            AccessFlags.STATIC.value or AccessFlags.CONSTRUCTOR.value,
            null,
            null,
            implWithStrings(1, 0, "com/google/android/apps/inputmethod/libs/search/ocr/OcrCaptureExtension"),
        )
        return ImmutableClassDef(
            "Lfake/Extension;",
            AccessFlags.PUBLIC.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(clinit, syntheticBridge, openMethod),
        )
    }

    private fun buildOcrCaptureExtensionClassWithDecoys(): ImmutableClassDef {
        val params = listOf(
            ImmutableMethodParameter("Landroid/content/Context;", null, null),
            ImmutableMethodParameter("Lcom/google/android/libraries/inputmethod/metadata/ImeDef;", null, null),
        )
        val body = MutableMethodImplementation(4).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val ctor = ImmutableMethod(
            "Lfake/ExtensionDecoy;",
            "<init>",
            params,
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.CONSTRUCTOR.value,
            null,
            null,
            ImmutableMethodImplementation(4, body.instructions, null, null),
        )
        val staticDecoy = ImmutableMethod(
            "Lfake/ExtensionDecoy;",
            "staticOpen",
            params,
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            null,
            null,
            ImmutableMethodImplementation(4, body.instructions, null, null),
        )
        val nonVoidBody = MutableMethodImplementation(4).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 1))
            addInstruction(BuilderInstruction11x(Opcode.RETURN, 0))
        }
        val nonVoidDecoy = ImmutableMethod(
            "Lfake/ExtensionDecoy;",
            "openBool",
            params,
            "Z",
            AccessFlags.PUBLIC.value,
            null,
            null,
            ImmutableMethodImplementation(4, nonVoidBody.instructions, null, null),
        )
        val realOpen = ImmutableMethod(
            "Lfake/ExtensionDecoy;",
            "open",
            params,
            "V",
            AccessFlags.PUBLIC.value,
            null,
            null,
            ImmutableMethodImplementation(4, body.instructions, null, null),
        )
        val clinit = ImmutableMethod(
            "Lfake/ExtensionDecoy;",
            "<clinit>",
            emptyList(),
            "V",
            AccessFlags.STATIC.value or AccessFlags.CONSTRUCTOR.value,
            null,
            null,
            implWithStrings(1, 0, "com/google/android/apps/inputmethod/libs/search/ocr/OcrCaptureExtension"),
        )
        return ImmutableClassDef(
            "Lfake/ExtensionDecoy;",
            AccessFlags.PUBLIC.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptyList(),
            emptyList(),
            listOf(clinit, ctor, staticDecoy, nonVoidDecoy, realOpen),
        )
    }

    private fun buildOcrCaptureKeyboardPeerClass(localCount: Int = 1): ImmutableClassDef {
        val activeField = ImmutableFieldReference("Lfake/Peer;", "isActive", "Z")
        val otherField = ImmutableFieldReference("Lfake/Peer;", "otherFlag", "Z")

        val actThisReg = localCount
        val actRegs = localCount + 3
        val activateImpl = MutableMethodImplementation(actRegs).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 1))
            addInstruction(
                BuilderInstruction22c(
                    Opcode.IPUT_BOOLEAN,
                    0,
                    if (actThisReg <= 15) actThisReg else 1,
                    activeField,
                ),
            )
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
            val earlyReturnLabel = newLabelForIndex(3)
            addInstruction(1, BuilderInstruction21t(Opcode.IF_EQZ, 0, earlyReturnLabel))
        }
        val activateMethod = ImmutableMethod(
            "Lfake/Peer;",
            "activate",
            listOf(
                ImmutableMethodParameter("Landroid/view/inputmethod/EditorInfo;", null, null),
                ImmutableMethodParameter("Ljava/lang/Object;", null, null),
            ),
            "V",
            AccessFlags.PUBLIC.value,
            null,
            null,
            ImmutableMethodImplementation(actRegs, activateImpl.instructions, null, null),
        )

        val deactThisReg = localCount
        val deactRegs = localCount + 1
        val deactivateImpl = MutableMethodImplementation(deactRegs).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            addInstruction(
                BuilderInstruction22c(
                    Opcode.IPUT_BOOLEAN,
                    0,
                    if (deactThisReg <= 15) deactThisReg else 1,
                    activeField,
                ),
            )
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val deactivateMethod = ImmutableMethod(
            "Lfake/Peer;",
            "deactivate",
            emptyList(),
            "V",
            AccessFlags.PUBLIC.value,
            null,
            null,
            ImmutableMethodImplementation(deactRegs, deactivateImpl.instructions, null, null),
        )

        val cleanupImpl = MutableMethodImplementation(3).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            addInstruction(BuilderInstruction22c(Opcode.IPUT_BOOLEAN, 0, 2, otherField))
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val cleanupMethod = ImmutableMethod(
            "Lfake/Peer;",
            "cleanup",
            emptyList(),
            "V",
            AccessFlags.PRIVATE.value,
            null,
            null,
            ImmutableMethodImplementation(3, cleanupImpl.instructions, null, null),
        )

        val syntheticDeactivate = ImmutableMethod(
            "Lfake/Peer;",
            "synthDeactivate",
            emptyList(),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.SYNTHETIC.value,
            null,
            null,
            ImmutableMethodImplementation(deactRegs, deactivateImpl.instructions, null, null),
        )

        val clinit = ImmutableMethod(
            "Lfake/Peer;",
            "<clinit>",
            emptyList(),
            "V",
            AccessFlags.STATIC.value or AccessFlags.CONSTRUCTOR.value,
            null,
            null,
            implWithStrings(1, 0, "com/google/android/apps/inputmethod/libs/search/ocr/OcrCaptureKeyboardPeer"),
        )

        return ImmutableClassDef(
            "Lfake/Peer;",
            AccessFlags.PUBLIC.value,
            "Ljava/lang/Object;",
            emptyList(),
            null,
            emptyList(),
            listOf(
                ImmutableField("Lfake/Peer;", "isActive", "Z", AccessFlags.PRIVATE.value, null, null, null),
                ImmutableField("Lfake/Peer;", "otherFlag", "Z", AccessFlags.PRIVATE.value, null, null, null),
            ),
            listOf(clinit, activateMethod, deactivateMethod, cleanupMethod, syntheticDeactivate),
        )
    }

    private fun buildOcrCaptureKeyboardPeerClassWithDecoys(): ImmutableClassDef {
        val base = buildOcrCaptureKeyboardPeerClass()
        val activeField = ImmutableFieldReference("Lfake/Peer;", "isActive", "Z")
        val initImpl = MutableMethodImplementation(2).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            addInstruction(BuilderInstruction22c(Opcode.IPUT_BOOLEAN, 0, 1, activeField))
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val ctor = ImmutableMethod(
            "Lfake/Peer;",
            "<init>",
            emptyList(),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.CONSTRUCTOR.value,
            null,
            null,
            ImmutableMethodImplementation(2, initImpl.instructions, null, null),
        )
        val staticActivate = ImmutableMethod(
            "Lfake/Peer;",
            "staticActivate",
            listOf(
                ImmutableMethodParameter("Landroid/view/inputmethod/EditorInfo;", null, null),
                ImmutableMethodParameter("Ljava/lang/Object;", null, null),
            ),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            null,
            null,
            implWithStrings(3, 0, "ignored"),
        )
        val staticDeactivateImpl = MutableMethodImplementation(2).apply {
            addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
            addInstruction(BuilderInstruction22c(Opcode.IPUT_BOOLEAN, 0, 1, activeField))
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val staticDeactivate = ImmutableMethod(
            "Lfake/Peer;",
            "staticDeactivate",
            emptyList(),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.STATIC.value,
            null,
            null,
            ImmutableMethodImplementation(2, staticDeactivateImpl.instructions, null, null),
        )
        return ImmutableClassDef(
            base.type,
            base.accessFlags,
            base.superclass,
            base.interfaces,
            base.sourceFile,
            base.annotations,
            base.fields,
            base.methods + listOf(ctor, staticActivate, staticDeactivate),
        )
    }

    private class InMemoryOcrDexLookup(
        private val classes: List<MutableClass>,
    ) : OcrDexLookup {
        private val byType = classes.associateBy { it.type }

        override fun findClass(predicate: (ClassDef) -> Boolean): ClassDef? =
            classes.firstOrNull(predicate)

        override fun classByType(type: String): ClassDef? = byType[type]

        override fun findMutableClass(predicate: (ClassDef) -> Boolean): MutableClass? =
            classes.firstOrNull(predicate)
    }

    private fun buildShutterClickListenerClass(clobberPeer: Boolean): ImmutableClassDef {
        val impl = MutableMethodImplementation(16).apply {
            addInstruction(BuilderInstruction21c(Opcode.CONST_STRING, 0, ImmutableStringReference("The last frame bitmap isn't initialized.")))
            addInstruction(
                BuilderInstruction35c(
                    Opcode.INVOKE_INTERFACE,
                    2,
                    0,
                    2,
                    0,
                    0,
                    0,
                    ImmutableMethodReference(
                        "Lcom/google/mlkit/vision/text/TextRecognizer;",
                        "b",
                        listOf("Lfake/InputImage;"),
                        "Lfake/Task;",
                    ),
                ),
            )
            addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
            if (clobberPeer) {
                addInstruction(BuilderInstruction11n(Opcode.CONST_4, 14, 0))
            }
            addInstruction(BuilderInstruction21c(Opcode.NEW_INSTANCE, 2, ImmutableTypeReference("Lfake/SuccessListener;")))
            addInstruction(
                BuilderInstruction35c(
                    Opcode.INVOKE_DIRECT,
                    2,
                    2,
                    14,
                    0,
                    0,
                    0,
                    ImmutableMethodReference(
                        "Lfake/SuccessListener;",
                        "<init>",
                        listOf("Lfake/Peer;"),
                        "V",
                    ),
                ),
            )
            addInstruction(
                BuilderInstruction35c(
                    Opcode.INVOKE_DIRECT,
                    3,
                    2,
                    13,
                    6,
                    0,
                    0,
                    ImmutableMethodReference(
                        "Lfake/FailureListener;",
                        "<init>",
                        listOf("Ljava/lang/Object;", "I"),
                        "V",
                    ),
                ),
            )
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        val onClick = ImmutableMethod(
            "Lfake/ClickListener;",
            "onClick",
            listOf(ImmutableMethodParameter("Landroid/view/View;", null, null)),
            "V",
            AccessFlags.PUBLIC.value,
            null,
            null,
            ImmutableMethodImplementation(16, impl.instructions, null, null),
        )
        return ImmutableClassDef(
            "Lfake/ClickListener;",
            AccessFlags.PUBLIC.value,
            "Ljava/lang/Object;",
            listOf("Landroid/view/View\$OnClickListener;"),
            null,
            emptyList(),
            emptyList(),
            listOf(onClick),
        )
    }

    private fun ctor(
        owner: String,
        params: List<String>,
        registers: Int,
        ins: Int,
    ): ImmutableMethod {
        val impl = MutableMethodImplementation(registers).apply {
            addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        }
        return ImmutableMethod(
            owner,
            "<init>",
            params.map { ImmutableMethodParameter(it, null, null) },
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.CONSTRUCTOR.value,
            null,
            null,
            ImmutableMethodImplementation(registers, impl.instructions, null, null),
        )
    }

    private fun implWithStrings(
        registers: Int,
        reg: Int,
        vararg strings: String,
    ): ImmutableMethodImplementation {
        val impl = MutableMethodImplementation(registers)
        strings.forEach { value ->
            impl.addInstruction(BuilderInstruction21c(Opcode.CONST_STRING, reg, ImmutableStringReference(value)))
        }
        impl.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        return ImmutableMethodImplementation(registers, impl.instructions, null, null)
    }

    private fun read(relativePath: String): String =
        Files.readString(repositoryRoot().resolve(relativePath), StandardCharsets.UTF_8)
            .replace("\r\n", "\n")

    private fun repositoryRoot(): Path {
        val workingDirectory = Path.of("").toAbsolutePath().normalize()
        return generateSequence(workingDirectory) { it.parent }
            .firstOrNull { Files.isRegularFile(it.resolve("settings.gradle.kts")) }
            ?: error("Could not locate repository root from $workingDirectory")
    }
}
