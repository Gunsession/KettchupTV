package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Shown over everything while the gateway hasn't approved this device. It retries
 * every few seconds; the first successful call clears DeviceGate and the app opens.
 */
@Composable
fun ActivationScreen(repo: Repository) {
    val scope = rememberCoroutineScope()
    var checking by remember { mutableStateOf(false) }
    suspend fun probe() { checking = true; runCatching { repo.channels() }; checking = false }
    LaunchedEffect(Unit) { while (true) { delay(5_000); probe() } }

    Box(Modifier.fillMaxSize().background(K.Ground), contentAlignment = Alignment.Center) {
        Column(
            Modifier.widthIn(max = 520.dp).fillMaxWidth().padding(24.dp)
                .background(K.Surface, RoundedCornerShape(18.dp)).padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text("Activate this device", style = MaterialTheme.typography.headlineLarge, color = K.Text)
            Text(
                "Give this code to your Kettchup admin. The app opens by itself once it's approved.",
                style = MaterialTheme.typography.bodyLarge, color = K.TextSoft,
            )
            Text(
                repo.session.deviceCode.chunked(3).joinToString(" "),
                fontSize = 44.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace,
                letterSpacing = 4.sp, color = K.Mustard,
                modifier = Modifier.padding(vertical = 8.dp),
            )
            Text(if (checking) "Checking…" else "Waiting for approval", style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
            val focus = remember { FocusRequester() }
            PrimaryButton("Check now", { scope.launch { probe() } }, Modifier.focusRequester(focus), enabled = !checking)
            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        }
    }
}
