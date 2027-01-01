package com.kettchuptv.tv.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.LiveViewer
import com.kettchuptv.tv.data.Person
import com.kettchuptv.tv.data.Social
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.launch

/** Pick Odyssey users to invite to watch [what] together. [what] is read when Send is pressed. */
@Composable
fun InviteDialog(what: () -> LiveViewer, onDismiss: () -> Unit) {
    var people by remember { mutableStateOf<List<Person>?>(null) }
    val picked = remember { mutableStateListOf<String>() }
    var status by remember { mutableStateOf<String?>(null) }
    // Watch party: everyone stays in step with you, with reactions and chat.
    var asParty by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { people = Social.people() }
    fun send(to: List<String>?) = scope.launch {
        status = "Sending\u2026"
        val v = what()
        val party = if (asParty) (com.kettchuptv.tv.Playback.partyId ?: com.kettchuptv.tv.data.Party.start(v, v.pos * 1000)?.also { com.kettchuptv.tv.Playback.partyId = it }) else null
        val n = Social.invite(to, v, party)
        status = if (n == null) "Couldn't send the invite. Try again." else "Invite sent to $n ${if (n == 1) "person" else "people"}."
        if (n != null) { kotlinx.coroutines.delay(1_200); onDismiss() }
    }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        Column(
            Modifier.widthIn(max = 460.dp).heightIn(max = 560.dp).background(K.Surface, RoundedCornerShape(16.dp)).padding(24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Watch together", style = MaterialTheme.typography.headlineSmall, color = K.Text)
            Text("They'll get an invite to join you where you are.", style = MaterialTheme.typography.bodyMedium, color = K.TextSoft)
            val myStatus by Social.status.collectAsState()
            val l = people
            when {
                myStatus != "online" -> Text("You're ${myStatus.replaceFirstChar { it.uppercase() }}. Switch to Online in Settings → Watch together to invite people.", color = K.Mustard)
                l == null -> Text("Loading\u2026", color = K.TextMuted)
                l.isEmpty() -> Text("No one else uses Odyssey yet.", color = K.TextMuted)
                else -> LazyColumn(Modifier.weight(1f, fill = false), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(l) { p ->
                        val on = p.code in picked
                        Pressable({ if (on) picked.remove(p.code) else picked.add(p.code) }, Modifier.fillMaxWidth(),
                            color = if (on) K.Accent.copy(alpha = .25f) else K.SurfaceHi, focusScale = 1.02f) {
                            Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium, color = K.Text)
                                    if (p.watching.isNotBlank()) Text("Watching ${p.watching}", style = MaterialTheme.typography.bodySmall, color = K.TextMuted)
                                }
                                Text(if (on) "\u2713" else "", style = MaterialTheme.typography.titleLarge, color = K.Accent)
                            }
                        }
                    }
                }
            }
            if (myStatus == "online") Pressable({ asParty = !asParty }, Modifier.fillMaxWidth(), color = if (asParty) K.Accent.copy(alpha = .25f) else K.SurfaceHi, focusScale = 1.02f) {
                Text((if (asParty) "\u2713 " else "") + "Watch party: keep everyone in sync, with reactions and chat", style = MaterialTheme.typography.bodyMedium, color = K.Text,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp))
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Mustard) }
            if (!l.isNullOrEmpty() && myStatus == "online") {
                PrimaryButton(if (picked.isEmpty()) "Pick someone" else "Send invite (${picked.size})", { send(picked.toList()) },
                    Modifier.fillMaxWidth(), enabled = picked.isNotEmpty())
                SecondaryButton("Invite everyone", { send(null) }, Modifier.fillMaxWidth())
            }
            SecondaryButton("Close", onDismiss, Modifier.fillMaxWidth())
        }
    }
}
