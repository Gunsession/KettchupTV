package com.kettchuptv.tv.ui.screens

import com.kettchuptv.tv.ui.components.LoadingScreen

import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.Routes
import com.kettchuptv.tv.data.Library
import kotlinx.coroutines.launch
import com.kettchuptv.tv.data.WatchEntry
import com.kettchuptv.tv.data.clockOf
import com.kettchuptv.tv.ui.components.ProgressBar
import androidx.compose.runtime.collectAsState
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.model.Channel
import com.kettchuptv.tv.data.model.Movie
import com.kettchuptv.tv.data.model.VodCategory
import com.kettchuptv.tv.ui.components.Artwork
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.FocusTile
import com.kettchuptv.tv.ui.components.LiveBadge
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.SecondaryButton
import com.kettchuptv.tv.ui.components.SectionTitle
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K

private data class HomeData(val channels: List<Channel>, val rows: List<Pair<VodCategory, List<Movie>>>)

/** Where a VOD title opens: series go to the season/episode screen. */
fun titleRoute(m: Movie) =
    if (m.isSeries.equals("true", true) || m.isSeries == "1") Routes.series(m.id) else Routes.movie(m.id)

@Composable
fun HomeScreen(repo: Repository, onNavigate: (String) -> Unit, onSignOut: () -> Unit) {
    var data by remember { mutableStateOf<HomeData?>(null) }
    val kids by com.kettchuptv.tv.data.AdminApi.isKids.collectAsState()
    val watching by Library.watching.collectAsState()
    val saved by Library.myList.collectAsState()
    var error by remember { mutableStateOf<String?>(null) }

    var attempt by remember { mutableStateOf(0) }
    // Whole catalogue (cached on the device) for Trending and Because you watched.
    var catalog by remember { mutableStateOf<List<com.kettchuptv.tv.data.model.Movie>>(emptyList()) }
    LaunchedEffect(Unit) { runCatching { repo.catalog.all() }.onSuccess { catalog = it } }
    val statsAll by com.kettchuptv.tv.data.Stats.titles.collectAsState()
    val trending = remember(catalog, statsAll, kids) {
        catalog.filter { !kids || com.kettchuptv.tv.data.Catalog.kidsOk(it) }.distinctBy { it.id }.map { it to (statsAll[(if (com.kettchuptv.tv.data.Catalog.isSeries(it)) "series:" else "movie:") + it.id]?.views ?: 0) }
            .filter { it.second > 0 }.sortedByDescending { it.second }.take(20).map { it.first }
    }
    val because = remember(catalog, watching, kids) { becauseYouWatched(catalog.filter { !kids || com.kettchuptv.tv.data.Catalog.kidsOk(it) }, watching) }
    val live by com.kettchuptv.tv.data.Stats.live.collectAsState()
    val others = live.filter { !it.self }
    var joining by remember { mutableStateOf<com.kettchuptv.tv.data.LiveViewer?>(null) }
    LaunchedEffect(Unit) { while (true) { com.kettchuptv.tv.data.Stats.refreshLive(); kotlinx.coroutines.delay(15_000) } }
    joining?.let { v -> JoinDialog(v, onDismiss = { joining = null }) { startMs -> joining = null; onNavigate(joinRoute(v, startMs)) } }
    // Watch-together invites: the newest one pops up; Not now drops it.
    val invites by com.kettchuptv.tv.data.Social.invites.collectAsState()
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    LaunchedEffect(Unit) { while (true) { com.kettchuptv.tv.data.Social.refreshInvites(); kotlinx.coroutines.delay(15_000) } }
    if (joining == null) invites.firstOrNull()?.let { inv ->
        val v = inv.asViewer()
        val drop = { scope.launch { com.kettchuptv.tv.data.Social.dismiss(inv.id) } }
        val isParty = inv.party.isNotBlank()
        JoinDialog(v, intro = if (isParty) "${inv.from} invited you to a watch party" else "${inv.from} invited you to watch together", party = isParty,
            onDismiss = { drop() }) { startMs -> drop(); onNavigate(joinRoute(v, startMs, if (isParty && startMs > 0) inv.party else "")) }
    }
    LaunchedEffect(attempt) {
        error = null
        val rows = runCatching { repo.homeRows() }.getOrDefault(emptyList())
        if (rows.isEmpty()) {
            // Nothing came back: usually no connection to the server. Retry by itself every 10 s.
            error = "Can't reach the Odyssey server. Check your internet connection. Retrying\u2026"
            kotlinx.coroutines.delay(10_000)
            attempt++
            return@LaunchedEffect
        }
        data = HomeData(emptyList(), rows)
    }

    val d = data?.let { h -> if (!kids) h else h.copy(rows = h.rows.map { (c, l) -> c to l.filter(com.kettchuptv.tv.data.Catalog::kidsOk) }.filter { it.second.isNotEmpty() }) }
    // Admin announcements pop up once.
    var news by remember { mutableStateOf<com.kettchuptv.tv.data.Announcement?>(null) }
    LaunchedEffect(Unit) { while (true) { com.kettchuptv.tv.data.Social.unseenAnnouncement()?.let { news = it }; kotlinx.coroutines.delay(300_000) } }
    news?.let { a ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { com.kettchuptv.tv.data.Social.markSeen(a); news = null }) {
            Column(Modifier.widthIn(max = 460.dp).background(K.Surface, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(24.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Text("\uD83D\uDCE3 From ${a.by.ifBlank { "Odyssey" }}", style = MaterialTheme.typography.titleMedium, color = K.Mustard)
                Text(a.text, style = MaterialTheme.typography.bodyLarge, color = K.Text)
                PrimaryButton("OK", { com.kettchuptv.tv.data.Social.markSeen(a); news = null }, Modifier.fillMaxWidth())
            }
        }
    }
    val g = gutter
    when {
        error != null -> Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically)) {
            Text(error!!, style = MaterialTheme.typography.bodyLarge, color = K.TextSoft)
            PrimaryButton("Watch your downloads", { onNavigate(Routes.DOWNLOADS) })
        }
        d == null -> LoadingScreen()
        else -> LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            item {
                val featured = d.rows.firstOrNull()?.second?.firstOrNull()
                if (d.channels.isEmpty() && featured != null) FeaturedHero(featured, onOpen = { onNavigate(titleRoute(featured)) }, onSignOut = onSignOut)
                else Hero(d.channels.firstOrNull(), onWatch = { onNavigate(Routes.LIVE) }, onSignOut = onSignOut)
            }
            if (others.isNotEmpty()) item { LiveRow(others) { joining = it } }
            if (watching.isNotEmpty()) item { ContinueWatchingRow(watching, onNavigate) }
            if (trending.isNotEmpty()) item { TitleRow("Trending at Odyssey", trending, onNavigate) }
            because?.let { (name, list) -> item { TitleRow("Because you watched $name", list, onNavigate) } }
            if (saved.isNotEmpty()) item { MyListRow(saved, onNavigate) }
            if (d.channels.isEmpty() && d.rows.isEmpty()) item { CenterMessage("Nothing in your packages yet.") }
            if (d.channels.isNotEmpty()) item {
                Column(Modifier.padding(start = g)) {
                    SectionTitle("On now")
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = g)) {
                        items(d.channels.take(20)) { ch -> ChannelChip(ch) { onNavigate(Routes.LIVE) } }
                    }
                }
            }
            items(d.rows) { (cat, movies) ->
                Column(Modifier.padding(start = g)) {
                    SectionTitle(cat.displayName)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = g)) {
                        items(movies) { m -> MovieCard(m) { onNavigate(titleRoute(m)) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(channel: Channel?, onWatch: () -> Unit, onSignOut: () -> Unit) {
    val compact = LocalCompact.current
    Box(Modifier.fillMaxWidth().height(if (compact) 260.dp else 340.dp).background(K.SurfaceHi)) {
        Artwork(channel?.iconUrl, channel?.name ?: "Featured", Modifier.fillMaxSize(), tint = Color(0xFF3A1712))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to K.Ground)))
        // On phones there is no rail, so sign-out lives at the top of Home.
        if (compact && !com.kettchuptv.tv.BuildConfig.NO_LOGIN) SecondaryButton("Sign out", onSignOut, Modifier.align(Alignment.TopEnd).padding(12.dp))
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = gutter, end = gutter, bottom = if (compact) 20.dp else 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                LiveBadge("LIVE NOW")
                channel?.category?.let { Text(it, color = K.TextSoft, style = MaterialTheme.typography.bodyMedium) }
            }
            Text(
                channel?.name ?: "Live TV",
                style = if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium,
                color = K.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 720.dp),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PrimaryButton("Watch live", onWatch)
                SecondaryButton("TV guide", onWatch)
            }
        }
    }
}

