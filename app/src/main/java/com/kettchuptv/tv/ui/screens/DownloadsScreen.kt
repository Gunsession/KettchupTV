package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.Routes
import com.kettchuptv.tv.data.Library
import com.kettchuptv.tv.data.WatchEntry
import com.kettchuptv.tv.offline.Downloads
import com.kettchuptv.tv.ui.components.*
import com.kettchuptv.tv.ui.theme.K

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun DownloadsScreen(onNavigate: (String) -> Unit) {
    TrackDownloads()
    val context = LocalContext.current
    val items by Downloads.items.collectAsState()
    val locked by Downloads.locked.collectAsState()
    LaunchedEffect(Unit) { Downloads.checkIn(context) }
    val g = gutter
    LazyColumn(contentPadding = PaddingValues(start = g, end = g, top = 16.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Text("Downloads", style = MaterialTheme.typography.headlineLarge, color = K.Text)
            Text("Watch without internet, in Odyssey on this device only. Each download lasts ${Downloads.VALID_MS / 86_400_000} days, " +
                "and this device needs to go online every ${Downloads.CHECKIN_MS / 86_400_000} days to keep them playing.",
                style = MaterialTheme.typography.bodyMedium, color = K.TextMuted, modifier = Modifier.padding(top = 6.dp))
            if (locked) Text("Downloads are paused: connect to the internet so Odyssey can check this device.",
                style = MaterialTheme.typography.bodyMedium, color = K.Mustard, modifier = Modifier.padding(top = 6.dp))
        }
        if (items.isEmpty()) item { Text("Nothing downloaded yet. Use Download on a movie or an episode.", color = K.TextSoft, style = MaterialTheme.typography.bodyLarge) }
        items(items, key = { it.meta.key }) { d ->
            val m = d.meta
            FocusTile({
                if (Downloads.playable(m.key)) {
                    Library.started(WatchEntry(m.key, m.titleId, m.isSeries, m.title, m.sub, m.image, if (m.key.startsWith("episode:")) m.key.substringAfter(':') else null))
                    val uri = Downloads.mediaItem(m.key)?.localConfiguration?.uri?.toString().orEmpty()
                    onNavigate(Routes.player(uri, listOfNotNull(m.title, m.sub).joinToString(" \u00b7 "), m.key))
                }
            }, Modifier.fillMaxWidth()) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.width(140.dp).height(79.dp)) {
                        Artwork(m.image, m.title, Modifier.fillMaxSize())
                        if (d.active) ProgressBar(d.percent / 100f, Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(m.title, style = MaterialTheme.typography.titleMedium, color = K.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        m.sub?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                        val mb = String.format(java.util.Locale.US, "%.0f MB", d.bytes / 1_048_576.0)
                        Text(when {
                            d.failed -> "Download failed"
                            d.active -> "Downloading ${d.percent.toInt()}% \u00b7 $mb"
                            else -> "$mb \u00b7 ${expiryText(d.expiresAt)}"
                        }, style = MaterialTheme.typography.bodySmall, color = if (d.failed) K.Mustard else K.TextMuted)
                    }
                    SecondaryButton(if (d.active) "Cancel" else "Remove", { Downloads.remove(context, m.key) })
                }
            }
        }
    }
}
