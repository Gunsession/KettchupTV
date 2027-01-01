package com.kettchuptv.tv.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import com.kettchuptv.tv.R
import com.kettchuptv.tv.data.Library
import com.kettchuptv.tv.ui.theme.K

/**
 * Loading: the Odyssey star turning and pulsing over rows of covers drifting past.
 * Covers come from what this device has shown before ([Library.posters]); on a first run
 * soft placeholder tiles drift instead.
 */
@Composable
fun LoadingScreen(text: String = "Loading\u2026") {
    val covers = remember { Library.posters().shuffled() }
    val t = rememberInfiniteTransition(label = "loading")
    val drift by t.animateFloat(0f, 1f, infiniteRepeatable(tween(24_000, easing = LinearEasing)), label = "drift")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(6_000, easing = LinearEasing)), label = "spin")
    val pulse by t.animateFloat(.9f, 1.08f, infiniteRepeatable(tween(1_100), RepeatMode.Reverse), label = "pulse")
    val tileW = 150.dp; val gap = 14.dp
    val screenW = LocalConfiguration.current.screenWidthDp.dp
    val perRow = ((screenW / (tileW + gap)).toInt() + 2)
    Box(Modifier.fillMaxSize().background(K.Ground)) {
        Column(Modifier.fillMaxSize().alpha(.35f), verticalArrangement = Arrangement.spacedBy(gap, Alignment.CenterVertically)) {
            repeat(4) { row ->
                val dir = if (row % 2 == 0) -1f else 1f
                val span = (tileW + gap).value * perRow
                val shift = (drift * span * dir) % span - (if (dir > 0) span else 0f)
                Row(Modifier.wrapContentWidth(unbounded = true, align = Alignment.Start).graphicsLayer { translationX = shift * density },
                    horizontalArrangement = Arrangement.spacedBy(gap)) {
                    repeat(perRow * 2) { i ->
                        val url = covers.getOrNull((row * perRow + i % perRow) % covers.size.coerceAtLeast(1))
                        Box(Modifier.width(tileW).height(tileW * 0.56f).clip(RoundedCornerShape(10.dp))
                            .background(Brush.linearGradient(listOf(K.SurfaceHi, K.Surface)))) {
                            if (url != null) AsyncImage(url, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                        }
                    }
                }
            }
        }
        Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(K.Ground.copy(alpha = .6f), K.Ground))))
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Image(painterResource(R.drawable.ic_odyssey), null, Modifier.size(96.dp).scale(pulse).rotate(spin))
            Text(text, style = MaterialTheme.typography.titleMedium, color = K.TextSoft)
        }
    }
}
