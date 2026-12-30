package com.samfoundsus.dayfall.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.samfoundsus.dayfall.data.ContrastLevel
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

// Expressive daylight-indigo / twilight-amber fallback palette for Android 8–11
// (and whenever dynamic color is disabled). Android 12+ uses system dynamic colors.

val ExpressiveLightPrimary = Color(0xFF394CC3)
val ExpressiveLightOnPrimary = Color(0xFFFFFFFF)
val ExpressiveLightPrimaryContainer = Color(0xFFDDE1FF)
val ExpressiveLightOnPrimaryContainer = Color(0xFF061666)
val ExpressiveLightSecondary = Color(0xFF525878)
val ExpressiveLightOnSecondary = Color(0xFFFFFFFF)
val ExpressiveLightSecondaryContainer = Color(0xFFE0E4FB)
val ExpressiveLightOnSecondaryContainer = Color(0xFF121836)
val ExpressiveLightTertiary = Color(0xFF8C4E00)
val ExpressiveLightOnTertiary = Color(0xFFFFFFFF)
val ExpressiveLightTertiaryContainer = Color(0xFFFFDCC0)
val ExpressiveLightOnTertiaryContainer = Color(0xFF2D1600)
val ExpressiveLightError = Color(0xFFB3261E)
val ExpressiveLightOnError = Color(0xFFFFFFFF)
val ExpressiveLightErrorContainer = Color(0xFFF9DEDC)
val ExpressiveLightOnErrorContainer = Color(0xFF410E0B)
val ExpressiveLightBackground = Color(0xFFFAF8FF)
val ExpressiveLightOnBackground = Color(0xFF171A26)
val ExpressiveLightSurface = Color(0xFFFAF8FF)
val ExpressiveLightOnSurface = Color(0xFF171A26)
val ExpressiveLightSurfaceVariant = Color(0xFFE2E2F0)
val ExpressiveLightOnSurfaceVariant = Color(0xFF434759)
val ExpressiveLightSurfaceContainerLowest = Color(0xFFFFFFFF)
val ExpressiveLightSurfaceContainerLow = Color(0xFFF3F1FC)
val ExpressiveLightSurfaceContainer = Color(0xFFECEAF6)
val ExpressiveLightSurfaceContainerHigh = Color(0xFFE5E3F0)
val ExpressiveLightSurfaceContainerHighest = Color(0xFFDEDBE9)
val ExpressiveLightOutline = Color(0xFF666A7E)
val ExpressiveLightOutlineVariant = Color(0xFF7B7F94)
val ExpressiveLightInverseSurface = Color(0xFF2C2F3E)
val ExpressiveLightInverseOnSurface = Color(0xFFF1F0FA)
val ExpressiveLightInversePrimary = Color(0xFFB8C3FF)
val ExpressiveLightScrim = Color(0xFF000000)

val ExpressiveDarkPrimary = Color(0xFFB8C3FF)
val ExpressiveDarkOnPrimary = Color(0xFF091B7A)
val ExpressiveDarkPrimaryContainer = Color(0xFF2437A2)
val ExpressiveDarkOnPrimaryContainer = Color(0xFFE2E5FF)
val ExpressiveDarkSecondary = Color(0xFFC2C6E4)
val ExpressiveDarkOnSecondary = Color(0xFF262C47)
val ExpressiveDarkSecondaryContainer = Color(0xFF3E4462)
val ExpressiveDarkOnSecondaryContainer = Color(0xFFE2E5FF)
val ExpressiveDarkTertiary = Color(0xFFFFB96E)
val ExpressiveDarkOnTertiary = Color(0xFF4A2600)
val ExpressiveDarkTertiaryContainer = Color(0xFF693900)
val ExpressiveDarkOnTertiaryContainer = Color(0xFFFFDCC0)
val ExpressiveDarkError = Color(0xFFF2B8B5)
val ExpressiveDarkOnError = Color(0xFF601410)
val ExpressiveDarkErrorContainer = Color(0xFF8C1D18)
val ExpressiveDarkOnErrorContainer = Color(0xFFF9DEDC)
val ExpressiveDarkBackground = Color(0xFF10121B)
val ExpressiveDarkOnBackground = Color(0xFFE6E6F2)
val ExpressiveDarkSurface = Color(0xFF10121B)
val ExpressiveDarkOnSurface = Color(0xFFE6E6F2)
val ExpressiveDarkSurfaceVariant = Color(0xFF434759)
val ExpressiveDarkOnSurfaceVariant = Color(0xFFC6C8DB)
val ExpressiveDarkSurfaceContainerLowest = Color(0xFF0B0C14)
val ExpressiveDarkSurfaceContainerLow = Color(0xFF191B26)
val ExpressiveDarkSurfaceContainer = Color(0xFF1E202D)
val ExpressiveDarkSurfaceContainerHigh = Color(0xFF282B3A)
val ExpressiveDarkSurfaceContainerHighest = Color(0xFF343748)
val ExpressiveDarkOutline = Color(0xFF9195A9)
val ExpressiveDarkOutlineVariant = Color(0xFF707488)
val ExpressiveDarkInverseSurface = Color(0xFFE6E6F2)
val ExpressiveDarkInverseOnSurface = Color(0xFF2C2F3E)
val ExpressiveDarkInversePrimary = Color(0xFF394CC3)
val ExpressiveDarkScrim = Color(0xFF000000)

