package com.kettchuptv.tv.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.BuildConfig
import com.kettchuptv.tv.data.LoginResult
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.ui.components.PrimaryButton
import com.kettchuptv.tv.ui.components.SecondaryButton
import com.kettchuptv.tv.ui.theme.K
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(repo: Repository, onSignedIn: () -> Unit) {
    // Debug builds pre-fill the demo account from local.properties; release builds stay empty.
    var email by remember { mutableStateOf(BuildConfig.DEMO_EMAIL) }
    var password by remember { mutableStateOf(BuildConfig.DEMO_PASSWORD) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var askForceLogout by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    fun submit(force: Boolean = false) {
        if (busy) return
        if (email.isBlank() || password.isBlank()) { error = "Enter your email and password."; return }
        busy = true; error = null
        scope.launch {
            when (val r = repo.login(email.trim(), password, force)) {
                LoginResult.Ok -> onSignedIn()
                LoginResult.DeviceLimit -> askForceLogout = true
                is LoginResult.Error -> error = r.message
            }
            busy = false
        }
    }

    Box(
        Modifier.fillMaxSize().background(K.Ground).systemBarsPadding().imePadding().verticalScroll(rememberScrollState()),
        contentAlignment = Alignment.Center,
    ) {
        Column(Modifier.widthIn(max = 480.dp).fillMaxWidth().padding(24.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Box(Modifier.size(52.dp).background(K.Accent, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                    Text("K", color = K.Ground, fontSize = 24.sp, style = MaterialTheme.typography.titleLarge)
                }
                Text("Kettchup TT", style = MaterialTheme.typography.titleLarge, color = K.Text)
            }
            Text("Sign in to start watching", style = MaterialTheme.typography.headlineLarge, color = K.Text)

            if (askForceLogout) {
                Text(
                    "This account is already signed in on the maximum number of devices. Sign out the other device and continue here?",
                    style = MaterialTheme.typography.bodyLarge, color = K.TextSoft,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PrimaryButton("Sign out other device", { askForceLogout = false; submit(force = true) })
                    SecondaryButton("Cancel", { askForceLogout = false })
                }
            } else {
                Field("Email", email, { email = it }, KeyboardType.Email, ImeAction.Next)
                Field("Password", password, { password = it }, KeyboardType.Password, ImeAction.Go, secret = true, onGo = { submit() })
                error?.let { Text(it, color = K.Mustard, style = MaterialTheme.typography.bodyMedium) }
                PrimaryButton(if (busy) "Signing in…" else "Sign in", { submit() }, Modifier.fillMaxWidth().height(58.dp))
            }
        }
    }
}

@Composable
private fun Field(label: String, value: String, onChange: (String) -> Unit, type: KeyboardType, ime: ImeAction, secret: Boolean = false, onGo: () -> Unit = {}) {
    var focused by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = K.TextMuted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = type, imeAction = ime),
            keyboardActions = KeyboardActions(onGo = { onGo() }),
            visualTransformation = if (secret) PasswordVisualTransformation() else VisualTransformation.None,
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = K.Text),
            cursorBrush = SolidColor(K.Accent),
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .onFocusChanged { focused = it.isFocused }
                .background(K.Surface, RoundedCornerShape(12.dp))
                .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color.White else K.Line), RoundedCornerShape(12.dp))
                .padding(horizontal = 18.dp, vertical = 14.dp),
        )
    }
}