@Composable
private fun ChannelChip(ch: Channel, onClick: () -> Unit) {
    FocusTile(onClick, Modifier.width(170.dp).height(68.dp)) {
        Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Artwork(ch.iconUrl, ch.name, Modifier.size(40.dp))
            Text(ch.name, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun MovieCard(m: Movie, modifier: Modifier = Modifier, width: Dp = if (LocalCompact.current) 160.dp else 200.dp, onClick: () -> Unit) {
    FocusTile(onClick, modifier.width(width)) {
        Column {
            Box(Modifier.fillMaxWidth().height(width * 0.56f)) {
                Artwork(m.backdropUrl ?: m.posterUrl, m.title, Modifier.fillMaxSize())
                androidx.compose.runtime.LaunchedEffect(m.id) { Library.notePoster(m.backdropUrl ?: m.posterUrl) }
                val all by com.kettchuptv.tv.data.Stats.titles.collectAsState()
                val st = all[if (com.kettchuptv.tv.data.Catalog.isSeries(m)) "series:${m.id}" else "movie:${m.id}"]
                if (st != null && st.watching > 0) ViewBadge("${st.watching} watching", live = true, Modifier.align(Alignment.TopStart).padding(6.dp))
                else if (st != null && st.views > 0) ViewBadge("${st.views} view${if (st.views == 1) "" else "s"}", live = false, Modifier.align(Alignment.TopStart).padding(6.dp))
            }
            Text(
                m.title, style = MaterialTheme.typography.titleMedium, color = K.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(12.dp),
            )
        }
    }
}

@Composable
fun ViewBadge(text: String, live: Boolean, modifier: Modifier = Modifier) {
    Row(
        modifier.background(Color.Black.copy(alpha = .7f), androidx.compose.foundation.shape.RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (live) { Box(Modifier.size(7.dp).background(Color(0xFFE5484D), androidx.compose.foundation.shape.CircleShape)); Spacer(Modifier.width(5.dp)) }
        Text(text, style = MaterialTheme.typography.labelMedium, color = Color.White)
    }
}

/** "3 watching now · 41 views" under a title, or nothing when there's no activity yet. */
@Composable
fun StatsLine(key: String) {
    val all by com.kettchuptv.tv.data.Stats.titles.collectAsState()
    val st = all[key] ?: return
    val parts = listOfNotNull(
        st.watching.takeIf { it > 0 }?.let { "$it watching now" },
        st.views.takeIf { it > 0 }?.let { "$it view${if (it == 1) "" else "s"}" },
    )
    if (parts.isEmpty()) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (st.watching > 0) { Box(Modifier.size(8.dp).background(Color(0xFFE5484D), androidx.compose.foundation.shape.CircleShape)); Spacer(Modifier.width(6.dp)) }
        Text(parts.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = K.Mustard)
    }
}

@Composable
private fun FeaturedHero(m: Movie, onOpen: () -> Unit, onSignOut: () -> Unit) {
    val compact = LocalCompact.current
    Box(Modifier.fillMaxWidth().height(if (compact) 260.dp else 380.dp).background(K.SurfaceHi)) {
        Artwork(m.backdropUrl ?: m.posterUrl, m.title, Modifier.fillMaxSize(), tint = Color(0xFF3A1712))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.3f to Color.Transparent, 1f to K.Ground)))
        if (compact && !com.kettchuptv.tv.BuildConfig.NO_LOGIN) SecondaryButton("Sign out", onSignOut, Modifier.align(Alignment.TopEnd).padding(12.dp))
        Column(
            Modifier.align(Alignment.BottomStart).padding(start = gutter, end = gutter, bottom = if (compact) 20.dp else 36.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("NEW", style = MaterialTheme.typography.labelMedium, color = K.Accent)
            Text(m.title, style = if (compact) MaterialTheme.typography.headlineLarge else MaterialTheme.typography.displayMedium,
                color = K.Text, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 720.dp))
            m.description?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = 2,
                    overflow = TextOverflow.Ellipsis, modifier = Modifier.widthIn(max = 640.dp))
            }
            PrimaryButton("More info", onOpen)
        }
    }
}