val ExpressiveLightColorScheme = lightColorScheme(
    primary = ExpressiveLightPrimary,
    onPrimary = ExpressiveLightOnPrimary,
    primaryContainer = ExpressiveLightPrimaryContainer,
    onPrimaryContainer = ExpressiveLightOnPrimaryContainer,
    secondary = ExpressiveLightSecondary,
    onSecondary = ExpressiveLightOnSecondary,
    secondaryContainer = ExpressiveLightSecondaryContainer,
    onSecondaryContainer = ExpressiveLightOnSecondaryContainer,
    tertiary = ExpressiveLightTertiary,
    onTertiary = ExpressiveLightOnTertiary,
    tertiaryContainer = ExpressiveLightTertiaryContainer,
    onTertiaryContainer = ExpressiveLightOnTertiaryContainer,
    error = ExpressiveLightError,
    onError = ExpressiveLightOnError,
    errorContainer = ExpressiveLightErrorContainer,
    onErrorContainer = ExpressiveLightOnErrorContainer,
    background = ExpressiveLightBackground,
    onBackground = ExpressiveLightOnBackground,
    surface = ExpressiveLightSurface,
    onSurface = ExpressiveLightOnSurface,
    surfaceVariant = ExpressiveLightSurfaceVariant,
    onSurfaceVariant = ExpressiveLightOnSurfaceVariant,
    surfaceContainerLowest = ExpressiveLightSurfaceContainerLowest,
    surfaceContainerLow = ExpressiveLightSurfaceContainerLow,
    surfaceContainer = ExpressiveLightSurfaceContainer,
    surfaceContainerHigh = ExpressiveLightSurfaceContainerHigh,
    surfaceContainerHighest = ExpressiveLightSurfaceContainerHighest,
    outline = ExpressiveLightOutline,
    outlineVariant = ExpressiveLightOutlineVariant,
    inverseSurface = ExpressiveLightInverseSurface,
    inverseOnSurface = ExpressiveLightInverseOnSurface,
    inversePrimary = ExpressiveLightInversePrimary,
    scrim = ExpressiveLightScrim,
)

val ExpressiveDarkColorScheme = darkColorScheme(
    primary = ExpressiveDarkPrimary,
    onPrimary = ExpressiveDarkOnPrimary,
    primaryContainer = ExpressiveDarkPrimaryContainer,
    onPrimaryContainer = ExpressiveDarkOnPrimaryContainer,
    secondary = ExpressiveDarkSecondary,
    onSecondary = ExpressiveDarkOnSecondary,
    secondaryContainer = ExpressiveDarkSecondaryContainer,
    onSecondaryContainer = ExpressiveDarkOnSecondaryContainer,
    tertiary = ExpressiveDarkTertiary,
    onTertiary = ExpressiveDarkOnTertiary,
    tertiaryContainer = ExpressiveDarkTertiaryContainer,
    onTertiaryContainer = ExpressiveDarkOnTertiaryContainer,
    error = ExpressiveDarkError,
    onError = ExpressiveDarkOnError,
    errorContainer = ExpressiveDarkErrorContainer,
    onErrorContainer = ExpressiveDarkOnErrorContainer,
    background = ExpressiveDarkBackground,
    onBackground = ExpressiveDarkOnBackground,
    surface = ExpressiveDarkSurface,
    onSurface = ExpressiveDarkOnSurface,
    surfaceVariant = ExpressiveDarkSurfaceVariant,
    onSurfaceVariant = ExpressiveDarkOnSurfaceVariant,
    surfaceContainerLowest = ExpressiveDarkSurfaceContainerLowest,
    surfaceContainerLow = ExpressiveDarkSurfaceContainerLow,
    surfaceContainer = ExpressiveDarkSurfaceContainer,
    surfaceContainerHigh = ExpressiveDarkSurfaceContainerHigh,
    surfaceContainerHighest = ExpressiveDarkSurfaceContainerHighest,
    outline = ExpressiveDarkOutline,
    outlineVariant = ExpressiveDarkOutlineVariant,
    inverseSurface = ExpressiveDarkInverseSurface,
    inverseOnSurface = ExpressiveDarkInverseOnSurface,
    inversePrimary = ExpressiveDarkInversePrimary,
    scrim = ExpressiveDarkScrim,
)

