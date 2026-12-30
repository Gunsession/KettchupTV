package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import com.kettchuptv.tv.ui.components.LocalCompact
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.model.Movie
import com.kettchuptv.tv.ui.components.Artwork
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.SecondaryButton
import com.kettchuptv.tv.ui.theme.K

@Composable
fun MovieScreen(repo: Repository, id: String, onBack: () -> Unit, onPlay: (url: String, title: String) -> Unit) {
    var movie by remember { mutableStateOf<Movie?>(null) }
    var error by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(id) {
        runCatching { repo.movie(id) }
            .onSuccess { if (it == null) error = "This title isn't available." else movie = it }
            .onFailure { error = "Couldn't load this title." }
    }

    Box(Modifier.fillMaxSize().background(K.Ground)) {
        val m = movie
        when {
            error != null -> CenterMessage(error!!)
            m == null -> CenterMessage("Loading…")
            else -> {
                Artwork(m.backdropUrl ?: m.posterUrl, m.title, Modifier.align(Alignment.TopEnd).width(760.dp).fillMaxHeight(), tint = Color(0xFF2B1B2A))
                // Fade so the text stays readable over any backdrop.
                Box(
                    Modifier.width(760.dp).fillMaxHeight()
                        .background(Brush.horizontalGradient(0.55f to K.Ground, 1f to Color.Transparent))
                )
                Column(
                    Modifier.padding(start = 56.dp, top = 120.dp).width(600.dp),
                    verticalArrangement = Arrangement.spacedBy(18.dp),
                ) {
                    val meta = listOfNotNull(m.year, m.rating, m.genre?.replace(",", ", ")).filter(String::isNotBlank).joinToString(" · ")
                    if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
                    Text(m.title, style = MaterialTheme.typography.displayMedium, color = K.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    m.description?.let {
                        Text(it, style = MaterialTheme.typography.bodyLarge, color = K.TextSoft, maxLines = 4, overflow = TextOverflow.Ellipsis)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        val url = m.streamUrl
                        if (url != null) PrimaryButton("Play", { onPlay(url, m.title) })
                        else Text("Not included in your packages", color = K.Mustard, style = MaterialTheme.typography.bodyLarge)
                        SecondaryButton("Back", onBack)
                    }
                }
            }
        }
    }
}
