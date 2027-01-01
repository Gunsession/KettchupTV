package com.kettchuptv.tv.ui.screens

import androidx.compose.ui.focus.focusRequester

import androidx.compose.material.icons.filled.Mic
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size

import androidx.compose.runtime.collectAsState

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.model.Movie
import com.kettchuptv.tv.ui.components.CenterMessage
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.ProgressBar
import com.kettchuptv.tv.ui.components.SecondaryButton
import com.kettchuptv.tv.ui.components.gutter
import com.kettchuptv.tv.ui.theme.K

@Composable
fun SearchScreen(repo: Repository, onNavigate: (String) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var titles by remember { mutableStateOf<List<Movie>?>(null) }
    var progress by remember { mutableFloatStateOf(0f) }
    var failed by remember { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    LaunchedEffect(attempt) {
        failed = false
        runCatching { repo.catalog.all { progress = it } }
            .onSuccess { if (it.isEmpty()) failed = true else titles = it }
            .onFailure { failed = true }
    }
    val all = titles
    val kids by com.kettchuptv.tv.data.AdminApi.isKids.collectAsState()
    val results = remember(query, all, kids) { all?.let { repo.catalog.search(it, query) }.orEmpty().filter { !kids || com.kettchuptv.tv.data.Catalog.kidsOk(it) } }
    val g = gutter
    val compact = LocalCompact.current
    val focus = LocalFocusManager.current

    Column(Modifier.fillMaxSize().padding(top = if (compact) 16.dp else 32.dp)) {
        Row(Modifier.padding(horizontal = g).widthIn(max = 780.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            SearchField(query, { query = it }, onDone = { focus.clearFocus() }, modifier = Modifier.weight(1f))
            VoiceSearchButton { heard -> query = heard; focus.clearFocus() }
        }
        Box(Modifier.fillMaxSize()) {
            when {
                failed -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Couldn't load the catalogue.", color = K.TextSoft, style = MaterialTheme.typography.bodyLarge)
                    SecondaryButton("Try again", { attempt++ }, Modifier.padding(top = 16.dp))
                }
                all == null -> Column(Modifier.fillMaxSize().padding(horizontal = g), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text("Loading the catalogue… ${(progress * 100).toInt()}%", color = K.TextSoft, style = MaterialTheme.typography.bodyLarge)
                    ProgressBar(progress, Modifier.padding(top = 14.dp).widthIn(max = 360.dp).fillMaxWidth().height(6.dp))
                }
                query.isBlank() -> CenterMessage("Search ${all.size} movies and series by title.")
                results.isEmpty() -> CenterMessage("Nothing matches \u201c${query.trim()}\u201d.")
                else -> LazyVerticalGrid(
                    columns = GridCells.Adaptive(if (compact) 150.dp else 200.dp),
                    contentPadding = PaddingValues(start = g, end = g, top = 20.dp, bottom = 32.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    items(results, key = { it.id }) { m ->
                        MovieCard(m, Modifier.fillMaxWidth(), width = if (compact) 150.dp else 200.dp) { onNavigate(titleRoute(m)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, onDone: () -> Unit, modifier: Modifier) {
    // Opening Search puts the cursor in the box with the keyboard up: type straight away.
    val focusMe = remember { androidx.compose.ui.focus.FocusRequester() }
    val keyboard = androidx.compose.ui.platform.LocalSoftwareKeyboardController.current
    val phone = LocalCompact.current
    LaunchedEffect(Unit) { if (phone) { kotlinx.coroutines.delay(150); runCatching { focusMe.requestFocus(); keyboard?.show() } } }
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier.height(56.dp)
            .background(K.Surface, RoundedCornerShape(12.dp))
            .border(BorderStroke(if (focused) 3.dp else 1.dp, if (focused) Color.White else K.Line), RoundedCornerShape(12.dp))
            .padding(horizontal = 18.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (value.isEmpty()) Text("Search movies and series", style = MaterialTheme.typography.bodyLarge, color = K.TextMuted)
        BasicTextField(
            value = value,
            onValueChange = onChange,
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(onSearch = { onDone() }),
            textStyle = MaterialTheme.typography.bodyLarge.copy(color = K.Text),
            cursorBrush = SolidColor(K.Accent),
            modifier = Modifier.fillMaxWidth().focusRequester(focusMe).onFocusChanged { focused = it.isFocused },
        )
    }
}

/** Say a title: Android's own speech recogniser turns it into the search text. Hidden where there is none. */
@Composable
private fun VoiceSearchButton(onHeard: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val intent = remember {
        android.content.Intent(android.speech.RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(android.speech.RecognizerIntent.EXTRA_LANGUAGE_MODEL, android.speech.RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(android.speech.RecognizerIntent.EXTRA_PROMPT, "Say a movie or series")
    }
    val available = remember { intent.resolveActivity(context.packageManager) != null }
    val launcher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { r ->
        r.data?.getStringArrayListExtra(android.speech.RecognizerIntent.EXTRA_RESULTS)?.firstOrNull()?.takeIf { it.isNotBlank() }?.let(onHeard)
    }
    if (!available) return
    com.kettchuptv.tv.ui.components.Pressable({ runCatching { launcher.launch(intent) } }, Modifier.size(56.dp),
        shape = androidx.compose.foundation.shape.CircleShape, color = K.Surface) {
        androidx.tv.material3.Icon(androidx.compose.material.icons.Icons.Filled.Mic, contentDescription = "Voice search", tint = K.Accent)
    }
}
