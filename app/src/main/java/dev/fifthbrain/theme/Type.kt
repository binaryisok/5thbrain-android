// Generated from website_frontend b2bfdb21 design-system/tokens.json v1.0.0
package dev.fifthbrain.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.sp
import dev.fifthbrain.R

private val inter =
    FontFamily(
        Font(R.font.inter_400),
        Font(R.font.inter_500, FontWeight.Medium),
        Font(R.font.inter_600, FontWeight.SemiBold),
    )
private val mono = FontFamily(Font(R.font.mono_500, FontWeight.Medium))

internal object StudyType {
    val display =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 40.sp,
            lineHeight = 48.sp,
            fontWeight = FontWeight(600),
            letterSpacing = (-0.5).sp,
        )
    val headlineLg =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 32.sp,
            lineHeight = 40.sp,
            fontWeight = FontWeight(600),
            letterSpacing = (-0.25).sp,
        )
    val headline =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 26.sp,
            lineHeight = 34.sp,
            fontWeight = FontWeight(600),
            letterSpacing = (0).sp,
        )
    val titleLg =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 21.sp,
            lineHeight = 28.sp,
            fontWeight = FontWeight(600),
            letterSpacing = (0).sp,
        )
    val title =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 18.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight(600),
            letterSpacing = (0).sp,
        )
    val titleSm =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 16.sp,
            lineHeight = 24.sp,
            fontWeight = FontWeight(600),
            letterSpacing = (0.1).sp,
        )
    val reading =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 17.sp,
            lineHeight = 29.sp,
            fontWeight = FontWeight(400),
            letterSpacing = (0).sp,
        )
    val body =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 16.sp,
            lineHeight = 26.sp,
            fontWeight = FontWeight(400),
            letterSpacing = (0).sp,
        )
    val bodySm =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 14.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight(400),
            letterSpacing = (0.1).sp,
        )
    val label =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight(500),
            letterSpacing = (0.1).sp,
        )
    val labelSm =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 12.sp,
            lineHeight = 16.sp,
            fontWeight = FontWeight(500),
            letterSpacing = (0.3).sp,
        )
    val caption =
        TextStyle(
            fontFamily = inter,
            fontFeatureSettings = "cv11, ss01",
            fontSize = 12.sp,
            lineHeight = 18.sp,
            fontWeight = FontWeight(400),
            letterSpacing = (0.2).sp,
        )
    val numericLg =
        TextStyle(
            fontFamily = mono,
            fontFeatureSettings = "tnum",
            fontSize = 24.sp,
            lineHeight = 32.sp,
            fontWeight = FontWeight(500),
            letterSpacing = (0).sp,
        )
    val numeric =
        TextStyle(
            fontFamily = mono,
            fontFeatureSettings = "tnum",
            fontSize = 14.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight(500),
            letterSpacing = (0).sp,
        )
    val typography =
        Typography(
            displayLarge = display,
            displayMedium = display,
            displaySmall = headlineLg,
            headlineLarge = headlineLg,
            headlineMedium = headline,
            headlineSmall = titleLg,
            titleLarge = titleLg,
            titleMedium = title,
            titleSmall = titleSm,
            bodyLarge = body,
            bodyMedium = bodySm,
            bodySmall = caption,
            labelLarge = label,
            labelMedium = labelSm,
            labelSmall = labelSm,
        )
}
