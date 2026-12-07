package com.samfoundsus.dayfall.data

import java.util.Locale

enum class DetectedSlotRole {
    LIGHT,
    DARK,
}

/**
 * Pure helper for assigning Light and Dark wallpaper roles when importing two images
 * shared from a gallery app. Checks file names for "light" / "dark" first, falling back
 * to mean Oklab lightness when file names are ambiguous or absent.
 */
object ShareImportHelper {

    fun detectRoleFromFileName(fileName: String?): DetectedSlotRole? {
        if (fileName.isNullOrBlank()) return null
        val baseName = fileName
            .substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBeforeLast('.')
            .lowercase(Locale.ROOT)
        if (baseName.isEmpty()) return null

        val hasLight = baseName.contains("light")
        val hasDark = baseName.contains("dark")
        return when {
            hasLight && !hasDark -> DetectedSlotRole.LIGHT
            hasDark && !hasLight -> DetectedSlotRole.DARK
            else -> null
        }
    }

    /**
     * Given metadata for two shared images at indices `0` and `1`, returns `(lightIndex, darkIndex)`.
     */
    fun assignTwoImageRoles(
        firstName: String?,
        secondName: String?,
        firstMeanLightness: Float,
        secondMeanLightness: Float,
    ): Pair<Int, Int> {
        val role0 = detectRoleFromFileName(firstName)
        val role1 = detectRoleFromFileName(secondName)

        return when {
            role0 == DetectedSlotRole.LIGHT && role1 != DetectedSlotRole.LIGHT -> 0 to 1
            role1 == DetectedSlotRole.LIGHT && role0 != DetectedSlotRole.LIGHT -> 1 to 0
            role0 == DetectedSlotRole.DARK && role1 != DetectedSlotRole.DARK -> 1 to 0
            role1 == DetectedSlotRole.DARK && role0 != DetectedSlotRole.DARK -> 0 to 1
            firstMeanLightness >= secondMeanLightness -> 0 to 1
            else -> 1 to 0
        }
    }
}
