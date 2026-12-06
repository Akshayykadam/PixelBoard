package com.akshaykadam.pixelboard.patches.gboard.features.packagerename

import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_PATCHED_PACKAGE_NAME
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction10x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11n
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction11x
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21c
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction21t
import com.android.tools.smali.dexlib2.builder.instruction.BuilderInstruction35c
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction10x
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableTypeReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardPackageRenameLocalSignerPatchTest {
    @Test
    fun `validates empty blank and 64-hex digests`() {
        assertTrue(isValidSigningCertificateSha256(null))
        assertTrue(isValidSigningCertificateSha256(""))
        assertTrue(isValidSigningCertificateSha256("   "))
        assertTrue(isValidSigningCertificateSha256(SAMPLE_DIGEST_LOWER))
        assertTrue(isValidSigningCertificateSha256("  $SAMPLE_DIGEST_LOWER  "))

        assertFalse(isValidSigningCertificateSha256("not-hex"))
        assertFalse(isValidSigningCertificateSha256("07e18f"))
    }

    @Test
    fun `patches startup check with package allowance when digest is omitted`() {
        val method = createStartupCheckMethod("Lslk;")

        patchStartupSigningCertificateCheck(
            method = method,
            verifier = "Lslk;",
            hexEncoder = "Lxnn;",
            signingCertificate = null,
        )

        val instructions = method.implementation!!.instructions
        val strings = instructions
            .filterIsInstance<ReferenceInstruction>()
            .mapNotNull { (it.reference as? StringReference)?.string }
        assertTrue(strings.contains(GBOARD_PATCHED_PACKAGE_NAME))
        assertFalse(strings.contains(SAMPLE_DIGEST_UPPER))

        val addedBranch = instructions.last { it.opcode == Opcode.IF_NEZ } as BuilderOffsetInstruction
        assertTrue(instructions[addedBranch.target.location.index] is Instruction10x)
        assertEquals(Opcode.RETURN_VOID, instructions[addedBranch.target.location.index].opcode)
        assertFalse(
            instructions.any {
                (it as? ReferenceInstruction)?.reference?.toString()?.contains("Lslk;->b(") == true
            },
        )
    }

    @Test
    fun `patches startup check with package allowance when digest is empty`() {
        val method = createStartupCheckMethod("Lvmo;")

        patchStartupSigningCertificateCheck(
            method = method,
            verifier = "Lvmo;",
            hexEncoder = "Laaig;",
            signingCertificate = "",
        )

        val strings = method.implementation!!.instructions
            .filterIsInstance<ReferenceInstruction>()
            .mapNotNull { (it.reference as? StringReference)?.string }
        assertTrue(strings.contains(GBOARD_PATCHED_PACKAGE_NAME))
    }

    @Test
    fun `patches startup check with exact digest check when configured`() {
        val method = createStartupCheckMethod("Lslk;")

        patchStartupSigningCertificateCheck(
            method = method,
            verifier = "Lslk;",
            hexEncoder = "Lxnn;",
            signingCertificate = SAMPLE_DIGEST_LOWER,
        )

        val instructions = method.implementation!!.instructions
        val strings = instructions
            .filterIsInstance<ReferenceInstruction>()
            .mapNotNull { (it.reference as? StringReference)?.string }
        assertTrue(strings.contains(GBOARD_PATCHED_PACKAGE_NAME))
        assertTrue(strings.contains(SAMPLE_DIGEST_UPPER))
        assertTrue(
            instructions.any {
                (it as? ReferenceInstruction)?.reference?.toString() ==
                    "Lslk;->b(Landroid/content/Context;)[B"
            },
        )
    }

    @Test
    fun `rejects malformed non-empty digest`() {
        val method = createStartupCheckMethod("Lslk;")

        assertThrows(IllegalStateException::class.java) {
            patchStartupSigningCertificateCheck(
                method = method,
                verifier = "Lslk;",
                hexEncoder = "Lxnn;",
                signingCertificate = "invalid",
            )
        }
    }

    private fun createStartupCheckMethod(verifier: String): MutableMethod {
        val impl = MutableMethodImplementation(15)
        impl.addInstruction(
            BuilderInstruction35c(
                Opcode.INVOKE_VIRTUAL,
                1,
                14,
                0,
                0,
                0,
                0,
                ImmutableMethodReference(
                    "Landroid/content/Context;",
                    "getPackageName",
                    emptyList(),
                    "Ljava/lang/String;",
                ),
            ),
        )
        impl.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT_OBJECT, 0))
        impl.addInstruction(
            BuilderInstruction35c(
                Opcode.INVOKE_STATIC,
                2,
                14,
                0,
                0,
                0,
                0,
                ImmutableMethodReference(
                    verifier,
                    "a",
                    listOf("Landroid/content/Context;", "Ljava/lang/String;"),
                    "Z",
                ),
            ),
        )
        impl.addInstruction(BuilderInstruction11x(Opcode.MOVE_RESULT, 0))
        impl.addInstruction(
            BuilderInstruction21c(
                Opcode.NEW_INSTANCE,
                0,
                ImmutableTypeReference("Ljava/lang/IllegalStateException;"),
            ),
        )
        impl.addInstruction(BuilderInstruction11n(Opcode.CONST_4, 0, 0))
        impl.addInstruction(BuilderInstruction10x(Opcode.RETURN_VOID))
        val acceptLabel = impl.newLabelForIndex(6)
        impl.addInstruction(4, BuilderInstruction21t(Opcode.IF_NEZ, 0, acceptLabel))

        val baseImpl = ImmutableMethodImplementation(15, impl.instructions, null, null)
        val immutableMethod = ImmutableMethod(
            "Lmi;",
            "run",
            emptyList(),
            "V",
            AccessFlags.PUBLIC.value or AccessFlags.FINAL.value,
            null,
            null,
            baseImpl,
        )
        return immutableMethod.toMutable()
    }

    private companion object {
        const val SAMPLE_DIGEST_LOWER =
            "07e18f42ec4f5f179dd25b8efab17c992a1fabf7e2deb37e4c4972e9e830e63d"
        const val SAMPLE_DIGEST_UPPER =
            "07E18F42EC4F5F179DD25B8EFAB17C992A1FABF7E2DEB37E4C4972E9E830E63D"
    }
}
