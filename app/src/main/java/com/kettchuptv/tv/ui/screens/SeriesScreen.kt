package com.kettchuptv.tv.ui.screens

import com.kettchuptv.tv.ui.components.LoadingScreen

import androidx.compose.ui.zIndex
import com.kettchuptv.tv.ui.components.BackArrow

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
import com.kettchuptv.tv.data.Library
import com.kettchuptv.tv.data.SavedTitle
import com.kettchuptv.tv.data.WatchEntry
import com.kettchuptv.tv.data.clockOf
import com.kettchuptv.tv.ui.components.ProgressBar
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.runtime.collectAsState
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
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SeriesScreen(repo: Repository, id: String, onBack: () -> Unit, onPlay: Play) {
    val watching by Library.watching.collectAsState()
    val saved by Library.myList.collectAsState()
    var series by remember { mutableStateOf<Series?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var season by remember { mutableIntStateOf(0) }

    LaunchedEffect(id) {
        runCatching { repo.series(id) }
            .onSuccess { if (it == null) error = "This series isn't available." else series = it }
            .onFailure { error = it.message?.takeIf { m -> m.length < 120 } ?: "Couldn't load this series." }
    }

    Box(Modifier.fillMaxSize().background(K.Ground).systemBarsPadding()) {
        BackArrow(onBack, Modifier.align(Alignment.TopStart).zIndex(2f))
        val s = series
        when {
            error != null -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text(error!!, color = K.TextSoft, style = MaterialTheme.typography.bodyLarge)
            }
            s == null -> LoadingScreen()
            else -> {
                val seasons = s.seasons.orEmpty()
                val episodes = seasons.getOrNull(season)?.episodes.orEmpty()
                val compact = LocalCompact.current
                val g = gutter
                val image = s.backdrop ?: s.image
                fun playEpisode(e: Episode) {
                    val url = e.streamUrl?.takeIf(String::isNotBlank) ?: return
                    val key = Library.episodeKey(e.id)
                    Library.started(WatchEntry(key, s.id, isSeries = true, title = s.title, subtitle = e.title, image = e.image ?: image, episodeId = e.id))
                    onPlay(url, "${s.title} · ${e.title}", key)
                }
                // The episode last in progress, found across every season.
                val last = watching.firstOrNull { it.isSeries && it.titleId == s.id }
                val lastEpisode = last?.episodeId?.let { eid -> seasons.flatMap { it.episodes.orEmpty() }.firstOrNull { it.id == eid } }
                LazyColumn(contentPadding = PaddingValues(bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    item {
                        Box(Modifier.fillMaxWidth().height(if (compact) 240.dp else 320.dp)) {
                            Artwork(s.backdrop ?: s.image, s.title, Modifier.fillMaxSize(), tint = Color(0xFF2B1B2A))
                            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to K.Ground)))
                            Column(Modifier.align(Alignment.BottomStart).padding(horizontal = g, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(s.title, style = if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium,
                                    color = K.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                StatsLine("series:${s.id}")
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
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                if (last != null && lastEpisode != null && !lastEpisode.streamUrl.isNullOrBlank()) {
                                    val at = if (last.position >= 30_000) " · ${clockOf(last.position)}" else ""
                                    PrimaryButton("Resume ${lastEpisode.title}".take(34) + at, { playEpisode(lastEpisode) })
                                } else episodes.firstOrNull { !it.streamUrl.isNullOrBlank() }?.let { e ->
                                    PrimaryButton("Play ${e.title}".take(40), { playEpisode(e) })
                                }
                                val inList = saved.any { it.id == s.id }
                                SecondaryButton(if (inList) "\u2713 In My List" else "+ My List", {
                                    Library.toggle(SavedTitle(s.id, s.title, image, isSeries = true))
                                })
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
                        val p = watching.firstOrNull { it.key == Library.episodeKey(e.id) }?.fraction ?: 0f
                        Row(Modifier.padding(horizontal = g), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            EpisodeRow(i + 1, e, p, Modifier.weight(1f)) { playEpisode(e) }
                            val ek = Library.episodeKey(e.id)
                            com.kettchuptv.tv.ui.components.DownloadIcon({ com.kettchuptv.tv.offline.DownloadMeta(ek, s.id, true, s.title, e.title, e.image ?: image) }, e.streamUrl, ek)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EpisodeRow(n: Int, e: Episode, progress: Float, modifier: Modifier, onClick: () -> Unit) {
    val compact = LocalCompact.current
    FocusTile(onClick, modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(if (compact) 120.dp else 200.dp).height(if (compact) 68.dp else 112.dp)) {
                Artwork(e.image, e.title, Modifier.fillMaxSize())
                if (progress > 0f) ProgressBar(progress, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp))
            }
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