/**
 * Strengthens text, icon/outline, and container separation for Medium and High contrast levels.
 * Works identically on Android 8–13 (including Android 13 dynamic color) as well as Android 14+.
 */
fun applyContrastLevel(
    base: ColorScheme,
    isDark: Boolean,
    contrastLevel: ContrastLevel,
): ColorScheme {
    if (contrastLevel == ContrastLevel.STANDARD) {
        return ensureMinimumContrast(base, isDark)
    }

    val isHigh = contrastLevel == ContrastLevel.HIGH
    val foregroundTarget = if (isDark) Color.White else Color.Black
    val backgroundTarget = if (isDark) Color.Black else Color.White

    val textShift = if (isHigh) 0.90f else 0.36f
    val accentShift = if (isHigh) 0.50f else 0.25f
    val outlineShift = if (isHigh) 0.72f else 0.32f
    val containerShift = if (isHigh) 0.16f else 0.10f

    val nextSurface = lerp(base.surface, backgroundTarget, if (isHigh) 0.50f else 0.18f)
    val nextBackground = lerp(base.background, backgroundTarget, if (isHigh) 0.50f else 0.18f)
    val nextSurfaceContainerLowest = lerp(base.surfaceContainerLowest, backgroundTarget, if (isHigh) 0.60f else 0.20f)
    val nextSurfaceContainerLow = shiftContainer(base.surfaceContainerLow, nextSurface, isDark, containerShift * 0.45f)
    val nextSurfaceContainer = shiftContainer(base.surfaceContainer, nextSurface, isDark, containerShift * 0.85f)
    val nextSurfaceContainerHigh = shiftContainer(base.surfaceContainerHigh, nextSurface, isDark, containerShift * 1.15f)
    val nextSurfaceContainerHighest = shiftContainer(base.surfaceContainerHighest, nextSurface, isDark, containerShift * 1.45f)

    val nextPrimary = lerp(base.primary, if (isDark) foregroundTarget else backgroundTarget, accentShift)
    val nextSecondary = lerp(base.secondary, if (isDark) foregroundTarget else backgroundTarget, accentShift)
    val nextTertiary = lerp(base.tertiary, if (isDark) foregroundTarget else backgroundTarget, accentShift)
    val nextError = lerp(base.error, if (isDark) foregroundTarget else backgroundTarget, accentShift)

    val nextPrimaryContainer = lerp(base.primaryContainer, if (isDark) foregroundTarget else backgroundTarget, if (isHigh) 0.20f else 0.10f)
    val nextSecondaryContainer = lerp(base.secondaryContainer, if (isDark) foregroundTarget else backgroundTarget, if (isHigh) 0.20f else 0.10f)
    val nextTertiaryContainer = lerp(base.tertiaryContainer, if (isDark) foregroundTarget else backgroundTarget, if (isHigh) 0.20f else 0.10f)
    val nextErrorContainer = lerp(base.errorContainer, if (isDark) foregroundTarget else backgroundTarget, if (isHigh) 0.20f else 0.10f)

    val adjusted = base.copy(
        primary = nextPrimary,
        onPrimary = pushForContrast(base.onPrimary, nextPrimary, if (isHigh) 7.0 else 5.5),
        primaryContainer = nextPrimaryContainer,
        onPrimaryContainer = pushForContrast(lerp(base.onPrimaryContainer, foregroundTarget, textShift * 0.5f), nextPrimaryContainer, if (isHigh) 7.0 else 5.5),
        secondary = nextSecondary,
        onSecondary = pushForContrast(base.onSecondary, nextSecondary, if (isHigh) 7.0 else 5.5),
        secondaryContainer = nextSecondaryContainer,
        onSecondaryContainer = pushForContrast(lerp(base.onSecondaryContainer, foregroundTarget, textShift * 0.5f), nextSecondaryContainer, if (isHigh) 7.0 else 5.5),
        tertiary = nextTertiary,
        onTertiary = pushForContrast(base.onTertiary, nextTertiary, if (isHigh) 7.0 else 5.5),
        tertiaryContainer = nextTertiaryContainer,
        onTertiaryContainer = pushForContrast(lerp(base.onTertiaryContainer, foregroundTarget, textShift * 0.5f), nextTertiaryContainer, if (isHigh) 7.0 else 5.5),
        error = nextError,
        onError = pushForContrast(base.onError, nextError, if (isHigh) 7.0 else 5.5),
        errorContainer = nextErrorContainer,
        onErrorContainer = pushForContrast(lerp(base.onErrorContainer, foregroundTarget, textShift * 0.5f), nextErrorContainer, if (isHigh) 7.0 else 5.5),
        background = nextBackground,
        onBackground = pushForContrast(lerp(base.onBackground, foregroundTarget, textShift), nextBackground, if (isHigh) 9.5 else 6.5),
        surface = nextSurface,
        onSurface = pushForContrast(lerp(base.onSurface, foregroundTarget, textShift), nextSurfaceContainerHighest, if (isHigh) 7.5 else 5.5),
        onSurfaceVariant = pushForContrast(lerp(base.onSurfaceVariant, foregroundTarget, textShift), nextSurfaceContainerHighest, if (isHigh) 7.0 else 4.8),
        surfaceContainerLowest = nextSurfaceContainerLowest,
        surfaceContainerLow = nextSurfaceContainerLow,
        surfaceContainer = nextSurfaceContainer,
        surfaceContainerHigh = nextSurfaceContainerHigh,
        surfaceContainerHighest = nextSurfaceContainerHighest,
        outline = pushForContrast(lerp(base.outline, foregroundTarget, outlineShift), nextSurfaceContainerHighest, if (isHigh) 5.0 else 3.5),
        outlineVariant = pushForContrast(lerp(base.outlineVariant, foregroundTarget, outlineShift), nextSurfaceContainerHighest, if (isHigh) 4.0 else 3.1),
    )

    return ensureMinimumContrast(adjusted, isDark, minText = if (isHigh) 7.0 else 4.8, minOutline = if (isHigh) 3.6 else 3.0)
}

