package com.kettchuptv.tv

import android.app.Application
import android.os.Build
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.kettchuptv.tv.data.DeviceGate
import com.kettchuptv.tv.data.ServerConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import com.kettchuptv.tv.ui.screens.ActivationScreen
import com.kettchuptv.tv.update.UpdatePrompt
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.LocalConfiguration
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.kettchuptv.tv.data.NovaApi
import com.kettchuptv.tv.data.Repository
import com.kettchuptv.tv.data.Session
import com.kettchuptv.tv.ui.components.AppScaffold
import com.kettchuptv.tv.ui.components.LocalCompact
import com.kettchuptv.tv.ui.components.Tab
import com.kettchuptv.tv.ui.screens.HomeScreen
import com.kettchuptv.tv.ui.screens.LiveTvScreen
import com.kettchuptv.tv.ui.screens.LoginScreen
import com.kettchuptv.tv.ui.screens.MovieScreen
import com.kettchuptv.tv.ui.screens.PlayerScreen
import com.kettchuptv.tv.ui.screens.RadioScreen
import com.kettchuptv.tv.ui.screens.SeriesListScreen
import com.kettchuptv.tv.ui.screens.SeriesScreen
import com.kettchuptv.tv.ui.screens.AdminScreen
import com.kettchuptv.tv.ui.screens.GenreBrowser
import com.kettchuptv.tv.ui.screens.SettingsScreen
import com.kettchuptv.tv.data.AdminApi
import com.kettchuptv.tv.ui.screens.SearchScreen
import com.kettchuptv.tv.ui.screens.MyListScreen
import com.kettchuptv.tv.ui.screens.DownloadsScreen
import com.kettchuptv.tv.data.Library
import com.kettchuptv.tv.ui.theme.KettchupTheme
import kotlinx.coroutines.launch

class KettchupApp : Application() {
    lateinit var repo: Repository
        private set

    override fun onCreate() {
        super.onCreate()
        // Crash reports: save the stack trace now, send it to the admins on the next start.
        val crashFile = java.io.File(filesDir, "crash.txt")
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching { crashFile.writeText("${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}\n" + android.util.Log.getStackTraceString(e).take(3800)) }
            previous?.uncaughtException(t, e)
        }
        // Gateway address: cached value now, fresh copy from GitHub in the background.
        ServerConfig.init(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { ServerConfig.refresh(this@KettchupApp) }
        Library.init(this)
        val session = Session(this)
        // Sent on every call; the gateway serves only devices an admin approved.
        val headers = mapOf(
            "X-Device-Key" to session.deviceKey,
            "X-Device-Name" to "${Build.MANUFACTURER} ${Build.MODEL}".filter { it.code in 32..126 }.take(80),
            "X-App-Version" to BuildConfig.VERSION_NAME,
        )
        AdminApi.init(headers)
        com.kettchuptv.tv.data.Stats.init(headers)
        com.kettchuptv.tv.data.Social.init(headers)
        com.kettchuptv.tv.data.Party.init(headers)
        com.kettchuptv.tv.data.Social.initStatus(this)
        com.kettchuptv.tv.offline.Downloads.init(this, headers)
        if (crashFile.exists()) CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            kotlinx.coroutines.delay(5_000)
            if (com.kettchuptv.tv.data.Social.sendCrash(crashFile.readText())) crashFile.delete()
        }
        ServerHealth.start()
        // Offline downloads: drop expired ones and re-check this device now and every 6 hours.
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            kotlinx.coroutines.delay(4_000)
            while (true) { com.kettchuptv.tv.offline.Downloads.checkIn(this@KettchupApp); kotlinx.coroutines.delay(6 * 3_600_000L) }
        }
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { kotlinx.coroutines.delay(3_000); com.kettchuptv.tv.data.Social.setStatus() }
        if (BuildConfig.NO_LOGIN) CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            while (true) { com.kettchuptv.tv.data.Stats.refresh(); kotlinx.coroutines.delay(60_000) }
        }
        if (BuildConfig.NO_LOGIN) CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { AdminApi.refreshRole() }
        repo = Repository(NovaApi.create(BuildConfig.API_BASE, headers), NovaApi.create(BuildConfig.CONTENT_BASE, headers), session, cacheDir)
        // Gateway mode: no login screen. Seed a placeholder session so the app is
        // "signed in"; the gateway replaces these with the real shared account.
        if (BuildConfig.NO_LOGIN && !repo.session.isSignedIn) repo.session.save("gateway", "gateway")
    }
}

