package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.AdminApi
import com.kettchuptv.tv.data.ApprovedDevice
import com.kettchuptv.tv.data.DeviceList
import com.kettchuptv.tv.data.PendingDevice
import com.kettchuptv.tv.ui.components.Pressable
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant

/** Approve, deny, rename and revoke devices. Only shown on admin devices. */
@Composable
fun AdminScreen(onBack: () -> Unit) {
    var list by remember { mutableStateOf<DeviceList?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf<String?>(null) }
    var confirmRevoke by remember { mutableStateOf<String?>(null) }
    var confirmAdmin by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

    fun act(code: String, block: suspend () -> DeviceList) {
        busy = code
        scope.launch {
            runCatching { block() }.onSuccess { list = it; error = null }.onFailure { error = friendly(it.message) }
            busy = null
        }
    }

    LaunchedEffect(Unit) {
        while (true) {
            runCatching { AdminApi.devices() }.onSuccess { list = it; error = null }.onFailure { error = friendly(it.message) }
            delay(10_000)
        }
    }

    val g = gutter
    LazyColumn(
        contentPadding = PaddingValues(start = g, end = g, top = 24.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Pressable(onBack, Modifier.size(48.dp), shape = androidx.compose.foundation.shape.CircleShape, color = K.Surface) {
                    androidx.tv.material3.Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to Settings", tint = K.Text)
                }
                Text("Devices", style = MaterialTheme.typography.headlineLarge, color = K.Text)
            }
            Text("Updates every 10 seconds.", style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
            error?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = K.Accent, modifier = Modifier.padding(top = 8.dp)) }
        }
        val l = list
        if (l == null) {
            item { Text(if (error == null) "Loading\u2026" else "", color = K.TextMuted) }
            return@LazyColumn
        }
        item { Section("Waiting for approval (${l.pending.size})") }
        if (l.pending.isEmpty()) item { Text("No devices waiting.", style = MaterialTheme.typography.bodyMedium, color = K.TextMuted) }
        items(l.pending, key = { "p" + it.code }) { d ->
            PendingCard(d, busy == d.code,
                onApprove = { label -> act(d.code) { AdminApi.approve(d.code, label) } },
                onDeny = { act(d.code) { AdminApi.deny(d.code) } })
        }
        item { Section("Approved (${l.approved.size})") }
        items(l.approved, key = { "a" + it.code }) { d ->
            ApprovedCard(
                d, isSelf = d.code == l.self, busy = busy == d.code,
                confirming = confirmRevoke == d.code, editing = editing == d.code,
                onRevoke = { if (confirmRevoke == d.code) { confirmRevoke = null; act(d.code) { AdminApi.revoke(d.code) } } else confirmRevoke = d.code },
                onCancel = { confirmRevoke = null; editing = null; confirmAdmin = null },
                confirmingAdmin = confirmAdmin == d.code,
                onAdmin = {
                    if (confirmAdmin == d.code) { confirmAdmin = null; act(d.code) { AdminApi.setAdmin(d.code, !d.admin) } }
                    else { confirmAdmin = d.code; confirmRevoke = null }
                },
                onKids = { act(d.code) { AdminApi.setKids(d.code, !d.kids) } },
                onEdit = { editing = d.code },
                onRename = { label -> editing = null; act(d.code) { AdminApi.rename(d.code, label) } },
            )
        }
    }
}

@Composable
private fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge, color = K.Text, modifier = Modifier.padding(top = 16.dp))
}

