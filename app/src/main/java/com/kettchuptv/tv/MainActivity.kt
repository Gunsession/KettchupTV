package com.kettchuptv.tv

import android.app.Application
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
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
import com.kettchuptv.tv.ui.screens.SportsScreen
import com.kettchuptv.tv.ui.theme.KettchupTheme
import kotlinx.coroutines.launch

class KettchupApp : Application() {
    lateinit var repo: Repository
        private set

    override fun onCreate() {
        super.onCreate()
        repo = Repository(NovaApi.create(BuildConfig.API_BASE), NovaApi.create(BuildConfig.CONTENT_BASE), Session(this))
    }
}

object Routes {
    const val LOGIN = "login"
    const val HOME = "home"
    const val LIVE = "live"
    const val SPORTS = "sports"
    const val RADIO = "radio"
    const val SERIES_LIST = "series"
    const val SERIES = "series/{id}"
    const val MOVIE = "movie/{id}"
    const val PLAYER = "player?url={url}&title={title}"
    fun movie(id: String) = "movie/${Uri.encode(id)}"
    fun series(id: String) = "series/${Uri.encode(id)}"
    fun player(url: String, title: String) = "player?url=${Uri.encode(url)}&title=${Uri.encode(title)}"
}

class MainActivity : ComponentActivity() {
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
                    Box { AppNav(repo); UpdatePrompt() }
                }
            }
        }
    }
}

@Composable
private fun AppNav(repo: Repository) {
    val nav = rememberNavController()
    val scope = rememberCoroutineScope()
    val start = if (repo.session.isSignedIn) Routes.HOME else Routes.LOGIN
    val play: (String, String) -> Unit = { url, title -> nav.navigate(Routes.player(url, title)) }
    val signOut: () -> Unit = { scope.launch { repo.logout(); nav.navigate(Routes.LOGIN) { popUpTo(0) } } }

    NavHost(nav, startDestination = start) {
        composable(Routes.LOGIN) {
            LoginScreen(repo) { nav.navigate(Routes.HOME) { popUpTo(Routes.LOGIN) { inclusive = true } } }
        }
        tab(Tab.Home, nav, signOut) { HomeScreen(repo, onNavigate = { nav.navigate(it) }, onSignOut = signOut) }
        tab(Tab.Live, nav, signOut) { LiveTvScreen(repo, onPlay = play) }
        tab(Tab.Sports, nav, signOut) { SportsScreen(repo, onPlay = play) }
        tab(Tab.Series, nav, signOut) { SeriesListScreen(repo, onNavigate = { nav.navigate(it) }) }
        tab(Tab.Radio, nav, signOut) { RadioScreen(repo) }
        composable(Routes.MOVIE, listOf(navArgument("id") { type = NavType.StringType })) { e ->
            MovieScreen(repo, e.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() }, onPlay = play)
        }
        composable(Routes.SERIES, listOf(navArgument("id") { type = NavType.StringType })) { e ->
            SeriesScreen(repo, e.arguments?.getString("id").orEmpty(), onBack = { nav.popBackStack() }, onPlay = play)
        }
        composable(
            Routes.PLAYER,
            listOf(
                navArgument("url") { type = NavType.StringType; defaultValue = "" },
                navArgument("title") { type = NavType.StringType; defaultValue = "" },
            ),
        ) { e -> PlayerScreen(e.arguments?.getString("url").orEmpty(), e.arguments?.getString("title").orEmpty()) }
    }
}

/** A top-level destination wrapped in the rail / bottom bar. Switching tabs keeps one copy of each on the stack. */
private fun NavGraphBuilder.tab(t: Tab, nav: NavHostController, onSignOut: () -> Unit, content: @Composable () -> Unit) {
    composable(t.route) {
        AppScaffold(
            current = t,
            onTab = { to ->
                if (to != t) nav.navigate(to.route) {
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
