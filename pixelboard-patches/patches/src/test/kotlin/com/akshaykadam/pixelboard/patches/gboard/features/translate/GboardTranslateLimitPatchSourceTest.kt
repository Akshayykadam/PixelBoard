package com.akshaykadam.pixelboard.patches.gboard.features.translate

import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardTranslateLimitPatchSourceTest {
    @Test
    fun `translate limit patch clears input filters and raises query limit and is wired into settings patch`() {
        val patchSource = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "features/translate/GboardTranslateLimitPatch.kt",
        )
        assertTrue(patchSource.contains("com/google/android/apps/inputmethod/libs/translate/TranslateKeyboard;"))
        assertTrue(patchSource.contains("Landroid/widget/TextView;->setFilters([Landroid/text/InputFilter;)V"))
        assertTrue(patchSource.contains("private const val QUERY_IGNORED_MSG = \"Query ignored, length exceeds %d.\""))
        assertTrue(patchSource.contains("private const val STOCK_TRANSLATE_QUERY_LIMIT = 0x2000L"))
        assertTrue(patchSource.contains("const v\$limitReg, 0x7fffffff"))
        assertTrue(patchSource.contains("TRANSLATE_RUNTIME_TRANSLATE_IF_NEEDED"))
        assertTrue(patchSource.contains("ThrottledTranslator"))
        assertTrue(patchSource.contains("GoogleCloudTranslator"))

        val runtimeSource = read(
            "extensions/extension/src/main/java/com/akshaykadam/pixelboard/extension/" +
                "translate/GboardTranslateRuntime.java",
        )
        assertTrue(runtimeSource.contains("public static boolean translateIfNeeded("))
        assertTrue(runtimeSource.contains("MAX_CHUNK_ENCODED_BYTES = 1400"))

        val settingsPatch = read(
            "patches/src/main/kotlin/com/akshaykadam/pixelboard/patches/gboard/" +
                "shared/GboardPatchesSettingsPatch.kt",
        )
        assertTrue(settingsPatch.contains("        gboardTranslateLimitPatch,\n"))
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