private fun ensureMinimumContrast(
    scheme: ColorScheme,
    isDark: Boolean,
    minText: Double = 4.6,
    minOutline: Double = 3.0,
): ColorScheme {
    val surfaceAnchor = scheme.surfaceContainerHighest
    val nextPrimary = pushForContrast(scheme.primary, surfaceAnchor, minOutline)
    val nextSecondary = pushForContrast(scheme.secondary, surfaceAnchor, minOutline)
    val nextTertiary = pushForContrast(scheme.tertiary, surfaceAnchor, minOutline)
    val nextError = pushForContrast(scheme.error, surfaceAnchor, minOutline)
    return scheme.copy(
        primary = nextPrimary,
        onPrimary = pushForContrast(scheme.onPrimary, nextPrimary, minText),
        onPrimaryContainer = pushForContrast(scheme.onPrimaryContainer, scheme.primaryContainer, minText),
        secondary = nextSecondary,
        onSecondary = pushForContrast(scheme.onSecondary, nextSecondary, minText),
        onSecondaryContainer = pushForContrast(scheme.onSecondaryContainer, scheme.secondaryContainer, minText),
        tertiary = nextTertiary,
        onTertiary = pushForContrast(scheme.onTertiary, nextTertiary, minText),
        onTertiaryContainer = pushForContrast(scheme.onTertiaryContainer, scheme.tertiaryContainer, minText),
        error = nextError,
        onError = pushForContrast(scheme.onError, nextError, minText),
        onErrorContainer = pushForContrast(scheme.onErrorContainer, scheme.errorContainer, minText),
        onBackground = pushForContrast(scheme.onBackground, scheme.background, minText),
        onSurface = pushForContrast(scheme.onSurface, surfaceAnchor, minText),
        onSurfaceVariant = pushForContrast(scheme.onSurfaceVariant, surfaceAnchor, minText),
        outline = pushForContrast(scheme.outline, surfaceAnchor, minOutline),
        outlineVariant = pushForContrast(scheme.outlineVariant, surfaceAnchor, minOutline),
    )
}

private fun shiftContainer(container: Color, surface: Color, isDark: Boolean, amount: Float): Color {
    val target = if (isDark) Color.White else Color.Black
    val blended = lerp(container, target, amount * 0.35f)
    return if (contrastRatio(blended, surface) >= 1.0) blended else container
}

private fun pushForContrast(foreground: Color, background: Color, minRatio: Double): Color {
    if (contrastRatio(foreground, background) >= minRatio) return foreground
    val target = if (relativeLuminance(background) > 0.5) Color.Black else Color.White
    var best = target
    var low = 0f
    var high = 1f
    repeat(10) {
        val mid = (low + high) * 0.5f
        val candidate = lerp(foreground, target, mid)
        if (contrastRatio(candidate, background) >= minRatio) {
            best = candidate
            high = mid
        } else {
            low = mid
        }
    }
    return best
}

fun relativeLuminance(color: Color): Double {
    fun linearize(channel: Float): Double {
        val c = channel.toDouble().coerceIn(0.0, 1.0)
        return if (c <= 0.03928) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
    }
    return 0.2126 * linearize(color.red) +
        0.7152 * linearize(color.green) +
        0.0722 * linearize(color.blue)
}

fun contrastRatio(foreground: Color, background: Color): Double {
    val l1 = relativeLuminance(foreground)
    val l2 = relativeLuminance(background)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05) / (darker + 0.05)
}
