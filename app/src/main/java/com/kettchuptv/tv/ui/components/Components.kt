package com.kettchuptv.tv.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.kettchuptv.tv.ui.theme.K
import androidx.compose.material.icons.automirrored.filled.ArrowBack

import java.text.SimpleDateFormat
import java.util.Locale

private val CardShape = RoundedCornerShape(12.dp)

/**
 * The one clickable primitive. Foundation `clickable` answers taps, mouse clicks and the
 * remote's OK/Enter key, unlike tv-material's Surface/Button, which ignore touch.
 */
@Composable
fun Pressable(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    color: Color = K.Surface,
    focusedColor: Color = K.SurfaceHi,
    focusScale: Float = 1.06f,
    outline: Boolean = true,
    enabled: Boolean = true,
    content: @Composable BoxScope.(focused: Boolean) -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val focused by source.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) focusScale else 1f, label = "focusScale")
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(if (focused) focusedColor else color)
            .then(if (focused && outline) Modifier.border(BorderStroke(3.dp, Color.White), shape) else Modifier)
            .clickable(interactionSource = source, indication = LocalIndication.current, enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content(focused) }
}

/** Card that scales up with a white outline when the remote lands on it; tappable on touch screens. */
@Composable
fun FocusTile(onClick: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Pressable(onClick, modifier) { content() }
}

@Composable
fun Artwork(url: String?, label: String, modifier: Modifier = Modifier, tint: Color = Color(0xFF2C2422)) {
    Box(modifier.background(tint)) {
        if (!url.isNullOrBlank()) {
            AsyncImage(model = url, contentDescription = label, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun TextButton(text: String, onClick: () -> Unit, modifier: Modifier, bg: Color, fg: Color, focusBg: Color, focusFg: Color, enabled: Boolean) {
    Pressable(
        onClick, modifier.defaultMinSize(minHeight = 48.dp),
        shape = RoundedCornerShape(12.dp), color = bg, focusedColor = focusBg, focusScale = 1.04f, outline = false, enabled = enabled,
    ) { focused ->
        Text(
            text, style = MaterialTheme.typography.labelLarge, color = if (focused) focusFg else fg,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 12.dp),
        )
    }
}

@Composable
fun PrimaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) =
    TextButton(text, onClick, modifier, K.Text, K.Ground, K.Accent, K.Ground, enabled)

@Composable
fun SecondaryButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier) =
    TextButton(text, onClick, modifier, K.Text.copy(alpha = .14f), K.Text, K.Text, K.Ground, true)

/** Filter chip: accent when selected. */
@Composable
fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Pressable(
        onClick, Modifier.defaultMinSize(minHeight = 44.dp), shape = RoundedCornerShape(22.dp),
        color = if (selected) K.Accent else K.Surface, focusedColor = if (selected) K.Accent else K.SurfaceHi, focusScale = 1.05f,
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (selected) K.Ground else K.TextSoft,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
    }
}

@Composable
fun LiveBadge(text: String = "LIVE") {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = K.Ground,
        modifier = Modifier.background(K.Accent, RoundedCornerShape(6.dp)).padding(horizontal = 9.dp, vertical = 4.dp),
    )
}

@Composable
fun ProgressBar(fraction: Float, modifier: Modifier = Modifier) {
    Box(modifier.background(K.Line, RoundedCornerShape(3.dp))) {
        Box(
            Modifier.fillMaxHeight().fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(K.Accent, RoundedCornerShape(3.dp))
        )
    }
}

@Composable
fun CenterMessage(text: String) {
    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = K.TextSoft)
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = K.Text, modifier = Modifier.padding(bottom = 14.dp))
}

/** EPG times arrive as epoch seconds, epoch millis or "yyyy-MM-dd HH:mm:ss". */
fun parseEpgTime(raw: String): Long? {
    raw.toLongOrNull()?.let { return if (it < 10_000_000_000L) it * 1000 else it }
    for (p in listOf("yyyy-MM-dd HH:mm:ss", "yyyy-MM-dd HH:mm", "yyyyMMddHHmmss Z", "yyyyMMddHHmmss")) {
        runCatching { return SimpleDateFormat(p, Locale.US).parse(raw)!!.time }
    }
    return null
}

fun clock(ms: Long): String = SimpleDateFormat("HH:mm", Locale.getDefault()).format(ms)
fun dayAndTime(ms: Long): String = SimpleDateFormat("EEE d MMM · HH:mm", Locale.getDefault()).format(ms)

/** The one back control: an arrow in the top-left corner. */
@Composable
fun BackArrow(onBack: () -> Unit, modifier: Modifier = Modifier) {
    Pressable(onBack, modifier.statusBarsPadding().padding(12.dp).size(48.dp), shape = androidx.compose.foundation.shape.CircleShape, color = Color.Black.copy(alpha = .45f)) {
        androidx.tv.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
    }
}
