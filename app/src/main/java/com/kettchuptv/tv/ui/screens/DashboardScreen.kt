package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.AdminApi
import com.kettchuptv.tv.data.Dashboard
import com.kettchuptv.tv.ui.components.*
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.launch
import java.util.TimeZone

/** Admin: usage, busiest hours, top titles, idle devices, crash reports and announcements. */
@Composable
fun DashboardScreen(onBack: () -> Unit) {
    var dash by remember { mutableStateOf<Dashboard?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var text by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var reload by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(reload) { runCatching { AdminApi.dashboard() }.onSuccess { dash = it; error = null }.onFailure { error = "Couldn't load the dashboard." } }
    val g = gutter
    LazyColumn(contentPadding = PaddingValues(start = g, end = g, top = 24.dp, bottom = 32.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pressable(onBack, Modifier.size(48.dp), shape = CircleShape, color = K.Surface) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back", tint = K.Text) }
                Text("Dashboard", style = MaterialTheme.typography.headlineLarge, color = K.Text)
            }
            error?.let { Text(it, color = K.Mustard) }
        }
        item {
            Card("Announcement to everyone") {
                dash?.announcement?.let { Text("Showing now: \u201c${it.text}\u201d", style = MaterialTheme.typography.bodyMedium, color = K.TextSoft) }
                BasicTextField(text, { text = it.take(500) }, textStyle = TextStyle(color = K.Text, fontSize = 17.sp), cursorBrush = SolidColor(K.Accent),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 60.dp).background(K.SurfaceHi, RoundedCornerShape(10.dp)).padding(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton("Send to all devices", { scope.launch { runCatching { AdminApi.announce(text.trim()) }.onSuccess { note = "Sent. Devices show it within 5 minutes."; text = ""; reload++ } } }, enabled = text.isNotBlank())
                    if (dash?.announcement != null) SecondaryButton("Clear", { scope.launch { runCatching { AdminApi.announce("") }; note = "Cleared."; reload++ } })
                }
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = K.Mustard) }
            }
        }
        val d = dash ?: return@LazyColumn
        item {
            Card("Busiest hours (your time)") {
                // Hours arrive in UTC; shift to this device's time zone.
                val off = TimeZone.getDefault().rawOffset / 3_600_000
                val local = (0 until 24).map { h -> d.hoursUtc.getOrElse(((h - off) % 24 + 24) % 24) { 0 } }
                val max = (local.maxOrNull() ?: 0).coerceAtLeast(1)
                Row(Modifier.fillMaxWidth().height(90.dp), horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Bottom) {
                    local.forEach { v -> Box(Modifier.weight(1f).fillMaxHeight(v / max.toFloat().coerceAtLeast(1f) * .95f + .05f).background(K.Accent, RoundedCornerShape(3.dp))) }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { listOf("12am", "6am", "12pm", "6pm", "11pm").forEach { Text(it, style = MaterialTheme.typography.labelSmall, color = K.TextMuted) } }
                val peak = local.indexOf(local.max())
                if (local.max() > 0) Text("Peak around ${if (peak % 12 == 0) 12 else peak % 12}${if (peak < 12) "am" else "pm"}.", style = MaterialTheme.typography.bodySmall, color = K.TextSoft)
            }
        }
        item {
            Card("Top titles") {
                if (d.top.isEmpty()) Text("No views yet.", color = K.TextMuted)
                d.top.forEachIndexed { i, t -> Line("${i + 1}. ${t.title.ifBlank { t.titleKey }}", "${t.views} view${if (t.views == 1) "" else "s"}" + if (t.watching > 0) " \u00b7 ${t.watching} now" else "") }
            }
        }
        item {
            Card("Who watches most") {
                d.devices.filter { !it.idle }.forEach { u -> Line(u.name, "${u.minutes / 60} h ${u.minutes % 60} m \u00b7 ${u.plays} plays") }
                val idle = d.devices.filter { it.idle }
                if (idle.isNotEmpty()) {
                    Text("Not used in 30 days (consider removing in Manage devices)", style = MaterialTheme.typography.titleSmall, color = K.Mustard, modifier = Modifier.padding(top = 8.dp))
                    idle.forEach { u -> Line("${u.name} \u00b7 ${u.code}", u.lastSeen.take(10).ifBlank { "never" }) }
                }
            }
        }
        item {
            Card("Crash reports") {
                if (d.crashes.isEmpty()) Text("None. \uD83C\uDF89", color = K.TextMuted)
                d.crashes.forEach { c ->
                    Text("${c.ts.take(16).replace('T', ' ')} \u00b7 ${c.name} \u00b7 ${c.version}", style = MaterialTheme.typography.titleSmall, color = K.Text)
                    Text(c.text, style = MaterialTheme.typography.bodySmall, color = K.TextMuted, maxLines = 6, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

@Composable
private fun Card(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().background(K.Surface, RoundedCornerShape(14.dp)).padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, color = K.Text)
        content()
    }
}

@Composable
private fun Line(left: String, right: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(left, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        Text(right, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
    }
}
