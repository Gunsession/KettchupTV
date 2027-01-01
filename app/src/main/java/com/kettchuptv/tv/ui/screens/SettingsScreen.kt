package com.kettchuptv.tv.ui.screens

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.BuildConfig
import com.kettchuptv.tv.data.AdminApi
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.SecondaryButton
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K
import com.kettchuptv.tv.update.Updater
import kotlinx.coroutines.launch

/** App version and updates, this device's details, and (on admin devices) the device list. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(repo: Repository, onAdmin: () -> Unit, onDashboard: () -> Unit = {}) {
    val scope = rememberCoroutineScope()
    val isAdmin by AdminApi.isAdmin.collectAsState()
    var updateStatus by remember { mutableStateOf<String?>(null) }
    var checking by remember { mutableStateOf(false) }
    var catalogStatus by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) { AdminApi.refreshRole() }

    val g = gutter
    LazyColumn(
        contentPadding = PaddingValues(start = g, end = g, top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item { Text("Settings", style = MaterialTheme.typography.headlineLarge, color = K.Text) }

        item {
            Section("App") {
                Info("Version", BuildConfig.VERSION_NAME)
                // Share this with new staff: Downloader app code, or the short link in a phone browser.
                Info("Downloader code", "2500092  (aftv.news/2500092)")
                updateStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Mustard) }
                PrimaryButton(if (checking) "Checking\u2026" else "Check for updates", {
                    if (checking) return@PrimaryButton
                    checking = true; updateStatus = null
                    scope.launch {
                        Updater.checkNow()
                            .onSuccess { r ->
                                if (r == null) updateStatus = "You're on the latest version."
                                else { updateStatus = "Version ${r.version} is available."; Updater.offer.value = r }
                            }
                            .onFailure { updateStatus = "Couldn't check right now. Try again in a moment." }
                        checking = false
                    }
                })
            }
        }

        item {
            Section("Library") {
                Text("Movies and series lists refresh every 6 hours. Refresh now if new titles are missing.",
                    style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
                catalogStatus?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Mustard) }
                SecondaryButton("Refresh titles", {
                    scope.launch { repo.catalog.forget(); catalogStatus = "Done. Open Movies or Series to load the latest titles." }
                })
            }
        }

        item {
            Section("Watch together") {
                val st by com.kettchuptv.tv.data.Social.status.collectAsState()
                var saved by remember { mutableStateOf<String?>(null) }
                Text(when (st) {
                    "private" -> "Private: others see you're on Odyssey, but not what you're watching, and can't join you. You also can't see or join them, or send invites."
                    "offline" -> "Offline: you're hidden from everyone and won't get invites. You also can't see or join others, or send invites."
                    else -> "Online: others can see what you're watching, join you and invite you."
                }, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
                androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf("online" to "Online", "private" to "Private", "offline" to "Offline").forEach { (v, label) ->
                        com.kettchuptv.tv.ui.components.Chip(label, st == v) {
                            scope.launch { saved = if (com.kettchuptv.tv.data.Social.setStatus(v)) null else "Saved here; the server will get it next time you're connected." }
                        }
                    }
                }
                saved?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = K.Mustard) }
            }
        }

        item {
            Section("This device") {
                Info("Device code", repo.session.deviceCode.chunked(3).joinToString(" "))
                Info("Model", "${Build.MANUFACTURER} ${Build.MODEL}")
                Info("Android", Build.VERSION.RELEASE)
            }
        }

        if (isAdmin) item {
            Section("Admin") {
                Text("Approve new devices and manage who has access.", style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
                PrimaryButton("Manage devices", onAdmin)
                SecondaryButton("Dashboard & announcements", onDashboard)
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(
        Modifier.widthIn(max = 720.dp).fillMaxWidth().background(K.Surface, RoundedCornerShape(14.dp)).padding(18.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = K.Text)
        content()
    }
}

@Composable
private fun Info(label: String, value: String) {
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted, modifier = Modifier.width(120.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft)
    }
}
