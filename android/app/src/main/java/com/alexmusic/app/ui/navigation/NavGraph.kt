package com.alexmusic.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.alexmusic.app.domain.model.AudioQuality
import com.alexmusic.app.domain.model.MusicSource
import com.alexmusic.app.domain.model.RadioStation
import com.alexmusic.app.domain.model.Track
import com.alexmusic.app.ui.screens.HomeScreen
import com.alexmusic.app.ui.screens.LibraryScreen
import com.alexmusic.app.ui.screens.PlayerScreen
import com.alexmusic.app.ui.screens.RadioScreen
import com.alexmusic.app.ui.screens.SearchScreen
import com.alexmusic.app.ui.screens.SettingsScreen
import com.alexmusic.app.ui.viewmodel.PlayerViewModel

enum class AlexMusicDestination(val route: String) {
    HOME("home"),
    SEARCH("search?query={query}"),
    LIBRARY("library"),
    RADIO("radio"),
    SETTINGS("settings"),
    PLAYER("player/{trackId}")
}

/** Convert a radio station into a playable (live) Track. */
fun RadioStation.toTrack(): Track = Track(
    id = "radio_$id",
    title = name,
    artist = "Радио",
    album = "",
    durationMs = 0L,
    coverUrl = favicon,
    streamUrl = urlResolved.ifBlank { url },
    source = MusicSource.RADIO_BROWSER,
    quality = AudioQuality.STREAM,
    isRadio = true
)

/**
 * Top-level navigation graph. Receives the Activity-scoped [PlayerViewModel]
 * so the mini player, full player, and every screen stay in sync.
 */
@Composable
fun AlexMusicNavGraph(
    navController: NavHostController,
    playerViewModel: PlayerViewModel,
    modifier: Modifier = Modifier
) {
    NavHost(
        navController = navController,
        startDestination = AlexMusicDestination.HOME.route,
        modifier = modifier
    ) {
        composable(AlexMusicDestination.HOME.route) {
            HomeScreen(
                onNavigateToSearch = { query ->
                    val encoded = java.net.URLEncoder.encode(query ?: "", "UTF-8")
                    navController.navigate("search?query=$encoded")
                },
                onTrackClick = { track, queue ->
                    playerViewModel.play(track, queue)
                    navController.navigate("player/${track.id}")
                },
                playerViewModel = playerViewModel
            )
        }
        composable(
            route = AlexMusicDestination.SEARCH.route,
            arguments = listOf(
                navArgument("query") {
                    type = NavType.StringType
                    defaultValue = ""
                }
            )
        ) { backStackEntry ->
            val initialQuery = backStackEntry.arguments?.getString("query")
                ?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                ?.takeIf { it.isNotBlank() }
            SearchScreen(
                initialQuery = initialQuery,
                onTrackClick = { track, queue ->
                    playerViewModel.play(track, queue)
                    navController.navigate("player/${track.id}")
                },
                playerViewModel = playerViewModel
            )
        }
        composable(AlexMusicDestination.LIBRARY.route) {
            LibraryScreen(
                onTrackClick = { track, queue ->
                    playerViewModel.play(track, queue)
                    navController.navigate("player/${track.id}")
                },
                playerViewModel = playerViewModel
            )
        }
        composable(AlexMusicDestination.RADIO.route) {
            RadioScreen(
                onStationClick = { station, queue ->
                    val trackQueue = queue.map { it.toTrack() }
                    playerViewModel.play(station.toTrack(), trackQueue)
                    navController.navigate("player/radio_${station.id}")
                },
                playerViewModel = playerViewModel
            )
        }
        composable(AlexMusicDestination.SETTINGS.route) {
            SettingsScreen()
        }
        composable(
            route = AlexMusicDestination.PLAYER.route,
            arguments = listOf(navArgument("trackId") { type = NavType.StringType })
        ) {
            PlayerScreen(
                playerViewModel = playerViewModel,
                onBack = { navController.popBackStack() }
            )
        }
    }
}
