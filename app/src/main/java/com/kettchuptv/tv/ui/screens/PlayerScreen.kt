package com.kettchuptv.tv.ui.screens

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.annotation.OptIn
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import android.view.View
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.ui.components.Pressable
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.runtime.LaunchedEffect
import androidx.media3.common.C
import androidx.media3.common.Player
import com.kettchuptv.tv.data.Library
import kotlinx.coroutines.delay
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import com.kettchuptv.tv.ui.components.CenterMessage
import android.media.AudioManager
import android.os.Build
import android.view.WindowManager
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.automirrored.filled.VolumeDown
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.AspectRatio
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.media3.ui.AspectRatioFrameLayout
import com.kettchuptv.tv.data.Stats
import com.kettchuptv.tv.ui.Pip
import androidx.compose.material.icons.filled.PictureInPictureAlt
import androidx.compose.material.icons.filled.Snooze
import androidx.compose.material.icons.filled.HighQuality
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Close
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.runtime.collectAsState
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.launch

private enum class Fit(val label: String, val mode: Int) {
    Fit("Fit", AspectRatioFrameLayout.RESIZE_MODE_FIT),
    Fill("Fill", AspectRatioFrameLayout.RESIZE_MODE_ZOOM),
    Stretch("Stretch", AspectRatioFrameLayout.RESIZE_MODE_FILL),
}

