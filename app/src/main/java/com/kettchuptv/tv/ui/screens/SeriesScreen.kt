package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import com.kettchuptv.tv.Routes
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.model.Episode
import com.kettchuptv.tv.data.model.Movie
import com.kettchuptv.tv.data.model.Series
import com.kettchuptv.tv.ui.components.Artwork
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.Chip
import com.kettchuptv.tv.ui.components.FocusTile
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.SecondaryButton
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K

/** Grid of every title flagged as a series. */
@Composable
fun SeriesListScreen(repo: Repository, onNavigate: (String) -> Unit) {
    var titles by remember { mutableStateOf<List<Movie>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        runCatching { repo.seriesTitles() }.onSuccess { titles = it }.onFailure { error = "Couldn't load series." }
    }
    val list = titles
    when {
        error != null -> CenterMessage(error!!)
        list == null -> CenterMessage("Loading series…")
        list.isEmpty() -> CenterMessage("No series in your packages yet.")
        else -> {
            val g = gutter
            val compact = LocalCompact.current
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (compact) 150.dp else 200.dp),
                contentPadding = PaddingValues(start = g, end = g, top = 24.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Series", style = MaterialTheme.typography.headlineLarge, color = K.Text)
                }
                items(list, key = { it.id }) { m ->
                    MovieCard(m, Modifier.fillMaxWidth(), width = if (compact) 150.dp else 200.dp) { onNavigate(Routes.series(m.id)) }
                }
            }
        }
    }
}

/** One series: header, season picker, episode list. */
@Composable
fun SeriesScreen(repo: Repository, id: String, onBack: () -> Unit, onPlay: (url: String, title: String) -> Unit) {
    var series by remember { mutableStateOf<Series?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var season by remember { mutableIntStateOf(0) }

    LaunchedEffect(id) {
        runCatching { repo.series(id) }
            .onSuccess { if (it == null) error = "This series isn't available." else series = it }
            .onFailure { error = it.message?.takeIf { m -> m.length < 120 } ?: "Couldn't load this series." }
    }

    Box(Modifier.fillMaxSize().background(K.Ground).systemBarsPadding()) {
        val s = series
        when {
            error != null -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(error!!, color = K.TextSoft, style = MaterialTheme.typography.bodyLarge)
                SecondaryButton("Back", onBack, Modifier.padding(top = 16.dp))
            }
            s == null -> CenterMessage("Loading…")
            else -> {
                val seasons = s.seasons.orEmpty()
                val episodes = seasons.getOrNull(season)?.episodes.orEmpty()
                val compact = LocalCompact.current
                val g = gutter
                LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Box(Modifier.fillMaxWidth().height(if (compact) 240.dp else 320.dp)) {
                            Artwork(s.backdrop ?: s.image, s.title, Modifier.fillMaxSize(), tint = Color(0xFF2B1B2A))
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to K.Ground)))
                            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = g, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(s.title, style = if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium,
                                    color = K.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text("${seasons.size} season${if (seasons.size == 1) "" else "s"}", style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
                            }
                        }
                    }
                    item {
                        Column(Modifier.padding(horizontal = g), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                            s.description?.let {
                                Text(it, style = MaterialTheme.typography.bodyLarge, color = K.TextSoft, maxLines = 4,
                                    overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 760.dp))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                episodes.firstOrNull { !it.streamUrl.isNullOrBlank() }?.let { e ->
                                    PrimaryButton("Play ${e.title}".take(40), { onPlay(e.streamUrl!!, "${s.title} · ${e.title}") })
                                }
                                SecondaryButton("Back", onBack)
                            }
                        }
                    }
                    if (seasons.size > 1) item {
                        LazyRow(contentPadding = PaddingValues(horizontal = g), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            itemsIndexed(seasons) { i, se -> Chip(se.title.ifBlank { "Season ${i + 1}" }, i == season) { season = i } }
                        }
                    }
                    if (episodes.isEmpty()) item {
                        Text("No episodes yet.", color = K.TextMuted, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(horizontal = g))
                    }
                    itemsIndexed(episodes, key = { _, e -> e.id }) { i, e ->
                        EpisodeRow(i + 1, e, Modifier.padding(horizontal = g)) {
                            e.streamUrl?.takeIf(String::isNotBlank)?.let { onPlay(it, "${s.title} · ${e.title}") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(n: Int, e: Episode, modifier: Modifier, onClick: () -> Unit) {
    val compact = LocalCompact.current
    FocusTile(onClick, modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Artwork(e.image, e.title, Modifier.width(if (compact) 120.dp else 200.dp).height(if (compact) 68.dp else 112.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("$n. ${e.title}", style = MaterialTheme.typography.titleMedium, color = K.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                e.description?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis)
                }
                if (e.streamUrl.isNullOrBlank()) Text("Not available", style = MaterialTheme.typography.labelMedium, color = K.Mustard)
            }
        }
    }
}
