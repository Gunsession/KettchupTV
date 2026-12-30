package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.model.Channel
import com.kettchuptv.tv.data.model.Programme
import com.kettchuptv.tv.ui.components.Artwork
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.FocusTile
import com.kettchuptv.tv.ui.components.LiveBadge
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.ProgressBar
import com.kettchuptv.tv.ui.components.clock
import com.kettchuptv.tv.ui.components.parseEpgTime
import com.kettchuptv.tv.ui.theme.K

private const val WINDOW_MS = 2 * 60 * 60 * 1000L // the guide shows 2 hours
private const val SLOT_MS = 30 * 60 * 1000L

private data class Slot(val p: Programme, val start: Long, val stop: Long)

@Composable
fun LiveTvScreen(repo: Repository, onPlay: (url: String, title: String) -> Unit) {
    var channels by remember { mutableStateOf<List<Channel>?>(null) }
    var guide by remember { mutableStateOf<Map<String, List<Slot>>>(emptyMap()) }
    var error by remember { mutableStateOf<String?>(null) }
    var selected by remember { mutableStateOf<Pair<Channel, Slot?>?>(null) }
    val now = remember { System.currentTimeMillis() }
    val windowStart = now - now % SLOT_MS

    LaunchedEffect(Unit) {
        runCatching { repo.channels() }
            .onSuccess { channels = it; selected = it.firstOrNull()?.let { c -> c to null } }
            .onFailure { error = "Couldn't load channels." }
        runCatching { repo.epg(now) }.onSuccess { map ->
            guide = map.mapValues { (_, ps) ->
                ps.mapNotNull { p ->
                    val s = parseEpgTime(p.start) ?: return@mapNotNull null
                    val e = parseEpgTime(p.stop) ?: return@mapNotNull null
                    Slot(p, s, e)
                }.filter { it.stop > windowStart && it.start < windowStart + WINDOW_MS }.sortedBy { it.start }
            }
        }
    }

    Column(Modifier.fillMaxSize().background(K.Ground)) {
        val list = channels
        when {
            error != null -> CenterMessage(error!!)
            list == null -> CenterMessage("Loading channels…")
            list.isEmpty() -> CenterMessage("Your package doesn't include live channels.")
            LocalCompact.current -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                item { Text("Live TV", style = MaterialTheme.typography.headlineLarge, color = K.Text, modifier = Modifier.padding(bottom = 6.dp)) }
                items(list, key = { it.id }) { ch ->
                    val slot = guide[ch.id].orEmpty().firstOrNull { now in it.start..it.stop }
                    FocusTile({ ch.streamUrl?.let { onPlay(it, ch.name) } }, Modifier.fillMaxWidth()) {
                        Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Artwork(ch.iconUrl, ch.name, Modifier.size(52.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(ch.name, style = MaterialTheme.typography.titleMedium, color = K.Text, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(slot?.let { "${clock(it.start)} ${it.p.title}" } ?: "No guide information",
                                    style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (slot != null) ProgressBar((now - slot.start).toFloat() / (slot.stop - slot.start), Modifier.fillMaxWidth().height(4.dp))
                            }
                        }
                    }
                }
            }
            else -> {
                Header(selected, now) { ch -> ch.streamUrl?.let { onPlay(it, ch.name) } }
                TimeBar(windowStart)
                LazyColumn(
                    contentPadding = PaddingValues(start = 48.dp, end = 48.dp, top = 8.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(list, key = { it.id }) { ch ->
                        GuideRow(
                            ch, guide[ch.id].orEmpty(), windowStart, now,
                            onFocus = { slot -> selected = ch to slot },
                            onClick = { ch.streamUrl?.let { onPlay(it, ch.name) } },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Header(sel: Pair<Channel, Slot?>?, now: Long, onWatch: (Channel) -> Unit) {
    val (ch, slot) = sel ?: return
    Row(Modifier.padding(start = 48.dp, end = 48.dp, top = 28.dp, bottom = 20.dp), horizontalArrangement = Arrangement.spacedBy(32.dp)) {
        Box(Modifier.width(420.dp).height(236.dp).background(K.SurfaceHi, RoundedCornerShape(14.dp))) {
            Artwork(ch.iconUrl, ch.name, Modifier.align(Alignment.Center).size(120.dp))
            Box(Modifier.padding(14.dp)) { LiveBadge() }
        }
        Column(Modifier.height(236.dp), verticalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterVertically)) {
            val time = slot?.let { " · ${clock(it.start)} – ${clock(it.stop)}" }.orEmpty()
            Text("${ch.name}$time", style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
            Text(
                slot?.p?.title ?: ch.name, style = MaterialTheme.typography.headlineLarge, color = K.Text,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            slot?.p?.description?.let {
                Text(it, style = MaterialTheme.typography.bodyLarge, color = K.TextSoft, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (slot != null && now in slot.start..slot.stop) {
                ProgressBar((now - slot.start).toFloat() / (slot.stop - slot.start), Modifier.width(420.dp).height(6.dp))
            }
            PrimaryButton("Watch full screen", { onWatch(ch) })
        }
    }
}

@Composable
private fun TimeBar(windowStart: Long) {
    Row(Modifier.fillMaxWidth().height(34.dp).padding(horizontal = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Today", modifier = Modifier.width(200.dp), style = MaterialTheme.typography.labelMedium, color = K.Text)
        for (i in 0 until 4) {
            Text(clock(windowStart + i * SLOT_MS), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
        }
    }
}

@Composable
private fun GuideRow(ch: Channel, slots: List<Slot>, windowStart: Long, now: Long, onFocus: (Slot?) -> Unit, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(64.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.width(192.dp).fillMaxHeight().background(K.Surface, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Artwork(ch.iconUrl, ch.name, Modifier.size(36.dp))
            Text(ch.name, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(Modifier.weight(1f).fillMaxHeight(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (slots.isEmpty()) {
                Cell("No guide information", null, 1f, onFocus = { onFocus(null) }, onClick = onClick)
            } else slots.forEach { s ->
                val from = maxOf(s.start, windowStart)
                val to = minOf(s.stop, windowStart + WINDOW_MS)
                val weight = ((to - from).toFloat() / WINDOW_MS).coerceAtLeast(0.05f)
                Cell(s.p.title, "${clock(s.start)} – ${clock(s.stop)}", weight, live = now in s.start..s.stop, onFocus = { onFocus(s) }, onClick = onClick)
            }
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.Cell(
    title: String, time: String?, weight: Float, live: Boolean = false, onFocus: () -> Unit, onClick: () -> Unit,
) {
    FocusTile(onClick, Modifier.weight(weight).fillMaxHeight().onFocusChanged { if (it.isFocused) onFocus() }) {
        Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.Center) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = if (live) K.Text else K.TextSoft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            time?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = K.TextMuted) }
        }
    }
}
