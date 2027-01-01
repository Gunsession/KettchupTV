package com.kettchuptv.tv.ui.screens

import com.kettchuptv.tv.ui.components.LoadingScreen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.Routes
import com.kettchuptv.tv.data.Catalog
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.model.Movie
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.Pressable
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K

private enum class Sort(val label: String) { Newest("Newest"), Popular("Most viewed"), Az("A\u2013Z") }

/** All movies or all series from the catalogue, filtered by genre. */
@Composable
fun GenreBrowser(repo: Repository, series: Boolean, onNavigate: (String) -> Unit) {
    val title = if (series) "Series" else "Movies"
    var all by remember { mutableStateOf<List<Movie>?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var error by remember { mutableStateOf(false) }
    var attempt by remember { mutableStateOf(0) }
    var genre by rememberSaveable { mutableStateOf<String?>(null) }
    var sort by rememberSaveable { mutableStateOf(Sort.Newest) }
    var collection by rememberSaveable { mutableStateOf<String?>(null) }

    LaunchedEffect(attempt) {
        error = false
        runCatching { repo.catalog.all { progress = it } }
            .onSuccess { list -> all = list.filter { Catalog.isSeries(it) == series && (!com.kettchuptv.tv.data.AdminApi.isKids.value || Catalog.kidsOk(it)) } }
            .onFailure { error = true }
    }

    val list = all
    if (list == null) {
        if (error) CenterMessage("Couldn't load $title. Check the connection and try again.")
        else LoadingScreen("Loading ${title.lowercase()}\u2026 ${(progress * 100).toInt()}%")
        if (error) LaunchedEffect(Unit) { kotlinx.coroutines.delay(5000); attempt++ }
        return
    }
    if (list.isEmpty()) { CenterMessage("No ${title.lowercase()} in your packages yet."); return }

    val tagged = remember(list) { list.map { it to Catalog.genresOf(it) } }
    val genres = remember(tagged) {
        tagged.flatMap { it.second }.groupingBy { it }.eachCount().filterValues { it >= 5 }
            .entries.sortedByDescending { it.value }.map { it.key }
    }
    // Collections: the catalogue's own groupings (Nova categories), biggest first.
    val collections = remember(list) {
        list.mapNotNull { it.category?.trim()?.takeIf(String::isNotBlank) }.groupingBy { it }.eachCount()
            .filterValues { it >= 5 }.entries.sortedByDescending { it.value }.map { it.key }
    }
    val stats by com.kettchuptv.tv.data.Stats.titles.collectAsState()
    val shown = remember(tagged, genre, collection, sort, if (sort == Sort.Popular) stats else null) {
        val f = tagged.filter { (genre == null || genre in it.second) && (collection == null || it.first.category?.trim() == collection) }.map { it.first }
        when (sort) {
            Sort.Newest -> f.sortedWith(compareByDescending<Movie> { it.year?.take(4)?.toIntOrNull() ?: 0 }.thenBy { it.title.lowercase() })
            Sort.Popular -> f.sortedWith(compareByDescending<Movie> { stats[(if (series) "series:" else "movie:") + it.id]?.views ?: 0 }.thenByDescending { it.year?.take(4)?.toIntOrNull() ?: 0 })
            Sort.Az -> f.sortedBy { it.title.lowercase().removePrefix("the ") }
        }
    }

    val g = gutter
    val compact = LocalCompact.current
    val w = if (compact) 150.dp else 200.dp
    val grid = rememberLazyGridState()
    LaunchedEffect(genre, collection, sort) { grid.scrollToItem(0) }
    LazyVerticalGrid(
        columns = GridCells.Adaptive(w),
        state = grid,
        contentPadding = PaddingValues(start = g, end = g, top = 24.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                // Phones: heading on its own line, sort chips underneath, so the heading never wraps.
                if (compact) {
                    Text(title, style = MaterialTheme.typography.headlineLarge, color = K.Text, maxLines = 1)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(Sort.entries) { s -> Chip(s.label, sort == s) { sort = s } }
                    }
                } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(title, style = MaterialTheme.typography.headlineLarge, color = K.Text, maxLines = 1, modifier = Modifier.weight(1f))
                    Sort.entries.forEach { s -> Chip(s.label, sort == s) { sort = s } }
                }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Chip("All", genre == null) { genre = null } }
                    items(genres) { name -> Chip(name, genre == name) { genre = if (genre == name) null else name } }
                }
                if (collections.size > 1) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { Chip("All collections", collection == null) { collection = null } }
                    items(collections) { name -> Chip(name, collection == name) { collection = if (collection == name) null else name } }
                }
                Text("${shown.size} ${if (genre == null) "" else "$genre "}${title.lowercase()}${collection?.let { " in $it" } ?: ""}",
                    style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
            }
        }
        items(shown, key = { it.id }) { m ->
            MovieCard(m, Modifier.fillMaxWidth(), width = w) { onNavigate(if (series) Routes.series(m.id) else Routes.movie(m.id)) }
        }
    }
}

@Composable
private fun Chip(text: String, selected: Boolean, onClick: () -> Unit) {
    Pressable(onClick, shape = RoundedCornerShape(50), color = if (selected) K.Accent else K.Surface,
        focusedColor = if (selected) K.Mustard else K.SurfaceHi, focusScale = 1.05f) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = if (selected) K.Ground else K.TextSoft,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
    }
}
