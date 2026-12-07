package com.akshaykadam.pixelboard.patches.gboard.features.undo

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardUndoUnlimitedPatchSourceTest {
    @Test
    fun `undo unlimited patch bypasses eviction and is wired into settings patch`() {
        val patchSource = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "features/undo/GboardUndoUnlimitedPatch.kt",
        )
        assertTrue(patchSource.contains("private const val UNDO_OFFER_TRACE_NAME = \"UndoStack.offer\""))
        assertTrue(patchSource.contains("private const val MONOTONIC_CHUNK_ASSERT_MSG = \"Chunk ID must be monotonically incremental\""))
        assertTrue(patchSource.contains("private const val UNDO_BUFFER_CHAR_CAP = 0x10000L"))
        assertTrue(patchSource.contains("goto :pixelboard_undo_post_evict"))

        val undoSettings = read(
            "extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/" +
                "settings/GboardUndoSettings.java",
        )
        assertTrue(undoSettings.contains("return 1_000_000L;"))

        val settingsPatch = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "shared/GboardPatchesSettingsPatch.kt",
        )
        assertTrue(settingsPatch.contains("        gboardUndoUnlimitedPatch,\n"))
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
