package com.akshaykadam.pixelboard.patches.gboard.features.writingtools

import com.akshaykadam.pixelboard.patches.gboard.shared.runtimeabi.RuntimeCallId
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardAiWritingTools1883HandlerTagPatchSourceTest {
    @Test
    fun `1883 handler tag patch restores current handler and ever provisioned tags via runtime ABI`() {
        val patchSource = Files.readString(
            repositoryRoot().resolve(
                "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                    "features/writingtools/GboardAiWritingTools1883HandlerTagPatch.kt",
            ),
        )

        assertTrue(patchSource.contains("ProofreadModelProvisionedTag"))
        assertTrue(patchSource.contains("CurrentHandlerModelProvisionedTag"))
        assertTrue(patchSource.contains("HandlerEverProvisionedTag"))
        assertTrue(patchSource.contains("genai_handler_ever_provisioned"))
        assertTrue(
            patchSource.contains(
                RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_RESOLVE_CURRENT_HANDLER_TYPE.name,
            ),
        )
        assertTrue(
            patchSource.contains(
                RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_SHOULD_PRESERVE_EVER_PROVISIONED.name,
            ),
        )
        assertTrue(
            patchSource.contains(
                RuntimeCallId.AI_WRITING_TOOLS_HANDLER_TAG_RUNTIME_TRACK_HANDLER_TAG_UPDATE.name,
            ),
        )
    }

    private fun repositoryRoot(): Path {
        val workingDirectory = Path.of("").toAbsolutePath().normalize()
        return generateSequence(workingDirectory) { it.parent }
            .firstOrNull { Files.isRegularFile(it.resolve("settings.gradle.kts")) }
            ?: error("Could not locate repository root from $workingDirectory")
    }
}
