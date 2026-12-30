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
    val Ground = Color(0xFF141110)
    val Rail = Color(0xFF0E0C0B)
    val Surface = Color(0xFF1E1A18)
    val SurfaceHi = Color(0xFF2A2523)
    val Line = Color(0xFF3A3330)
    val Text = Color(0xFFF4EFEA)
    val TextSoft = Color(0xFFD6CBC4)
    val TextMuted = Color(0xFFA89C95)
    val Accent = Color(0xFFF0533A)
    val Mustard = Color(0xFFF2B33D)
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
