package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.filled.Close

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.Library
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K

/** Continue Watching and My List for this device. */
@Composable
fun MyListScreen(onNavigate: (String) -> Unit, startOnDownloads: Boolean = false) {
    // My List and Downloads share this tab: a switch at the top picks which.
    var downloads by androidx.compose.runtime.saveable.rememberSaveable { androidx.compose.runtime.mutableStateOf(startOnDownloads) }
    val offline by com.kettchuptv.tv.offline.Downloads.items.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = gutter, end = gutter, top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            com.kettchuptv.tv.ui.components.Chip("My List", !downloads) { downloads = false }
            com.kettchuptv.tv.ui.components.Chip(if (offline.isEmpty()) "Downloads" else "Downloads (${offline.size})", downloads) { downloads = true }
        }
        Box(Modifier.weight(1f)) { if (downloads) DownloadsScreen(onNavigate) else SavedAndWatching(onNavigate) }
    }
}

@Composable
private fun SavedAndWatching(onNavigate: (String) -> Unit) {
    val watching by Library.watching.collectAsState()
    val saved by Library.myList.collectAsState()
    if (watching.isEmpty() && saved.isEmpty()) {
        CenterMessage("Nothing here yet. Add titles with \u201c+ My List\u201d, and anything you start watching shows up here.")
        return
    }
    val g = gutter
    val compact = LocalCompact.current
    val w = if (compact) 150.dp else 200.dp
    LazyVerticalGrid(
        columns = GridCells.Adaptive(w),
        contentPadding = PaddingValues(start = g, end = g, top = 16.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (watching.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Heading("Continue watching") }
            items(watching, key = { "w:" + it.key }) { e -> Removable("Remove from Continue watching", { Library.forget(e.key) }) { WatchCard(e, Modifier.fillMaxWidth(), w) { onNavigate(e.route()) } } }
        }
        if (saved.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Heading("My List", top = watching.isNotEmpty()) }
            items(saved, key = { "s:" + it.id }) { t -> Removable("Remove from My List", { Library.toggle(t) }) { SavedCard(t, Modifier.fillMaxWidth(), w) { onNavigate(t.route()) } } }
        }
    }
}

@Composable
private fun Heading(text: String, top: Boolean = false) =
    Text(text, style = MaterialTheme.typography.headlineLarge, color = K.Text, modifier = Modifier.padding(top = if (top) 16.dp else 0.dp))

/** A card with a small remove (✕) button in its corner. */
@Composable
private fun Removable(label: String, onRemove: () -> Unit, card: @Composable () -> Unit) {
    Box {
        card()
        com.kettchuptv.tv.ui.components.Pressable(onRemove, Modifier.align(androidx.compose.ui.Alignment.TopEnd).padding(6.dp).size(32.dp),
            shape = androidx.compose.foundation.shape.CircleShape, color = androidx.compose.ui.graphics.Color.Black.copy(alpha = .65f)) {
            androidx.tv.material3.Icon(androidx.compose.material.icons.Icons.Filled.Close, contentDescription = label, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(18.dp))
        }
    }
}
