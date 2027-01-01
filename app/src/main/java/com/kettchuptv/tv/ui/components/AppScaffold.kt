package com.kettchuptv.tv.ui.components

import androidx.compose.material.icons.filled.Download

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Radio
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.VideoLibrary
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.tv.material3.Icon
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.kettchuptv.tv.Routes
import com.kettchuptv.tv.ui.theme.K

/** True on phones and small tablets: bottom tab bar, tighter spacing, stacked layouts. */
val LocalCompact = compositionLocalOf { false }

val gutter: Dp @Composable get() = if (LocalCompact.current) 16.dp else 56.dp

enum class Tab(val route: String, val label: String, val icon: ImageVector) {
    Home(Routes.HOME, "Home", Icons.Filled.Home),
    Search(Routes.SEARCH, "Search", Icons.Filled.Search),
    Movies(Routes.MOVIES, "Movies", Icons.Filled.Movie),
    Series(Routes.SERIES_LIST, "Series", Icons.Filled.VideoLibrary),
    MyList(Routes.MY_LIST, "My List", Icons.Filled.BookmarkBorder),
    Downloads(Routes.DOWNLOADS, "Downloads", Icons.Filled.Download),
    Settings(Routes.SETTINGS, "Settings", Icons.Filled.Settings),
}

/** Top-level frame: side rail on TV, bottom tab bar on compact touch screens. */
@Composable
fun AppScaffold(current: Tab, onTab: (Tab) -> Unit, onSignOut: () -> Unit, content: @Composable () -> Unit) {
    // Downloads lives inside My List; on phones Search is the bar at the top instead of a tab.
    val compact = LocalCompact.current
    val tabs = Tab.entries.filter { it != Tab.Downloads && !(compact && it == Tab.Search) }
    val lit = if (current == Tab.Downloads) Tab.MyList else current
    if (compact) {
        Column(Modifier.fillMaxSize().background(K.Ground)) {
            Box(Modifier.weight(1f).fillMaxWidth().statusBarsPadding()) { Column {
                ServerBanner()
                if (current != Tab.Search && current != Tab.Settings) SearchBarButton { onTab(Tab.Search) }
                Box(Modifier.weight(1f)) { content() }
            } }
            Row(
                Modifier.fillMaxWidth().background(K.Rail).navigationBarsPadding().height(64.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                tabs.forEach { t ->
                    Pressable(
                        { onTab(t) }, Modifier.weight(1f).fillMaxHeight(), shape = RoundedCornerShape(0.dp),
                        color = K.Rail, focusedColor = K.SurfaceHi, focusScale = 1f, outline = false,
                    ) {
                        val tint = if (t == lit) K.Accent else K.TextMuted
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(t.icon, contentDescription = null, tint = tint, modifier = Modifier.size(24.dp))
                            Text(t.label, style = MaterialTheme.typography.labelMedium, color = tint)
                        }
                    }
                }
            }
        }
    } else {
        Row(Modifier.fillMaxSize().background(K.Ground).systemBarsPadding()) {
            Column(
                Modifier.width(88.dp).fillMaxHeight().background(K.Rail).padding(vertical = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                androidx.compose.foundation.Image(
                    androidx.compose.ui.res.painterResource(com.kettchuptv.tv.R.drawable.ic_odyssey),
                    contentDescription = "Odyssey", modifier = Modifier.size(48.dp),
                )
                Spacer(Modifier.height(22.dp))
                tabs.forEach { t -> RailButton(t.icon, t.label, t == lit) { onTab(t) } }
                Spacer(Modifier.weight(1f))
                if (!com.kettchuptv.tv.BuildConfig.NO_LOGIN)
                    RailButton(Icons.AutoMirrored.Filled.Logout, "Sign out", false, onSignOut)
            }
            Box(Modifier.weight(1f).fillMaxHeight()) { Column { ServerBanner(); Box(Modifier.weight(1f)) { content() } } }
        }
    }
}

@Composable
private fun RailButton(icon: ImageVector, label: String, selected: Boolean, onClick: () -> Unit) {
    Pressable(onClick, Modifier.size(56.dp), shape = RoundedCornerShape(14.dp), color = K.Rail, focusedColor = K.SurfaceHi, outline = false) { focused ->
        Icon(icon, contentDescription = label, tint = if (focused || selected) K.Accent else K.TextMuted)
    }
}

/** A strip at the top when the server can't be reached. */
@Composable
fun ServerBanner() {
    val down by com.kettchuptv.tv.ServerHealth.down.collectAsState()
    if (!down) return
    Text("Can't reach the Odyssey server right now. Your downloads still play. Retrying\u2026",
        style = androidx.tv.material3.MaterialTheme.typography.bodyMedium, color = K.Ground,
        modifier = Modifier.fillMaxWidth().background(K.Mustard).padding(horizontal = 16.dp, vertical = 8.dp))
}

/** Phones: a search field look-alike at the top of each screen; tapping opens Search. */
@Composable
fun SearchBarButton(onClick: () -> Unit) {
    Pressable(onClick, Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).height(46.dp), shape = RoundedCornerShape(23.dp),
        color = K.Surface, focusScale = 1f) {
        Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = K.TextMuted, modifier = Modifier.size(20.dp))
            Text("Search movies and series", style = MaterialTheme.typography.bodyLarge, color = K.TextMuted)
        }
    }
}
