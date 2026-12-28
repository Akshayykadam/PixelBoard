package com.akshaykadam.pixelboard.patches.shared

import com.akshaykadam.pixelboard.patches.gboard.shared.generated.GboardTargetAdmission

internal object Constants {
    const val GBOARD_PACKAGE_NAME = "com.google.android.inputmethod.latin"
    const val GBOARD_PATCHED_PACKAGE_NAME = "com.akshaykadam.pixelboard"
    const val GBOARD_PATCH_AUTHOR = "Akshay Kadam"
    const val GBOARD_PATCH_AUTHOR_URL = "https://github.com/Akshayykadam"
    const val GBOARD_PATCH_REPOSITORY_URL = "https://github.com/Akshayykadam/PixelBoard"
    const val GBOARD_18610_RELEASE = "18.6.10.1002251336-release-arm64-v8a"
    const val GBOARD_1883_RELEASE = "18.8.3.1022711984-release-arm64-v8a"
    const val GBOARD_1884_RELEASE = "18.8.4.1022711984-release-arm64-v8a"
    val GBOARD_PATCH_VERSION = PatchBuildInfo.VERSION

    val COMPATIBILITY_GBOARD = gboardCompatibility(GboardTargetAdmission.versionNames)
    val COMPATIBILITY_GBOARD_SIGNATURE_BYPASS = gboardCompatibility(
        GboardTargetAdmission.versionNames.filterNot {
            it == GBOARD_18610_RELEASE || it == GBOARD_1883_RELEASE || it == GBOARD_1884_RELEASE
        },
    )

    private fun gboardCompatibility(versions: List<String>) = Compatibility(
        name = "Gboard",
        packageName = GboardTargetAdmission.packageName,
        apkFileType = GboardTargetAdmission.apkFileType,
        appIconColor = 0x1A73E8,
        signatures = GboardTargetAdmission.signatures,
        targets = versions.map { versionName ->
            AppTarget(
                version = versionName,
                isExperimental = false,
            )
        },
    )
}
