package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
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
fun MyListScreen(onNavigate: (String) -> Unit) {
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
        contentPadding = PaddingValues(start = g, end = g, top = 24.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        if (watching.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Heading("Continue watching") }
            items(watching, key = { "w:" + it.key }) { e -> WatchCard(e, Modifier.fillMaxWidth(), w) { onNavigate(e.route()) } }
        }
        if (saved.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }) { Heading("My List", top = watching.isNotEmpty()) }
            items(saved, key = { "s:" + it.id }) { t -> SavedCard(t, Modifier.fillMaxWidth(), w) { onNavigate(t.route()) } }
        }
    }
}

@Composable
private fun Heading(text: String, top: Boolean = false) =
    Text(text, style = MaterialTheme.typography.headlineLarge, color = K.Text, modifier = Modifier.padding(top = if (top) 16.dp else 0.dp))