@OptIn(UnstableApi::class)
@Composable
fun PlayerScreen(url: String, title: String, key: String, startMs: Long = -1, mini: Boolean = false,
                 onMinimize: () -> Unit = {}, onExpand: () -> Unit = {}, onClose: () -> Unit = {}, modifier: Modifier = Modifier.fillMaxSize()) {
    val onBack = onMinimize
    if (url.isBlank()) { CenterMessage("No stream for this item."); return }
    val context = LocalContext.current
    // A download plays from the device only, through its own read-only source.
    val offline = remember(key) { key.isNotBlank() && com.kettchuptv.tv.offline.Downloads.playable(key) }
    val player = remember {
        ExoPlayer.Builder(context)
            .apply { if (offline) setMediaSourceFactory(androidx.media3.exoplayer.source.DefaultMediaSourceFactory(com.kettchuptv.tv.offline.Downloads.sourceFactory())) }
            .setAudioAttributes(androidx.media3.common.AudioAttributes.DEFAULT, /* handleAudioFocus = */ true)
            .build().apply {
            val meta = MediaMetadata.Builder().setTitle(title).build()
            setMediaItem(
                (if (offline) com.kettchuptv.tv.offline.Downloads.mediaItem(key)?.buildUpon()?.setMediaMetadata(meta)?.build() else null)
                    ?: MediaItem.Builder().setUri(url).setMediaMetadata(meta).build()
            )
            // Pick up where this title was left.
            // Or where someone else is (joining them), or the very start.
            if (startMs >= 0) seekTo(startMs) else Library.resumeAt(key).takeIf { it > 0 }?.let { seekTo(it) }
            // Best available by default: the top stream the device can play, not adaptive guessing.
            trackSelectionParameters = trackSelectionParameters.buildUpon().setForceHighestSupportedBitrate(true).build()
            playWhenReady = true
            prepare()
        }
    }
    fun saveProgress() {
        val d = player.duration
        if (key.isNotBlank() && d != C.TIME_UNSET && d > 0) Library.progress(key, player.currentPosition, d)
    }
    // Views / watching now: play once, a ping every minute while playing, stop on exit.
    val entry = remember(key) { Library.entry(key) }
    val titleKey = entry?.let { if (it.isSeries) Stats.seriesKey(it.titleId) else Stats.movieKey(it.titleId) }.orEmpty()
    val mediaId = key.substringAfter(':', "")
    val statTitle = entry?.title ?: title
    val scope = rememberCoroutineScope()
    LaunchedEffect(titleKey) {
        if (titleKey.isEmpty() || mediaId.isEmpty()) return@LaunchedEffect
        fun send(action: String) = scope.launch {
            Stats.report(action, mediaId, titleKey, statTitle, player.currentPosition, player.duration.coerceAtLeast(0), key, url, entry?.image, entry?.subtitle)
        }
        delay(3_000)  // let a join's seek settle so the first report has the right spot
        send("play")
        while (true) { delay(30_000); if (player.isPlaying) send("ping") }
    }
    // Save every 10 s while open and whenever playback pauses.
    LaunchedEffect(player) { while (true) { delay(10_000); saveProgress() } }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { if (!isPlaying) saveProgress() }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    // Sleep timer: pauses playback when it runs out.
    var sleepAt by remember { mutableStateOf<Long?>(null) }
    var sleepLeft by remember { mutableStateOf(0L) }
    LaunchedEffect(sleepAt) {
        val end = sleepAt ?: return@LaunchedEffect
        while (true) {
            sleepLeft = end - System.currentTimeMillis()
            if (sleepLeft <= 0) { saveProgress(); player.pause(); sleepAt = null; break }
            delay(1_000)
        }
    }
    var inviting by remember { mutableStateOf(false) }
    if (inviting) com.kettchuptv.tv.ui.components.InviteDialog({
        com.kettchuptv.tv.data.LiveViewer(titleKey = titleKey, title = statTitle, key = key, url = url, image = entry?.image.orEmpty(),
            sub = entry?.subtitle.orEmpty(), pos = player.currentPosition / 1000, dur = player.duration.coerceAtLeast(0) / 1000)
    }, onDismiss = { inviting = false })
    // Quality: "best" (default), "auto" (adapts to the connection) or a height like 720.
    var quality by remember { mutableStateOf("best") }
    var heights by remember { mutableStateOf(listOf<Int>()) }
    var playingHeight by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                heights = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                    .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g.getTrackFormat(it).height } }
                    .filter { it > 0 }.distinct().sortedDescending()
            }
            override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) { playingHeight = v.height }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    fun applyQuality(q: String) {
        quality = q
        val b = player.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        when (q) {
            "best" -> b.setForceHighestSupportedBitrate(true)
            "auto" -> b.setForceHighestSupportedBitrate(false)
            else -> {
                b.setForceHighestSupportedBitrate(false)
                val h = q.toInt()
                player.currentTracks.groups.firstOrNull { it.type == C.TRACK_TYPE_VIDEO }?.let { g ->
                    val idx = (0 until g.length).filter { g.getTrackFormat(it).height == h }
                    if (idx.isNotEmpty()) b.setOverrideForType(androidx.media3.common.TrackSelectionOverride(g.mediaTrackGroup, idx))
                }
            }
        }
        player.trackSelectionParameters = b.build()
    }
    fun label(h: Int) = if (h >= 2160) "4K" else "${h}p"
    if (picking) androidx.compose.ui.window.Dialog(onDismissRequest = { picking = false }) {
        Column(Modifier.widthIn(max = 360.dp).background(K.Surface, androidx.compose.foundation.shape.RoundedCornerShape(16.dp)).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Quality", style = MaterialTheme.typography.headlineSmall, color = K.Text)
            val opts = listOf("best" to "Best available", "auto" to "Auto (adjusts to your connection)") + heights.map { it.toString() to label(it) }
            opts.forEach { (v, name) ->
                Pressable({ applyQuality(v); picking = false }, Modifier.fillMaxWidth(), color = if (quality == v) K.Accent.copy(alpha = .25f) else K.SurfaceHi, focusScale = 1.02f) {
                    Text((if (quality == v) "\u2713  " else "") + name, style = MaterialTheme.typography.titleMedium, color = K.Text,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp))
                }
            }
            if (heights.isEmpty()) Text("This title has one quality only.", style = MaterialTheme.typography.bodySmall, color = K.TextMuted)
        }
    }
    val sleepSteps = listOf(0, 15, 30, 45, 60, 90)
    var sleepStep by remember { mutableStateOf(0) }
    val activity = context as? Activity
    // Downloaded titles: no screenshots or screen recording.
    DisposableEffect(offline) {
        if (offline) activity?.window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (offline) activity?.window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
    val inPip by Pip.active.collectAsState()
    // Android PiP only from full screen; the mini player stays inside the app.
    DisposableEffect(activity, mini) {
        Pip.playerOpen = !mini
        activity?.let { Pip.setAuto(it, !mini) }
        onDispose { Pip.playerOpen = false; activity?.let { Pip.setAuto(it, false) } }
    }
    // Stopped = app fully in the background or the PiP window was closed: pause, don't play unseen.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) { saveProgress(); player.pause() } }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    // Leaving the player for good: save, tell the gateway, free the decoder.
    DisposableEffect(player) {
        onDispose {
            saveProgress()
            if (titleKey.isNotEmpty() && mediaId.isNotEmpty()) {
                val pos = player.currentPosition; val dur = player.duration.coerceAtLeast(0)
                // Not tied to this screen's scope, which is ending.
                kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { Stats.report("stop", mediaId, titleKey, statTitle, pos, dur) }
            }
            player.release()
        }
    }
    // Full screen only: landscape, no system bars, use the cut-out area. The mini player leaves the app as it is.
    DisposableEffect(mini) {
        if (mini) return@DisposableEffect onDispose { }
        val window = activity?.window
        val bars = window?.let { WindowCompat.getInsetsController(it, it.decorView) }
        activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        bars?.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars?.hide(WindowInsetsCompat.Type.systemBars())
        val oldCutout = if (Build.VERSION.SDK_INT >= 28) window?.attributes?.layoutInDisplayCutoutMode else null
        if (Build.VERSION.SDK_INT >= 28) window?.let { w ->
            w.attributes = w.attributes.apply { layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES }
        }
        onDispose {
            bars?.show(WindowInsetsCompat.Type.systemBars())
            if (Build.VERSION.SDK_INT >= 28 && oldCutout != null) window?.let { w -> w.attributes = w.attributes.apply { layoutInDisplayCutoutMode = oldCutout } }
            activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        }
    }
    // Back (or the arrow) shrinks the video into the mini player instead of stopping it.
    androidx.activity.compose.BackHandler(enabled = !mini) { onMinimize() }
    // The back bar shows and hides together with the playback controls.
    var controlsVisible by remember { mutableStateOf(true) }
    var fit by remember { mutableStateOf(Fit.Fit) }
    var view by remember { mutableStateOf<PlayerView?>(null) }
    val audio = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    val maxVol = remember { audio.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var vol by remember { mutableIntStateOf(audio.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    var lastVol by remember { mutableIntStateOf(maxOf(1, vol)) }
    fun setVol(v: Int) {
        val n = v.coerceIn(0, maxVol)
        audio.setStreamVolume(AudioManager.STREAM_MUSIC, n, 0)
        vol = audio.getStreamVolume(AudioManager.STREAM_MUSIC)
        if (vol > 0) lastVol = vol
        view?.showController()
    }
    // Follow the phone's own volume buttons and the TV remote.
    LaunchedEffect(Unit) { while (true) { delay(500); vol = audio.getStreamVolume(AudioManager.STREAM_MUSIC) } }
    Box(modifier.background(Color.Black)) {
        AndroidView(
            factory = { ctx ->
                PlayerView(ctx).apply {
                    this.player = player
                    useController = true
                    keepScreenOn = true
                    setShowNextButton(false)
                    setShowPreviousButton(false)
                    // CC button: lists the stream's subtitle languages (greyed out when it has none).
                    // The settings gear next to it holds playback speed and audio track.
                    setShowSubtitleButton(true)
                    setControllerVisibilityListener(PlayerView.ControllerVisibilityListener { v ->
                        controlsVisible = v == View.VISIBLE
                    })
                    resizeMode = fit.mode
                    requestFocus()
                    view = this
                }
            },
            update = {
                it.resizeMode = fit.mode
                // The PiP window is too small for controls; Android draws its own play/close buttons.
                it.useController = !inPip && !mini
                if (inPip || mini) it.hideController()
            },
            modifier = Modifier.fillMaxSize(),
        )
        if (mini && !inPip) {
            // Tap to go back to full screen; play/pause and close in the corners.
            Box(Modifier.fillMaxSize().clickable { onExpand() })
            var playing by remember { mutableStateOf(player.isPlaying) }
            LaunchedEffect(player) { while (true) { playing = player.isPlaying; delay(400) } }
            Pressable({ if (player.isPlaying) player.pause() else player.play() }, Modifier.align(Alignment.BottomStart).padding(6.dp).size(36.dp),
                shape = CircleShape, color = Color.Black.copy(alpha = .55f)) {
                Icon(if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = if (playing) "Pause" else "Play", tint = Color.White)
            }
            Pressable(onClose, Modifier.align(Alignment.TopEnd).padding(6.dp).size(32.dp), shape = CircleShape, color = Color.Black.copy(alpha = .55f)) {
                Icon(Icons.Filled.Close, contentDescription = "Close player", tint = Color.White)
            }
        }
        AnimatedVisibility(controlsVisible && !inPip && !mini, Modifier.align(Alignment.TopStart), enter = fadeIn(), exit = fadeOut()) {
            Row(
                Modifier.fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = .75f), Color.Transparent)))
                    .windowInsetsPadding(WindowInsets.safeDrawing)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Pressable(onBack, Modifier.size(48.dp), shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
                Text(title, style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f))
                Pressable({ setVol(if (vol > 0) 0 else lastVol) }, Modifier.size(44.dp), shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                    Icon(if (vol == 0) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = if (vol == 0) "Unmute" else "Mute", tint = Color.White)
                }
                Pressable({ setVol(vol - 1) }, Modifier.size(44.dp), shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                    Icon(Icons.AutoMirrored.Filled.VolumeDown, contentDescription = "Volume down", tint = Color.White)
                }
                Box(Modifier.width(90.dp).height(6.dp).background(Color.White.copy(alpha = .25f), CircleShape)) {
                    Box(Modifier.fillMaxWidth(vol.toFloat() / maxVol).height(6.dp).background(K.Accent, CircleShape))
                }
                Pressable({ setVol(vol + 1) }, Modifier.size(44.dp), shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = "Volume up", tint = Color.White)
                }
                if (key.isNotBlank()) Pressable({ inviting = true }, Modifier.size(44.dp), shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                    Icon(Icons.Filled.GroupAdd, contentDescription = "Watch together", tint = Color.White)
                }
                Pressable({ picking = true }, shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.HighQuality, contentDescription = "Quality", tint = Color.White, modifier = Modifier.size(20.dp))
                        if (playingHeight > 0) { Spacer(Modifier.width(6.dp)); Text(label(playingHeight), style = MaterialTheme.typography.labelLarge, color = Color.White) }
                    }
                }
                Pressable({
                    sleepStep = (sleepStep + 1) % sleepSteps.size
                    val m = sleepSteps[sleepStep]
                    sleepAt = if (m == 0) null else System.currentTimeMillis() + m * 60_000L
                    view?.showController()
                }, shape = CircleShape, color = if (sleepAt != null) K.Accent.copy(alpha = .35f) else Color.Black.copy(alpha = .35f)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.Snooze, contentDescription = "Sleep timer", tint = Color.White, modifier = Modifier.size(20.dp))
                        if (sleepAt != null) {
                            Spacer(Modifier.width(6.dp))
                            Text("${(sleepLeft / 60_000) + 1}m", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    }
                }
                if (activity != null && Pip.supported(activity)) {
                    Pressable({ Pip.enter(activity) }, Modifier.size(44.dp), shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White)
                    }
                }
                Spacer(Modifier.width(4.dp))
                Pressable({ fit = Fit.entries[(fit.ordinal + 1) % Fit.entries.size]; view?.showController() },
                    shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                    Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Filled.AspectRatio, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(fit.label, style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
                }
            }
        }
    }
}
