package com.akshaykadam.pixelboard.patches.gboard.features.phenotype

import com.akshaykadam.pixelboard.patches.gboard.shared.GboardFlagFamilyArgumentShape
import com.akshaykadam.pixelboard.patches.gboard.shared.GboardFlagFamilyFeature
import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardPhenotypeBaselinePatchSourceTest {
    @Test
    fun phenotypeBaselineRunsBeforeFeatureFlagOverrides() {
        val baseline = GboardFlagFamilyFeature.PHENOTYPE_BASELINE
        assertEquals(100, baseline.compositionOrder)
        assertTrue(baseline.compositionOrder < GboardFlagFamilyFeature.ADVANCED_VOICE_TYPING.compositionOrder)
        assertTrue(baseline.compositionOrder < GboardFlagFamilyFeature.AI_WRITING_TOOLS.compositionOrder)
        assertEquals(
            RuntimeCallId.PHENOTYPE_RUNTIME_APPLY_BASELINE_FLAG_VALUE,
            baseline.runtimeCall,
        )
        assertEquals(GboardFlagFamilyArgumentShape.RECEIVER_AND_RESULT, baseline.argumentShape)
    }

    @Test
    fun patchRegistersViaComposerAndSettingsDependencies() {
        val patchSource = readSource(
            "features/phenotype/GboardPhenotypeBaselinePatch.kt",
        )
        val settingsSource = readSource(
            "shared/GboardPatchesSettingsPatch.kt",
        )
        val runtimeAbiSource = readSource(
            "shared/runtimeabi/RuntimeAbi.kt",
        )

        assertTrue(patchSource.contains("gboardFlagFamilyFeaturePatch("))
        assertTrue(patchSource.contains("GboardFlagFamilyFeature.PHENOTYPE_BASELINE"))
        assertTrue(settingsSource.contains("gboardPhenotypeBaselinePatch"))
        assertTrue(runtimeAbiSource.contains("PHENOTYPE_RUNTIME_APPLY_BASELINE_FLAG_VALUE"))
    }

    private fun readSource(relativePath: String): String = String(
        Files.readAllBytes(
            Path.of(
                "src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/$relativePath",
            ),
        ),
        StandardCharsets.UTF_8,
    )
}
