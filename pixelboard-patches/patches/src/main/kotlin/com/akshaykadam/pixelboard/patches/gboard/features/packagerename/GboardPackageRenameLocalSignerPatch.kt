package com.akshaykadam.pixelboard.patches.gboard.features.packagerename

import com.akshaykadam.pixelboard.patches.gboard.shared.GboardMethodTarget
import com.akshaykadam.pixelboard.patches.gboard.shared.findMutableMethodOrThrow
import com.akshaykadam.pixelboard.patches.gboard.shared.gboardPatchesExtensionCarrierPatch
import com.akshaykadam.pixelboard.patches.gboard.shared.isInvoke
import com.akshaykadam.pixelboard.patches.gboard.shared.isRegisterOperation
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallEmitter
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_18610_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1883_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_1884_RELEASE
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_PATCHED_PACKAGE_NAME
import com.akshaykadam.pixelboard.patches.shared.ExternalLabel
import com.akshaykadam.pixelboard.patches.shared.MutableMethod
import com.akshaykadam.pixelboard.patches.shared.addInstructionsWithLabels
import com.akshaykadam.pixelboard.patches.shared.bytecodePatch
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import java.util.Locale

internal const val SIGNING_CERTIFICATE_SHA256_OPTION = "signing_certificate_sha256"
private val certificateDigestPattern = Regex("[0-9A-Fa-f]{64}")
private data class SigningCheck(val owner: String, val verifier: String)

private val signingChecks = mapOf(
    GBOARD_18610_RELEASE to SigningCheck("Lme;", "Lvmo;"),
    GBOARD_1883_RELEASE to SigningCheck("Lmi;", "Lslk;"),
    GBOARD_1884_RELEASE to SigningCheck("Lmi;", "Lslm;"),
)

internal fun isValidSigningCertificateSha256(value: String?): Boolean =
    value.isNullOrBlank() || certificateDigestPattern.matches(value.trim())

internal fun gboardLocalSigningCertificatePatch(signingCertificate: () -> String?) = bytecodePatch(
    description = "Trust the configured PixelBoard certificate for the renamed app's startup check.",
) {
    dependsOn(gboardPatchesExtensionCarrierPatch)

    execute {
        val version = packageMetadata.versionName
        val (owner, verifier) = signingChecks[version] ?: return@execute

        val method = findMutableMethodOrThrow(GboardMethodTarget(owner, "run", emptyList(), "V"))
        patchStartupSigningCertificateCheck(
            method = method,
            verifier = verifier,
            signingCertificate = signingCertificate(),
        )
    }
}

internal fun patchStartupSigningCertificateCheck(
    method: MutableMethod,
    verifier: String,
    signingCertificate: String?,
) {
    val rawDigest = signingCertificate?.trim()
    val digest = if (rawDigest.isNullOrEmpty()) {
        null
    } else {
        rawDigest.uppercase(Locale.ROOT).also { normalized ->
            check(certificateDigestPattern.matches(normalized)) {
                "Package Rename requires a valid 64-character SHA-256 signing certificate digest."
            }
        }
    }

    val implementation = checkNotNull(method.implementation)
    check(implementation.registerCount == 15) { "Unexpected startup certificate check register count" }
    val instructions = implementation.instructions
    val checkIndex = instructions.indices.singleOrNull { index ->
        instructions[index].isInvoke(
            "INVOKE_STATIC", "${verifier}->a(Landroid/content/Context;Ljava/lang/String;)Z", 14, 0,
        ) &&
            instructions.getOrNull(index - 1)?.isRegisterOperation("MOVE_RESULT_OBJECT", 0) == true &&
            instructions.getOrNull(index - 2)?.isInvoke(
                "INVOKE_VIRTUAL", "Landroid/content/Context;->getPackageName()Ljava/lang/String;", 14,
            ) == true &&
            instructions.getOrNull(index + 1)?.isRegisterOperation("MOVE_RESULT", 0) == true &&
            instructions.getOrNull(index + 2)?.isRegisterOperation("IF_NEZ", 0) == true
    } ?: error("Could not identify the check of Gboard's own signing certificate")

    val stockBranch = instructions[checkIndex + 2] as BuilderOffsetInstruction
    val accept = instructions[stockBranch.target.location.index]
    val reject = instructions[checkIndex + 3]
    // Keep the stock check and rejection path. The added allowance applies only to
    // the app's own package during startup, where no caller-supplied package is involved.
    // When no certificate digest is configured (e.g. Morphe Manager on-device signing),
    // allow the renamed package at startup without weakening caller signature checks.
    if (digest != null) {
        val matchSigner = RuntimeCallEmitter.invoke(
            RuntimeCallId.PIXELBOARD_SIGNING_MATCHES_CURRENT_SIGNER, "v14, v1",
        )
        method.addInstructionsWithLabels(
            checkIndex + 3,
            """
                const-string v0, "$GBOARD_PATCHED_PACKAGE_NAME"
                invoke-virtual {v14}, Landroid/content/Context;->getPackageName()Ljava/lang/String;
                move-result-object v1
                invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                move-result v0
                if-eqz v0, :stock_rejection
                const-string v1, "$digest"
                $matchSigner
                move-result v0
                if-nez v0, :stock_acceptance
            """.trimIndent(),
            ExternalLabel("stock_rejection", reject),
            ExternalLabel("stock_acceptance", accept),
        )
    } else {
        method.addInstructionsWithLabels(
            checkIndex + 3,
            """
                const-string v0, "$GBOARD_PATCHED_PACKAGE_NAME"
                invoke-virtual {v14}, Landroid/content/Context;->getPackageName()Ljava/lang/String;
                move-result-object v1
                invoke-virtual {v0, v1}, Ljava/lang/String;->equals(Ljava/lang/Object;)Z
                move-result v0
                if-nez v0, :stock_acceptance
            """.trimIndent(),
            ExternalLabel("stock_acceptance", accept),
        )
    }
}
