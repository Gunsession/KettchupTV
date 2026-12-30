package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import android.content.ComponentName
import android.net.Uri
import androidx.core.content.ContextCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.kettchuptv.tv.playback.RadioService
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.model.Radio
import com.kettchuptv.tv.ui.components.Artwork
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.FocusTile
import com.kettchuptv.tv.ui.components.LiveBadge
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.Pressable
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K

/** Station grid with a now-playing bar; audio plays in place, without leaving the screen. */
@Composable
fun RadioScreen(repo: Repository) {
    var stations by remember { mutableStateOf<List<Radio>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var currentId by remember { mutableStateOf<String?>(null) }
    var playing by remember { mutableStateOf(false) }
    var controller by remember { mutableStateOf<MediaController?>(null) }
    val context = LocalContext.current

    // Playback lives in RadioService, so it carries on after leaving this screen or the app.
    DisposableEffect(Unit) {
        val token = SessionToken(context, ComponentName(context, RadioService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        val listener = object : Player.Listener {
            override fun onEvents(player: Player, events: Player.Events) {
                playing = player.isPlaying || (player.playWhenReady && player.playbackState == Player.STATE_BUFFERING)
                currentId = player.currentMediaItem?.mediaId?.takeIf { player.playbackState != Player.STATE_IDLE }
            }
        }
        future.addListener({
            runCatching { future.get() }.getOrNull()?.let { c ->
                c.addListener(listener)
                listener.onEvents(c, Player.Events(androidx.media3.common.FlagSet.Builder().build()))
                controller = c
            }
        }, ContextCompat.getMainExecutor(context))
        onDispose { MediaController.releaseFuture(future) }
    }
    LaunchedEffect(Unit) {
        runCatching { repo.radios() }.onSuccess { stations = it }.onFailure { error = "Couldn't load radio stations." }
    }

    fun tune(r: Radio) {
        val url = r.streamUrl?.takeIf(String::isNotBlank) ?: return
        val c = controller ?: return
        val art = (r.image ?: r.imageWide)?.let(Uri::parse)
        c.setMediaItem(
            MediaItem.Builder().setMediaId(r.id).setUri(url)
                .setMediaMetadata(MediaMetadata.Builder().setTitle(r.title).setArtist("Kettchup TT Radio").setArtworkUri(art).build())
                .build()
        )
        c.prepare(); c.play()
    }

    Column(Modifier.fillMaxSize()) {
        val list = stations
        Box(Modifier.weight(1f)) {
            when {
                error != null -> CenterMessage(error!!)
                list == null -> CenterMessage("Loading stations…")
                list.isEmpty() -> CenterMessage("No radio stations in your packages yet.")
                else -> {
                    val g = gutter
                    LazyVerticalGrid(
                        columns = GridCells.Adaptive(if (LocalCompact.current) 150.dp else 200.dp),
                        contentPadding = PaddingValues(start = g, end = g, top = 24.dp, bottom = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            Text("Radio", style = MaterialTheme.typography.headlineLarge, color = K.Text)
                        }
                        items(list, key = { it.id }) { r -> StationCard(r, r.id == currentId) { tune(r) } }
                    }
                }
            }
        }
        stations?.firstOrNull { it.id == currentId }?.let { r ->
            NowPlaying(r, playing,
                onToggle = { controller?.let { if (it.isPlaying) it.pause() else it.play() } },
                onStop = { controller?.run { stop(); clearMediaItems() }; currentId = null })
        }
    }
}

@Composable
private fun StationCard(r: Radio, active: Boolean, onClick: () -> Unit) {
    FocusTile(onClick, Modifier.fillMaxWidth()) {
        Column {
            Box(Modifier.fillMaxWidth().aspectRatio(1f).background(K.SurfaceHi), contentAlignment = Alignment.Center) {
                Artwork(r.image ?: r.imageWide, r.title, Modifier.fillMaxSize(0.8f))
                if (active) Box(Modifier.align(Alignment.TopStart).padding(10.dp)) { LiveBadge("ON AIR") }
            }
            Text(r.title, style = MaterialTheme.typography.titleMedium, color = if (active) K.Accent else K.Text,
                maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(12.dp))
        }
    }
}

@Composable
private fun NowPlaying(r: Radio, playing: Boolean, onToggle: () -> Unit, onStop: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(K.Surface).padding(horizontal = gutter, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Artwork(r.image ?: r.imageWide, r.title, Modifier.size(52.dp))
        Column(Modifier.weight(1f)) {
            Text(r.title, style = MaterialTheme.typography.titleMedium, color = K.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(r.description ?: if (playing) "Playing" else "Paused", style = MaterialTheme.typography.bodyMedium,
                color = K.TextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        RoundButton(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, if (playing) "Pause" else "Play", accent = true, onToggle)
        RoundButton(Icons.Filled.Stop, "Stop", accent = false, onStop)
    }
}

@Composable
private fun RoundButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, accent: Boolean, onClick: () -> Unit) {
    Pressable(onClick, Modifier.size(52.dp), shape = CircleShape,
        color = if (accent) K.Accent else K.SurfaceHi, focusedColor = if (accent) K.Text else K.Line) {
        Icon(icon, contentDescription = label, tint = if (accent) K.Ground else K.Text)
    }
}
