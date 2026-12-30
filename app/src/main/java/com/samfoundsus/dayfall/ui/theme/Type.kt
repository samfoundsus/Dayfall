package com.samfoundsus.dayfall.ui.theme

import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import com.example.R

@OptIn(ExperimentalTextApi::class)
private fun googleSansFlex(
    weight: Int,
    width: Float,
    opticalSize: TextUnit,
    round: Float = 0f,
): FontFamily = FontFamily(
    Font(
        resId = R.font.google_sans_flex,
        weight = FontWeight(weight),
        variationSettings = FontVariation.Settings(
            FontVariation.weight(weight),
            FontVariation.width(width),
            FontVariation.Setting("opsz", opticalSize.value.coerceIn(1f, 144f)),
            FontVariation.Setting("ROND", round),
        ),
    )
)

private val DisplayLargeFont = googleSansFlex(weight = 650, width = 112f, opticalSize = 57.sp, round = 35f)
private val DisplayMediumFont = googleSansFlex(weight = 650, width = 110f, opticalSize = 45.sp, round = 35f)
private val DisplaySmallFont = googleSansFlex(weight = 650, width = 110f, opticalSize = 36.sp, round = 30f)

private val HeadlineLargeFont = googleSansFlex(weight = 640, width = 110f, opticalSize = 32.sp, round = 30f)
private val HeadlineMediumFont = googleSansFlex(weight = 620, width = 108f, opticalSize = 28.sp, round = 28f)
private val HeadlineSmallFont = googleSansFlex(weight = 600, width = 106f, opticalSize = 24.sp, round = 24f)

private val TitleLargeFont = googleSansFlex(weight = 580, width = 104f, opticalSize = 22.sp, round = 20f)
private val TitleMediumFont = googleSansFlex(weight = 560, width = 102f, opticalSize = 16.sp, round = 16f)
private val TitleSmallFont = googleSansFlex(weight = 560, width = 102f, opticalSize = 14.sp, round = 12f)

private val BodyLargeFont = googleSansFlex(weight = 400, width = 100f, opticalSize = 16.sp)
private val BodyMediumFont = googleSansFlex(weight = 400, width = 100f, opticalSize = 14.sp)
private val BodySmallFont = googleSansFlex(weight = 400, width = 100f, opticalSize = 12.sp)

private val LabelLargeFont = googleSansFlex(weight = 540, width = 102f, opticalSize = 14.sp, round = 16f)
private val LabelMediumFont = googleSansFlex(weight = 540, width = 100f, opticalSize = 12.sp, round = 12f)
private val LabelSmallFont = googleSansFlex(weight = 540, width = 100f, opticalSize = 12.sp, round = 12f)

private val EmphasizedDisplayLargeFont = googleSansFlex(weight = 760, width = 118f, opticalSize = 57.sp, round = 45f)
private val EmphasizedDisplayMediumFont = googleSansFlex(weight = 750, width = 116f, opticalSize = 45.sp, round = 40f)
private val EmphasizedDisplaySmallFont = googleSansFlex(weight = 740, width = 114f, opticalSize = 36.sp, round = 40f)

private val EmphasizedHeadlineLargeFont = googleSansFlex(weight = 740, width = 114f, opticalSize = 32.sp, round = 40f)
private val EmphasizedHeadlineMediumFont = googleSansFlex(weight = 720, width = 112f, opticalSize = 28.sp, round = 35f)
private val EmphasizedHeadlineSmallFont = googleSansFlex(weight = 700, width = 110f, opticalSize = 24.sp, round = 30f)

private val EmphasizedTitleLargeFont = googleSansFlex(weight = 680, width = 108f, opticalSize = 22.sp, round = 28f)
private val EmphasizedTitleMediumFont = googleSansFlex(weight = 660, width = 106f, opticalSize = 16.sp, round = 24f)
private val EmphasizedTitleSmallFont = googleSansFlex(weight = 660, width = 104f, opticalSize = 14.sp, round = 20f)

private val EmphasizedBodyLargeFont = googleSansFlex(weight = 520, width = 102f, opticalSize = 16.sp)
private val EmphasizedBodyMediumFont = googleSansFlex(weight = 520, width = 102f, opticalSize = 14.sp)
private val EmphasizedBodySmallFont = googleSansFlex(weight = 520, width = 100f, opticalSize = 12.sp)

