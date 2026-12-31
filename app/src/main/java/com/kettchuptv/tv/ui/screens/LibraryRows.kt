package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.Routes
import com.kettchuptv.tv.data.SavedTitle
import com.kettchuptv.tv.data.WatchEntry
import com.kettchuptv.tv.data.clockOf
import com.kettchuptv.tv.ui.components.Artwork
import com.kettchuptv.tv.ui.components.FocusTile
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.ProgressBar
import com.kettchuptv.tv.ui.components.SectionTitle
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K

fun WatchEntry.route() = if (isSeries) Routes.series(titleId) else Routes.movie(titleId)
fun SavedTitle.route() = if (isSeries) Routes.series(id) else Routes.movie(id)

@Composable
fun cardWidth(): Dp = if (LocalCompact.current) 160.dp else 200.dp

/** Artwork with a progress bar, the title, and time left. */
@Composable
fun WatchCard(e: WatchEntry, modifier: Modifier = Modifier, width: Dp = cardWidth(), onClick: () -> Unit) {
    FocusTile(onClick, modifier.width(width)) {
        Column {
            Box(Modifier.fillMaxWidth().height(width * 0.56f)) {
                Artwork(e.image, e.title, Modifier.fillMaxWidth().height(width * 0.56f))
                ProgressBar(e.fraction, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp))
            }
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(e.title, style = MaterialTheme.typography.titleMedium, color = K.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val left = if (e.duration > 0) "${clockOf(e.duration - e.position)} left" else null
                listOfNotNull(e.subtitle, left).joinToString(" · ").takeIf { it.isNotBlank() }?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, color = K.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
fun SavedCard(t: SavedTitle, modifier: Modifier = Modifier, width: Dp = cardWidth(), onClick: () -> Unit) {
    FocusTile(onClick, modifier.width(width)) {
        Column {
            Artwork(t.image, t.title, Modifier.fillMaxWidth().height(width * 0.56f))
            Text(t.title, style = MaterialTheme.typography.titleMedium, color = K.Text, maxLines = 1,
                overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
fun ContinueWatchingRow(items: List<WatchEntry>, onNavigate: (String) -> Unit) {
    if (items.isEmpty()) return
    val g = gutter
    Column(Modifier.padding(start = g)) {
        SectionTitle("Continue watching")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = g)) {
            items(items, key = { it.key }) { e -> WatchCard(e) { onNavigate(e.route()) } }
        }
    }
}

@Composable
fun MyListRow(items: List<SavedTitle>, onNavigate: (String) -> Unit) {
    if (items.isEmpty()) return
    val g = gutter
    Column(Modifier.padding(start = g)) {
        SectionTitle("My List")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = g)) {
            items(items, key = { it.id }) { t -> SavedCard(t) { onNavigate(t.route()) } }
        }
    }
}
