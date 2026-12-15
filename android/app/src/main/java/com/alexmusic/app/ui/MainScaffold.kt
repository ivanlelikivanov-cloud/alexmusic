package com.alexmusic.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Podcasts
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.alexmusic.app.ui.components.MiniPlayerBar
import com.alexmusic.app.ui.navigation.AlexMusicNavGraph
import com.alexmusic.app.ui.viewmodel.PlayerViewModel

/**
 * Bottom-navigation item definition.
 */
sealed class NavItem(
    val route: String,
    val label: String,
    val icon: ImageVector
) {
    data object Home : NavItem("home", "Главная", Icons.Filled.Home)
    data object Search : NavItem("search", "Поиск", Icons.Filled.Search)
    data object Library : NavItem("library", "Медиатека", Icons.Filled.LibraryMusic)
    data object Radio : NavItem("radio", "Радио", Icons.Filled.Podcasts)
    data object Settings : NavItem("settings", "Настройки", Icons.Filled.Settings)
}

/**
 * Top-level scaffold: floating mini player + bottom navigation + NavHost.
 * The [PlayerViewModel] is created here (Activity scope) and shared
 * with every screen so the mini player and full player stay in sync.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainScaffold(
    modifier: Modifier = Modifier
) {
    val navController = rememberNavController()
    val playerViewModel: PlayerViewModel = hiltViewModel()
    val playerState by playerViewModel.state.collectAsStateWithLifecycle()

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route
    val isPlayerRoute = currentRoute?.startsWith("player") == true

    Scaffold(
        modifier = modifier,
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            Column {
                // Mini player – floating card with horizontal margin
                // На экране плеера не показываем: там те же данные и управление,
                // а лишняя полоса внизу съедала место у обложки и кнопки Play.
                if (playerState.currentTrack != null && !isPlayerRoute) {
                    MiniPlayerBar(
                        state = playerState,
                        onPlayPause = { playerViewModel.togglePlayPause() },
                        onNext = { playerViewModel.next() },
                        onToggleFavorite = {
                            playerState.currentTrack?.let { playerViewModel.toggleFavorite(it) }
                        },
                        onClick = {
                            val trackId = playerState.currentTrack?.id ?: ""
                            navController.navigate("player/$trackId")
                        },
                        modifier = Modifier
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }

                // Bottom navigation bar
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surfaceContainer,
                    tonalElevation = 0.dp
                ) {
                    val navItems = listOf(
                        NavItem.Home, NavItem.Search, NavItem.Library,
                        NavItem.Radio, NavItem.Settings
                    )
                    navItems.forEach { item ->
                        NavigationBarItem(
                            selected = currentRoute?.startsWith(item.route) == true,
                            onClick = {
                                if (currentRoute != item.route) {
                                    navController.navigate(item.route) {
                                        popUpTo(navController.graph.startDestinationId) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                }
                            },
                            icon = { Icon(item.icon, contentDescription = item.label) },
                            label = { Text(item.label, style = MaterialTheme.typography.labelSmall) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                indicatorColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                            )
                        )
                    }
                }
            }
        }
    ) { innerPadding ->
        AlexMusicNavGraph(
            navController = navController,
            playerViewModel = playerViewModel,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        )
    }
}
