package com.akshaykadam.pixelboard.patches.gboard.features.rambler

import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardRamblerLimitBannerPatchSourceTest {
    @Test
    fun `limit banner rounds the session cap up to whole minutes and is wired into the bundle`() {
        val root = generateSequence(Path.of("").toAbsolutePath()) { it.parent }
            .first { Files.isRegularFile(it.resolve("settings.gradle.kts")) }
        val base = "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/"
        val source = Files.readString(root.resolve(base + "features/rambler/GboardRamblerLimitBannerPatch.kt"))
        assertTrue(source.contains("isReference(\"onTimeoutApproaching: %s remaining\")"))
        assertTrue(source.contains("isReference(\"agentic_dictation_session_limit_reminder\")"))
        assertTrue(source.contains("val site = sites.singleOrNull() ?: return@execute"))
        // 290 s + 59 s = 349 s, which toMinutes() floors to 5.
        assertTrue(source.contains("add-int/lit8 v\$v, v\$v, 0x3b"))
        val settings = Files.readString(root.resolve(base + "shared/GboardPatchesSettingsPatch.kt"))
        assertTrue(settings.contains("        gboardRamblerLimitBannerPatch,\n"))
    }
}
