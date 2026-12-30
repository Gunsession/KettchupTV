package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.model.SportsEvent
import com.kettchuptv.tv.ui.components.Artwork
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.Chip
import com.kettchuptv.tv.ui.components.FocusTile
import com.kettchuptv.tv.ui.components.LiveBadge
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.dayAndTime
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.components.parseEpgTime
import com.kettchuptv.tv.ui.theme.K

@Composable
fun SportsScreen(repo: Repository, onPlay: (url: String, title: String) -> Unit) {
    var events by remember { mutableStateOf<List<SportsEvent>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var filter by remember { mutableStateOf("All") }

    LaunchedEffect(Unit) {
        runCatching { repo.sports() }
            .onSuccess { list -> events = list.sortedWith(compareByDescending<SportsEvent> { it.isLive }.thenBy { it.datetime?.let(::parseEpgTime) ?: Long.MAX_VALUE }) }
            .onFailure { error = "Couldn't load sports events." }
    }

    val list = events
    when {
        error != null -> CenterMessage(error!!)
        list == null -> CenterMessage("Loading sports…")
        list.isEmpty() -> CenterMessage("No sports events scheduled right now.")
        else -> {
            val filters = listOf("All", "Live") + list.mapNotNull { it.stage?.takeIf(String::isNotBlank) }.distinct()
            val shown = when (filter) {
                "All" -> list
                "Live" -> list.filter { it.isLive }
                else -> list.filter { it.stage == filter }
            }
            val g = gutter
            LazyVerticalGrid(
                columns = GridCells.Adaptive(if (LocalCompact.current) 280.dp else 340.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = g, end = g, top = 24.dp, bottom = 32.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text("Sports", style = MaterialTheme.typography.headlineLarge, color = K.Text)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            items(filters) { f -> Chip(f, f == filter) { filter = f } }
                        }
                    }
                }
                if (shown.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }) {
                    Text("Nothing here yet.", color = K.TextMuted, style = MaterialTheme.typography.bodyLarge)
                }
                items(shown, key = { it.id }) { e ->
                    MatchCard(e) { e.streamUrl?.takeIf(String::isNotBlank)?.let { onPlay(it, "${e.teamA} v ${e.teamB}") } }
                }
            }
        }
    }
}

@Composable
private fun MatchCard(e: SportsEvent, onClick: () -> Unit) {
    FocusTile(onClick, Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (e.isLive) LiveBadge()
                val meta = listOfNotNull(e.stage, e.group).filter(String::isNotBlank).joinToString(" · ")
                Text(meta, style = MaterialTheme.typography.labelMedium, color = K.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Team(e.teamA, e.teamALogo, Modifier.weight(1f))
                val score = if (e.goalsA.isNullOrBlank() && e.goalsB.isNullOrBlank()) "v" else "${e.goalsA ?: 0} – ${e.goalsB ?: 0}"
                Text(score, style = MaterialTheme.typography.headlineLarge, color = K.Text, modifier = Modifier.padding(horizontal = 8.dp))
                Team(e.teamB, e.teamBLogo, Modifier.weight(1f))
            }
            val whenText = e.datetime?.let(::parseEpgTime)?.let(::dayAndTime) ?: e.datetime
            val where = listOfNotNull(whenText, e.stadium, e.location).filter(String::isNotBlank).joinToString(" · ")
            Text(where, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            if (e.streamUrl.isNullOrBlank()) Text("No stream yet", style = MaterialTheme.typography.labelMedium, color = K.Mustard)
        }
    }
}

@Composable
private fun Team(name: String?, logo: String?, modifier: Modifier) {
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.size(56.dp).clip(CircleShape)) { Artwork(logo, name ?: "", Modifier.fillMaxSize()) }
        Text(name ?: "TBC", style = MaterialTheme.typography.titleMedium, color = K.Text, maxLines = 2,
            overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}
