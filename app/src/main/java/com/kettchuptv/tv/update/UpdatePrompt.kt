package com.kettchuptv.tv.update

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.BuildConfig
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.ProgressBar
import com.kettchuptv.tv.ui.components.SecondaryButton
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.launch
import java.io.File

/** Checks GitHub at launch and every 30 minutes while open; offers a newer build over the current screen. */
@Composable
fun UpdatePrompt() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var release by remember { mutableStateOf<Updater.Release?>(null) }
    var progress by remember { mutableStateOf<Float?>(null) }
    var dl by remember { mutableStateOf<Updater.Progress?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    var snoozed by remember { mutableStateOf(false) }
    val offered by Updater.offer.collectAsState()
    LaunchedEffect(offered) { offered?.let { release = it; Updater.offer.value = null } }
    LaunchedEffect(release) {
        if (release != null) return@LaunchedEffect
        if (snoozed) { kotlinx.coroutines.delay(30 * 60_000L); snoozed = false }
        while (release == null) {
            release = Updater.check()
            if (release == null) kotlinx.coroutines.delay(30 * 60_000L)
        }
    }
    val r = release ?: return

    fun installNow(apk: File) {
        if (Updater.canInstall(context)) Updater.install(context, apk)
        else {
            message = "Allow Odyssey to install apps, then come back and tap Install."
            Updater.openInstallPermission(context)
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .7f)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(24.dp)
                .background(K.Surface, RoundedCornerShape(18.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text("Update available", style = MaterialTheme.typography.headlineLarge, color = K.Text)
            Text("Version ${r.version} is ready (you have ${BuildConfig.VERSION_NAME}).", style = MaterialTheme.typography.bodyLarge, color = K.TextSoft)
            if (r.notes.isNotBlank()) Text(r.notes, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted, maxLines = 6, overflow = TextOverflow.Ellipsis)
            message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Mustard) }
            progress?.let { ProgressBar(it, Modifier.fillMaxWidth().height(6.dp)) }
            dl?.takeIf { progress != null }?.let { d ->
                fun mb(b: Long) = String.format(java.util.Locale.US, "%.1f MB", b / 1_048_576.0)
                val speed = if (d.bytesPerSec > 0) String.format(java.util.Locale.US, "%.1f MB/s", d.bytesPerSec / 1_048_576.0) else "measuring speed\u2026"
                val left = d.secondsLeft?.let { s -> if (s >= 60) "${s / 60} min ${s % 60} s left" else "$s s left" }
                Text(listOfNotNull(mb(d.done) + (d.total?.let { " of " + mb(it) } ?: ""), speed, left).joinToString(" \u00b7 "),
                    style = MaterialTheme.typography.bodyMedium, color = K.TextSoft)
            }
            val focus = remember { FocusRequester() }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val ready = file
                when {
                    ready != null -> PrimaryButton("Install", { installNow(ready) }, Modifier.focusRequester(focus))
                    progress != null -> PrimaryButton("Downloading…", {}, enabled = false)
                    else -> PrimaryButton("Update now", {
                        progress = 0f; message = null
                        scope.launch {
                            runCatching { Updater.download(context, r) { p -> dl = p; progress = p.fraction ?: 0f } }
                                .onSuccess { file = it; installNow(it) }
                                .onFailure { progress = null; message = "Download failed. Check your connection and try again." }
                        }
                    }, Modifier.focusRequester(focus))
                }
                SecondaryButton("Later", { snoozed = true; release = null })
            }
            LaunchedEffect(file, progress == null) { runCatching { focus.requestFocus() } }
        }
    }
}
