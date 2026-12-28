package com.akshaykadam.pixelboard.patches.gboard.registry

import com.google.gson.JsonParser
import com.akshaykadam.pixelboard.patches.gboard.features.packagerename.gboardPackageRenameResourcePatch
import com.akshaykadam.pixelboard.patches.gboard.features.packagerename.SIGNING_CERTIFICATE_SHA256_OPTION
import com.akshaykadam.pixelboard.patches.gboard.features.phenotype.gboardPhenotypeBaselinePatch
import com.akshaykadam.pixelboard.patches.shared.Constants.COMPATIBILITY_GBOARD
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_PACKAGE_NAME
import com.akshaykadam.pixelboard.patches.shared.Constants.GBOARD_PATCHED_PACKAGE_NAME
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Path
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class GboardPackageRenamePatchContractTest {
    private val repositoryRoot = findRepositoryRoot()

    @Test
    fun `public patch keeps exact install time metadata dependency and compatibility`() {
        val patch = gboardPackageRenamePatch

        assertEquals("Package Rename", patch.name)
        assertEquals(PACKAGE_RENAME_DESCRIPTION, patch.description)
        assertTrue(patch.default)
        assertEquals(setOf(APP_DISPLAY_NAME_OPTION_KEY, SIGNING_CERTIFICATE_SHA256_OPTION), patch.options.keys)
        val option = patch.options[APP_DISPLAY_NAME_OPTION_KEY]
        assertEquals(APP_DISPLAY_NAME_OPTION_DESCRIPTION, option.description)
        assertEquals(APP_DISPLAY_NAME_DEFAULT, option.default)
        assertEquals(APP_DISPLAY_NAME_DEFAULT, option.value)
        assertTrue(option.required)
        assertEquals("kotlin.String", option.type.toString())
        assertEquals(APP_DISPLAY_NAME_PRESETS, option.values)
        assertFalse(patch.options[SIGNING_CERTIFICATE_SHA256_OPTION].required)
        assertEquals(3, patch.dependencies.size)
        assertTrue(patch.dependencies.contains(gboardPackageRenameResourcePatch))
        assertTrue(patch.dependencies.contains(gboardPhenotypeBaselinePatch))
        assertEquals("com.google.android.inputmethod.latin", GBOARD_PACKAGE_NAME)
        assertEquals("com.akshaykadam.pixelboard", GBOARD_PATCHED_PACKAGE_NAME)

        val compatibilities = checkNotNull(patch.compatibility)
        assertEquals(1, compatibilities.size)
        assertSame(COMPATIBILITY_GBOARD, compatibilities.single())
        assertEquals(GBOARD_PACKAGE_NAME, compatibilities.single().packageName)
        assertEquals(
            listOf(
                TARGET_VERSION,
                TARGET_VERSION_1831,
                TARGET_VERSION_1831_RELEASE,
                TARGET_VERSION_1841_RELEASE,
                TARGET_VERSION_1853_RELEASE,
                TARGET_VERSION_1863_RELEASE,
                TARGET_VERSION_18610_RELEASE,
                TARGET_VERSION_1883_RELEASE,
                TARGET_VERSION_1884_RELEASE,
            ),
            compatibilities.single().targets.map { target -> target.version },
        )
        assertTrue(compatibilities.single().targets.none { target -> target.isExperimental })
    }

    @Test
    fun `active inventory matches registrations with package rename exactly once`() {
        val patches = generatedPublishedPatches()

        assertMatchesPublishedRegistrationCount(patches.size)
        val rows = patches.filter { row -> row.get("name").asString == "Package Rename" }
        assertEquals(1, rows.size)
        val row = rows.single()
        assertTrue(row.get("use").asBoolean)
        assertEquals(PACKAGE_RENAME_DESCRIPTION, row.get("description").asString)
        assertTrue(row.getAsJsonArray("dependencies").isEmpty)
        val options = row.getAsJsonArray("options")
        assertEquals(2, options.size())
        val option = options.map { it.asJsonObject }.single { it.get("key").asString == APP_DISPLAY_NAME_OPTION_KEY }
        assertEquals(APP_DISPLAY_NAME_OPTION_KEY, option.get("key").asString)
        assertEquals(APP_DISPLAY_NAME_OPTION_TITLE, option.get("title").asString)
        assertEquals(APP_DISPLAY_NAME_OPTION_DESCRIPTION, option.get("description").asString)
        assertEquals(APP_DISPLAY_NAME_DEFAULT, option.get("default").asString)
        assertTrue(option.get("required").asBoolean)
        assertEquals("kotlin.String", option.get("type").asString)
        assertEquals(
            APP_DISPLAY_NAME_PRESETS.entries.map { entry -> entry.key to entry.value },
            option.getAsJsonObject("values").entrySet().map { entry ->
                entry.key to entry.value.asString
            },
        )
        val packages = row.getAsJsonObject("compatiblePackages")
        assertEquals(setOf(GBOARD_PACKAGE_NAME), packages.keySet())
        assertEquals(
            listOf(
                TARGET_VERSION,
                TARGET_VERSION_1831,
                TARGET_VERSION_1831_RELEASE,
                TARGET_VERSION_1841_RELEASE,
                TARGET_VERSION_1853_RELEASE,
                TARGET_VERSION_1863_RELEASE,
                TARGET_VERSION_18610_RELEASE,
                TARGET_VERSION_1883_RELEASE,
                TARGET_VERSION_1884_RELEASE,
            ),
            packages.getAsJsonArray(GBOARD_PACKAGE_NAME).map { it.asString },
        )
    }

    @Test
    fun `package rename adds no runtime binding family or flag factory`() {
        val profile = JsonParser.parseString(readSource(BINDINGS_PROFILE_PATH)).asJsonObject

        assertEquals("18.0.3", profile.get("target_version").asString)
        val bindings = profile.getAsJsonObject("bindings")
        assertFalse(bindings.has("flag_factory"))
        assertTrue(bindings.keySet().none { key -> key.contains("package_rename") })
        assertFalse(GboardPublishedPatchCatalog.publishedInventory("test-version").contains("family_ids"))
    }

    @Test
    fun `keyboard symbol key label escaping regex correctly sanitizes escaped question mark attributes`() {
        val escapedQuestionRegex = Regex("""(=["'])\\\\+(\?[^"']*["'])""")

        val testCases = listOf(
            """<item android:label_value="\\?123" />""" to """<item android:label_value="\?123" />""",
            """<item value="\\?123" />""" to """<item value="\?123" />""",
            """<item long_press_data="\\?,¿" />""" to """<item long_press_data="\?,¿" />""",
            """<item value="\\\?123" />""" to """<item value="\?123" />""",
            """<item value="\\?१२३" />""" to """<item value="\?१२३" />""",
            """<item value="\\?!@#" />""" to """<item value="\?!@#" />""",
        )

        for ((input, expected) in testCases) {
            val sanitized = escapedQuestionRegex.replace(input) { match ->
                "${match.groupValues[1]}\\${match.groupValues[2]}"
            }
            assertEquals(expected, sanitized)
        }
    }

    private fun readSource(relativePath: String): String = Files.readString(
        repositoryRoot.resolve(relativePath),
        StandardCharsets.UTF_8,
    )

    private fun findRepositoryRoot(): Path {
        var current = Path.of("").toAbsolutePath().normalize()
        while (true) {
            if (Files.isRegularFile(current.resolve("settings.gradle.kts"))) return current
            current = current.parent ?: error("Could not resolve repository root")
        }
    }

    private companion object {
        const val TARGET_VERSION = "18.0.3.954559732-release-arm64-v8a"
        const val TARGET_VERSION_1831 = "18.3.1.977415014-beta-arm64-v8a"
        const val TARGET_VERSION_1831_RELEASE = "18.3.1.977415014-release-arm64-v8a"
        const val TARGET_VERSION_1841_RELEASE = "18.4.1.985164140-release-arm64-v8a"
        const val TARGET_VERSION_1853_RELEASE = "18.5.3.993608717-release-arm64-v8a"
        const val TARGET_VERSION_1863_RELEASE = "18.6.3.1002251336-release-arm64-v8a"
        const val TARGET_VERSION_18610_RELEASE = "18.6.10.1002251336-release-arm64-v8a"
        const val TARGET_VERSION_1883_RELEASE = "18.8.3.1022711984-release-arm64-v8a"
        const val TARGET_VERSION_1884_RELEASE = "18.8.4.1022711984-release-arm64-v8a"
        const val PACKAGE_RENAME_DESCRIPTION =
            "Rename the package to com.akshaykadam.pixelboard " +
                "and allow a custom app name so it can be installed alongside " +
                "the official Gboard."
        const val APP_DISPLAY_NAME_OPTION_KEY = "app_display_name"
        const val APP_DISPLAY_NAME_OPTION_TITLE = "App Name"
        const val APP_DISPLAY_NAME_OPTION_DESCRIPTION = ""
        const val APP_DISPLAY_NAME_DEFAULT = "PixelBoard"
        val APP_DISPLAY_NAME_PRESETS = linkedMapOf(
            "PixelBoard" to "PixelBoard",
            "Gboard" to "Gboard",
            "Gboard Dev" to "Gboard Dev",
            "Gboard Patches" to "Gboard Patches",
            "Gboard Mod" to "Gboard Mod",
        )
        const val BINDINGS_PROFILE_PATH =
            "patches/src/main/resources/gboard/gboard-version-bindings.json"
    }
}
