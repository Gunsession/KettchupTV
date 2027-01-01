package com.kettchuptv.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.PartyEvent
import com.kettchuptv.tv.data.PartyView
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.delay

private val REACTIONS = listOf("\uD83D\uDE02", "\uD83D\uDE31", "\uD83D\uDC4D", "\u2764\uFE0F", "\uD83D\uDD25")

/** Party badge, recent chat, floating reactions and the reaction / chat bar. */
@Composable
fun PartyOverlay(view: PartyView?, recent: List<PartyEvent>, controls: Boolean, onSay: (type: String, text: String) -> Unit, modifier: Modifier = Modifier,
                 onJoinVoice: () -> Unit = {}) {
    val voiceOn by com.kettchuptv.tv.data.VoiceChat.on.collectAsState()
    val muted by com.kettchuptv.tv.data.VoiceChat.muted.collectAsState()
    val talkers by com.kettchuptv.tv.data.VoiceChat.others.collectAsState()
    val voiceError by com.kettchuptv.tv.data.VoiceChat.error.collectAsState()
    var chatting by remember { mutableStateOf(false) }
    Column(modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        view?.let { v ->
            Text("\uD83C\uDF89 Watch party \u00b7 ${v.members.size} watching" + if (v.isHost) " \u00b7 you're the host" else " \u00b7 with ${v.host}",
                style = MaterialTheme.typography.labelLarge, color = Color.White,
                modifier = Modifier.background(Color.Black.copy(alpha = .65f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
        }
        // While the microphone is live, always say so (even with the controls hidden).
        if (voiceOn) Text(if (muted) "\uD83D\uDD07 Voice: you're muted" else "\uD83C\uDF99\uFE0F Voice on \u00b7 your mic is live" + if (talkers.isEmpty()) "" else " \u00b7 with ${talkers.joinToString(", ")}",
            style = MaterialTheme.typography.labelLarge, color = Color.White,
            modifier = Modifier.background(if (muted) Color.Black.copy(alpha = .65f) else Color(0xFFB3261E).copy(alpha = .85f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
        voiceError?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = K.Mustard) }
        // Newest reactions float big; chat lines stay a few seconds.
        recent.filter { it.type == "react" }.takeLast(3).forEach { e ->
            Text("${e.text}  ${e.who}", style = MaterialTheme.typography.titleLarge.copy(fontSize = 26.sp), color = Color.White)
        }
        recent.filter { it.type == "chat" }.takeLast(4).forEach { e ->
            Text("${e.who}: ${e.text}", style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 2,
                modifier = Modifier.widthIn(max = 420.dp).background(Color.Black.copy(alpha = .6f), RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 6.dp))
        }
        if (controls) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            REACTIONS.forEach { r ->
                Pressable({ onSay("react", r) }, Modifier.size(44.dp), shape = CircleShape, color = Color.Black.copy(alpha = .55f)) {
                    Text(r, fontSize = 20.sp)
                }
            }
            if (view?.voiceAvailable == true || voiceOn) {
                if (!voiceOn) Pressable(onJoinVoice, shape = CircleShape, color = Color.Black.copy(alpha = .55f)) {
                    Text("\uD83C\uDF99\uFE0F Join voice", style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                } else {
                    Pressable({ com.kettchuptv.tv.data.VoiceChat.setMuted(!muted) }, shape = CircleShape, color = Color.Black.copy(alpha = .55f)) {
                        Text(if (muted) "Unmute mic" else "Mute mic", style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                    Pressable({ com.kettchuptv.tv.data.VoiceChat.stop() }, shape = CircleShape, color = Color.Black.copy(alpha = .55f)) {
                        Text("Leave voice", style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
                    }
                }
            }
            Pressable({ chatting = true }, shape = CircleShape, color = Color.Black.copy(alpha = .55f)) {
                Text("Chat", style = MaterialTheme.typography.labelLarge, color = Color.White, modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp))
            }
        }
    }
    if (chatting) androidx.compose.ui.window.Dialog(onDismissRequest = { chatting = false }) {
        var text by remember { mutableStateOf("") }
        Column(Modifier.widthIn(max = 420.dp).background(K.Surface, RoundedCornerShape(16.dp)).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Say something", style = MaterialTheme.typography.headlineSmall, color = K.Text)
            BasicTextField(text, { text = it.take(200) }, singleLine = true, textStyle = TextStyle(color = K.Text, fontSize = 18.sp),
                cursorBrush = SolidColor(K.Accent),
                modifier = Modifier.fillMaxWidth().background(K.SurfaceHi, RoundedCornerShape(10.dp)).padding(14.dp))
            PrimaryButton("Send", { if (text.isNotBlank()) onSay("chat", text.trim()); chatting = false }, Modifier.fillMaxWidth())
        }
    }
}

/** Events shown for a while after they arrive. */
@Composable
fun rememberRecent(incoming: List<PartyEvent>): List<PartyEvent> {
    val shown = remember { mutableStateListOf<Pair<PartyEvent, Long>>() }
    LaunchedEffect(incoming) { incoming.forEach { e -> if (shown.none { it.first.seq == e.seq }) shown += e to System.currentTimeMillis() } }
    LaunchedEffect(Unit) { while (true) { delay(1_000); val now = System.currentTimeMillis(); shown.removeAll { now - it.second > (if (it.first.type == "react") 4_000 else 10_000) } } }
    return shown.map { it.first }
}
