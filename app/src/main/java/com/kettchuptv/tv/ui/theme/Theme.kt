package com.kettchuptv.tv.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Typography
import androidx.tv.material3.darkColorScheme

object K {
    val Ground = Color(0xFF0B1530)
    val Rail = Color(0xFF070E22)
    val Surface = Color(0xFF14204A)
    val SurfaceHi = Color(0xFF1C2A52)
    val Line = Color(0xFF2C3B68)
    val Text = Color(0xFFF5F3EC)
    val TextSoft = Color(0xFFC9D2EA)
    val TextMuted = Color(0xFF8E9AC0)
    val Accent = Color(0xFFF2C45A)
    val Mustard = Color(0xFFE8B04A)
}

// TODO: bundle Sora (headings) + Inter (body) as res/font for the full concept look.
private val Display = FontFamily.SansSerif
private val Body = FontFamily.SansSerif

private val typography = Typography(
    displayMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 52.sp, lineHeight = 56.sp, letterSpacing = (-1).sp),
    headlineLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.ExtraBold, fontSize = 40.sp, lineHeight = 44.sp),
    titleLarge = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = Display, fontWeight = FontWeight.Bold, fontSize = 16.sp),
    bodyLarge = TextStyle(fontFamily = Body, fontSize = 18.sp, lineHeight = 28.sp),
    bodyMedium = TextStyle(fontFamily = Body, fontSize = 15.sp, lineHeight = 22.sp),
    labelLarge = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 17.sp),
    labelMedium = TextStyle(fontFamily = Body, fontWeight = FontWeight.SemiBold, fontSize = 13.sp),
)

@Composable
fun KettchupTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = K.Accent, onPrimary = K.Ground, secondary = K.Mustard,
            background = K.Ground, onBackground = K.Text,
            surface = K.Surface, onSurface = K.Text, onSurfaceVariant = K.TextMuted,
            border = K.Line,
        ),
        typography = typography,
        content = content,
    )
}