private val EmphasizedLabelLargeFont = googleSansFlex(weight = 660, width = 106f, opticalSize = 14.sp, round = 24f)
private val EmphasizedLabelMediumFont = googleSansFlex(weight = 640, width = 104f, opticalSize = 12.sp, round = 20f)
private val EmphasizedLabelSmallFont = googleSansFlex(weight = 640, width = 104f, opticalSize = 12.sp, round = 20f)

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
val DayfallTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = DisplayLargeFont,
        fontWeight = FontWeight(650),
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.5).sp,
    ),
    displayMedium = TextStyle(
        fontFamily = DisplayMediumFont,
        fontWeight = FontWeight(650),
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = (-0.25).sp,
    ),
    displaySmall = TextStyle(
        fontFamily = DisplaySmallFont,
        fontWeight = FontWeight(650),
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.15).sp,
    ),
    headlineLarge = TextStyle(
        fontFamily = HeadlineLargeFont,
        fontWeight = FontWeight(640),
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineMedium = TextStyle(
        fontFamily = HeadlineMediumFont,
        fontWeight = FontWeight(620),
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.1).sp,
    ),
    headlineSmall = TextStyle(
        fontFamily = HeadlineSmallFont,
        fontWeight = FontWeight(600),
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp,
    ),
    titleLarge = TextStyle(
        fontFamily = TitleLargeFont,
        fontWeight = FontWeight(580),
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleMedium = TextStyle(
        fontFamily = TitleMediumFont,
        fontWeight = FontWeight(560),
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmall = TextStyle(
        fontFamily = TitleSmallFont,
        fontWeight = FontWeight(560),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLarge = TextStyle(
        fontFamily = BodyLargeFont,
        fontWeight = FontWeight.Normal,
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
    ),
    bodyMedium = TextStyle(
        fontFamily = BodyMediumFont,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
    ),
    bodySmall = TextStyle(
        fontFamily = BodySmallFont,
        fontWeight = FontWeight.Normal,
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp,
    ),
    labelLarge = TextStyle(
        fontFamily = LabelLargeFont,
        fontWeight = FontWeight(540),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMedium = TextStyle(
        fontFamily = LabelMediumFont,
        fontWeight = FontWeight(540),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmall = TextStyle(
        fontFamily = LabelSmallFont,
        fontWeight = FontWeight(540),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp,
    ),
    displayLargeEmphasized = TextStyle(
        fontFamily = EmphasizedDisplayLargeFont,
        fontWeight = FontWeight(760),
        fontSize = 57.sp,
        lineHeight = 64.sp,
        letterSpacing = (-0.5).sp,
    ),
    displayMediumEmphasized = TextStyle(
        fontFamily = EmphasizedDisplayMediumFont,
        fontWeight = FontWeight(750),
        fontSize = 45.sp,
        lineHeight = 52.sp,
        letterSpacing = (-0.25).sp,
    ),
    displaySmallEmphasized = TextStyle(
        fontFamily = EmphasizedDisplaySmallFont,
        fontWeight = FontWeight(740),
        fontSize = 36.sp,
        lineHeight = 44.sp,
        letterSpacing = (-0.15).sp,
    ),
    headlineLargeEmphasized = TextStyle(
        fontFamily = EmphasizedHeadlineLargeFont,
        fontWeight = FontWeight(740),
        fontSize = 32.sp,
        lineHeight = 38.sp,
        letterSpacing = (-0.2).sp,
    ),
    headlineMediumEmphasized = TextStyle(
        fontFamily = EmphasizedHeadlineMediumFont,
        fontWeight = FontWeight(720),
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.1).sp,
    ),
    headlineSmallEmphasized = TextStyle(
        fontFamily = EmphasizedHeadlineSmallFont,
        fontWeight = FontWeight(700),
        fontSize = 24.sp,
        lineHeight = 30.sp,
        letterSpacing = 0.sp,
    ),
    titleLargeEmphasized = TextStyle(
        fontFamily = EmphasizedTitleLargeFont,
        fontWeight = FontWeight(680),
        fontSize = 22.sp,
        lineHeight = 28.sp,
        letterSpacing = 0.sp,
    ),
    titleMediumEmphasized = TextStyle(
        fontFamily = EmphasizedTitleMediumFont,
        fontWeight = FontWeight(660),
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.1.sp,
    ),
    titleSmallEmphasized = TextStyle(
        fontFamily = EmphasizedTitleSmallFont,
        fontWeight = FontWeight(660),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    bodyLargeEmphasized = TextStyle(
        fontFamily = EmphasizedBodyLargeFont,
        fontWeight = FontWeight(520),
        fontSize = 16.sp,
        lineHeight = 24.sp,
        letterSpacing = 0.15.sp,
    ),
    bodyMediumEmphasized = TextStyle(
        fontFamily = EmphasizedBodyMediumFont,
        fontWeight = FontWeight(520),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.2.sp,
    ),
    bodySmallEmphasized = TextStyle(
        fontFamily = EmphasizedBodySmallFont,
        fontWeight = FontWeight(520),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp,
    ),
    labelLargeEmphasized = TextStyle(
        fontFamily = EmphasizedLabelLargeFont,
        fontWeight = FontWeight(660),
        fontSize = 14.sp,
        lineHeight = 20.sp,
        letterSpacing = 0.1.sp,
    ),
    labelMediumEmphasized = TextStyle(
        fontFamily = EmphasizedLabelMediumFont,
        fontWeight = FontWeight(640),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.2.sp,
    ),
    labelSmallEmphasized = TextStyle(
        fontFamily = EmphasizedLabelSmallFont,
        fontWeight = FontWeight(640),
        fontSize = 12.sp,
        lineHeight = 16.sp,
        letterSpacing = 0.25.sp,
    ),
)