object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val LIVE = "live"
    const val ADMIN = "admin"
    const val SETTINGS = "settings"
    const val MOVIES = "movies"
    const val RADIO = "radio"
    const val SERIES_LIST = "series"
    const val SEARCH = "search"
    const val MY_LIST = "mylist"
    const val DOWNLOADS = "downloads"
    const val DASHBOARD = "dashboard"
    const val SERIES = "series/{id}"
    const val MOVIE = "movie/{id}"
    const val PLAYER = "player?url={url}&title={title}&key={key}&start={start}&party={party}"
    fun movie(id: String) = "movie/${Uri.encode(id)}"
    fun series(id: String) = "series/${Uri.encode(id)}"
    /** [startMs] -1 = resume where this device left off. */
    fun player(url: String, title: String, key: String = "", startMs: Long = -1, party: String = "") =
        "player?url=${Uri.encode(url)}&title=${Uri.encode(title)}&key=${Uri.encode(key)}&start=$startMs&party=$party"
}

class MainActivity : androidx.fragment.app.FragmentActivity() {
    // Android 8–11 has no auto-enter, so shrink the player when the person leaves the app.
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (com.kettchuptv.tv.ui.Pip.playerOpen && Build.VERSION.SDK_INT in 26..30) com.kettchuptv.tv.ui.Pip.enter(this)
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        com.kettchuptv.tv.ui.Pip.setActive(isInPictureInPictureMode)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val repo = (application as KettchupApp).repo
        setContent {
            val cfg = LocalConfiguration.current
            // Phones (portrait or landscape) and small tablets get the touch layout.
            val compact = cfg.screenWidthDp < 600 || cfg.screenHeightDp < 480
            CompositionLocalProvider(LocalCompact provides compact) {
                KettchupTheme {
                    val blocked by DeviceGate.blocked.collectAsState()
                    val serverChanges by ServerConfig.changes.collectAsState()
                    // Screens that failed while blocked reload once the device is approved.
                    var epoch by remember { mutableIntStateOf(0) }
                    var wasBlocked by remember { mutableStateOf(false) }
                    LaunchedEffect(blocked) {
                        if (blocked) wasBlocked = true else if (wasBlocked) { wasBlocked = false; epoch++ }
                    }
                    Box {
                        key(epoch, serverChanges) { AppNav(repo) }
                        if (blocked) ActivationScreen(repo)
                        UpdatePrompt()
                    }
                }
            }
        }
    }
}