@Composable
private fun Card(content: @Composable () -> Unit) {
    Column(
        Modifier.fillMaxWidth().background(K.Surface, RoundedCornerShape(14.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) { content() }
}

@Composable
private fun Detail(label: String, value: String) {
    if (value.isBlank()) return
    Row {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted, modifier = Modifier.width(110.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = K.TextSoft)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PendingCard(d: PendingDevice, busy: Boolean, onApprove: (String) -> Unit, onDeny: () -> Unit) {
    var label by remember(d.code) { mutableStateOf("") }
    Card {
        Text(d.name.ifBlank { "Unknown device" }, style = MaterialTheme.typography.titleMedium, color = K.Text)
        Detail("Code", d.code.chunked(3).joinToString(" "))
        Detail("App version", d.version)
        Detail("IP address", d.ip)
        Detail("First asked", ago(d.firstSeen))
        Detail("Last tried", ago(d.lastSeen))
        Field(label, { label = it }, "Name it, e.g. Front desk TV (optional)")
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Action(if (busy) "Working\u2026" else "Approve", primary = true) { if (!busy) onApprove(label.trim()) }
            Action("Deny") { if (!busy) onDeny() }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ApprovedCard(
    d: ApprovedDevice, isSelf: Boolean, busy: Boolean, confirming: Boolean, editing: Boolean,
    onRevoke: () -> Unit, onCancel: () -> Unit, onEdit: () -> Unit, onRename: (String) -> Unit,
    confirmingAdmin: Boolean = false, onAdmin: () -> Unit = {}, onKids: () -> Unit = {},
) {
    var label by remember(d.code, editing) { mutableStateOf(d.label) }
    Card {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(d.label.ifBlank { d.name.ifBlank { "Device" } }, style = MaterialTheme.typography.titleMedium, color = K.Text)
            if (isSelf) Tag("This device")
            if (d.admin) Tag("Admin")
        }
        Detail("Watching now", d.watching)
        Detail("Model", d.name)
        Detail("Code", d.code.chunked(3).joinToString(" "))
        Detail("App version", d.version)
        Detail("IP address", d.ip)
        Detail("Last active", if (d.lastSeen.isBlank()) "Not since approval" else ago(d.lastSeen))
        Detail("Approved", ago(d.approvedAt))
        if (editing) {
            Field(label, { label = it }, "Device name")
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Action("Save", primary = true) { onRename(label.trim()) }
                Action("Cancel", onClick = onCancel)
            }
        } else FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (confirmingAdmin) {
                Action(if (d.admin) "Yes, remove admin" else "Yes, make admin", primary = true, onClick = onAdmin)
                Action("Cancel", onClick = onCancel)
            } else {
                Action("Rename", onClick = onEdit)
                if (!isSelf) Action(if (d.admin) "Remove admin" else "Make admin", onClick = onAdmin)
                Action(if (d.kids) "Turn off kids mode" else "Kids mode", onClick = onKids)
            }
            if (!isSelf && !confirmingAdmin) {
                if (confirming) {
                    Action(if (busy) "Working\u2026" else "Yes, remove access", primary = true, onClick = onRevoke)
                    Action("Cancel", onClick = onCancel)
                } else Action("Remove access", onClick = onRevoke)
            }
        }
    }
}

@Composable
private fun Tag(text: String) {
    Spacer(Modifier.width(8.dp))
    Box(Modifier.background(K.SurfaceHi, RoundedCornerShape(6.dp)).padding(horizontal = 8.dp, vertical = 2.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = K.Accent)
    }
}

@Composable
private fun Action(text: String, primary: Boolean = false, onClick: () -> Unit) {
    Pressable(onClick, shape = RoundedCornerShape(10.dp), color = if (primary) K.Accent else K.SurfaceHi,
        focusedColor = if (primary) K.Mustard else K.Line, focusScale = 1.04f) {
        Text(text, style = MaterialTheme.typography.labelLarge, color = if (primary) K.Ground else K.Text,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp))
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String) {
    Box(Modifier.fillMaxWidth().background(K.Ground, RoundedCornerShape(10.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        if (value.isEmpty()) Text(hint, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
        BasicTextField(value, { onChange(it.take(60)) }, singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(color = K.Text), cursorBrush = SolidColor(Color.White),
            modifier = Modifier.fillMaxWidth())
    }
}

private fun ago(iso: String): String {
    if (iso.isBlank()) return ""
    val t = runCatching { Instant.parse(iso) }.getOrNull() ?: return iso
    val s = Duration.between(t, Instant.now()).seconds.coerceAtLeast(0)
    return when {
        s < 60 -> "just now"
        s < 3600 -> "${s / 60} min ago"
        s < 86400 -> "${s / 3600} h ago"
        else -> "${s / 86400} days ago"
    }
}

private fun friendly(e: String?): String = when (e) {
    "not_admin" -> "This device isn't an admin."
    "cannot_unadmin_self" -> "You can't remove admin from this device."
    "cannot_revoke_self" -> "You can't remove this device's own access."
    "code_not_found" -> "That device is gone already. Refreshing."
    else -> "Couldn't reach the gateway (${e ?: "unknown"})."
}
