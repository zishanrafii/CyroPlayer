package com.rafi.cyroplayer.ui.navigation

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.rafi.cyroplayer.ui.components.MiniPlayerBar
import com.rafi.cyroplayer.ui.library.LibraryScreen
import com.rafi.cyroplayer.ui.library.LibraryTab
import com.rafi.cyroplayer.ui.network.NetworkScreen
import com.rafi.cyroplayer.ui.player.NowPlayingScreen
import com.rafi.cyroplayer.ui.playlist.PlaylistDetailScreen
import com.rafi.cyroplayer.ui.playlist.PlaylistsScreen
import com.rafi.cyroplayer.ui.settings.AppLockScreen
import com.rafi.cyroplayer.ui.settings.BackupScreen
import com.rafi.cyroplayer.ui.settings.DuplicateFinderScreen
import com.rafi.cyroplayer.ui.settings.FileExplorerScreen
import com.rafi.cyroplayer.ui.settings.HiddenFoldersScreen
import com.rafi.cyroplayer.ui.settings.MissingFileCleanerScreen
import com.rafi.cyroplayer.ui.settings.SettingsScreen
import com.rafi.cyroplayer.ui.settings.ThemeSettingsScreen
import com.rafi.cyroplayer.ui.tools.ScreenRecorderScreen
import com.rafi.cyroplayer.ui.tools.TrimmerScreen

private val icons = mapOf(
    Screen.Songs.route to Icons.Filled.MusicNote,
    Screen.Videos.route to Icons.Filled.Movie,
    Screen.Playlists.route to Icons.Filled.QueueMusic,
    Screen.Network.route to Icons.Filled.Public,
    Screen.Search.route to Icons.Filled.Search
)

// Routes where the bottom nav + mini player shouldn't show (full-screen destinations).
private val fullScreenRoutes = setOf(
    Screen.NowPlaying.route,
    Screen.PlaylistDetail.route,
    Screen.Settings.route,
    Screen.HiddenFolders.route,
    Screen.DuplicateFinder.route,
    Screen.MissingFileCleaner.route,
    Screen.FileExplorer.route,
    Screen.AppLockSetup.route,
    Screen.ThemeSettings.route,
    Screen.Backup.route,
    Screen.Trimmer.route,
    Screen.ScreenRecorder.route
)

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = backStackEntry?.destination?.route

    Scaffold(
        bottomBar = {
            if (currentRoute !in fullScreenRoutes) {
                Column {
                    // Mini player floats just above the bottom nav whenever something is loaded.
                    MiniPlayerBar(onExpand = { navController.navigate(Screen.NowPlaying.route) })
                    NavigationBar {
                        Screen.bottomNavItems.forEach { screen ->
                            if (screen == null) return@forEach
                            NavigationBarItem(
                                selected = currentRoute == screen.route,
                                onClick = {
                                    navController.navigate(screen.route) {
                                        popUpTo(navController.graph.findStartDestination().id) {
                                            saveState = true
                                        }
                                        launchSingleTop = true
                                        restoreState = true
                                    }
                                },
                                icon = { Icon(icons[screen.route] ?: Icons.Filled.Circle, contentDescription = screen.label) },
                                label = { Text(screen.label) }
                            )
                        }
                    }
                }
            }
        }
    ) { padding ->
        NavHost(
            navController = navController,
            startDestination = Screen.Songs.route,
            modifier = Modifier.padding(padding)
        ) {
            composable(Screen.Songs.route) {
                LibraryScreen(
                    tab = LibraryTab.SONGS,
                    onItemClick = { navController.navigate(Screen.NowPlaying.route) },
                    onSettingsClick = { navController.navigate(Screen.Settings.route) }
                )
            }
            composable(Screen.Videos.route) {
                LibraryScreen(
                    tab = LibraryTab.VIDEOS,
                    onItemClick = { navController.navigate(Screen.NowPlaying.route) },
                    onSettingsClick = { navController.navigate(Screen.Settings.route) }
                )
            }
            composable(Screen.Playlists.route) {
                PlaylistsScreen(
                    onPlaylistClick = { id, name ->
                        navController.navigate(Screen.playlistDetailRoute(id, name))
                    }
                )
            }
            composable(Screen.Search.route) {
                LibraryScreen(tab = LibraryTab.SEARCH, onItemClick = { navController.navigate(Screen.NowPlaying.route) })
            }
            composable(Screen.Network.route) {
                NetworkScreen(onItemClick = { navController.navigate(Screen.NowPlaying.route) })
            }
            composable(Screen.NowPlaying.route) {
                NowPlayingScreen(
                    onCollapse = { navController.popBackStack() },
                    onOpenTrimmer = { mediaUri, isVideo ->
                        navController.navigate(Screen.trimmerRoute(mediaUri, isVideo))
                    }
                )
            }
            composable(Screen.Settings.route) {
                SettingsScreen(
                    onOpenHiddenFolders = { navController.navigate(Screen.HiddenFolders.route) },
                    onOpenDuplicateFinder = { navController.navigate(Screen.DuplicateFinder.route) },
                    onOpenMissingFileCleaner = { navController.navigate(Screen.MissingFileCleaner.route) },
                    onOpenFileExplorer = { navController.navigate(Screen.FileExplorer.route) },
                    onOpenAppLock = { navController.navigate(Screen.AppLockSetup.route) },
                    onOpenThemeSettings = { navController.navigate(Screen.ThemeSettings.route) },
                    onOpenBackup = { navController.navigate(Screen.Backup.route) },
                    onOpenScreenRecorder = { navController.navigate(Screen.ScreenRecorder.route) }
                )
            }
            composable(Screen.ThemeSettings.route) {
                ThemeSettingsScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.Backup.route) {
                BackupScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.ScreenRecorder.route) {
                ScreenRecorderScreen(onBack = { navController.popBackStack() })
            }
            composable(
                Screen.Trimmer.route,
                arguments = listOf(
                    navArgument("mediaUri") { type = NavType.StringType },
                    navArgument("isVideo") { type = NavType.StringType }
                )
            ) {
                TrimmerScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.HiddenFolders.route) {
                HiddenFoldersScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.DuplicateFinder.route) {
                DuplicateFinderScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.MissingFileCleaner.route) {
                MissingFileCleanerScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.FileExplorer.route) {
                FileExplorerScreen(onBack = { navController.popBackStack() })
            }
            composable(Screen.AppLockSetup.route) {
                AppLockScreen(onBack = { navController.popBackStack() })
            }
            composable(
                Screen.PlaylistDetail.route,
                arguments = listOf(
                    navArgument("playlistId") { type = NavType.LongType },
                    navArgument("playlistName") { type = NavType.StringType }
                )
            ) { backStack ->
                PlaylistDetailScreen(
                    playlistId = backStack.arguments?.getLong("playlistId") ?: 0L,
                    playlistName = backStack.arguments?.getString("playlistName") ?: "",
                    onBack = { navController.popBackStack() },
                    onItemClick = { navController.navigate(Screen.NowPlaying.route) }
                )
            }
        }
    }
}