@Composable
private fun AppNav(repo: Repository) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val start = if (BuildConfig.NO_LOGIN || repo.session.isSignedIn) Routes.HOME else Routes.LOGIN
    val play: (String, String) -> Unit = { url, title -> nav.navigate(Routes.player(url, title)) }
    val playSaved: (String, String, String) -> Unit = { url, title, key -> nav.navigate(Routes.player(url, title, key)) }
    val signOut: () -> Unit = { scope.launch { repo.logout(); nav.navigate(Routes.LOGIN) { popUpTo(0) } } }

    androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.fillMaxSize()) {
    NavHost(nav, startDestination = start) {
        composable(Routes.LOGIN) {
            LoginScreen(repo) { nav.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } } }
        }
        tab(Tab.Home, nav, signOut) { HomeScreen(repo, onNavigate = { nav.navigate(it) }, onSignOut = signOut) }
        tab(Tab.Search, nav, signOut) { SearchScreen(repo, onNavigate = { nav.navigate(it) }) }
        tab(Tab.Movies, nav, signOut) { GenreBrowser(repo, series = false, onNavigate = { nav.navigate(it) }) }
        tab(Tab.Series, nav, signOut) { GenreBrowser(repo, series = true, onNavigate = { nav.navigate(it) }) }
        tab(Tab.MyList, nav, signOut) { MyListScreen(onNavigate = { nav.navigate(it) }) }
        tab(Tab.Downloads, nav, signOut) { MyListScreen(onNavigate = { nav.navigate(it) }, startOnDownloads = true) }
        tab(Tab.Settings, nav, signOut) { SettingsScreen(repo, onAdmin = { nav.navigate(Routes.ADMIN) }, onDashboard = { nav.navigate(Routes.DASHBOARD) }) }
        tab(Tab.Settings, nav, signOut, route = Routes.DASHBOARD) { com.kettchuptv.tv.ui.screens.DashboardScreen(onBack = { nav.popBackStack() }) }
        tab(Tab.Settings, nav, signOut, route = Routes.ADMIN) { AdminScreen(onBack = { nav.popBackStack() }) }
        // Live TV and Radio are off the tab bar: the shared account has no live package.
        composable(Routes.LIVE) { LiveTvScreen(repo, onPlay = play) }
        composable(Routes.RADIO) { RadioScreen(repo) }
        composable(Routes.MOVIE, listOf(navArgument("id") { type = NavType.StringType })) { e ->
            MovieScreen(repo, e.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() }, onPlay = playSaved)
        }
        composable(Routes.SERIES, listOf(navArgument("id") { type = NavType.StringType })) { e ->
            SeriesScreen(repo, e.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() }, onPlay = playSaved)
        }
        composable(
            Routes.PLAYER,
            listOf(
                navArgument("url") { type = NavType.StringType; defaultValue = "" },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
                navArgument("key") { type = NavType.StringType; defaultValue = "" },
                navArgument("start") { type = NavType.LongType; defaultValue = -1L },
                navArgument("party") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { e ->
            // The player lives above the screens (so it can shrink to a mini player); this route just starts it.
            val a = e.arguments
            androidx.compose.runtime.LaunchedEffect(Unit) {
                Playback.open(a?.getString("url").orEmpty(), a?.getString("title").orEmpty(), a?.getString("key").orEmpty(), a?.getLong("start") ?: -1L, a?.getString("party").orEmpty().ifBlank { null })
                nav.popBackStack()
            }
        }
    }
    Playback.session?.let { s ->
        androidx.compose.runtime.key(s.id) {
            val compact = com.kettchuptv.tv.ui.components.LocalCompact.current
            PlayerScreen(s.url, s.title, s.key, s.startMs, mini = Playback.mini,
                onMinimize = { Playback.mini = true }, onExpand = { Playback.mini = false }, onClose = { Playback.session = null },
                modifier = if (!Playback.mini) androidx.compose.ui.Modifier.fillMaxSize()
                else androidx.compose.ui.Modifier.align(androidx.compose.ui.Alignment.BottomEnd)
                    .navigationBarsPadding().padding(end = 12.dp, bottom = if (compact) 84.dp else 20.dp)
                    .width(if (compact) 220.dp else 320.dp).aspectRatio(16f / 9f)
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)))
        }
    }
    }
}

/** What's playing, shown full screen or as the mini player over whatever screen is open. */
object Playback {
    data class Session(val url: String, val title: String, val key: String, val startMs: Long, val id: Long = System.nanoTime())
    var session by androidx.compose.runtime.mutableStateOf<Session?>(null)
    var mini by androidx.compose.runtime.mutableStateOf(false)
    /** The watch party this player is in, if any. */
    var partyId by androidx.compose.runtime.mutableStateOf<String?>(null)
    fun open(url: String, title: String, key: String, startMs: Long, party: String? = null) { session = Session(url, title, key, startMs); mini = false; partyId = party }
}

/** A top-level destination wrapped in the rail / bottom bar. Switching tabs keeps one copy of each on the stack. */
private fun NavGraphBuilder.tab(t: Tab, nav: NavHostController, onSignOut: () -> Unit, route: String = t.route, content: @Composable () -> Unit) {
    composable(route) {
        AppScaffold(
            current = t,
            onTab = { to ->
                if (to != t || route != t.route) nav.navigate(to.route) {
                    popUpTo(Routes.HOME) { saveState = true }
                    launchSingleTop = true
                    restoreState = true
                }
            },
            onSignOut = onSignOut,
            content = content,
        )
    }
}
