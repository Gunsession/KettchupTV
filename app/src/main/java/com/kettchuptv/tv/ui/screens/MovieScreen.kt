package com.kettchuptv.tv.ui.screens

import com.kettchuptv.tv.ui.components.LoadingScreen

import androidx.compose.ui.zIndex
import com.kettchuptv.tv.ui.components.BackArrow

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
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
import com.kettchuptv.tv.data.Library
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.SavedTitle
import com.kettchuptv.tv.data.WatchEntry
import com.kettchuptv.tv.data.clockOf
import com.kettchuptv.tv.data.model.Movie
import com.kettchuptv.tv.ui.components.Artwork
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.ProgressBar
import com.kettchuptv.tv.ui.components.SecondaryButton
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K

/** Opens the player: stream URL, title for the top bar, and the key progress is saved under. */
typealias Play = (url: String, title: String, key: String) -> Unit

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MovieScreen(repo: Repository, id: String, onBack: () -> Unit, onPlay: Play) {
    var movie by remember { mutableStateOf<Movie?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    val watching by Library.watching.collectAsState()
    val saved by Library.myList.collectAsState()

    LaunchedEffect(id) {
        runCatching { repo.movie(id) }
            .onSuccess { if (it == null) error = "This title isn't available." else movie = it }
            .onFailure { error = "Couldn't load this title." }
    }

    val compact = LocalCompact.current
    Box(Modifier.fillMaxSize().background(K.Ground)) {
        BackArrow(onBack, Modifier.align(Alignment.TopStart).zIndex(2f))
        val m = movie
        when {
            error != null -> CenterMessage(error!!)
            m == null -> LoadingScreen()
            else -> {
                val image = m.backdropUrl ?: m.posterUrl
                val key = Library.movieKey(m.id)
                val progress = watching.firstOrNull { it.key == key }
                val inList = saved.any { it.id == m.id }
                fun play(fromStart: Boolean) {
                    val url = m.streamUrl ?: return
                    if (fromStart) Library.forget(key)
                    Library.started(WatchEntry(key, m.id, isSeries = false, title = m.title, image = image))
                    onPlay(url, m.title, key)
                }

                if (compact) {
                    Artwork(image, m.title, Modifier.fillMaxWidth().height(260.dp), tint = Color(0xFF2B1B2A))
                    Box(Modifier.fillMaxWidth().height(260.dp).background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to K.Ground)))
                } else {
                    Artwork(image, m.title, Modifier.align(Alignment.TopEnd).width(760.dp).fillMaxHeight(), tint = Color(0xFF2B1B2A))
                    // Fade so the text stays readable over any backdrop.
                    Box(Modifier.width(760.dp).fillMaxHeight().background(Brush.horizontalGradient(0.55f to K.Ground, 1f to Color.Transparent)))
                }
                Column(
                    Modifier.fillMaxSize().systemBarsPadding().verticalScroll(rememberScrollState())
                        .padding(start = gutter, end = gutter, top = if (compact) 190.dp else 120.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 18.dp),
                ) {
                    Column(Modifier.widthIn(max = 600.dp), verticalArrangement = Arrangement.spacedBy(if (compact) 14.dp else 18.dp)) {
                        val meta = listOfNotNull(m.year, m.rating, m.genre?.replace(",", ", ")).filter(String::isNotBlank).joinToString(" · ")
                        if (meta.isNotBlank()) Text(meta, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
                        Text(m.title, style = if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium,
                            color = K.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        StatsLine("movie:${m.id}")
                        m.description?.let {
                            Text(it, style = MaterialTheme.typography.bodyLarge, color = K.TextSoft, maxLines = if (compact) 6 else 4, overflow = TextOverflow.Ellipsis)
                        }
                        if (progress != null && progress.position > 0) {
                            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ProgressBar(progress.fraction, Modifier.widthIn(max = 360.dp).fillMaxWidth().height(5.dp))
                                Text("${clockOf(progress.duration - progress.position)} left", style = MaterialTheme.typography.bodySmall, color = K.TextMuted)
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            when {
                                m.streamUrl == null -> Text("Not included in your packages", color = K.Mustard, style = MaterialTheme.typography.bodyLarge)
                                progress != null && progress.position >= 30_000 -> {
                                    PrimaryButton("Resume ${clockOf(progress.position)}", { play(fromStart = false) })
                                    SecondaryButton("Start over", { play(fromStart = true) })
                                }
                                else -> PrimaryButton("Play", { play(fromStart = false) })
                            }
                            SecondaryButton(if (inList) "\u2713 In My List" else "+ My List", {
                                Library.toggle(SavedTitle(m.id, m.title, image, isSeries = false))
                            })
                            com.kettchuptv.tv.ui.components.DownloadButton({ com.kettchuptv.tv.offline.DownloadMeta(key, m.id, false, m.title, null, image) }, m.streamUrl, key)
                        }
                    }
                }
            }
        }
    }
}
