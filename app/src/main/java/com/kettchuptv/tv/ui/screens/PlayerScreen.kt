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
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.SecondaryButton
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
    var applyQualityRef: ((String) -> Unit)? = null
    // Quality: "best" (default), "auto" (adapts to the connection) or a height like 720.
    val prefs = remember { context.getSharedPreferences("odyssey_player", android.content.Context.MODE_PRIVATE) }
    // Remembered across videos on this device.
    var quality by remember { mutableStateOf(prefs.getString("quality", "best") ?: "best") }
    var qualityApplied by remember { mutableStateOf(false) }
    var heights by remember { mutableStateOf(listOf<Int>()) }
    var playingHeight by remember { mutableStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) {
                heights = tracks.groups.filter { it.type == C.TRACK_TYPE_VIDEO }
                    .flatMap { g -> (0 until g.length).filter { g.isTrackSupported(it) }.map { g.getTrackFormat(it).height } }
                    .filter { it > 0 }.distinct().sortedDescending()
                if (!qualityApplied && heights.isNotEmpty()) { qualityApplied = true; if (quality != "best") applyQualityRef?.invoke(quality) }
            }
            override fun onVideoSizeChanged(v: androidx.media3.common.VideoSize) { playingHeight = v.height }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    fun applyQuality(q: String) {
        quality = q
        prefs.edit().putString("quality", q).apply()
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
    applyQualityRef = ::applyQuality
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
    // --- Next episode (auto-plays at the end) and Skip intro --------------------------------
    var next by remember { mutableStateOf<Pair<com.kettchuptv.tv.data.model.Episode, com.kettchuptv.tv.data.model.Series>?>(null) }
    LaunchedEffect(key) {
        val e = entry ?: return@LaunchedEffect
        if (!key.startsWith("episode:")) return@LaunchedEffect
        val app = context.applicationContext as? com.kettchuptv.tv.KettchupApp ?: return@LaunchedEffect
        val s = runCatching { app.repo.series(e.titleId) }.getOrNull() ?: return@LaunchedEffect
        val all = s.seasons.orEmpty().flatMap { it.episodes.orEmpty() }
        val i = all.indexOfFirst { it.id == mediaId }
        next = all.getOrNull(i + 1)?.takeIf { i >= 0 && !it.streamUrl.isNullOrBlank() }?.let { it to s }
    }
    fun playNext() {
        val (e, s) = next ?: return
        val k = Library.episodeKey(e.id)
        Library.started(com.kettchuptv.tv.data.WatchEntry(k, s.id, true, s.title, e.title, e.image ?: s.backdrop ?: s.image, e.id))
        com.kettchuptv.tv.Playback.open(e.streamUrl!!, "${s.title} \u00b7 ${e.title}", k, 0)
    }
    var posMs by remember { mutableStateOf(0L) }
    var durMs by remember { mutableStateOf(0L) }
    var nextCancelled by remember { mutableStateOf(false) }
    var introSkipped by remember { mutableStateOf(false) }
    LaunchedEffect(player) { while (true) { posMs = player.currentPosition; durMs = player.duration.takeIf { it > 0 } ?: 0; delay(500) } }
    DisposableEffect(player) {
        val l = object : Player.Listener {
            override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED && !nextCancelled) playNext() }
        }
        player.addListener(l)
        onDispose { player.removeListener(l) }
    }
    val nextIn = if (next != null && !nextCancelled && durMs > 0) (durMs - posMs).takeIf { it in 1..20_000 } else null
    val showSkip = key.startsWith("episode:") && !introSkipped && posMs in 5_000..180_000 && durMs > 600_000

    // --- Chromecast: hand the stream to the TV and pause here -----------------------------
    val cast = remember { runCatching { com.google.android.gms.cast.framework.CastContext.getSharedInstance(context) }.getOrNull() }
    var castingTo by remember { mutableStateOf<String?>(null) }
    DisposableEffect(cast) {
        val mgr = cast?.sessionManager
        val l = object : com.google.android.gms.cast.framework.SessionManagerListener<com.google.android.gms.cast.framework.CastSession> {
            override fun onSessionStarted(s: com.google.android.gms.cast.framework.CastSession, id: String) { castTo(s) }
            override fun onSessionResumed(s: com.google.android.gms.cast.framework.CastSession, wasSuspended: Boolean) { castTo(s) }
            override fun onSessionEnded(s: com.google.android.gms.cast.framework.CastSession, error: Int) { castingTo = null }
            override fun onSessionStarting(s: com.google.android.gms.cast.framework.CastSession) {}
            override fun onSessionStartFailed(s: com.google.android.gms.cast.framework.CastSession, error: Int) {}
            override fun onSessionEnding(s: com.google.android.gms.cast.framework.CastSession) {}
            override fun onSessionResuming(s: com.google.android.gms.cast.framework.CastSession, id: String) {}
            override fun onSessionResumeFailed(s: com.google.android.gms.cast.framework.CastSession, error: Int) {}
            override fun onSessionSuspended(s: com.google.android.gms.cast.framework.CastSession, reason: Int) {}
            fun castTo(s: com.google.android.gms.cast.framework.CastSession) {
                if (offline) return
                val md = com.google.android.gms.cast.MediaMetadata(com.google.android.gms.cast.MediaMetadata.MEDIA_TYPE_MOVIE).apply {
                    putString(com.google.android.gms.cast.MediaMetadata.KEY_TITLE, title)
                    entry?.image?.let { addImage(com.google.android.gms.common.images.WebImage(android.net.Uri.parse(it))) }
                }
                val info = com.google.android.gms.cast.MediaInfo.Builder(url).setContentType("application/x-mpegURL")
                    .setStreamType(com.google.android.gms.cast.MediaInfo.STREAM_TYPE_BUFFERED).setMetadata(md).build()
                s.remoteMediaClient?.load(com.google.android.gms.cast.MediaLoadRequestData.Builder().setMediaInfo(info)
                    .setCurrentTime(player.currentPosition).setAutoplay(true).build())
                player.pause()
                castingTo = s.castDevice?.friendlyName ?: "your TV"
            }
        }
        mgr?.addSessionManagerListener(l, com.google.android.gms.cast.framework.CastSession::class.java)
        onDispose { mgr?.removeSessionManagerListener(l, com.google.android.gms.cast.framework.CastSession::class.java) }
    }
    // --- Watch party: the host reports, guests follow --------------------------------------
    val partyId = com.kettchuptv.tv.Playback.partyId
    var partyView by remember { mutableStateOf<com.kettchuptv.tv.data.PartyView?>(null) }
    var partyIncoming by remember { mutableStateOf<List<com.kettchuptv.tv.data.PartyEvent>>(emptyList()) }
    var partyNote by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(partyId) {
        val id = partyId ?: return@LaunchedEffect
        var since = 0L
        while (true) {
            val (v, ended) = com.kettchuptv.tv.data.Party.get(id, since)
            if (ended) { com.kettchuptv.tv.data.VoiceChat.stop(); partyNote = "The watch party has ended."; com.kettchuptv.tv.Playback.partyId = null; partyView = null; break }
            if (v != null) {
                partyView = v; since = v.seq; if (v.events.isNotEmpty()) partyIncoming = v.events
                com.kettchuptv.tv.data.VoiceChat.onPoll(v)
                if (v.isHost) com.kettchuptv.tv.data.Party.state(id, player.currentPosition, player.isPlaying)
                else {
                    val target = v.state.pos + if (v.state.playing) v.state.ageMs else 0
                    if (kotlin.math.abs(target - player.currentPosition) > 3_000) player.seekTo(target)
                    if (v.state.playing && !player.isPlaying) player.play()
                    if (!v.state.playing && player.isPlaying) player.pause()
                }
            }
            delay(if (com.kettchuptv.tv.data.Party.backOff) 5_000 else 1_500)
        }
    }
    DisposableEffect(partyId) { onDispose { com.kettchuptv.tv.data.VoiceChat.stop(); partyId?.let { kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch { com.kettchuptv.tv.data.Party.leave(it) } } } }
    val partyRecent = com.kettchuptv.tv.ui.components.rememberRecent(partyIncoming)
    // Voice: ask for the microphone the first time, then join.
    fun joinVoice() { val id = partyId ?: return; scope.launch { com.kettchuptv.tv.data.VoiceChat.start(context, id) } }
    val micAsk = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) { ok -> if (ok) joinVoice() }
    LaunchedEffect(partyNote) { if (partyNote != null) { delay(5_000); partyNote = null } }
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
        val obs = LifecycleEventObserver { _, e -> if (e == Lifecycle.Event.ON_STOP) { saveProgress(); player.pause(); com.kettchuptv.tv.data.VoiceChat.stop() } }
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
    // Starts hidden and follows the player's own controls from then on (they begin hidden too).
    var controlsVisible by remember { mutableStateOf(false) }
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
                    // No staged slide-out: the controls vanish in one go, together with our top and bottom bars.
                    setControllerAnimationEnabled(false)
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
        if (!mini && !inPip && (partyView != null || partyRecent.isNotEmpty() || com.kettchuptv.tv.data.VoiceChat.on.collectAsState().value)) com.kettchuptv.tv.ui.components.PartyOverlay(partyView, partyRecent, controls = controlsVisible,
            onSay = { t, x -> partyId?.let { id -> scope.launch { com.kettchuptv.tv.data.Party.say(id, t, x) } } },
            onJoinVoice = {
                if (context.checkSelfPermission(android.Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) joinVoice()
                else micAsk.launch(android.Manifest.permission.RECORD_AUDIO)
            },
            modifier = Modifier.align(Alignment.BottomStart).padding(bottom = 140.dp))
        partyNote?.let { Text(it, style = MaterialTheme.typography.titleMedium, color = Color.White,
            modifier = Modifier.align(Alignment.Center).background(Color.Black.copy(alpha = .7f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(14.dp)) }
        if (!mini && !inPip) Column(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 150.dp), horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            castingTo?.let { Text("Playing on $it", style = MaterialTheme.typography.titleMedium, color = Color.White,
                modifier = Modifier.background(Color.Black.copy(alpha = .7f), androidx.compose.foundation.shape.RoundedCornerShape(10.dp)).padding(12.dp)) }
            if (showSkip) Pressable({ player.seekTo(posMs + 85_000); introSkipped = true }, shape = CircleShape, color = Color.Black.copy(alpha = .7f)) {
                Text("Skip intro \u203a", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
            }
            nextIn?.let { ms ->
                Column(Modifier.background(Color.Black.copy(alpha = .8f), androidx.compose.foundation.shape.RoundedCornerShape(12.dp)).padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Next episode in ${ms / 1000 + 1} s", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    next?.first?.title?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = 1) }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrimaryButton("Play now", { playNext() })
                        SecondaryButton("Cancel", { nextCancelled = true })
                    }
                }
            }
        }
        AnimatedVisibility(controlsVisible && !inPip && !mini, Modifier.align(Alignment.TopStart), enter = fadeIn(androidx.compose.animation.core.tween(120)), exit = fadeOut(androidx.compose.animation.core.tween(120))) {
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
                // Mute: crossed-out speaker + word, so it can't be mistaken for volume up.
                Pressable({ setVol(if (vol > 0) 0 else lastVol) }, shape = CircleShape, color = if (vol == 0) K.Accent.copy(alpha = .35f) else Color.Black.copy(alpha = .35f)) {
                    Row(Modifier.padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.AutoMirrored.Filled.VolumeOff, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(if (vol == 0) "Unmute" else "Mute", style = MaterialTheme.typography.labelLarge, color = Color.White)
                    }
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
                if (activity != null && Pip.supported(activity)) {
                    Pressable({ Pip.enter(activity) }, Modifier.size(44.dp), shape = CircleShape, color = Color.Black.copy(alpha = .35f)) {
                        Icon(Icons.Filled.PictureInPictureAlt, contentDescription = "Picture in picture", tint = Color.White)
                    }
                }
                if (cast != null && !offline && com.kettchuptv.tv.ui.components.LocalCompact.current) androidx.compose.ui.viewinterop.AndroidView({ ctx ->
                    androidx.mediarouter.app.MediaRouteButton(android.view.ContextThemeWrapper(ctx, androidx.appcompat.R.style.Theme_AppCompat_NoActionBar)).also {
                        com.google.android.gms.cast.framework.CastButtonFactory.setUpMediaRouteButton(ctx.applicationContext, it)
                        it.dialogFactory = com.kettchuptv.tv.CastDialogs.Factory()
                    }
                }, Modifier.size(44.dp))
            }
        }
        AnimatedVisibility(controlsVisible && !inPip && !mini, Modifier.align(Alignment.BottomCenter).padding(bottom = 84.dp), enter = fadeIn(androidx.compose.animation.core.tween(120)), exit = fadeOut(androidx.compose.animation.core.tween(120))) {
            // Extras sit above the seek bar so the top bar stays simple: back, title, volume.
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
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
