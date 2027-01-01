package com.kettchuptv.tv.ui.components

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Downloading
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.offline.DownloadMeta
import com.kettchuptv.tv.offline.Downloads
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Days (or hours) until a download expires, e.g. "6 days left". */
fun expiryText(at: Long): String {
    val ms = at - System.currentTimeMillis()
    if (ms <= 0) return "Expired"
    val h = ms / 3_600_000
    return if (h >= 48) "${h / 24} days left" else if (h >= 1) "$h h left" else "Under an hour left"
}

/** Keeps [Downloads.items] fresh while anything is downloading. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun TrackDownloads() {
    val items by Downloads.items.collectAsState()
    val busy = items.any { it.active }
    LaunchedEffect(busy) { while (busy) { delay(1_000); Downloads.refresh() } }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun rememberStarter(meta: () -> DownloadMeta, url: String?, onError: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val go = { scope.launch { runCatching { Downloads.start(context, meta(), url ?: error("No stream")) }.onFailure { onError(it.message ?: "Couldn't download this.") } }; Unit }
    // Android 13+: ask once to show the download progress notification (downloads work either way).
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { go() }
    return {
        if (Build.VERSION.SDK_INT >= 33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED)
            ask.launch(Manifest.permission.POST_NOTIFICATIONS) else go()
    }
}

/** Download / progress / downloaded button for a movie page. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DownloadButton(meta: () -> DownloadMeta, url: String?, key: String) {
    TrackDownloads()
    val context = LocalContext.current
    val items by Downloads.items.collectAsState()
    val it = items.firstOrNull { i -> i.meta.key == key }
    var error by remember { mutableStateOf<String?>(null) }
    val start = rememberStarter(meta, url) { error = it }
    when {
        url == null -> return
        it == null || it.failed -> SecondaryButton(if (it?.failed == true) "Retry download" else "\u2193 Download", { error = null; start() })
        it.active -> SecondaryButton("Downloading ${it.percent.toInt()}% \u00b7 Cancel", { Downloads.remove(context, key) })
        else -> SecondaryButton("\u2713 Downloaded \u00b7 ${expiryText(it.expiresAt)} \u00b7 Remove", { Downloads.remove(context, key) })
    }
    error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Mustard) }
}

/** Small round download control for an episode row. */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DownloadIcon(meta: () -> DownloadMeta, url: String?, key: String) {
    if (url.isNullOrBlank()) return
    val context = LocalContext.current
    val items by Downloads.items.collectAsState()
    val d = items.firstOrNull { i -> i.meta.key == key }
    val start = rememberStarter(meta, url) { }
    Pressable({ if (d == null || d.failed) start() else Downloads.remove(context, key) }, Modifier.size(44.dp), shape = CircleShape, color = K.SurfaceHi) {
        when {
            d == null || d.failed -> Icon(Icons.Filled.Download, "Download", tint = K.Text)
            d.active -> Box { Text("${d.percent.toInt()}", style = MaterialTheme.typography.labelMedium, color = K.Accent) }
            else -> Icon(Icons.Filled.DownloadDone, "Downloaded, tap to remove", tint = K.Accent)
        }
    }
}