/** Start the same stream as [v] on this device, at [startMs]. */
private fun joinRoute(v: com.kettchuptv.tv.data.LiveViewer, startMs: Long, party: String = ""): String {
    val titleId = v.titleKey.substringAfter(':')
    val key = v.key.ifBlank { (if (v.isSeries) "episode:" else "movie:") + titleId }
    Library.started(WatchEntry(key, titleId, isSeries = v.isSeries, title = v.title, subtitle = v.sub.ifBlank { null },
        image = v.image.ifBlank { null }, episodeId = if (key.startsWith("episode:")) key.substringAfter(':') else null))
    return Routes.player(v.url, if (v.sub.isBlank()) v.title else "${v.title} · ${v.sub}", key, startMs, party)
}

@Composable
private fun LiveRow(viewers: List<com.kettchuptv.tv.data.LiveViewer>, onPick: (com.kettchuptv.tv.data.LiveViewer) -> Unit) {
    val g = gutter
    val w = if (LocalCompact.current) 200.dp else 240.dp
    Column(Modifier.padding(start = g)) {
        SectionTitle("Watching now")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = g)) {
            items(viewers) { v ->
                FocusTile({ onPick(v) }, Modifier.width(w)) {
                    Column {
                        Box(Modifier.fillMaxWidth().height(w * 0.56f)) {
                            Artwork(v.image.ifBlank { null }, v.title, Modifier.fillMaxSize())
                            ViewBadge(if (v.status == "online") v.who else "${v.who} · ${v.status.replaceFirstChar { it.uppercase() }}", live = true, Modifier.align(Alignment.TopStart).padding(6.dp))
                            if (v.dur > 0) ProgressBar(v.nowMs / (v.dur * 1000f), Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp))
                        }
                        Column(Modifier.padding(12.dp)) {
                            Text(v.title, style = MaterialTheme.typography.titleMedium, color = K.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOf(v.sub, clockOf(v.nowMs) + " in").filter(String::isNotBlank).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall, color = K.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun JoinDialog(v: com.kettchuptv.tv.data.LiveViewer, intro: String? = null, party: Boolean = false, onDismiss: () -> Unit, onStart: (Long) -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 460.dp).background(K.Surface, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            intro?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = K.Mustard) }
            Text(v.title, style = MaterialTheme.typography.headlineSmall, color = K.Text, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${v.who} is watching${if (v.sub.isBlank()) "" else " " + v.sub}, ${clockOf(v.nowMs)} in.",
                style = MaterialTheme.typography.bodyMedium, color = K.TextSoft)
            PrimaryButton(if (party) "Join the party · ${clockOf(v.nowMs)}" else "Watch with ${v.who.take(18)} · ${clockOf(v.nowMs)}", { onStart(v.nowMs) }, Modifier.fillMaxWidth())
            SecondaryButton("Start from the beginning", { onStart(0) }, Modifier.fillMaxWidth())
            SecondaryButton(if (intro != null) "Not now" else "Cancel", onDismiss, Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun TitleRow(heading: String, movies: List<com.kettchuptv.tv.data.model.Movie>, onNavigate: (String) -> Unit) {
    val g = gutter
    Column(Modifier.padding(start = g)) {
        SectionTitle(heading)
        LazyRow(horizontalArrangement = Arrangement.spacedBy(14.dp), contentPadding = PaddingValues(end = g)) {
            items(movies, key = { it.id }) { m -> MovieCard(m) { onNavigate(titleRoute(m)) } }
        }
    }
}

/** Titles sharing the most genres with the last thing watched here, best matches first. */
private fun becauseYouWatched(all: List<com.kettchuptv.tv.data.model.Movie>, watching: List<WatchEntry>): Pair<String, List<com.kettchuptv.tv.data.model.Movie>>? {
    val last = watching.firstOrNull() ?: return null
    val seed = all.firstOrNull { it.id == last.titleId } ?: return null
    val g = com.kettchuptv.tv.data.Catalog.genresOf(seed).toSet().ifEmpty { return null }
    val seen = watching.map { it.titleId }.toSet()
    val picks = all.asSequence().distinctBy { it.id }.filter { it.id !in seen && it.id != seed.id }
        .map { it to com.kettchuptv.tv.data.Catalog.genresOf(it).count { x -> x in g } }
        .filter { it.second > 0 }.sortedByDescending { it.second }.take(20).map { it.first }.toList()
    return if (picks.size < 4) null else last.title to picks
}
