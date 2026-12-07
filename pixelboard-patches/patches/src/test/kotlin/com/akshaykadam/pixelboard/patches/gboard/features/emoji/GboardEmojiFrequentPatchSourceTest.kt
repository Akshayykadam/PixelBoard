package com.akshaykadam.pixelboard.patches.gboard.features.emoji

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardEmojiFrequentPatchSourceTest {
    @Test
    fun `frequent emoji patch hooks EmojiSharesHistory and is wired into settings patch`() {
        val patchSource = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "features/emoji/GboardEmojiFrequentPatch.kt",
        )
        assertTrue(patchSource.contains("EMOJI_RUNTIME_RESOLVE_USE_CACHE"))
        assertTrue(patchSource.contains("EMOJI_RUNTIME_RESOLVE_SHARES_QUERY"))
        assertTrue(patchSource.contains("EMOJI_RUNTIME_RESOLVE_CATEGORY_TITLE"))
        assertTrue(patchSource.contains("ORDER BY last_shared_timestamp DESC LIMIT ?"))

        val runtimeAbi = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "shared/runtimeabi/RuntimeAbi.kt",
        )
        assertTrue(runtimeAbi.contains("EMOJI_RUNTIME_RESOLVE_USE_CACHE"))
        assertTrue(runtimeAbi.contains("EMOJI_RUNTIME_RESOLVE_SHARES_QUERY"))
        assertTrue(runtimeAbi.contains("EMOJI_RUNTIME_RESOLVE_CATEGORY_TITLE"))

        val settingsPatch = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "shared/GboardPatchesSettingsPatch.kt",
        )
        assertTrue(settingsPatch.contains("        gboardEmojiFrequentPatch,\n"))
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
