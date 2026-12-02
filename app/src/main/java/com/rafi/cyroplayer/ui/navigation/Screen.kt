package com.rafi.cyroplayer.ui.navigation

sealed class Screen(val route: String, val label: String) {
    data object Songs : Screen("songs", "Music")
    data object Videos : Screen("videos", "Videos")
    data object Playlists : Screen("playlists", "Playlists")
    data object Network : Screen("network", "Network")
    data object Search : Screen("search", "Search")
    data object NowPlaying : Screen("now_playing", "Now Playing")
    data object PlaylistDetail : Screen("playlist_detail/{playlistId}/{playlistName}", "Playlist")

    // Phase 4 — Library & Privacy
    data object Settings : Screen("settings", "Settings")
    data object HiddenFolders : Screen("settings/hidden_folders", "Hidden Folders")
    data object DuplicateFinder : Screen("settings/duplicate_finder", "Duplicate Finder")
    data object MissingFileCleaner : Screen("settings/missing_file_cleaner", "Missing Files")
    data object FileExplorer : Screen("settings/file_explorer", "File Explorer")
    data object AppLockSetup : Screen("settings/app_lock", "App Lock")

    // Phase 5 — UI polish & extra features
    data object ThemeSettings : Screen("settings/theme", "Theme")
    data object Backup : Screen("settings/backup", "Backup & Restore")
    data object Trimmer : Screen("tools/trimmer/{mediaUri}/{isVideo}", "Trim / Convert")

    // Phase 6 — Screen Recording
    data object ScreenRecorder : Screen("tools/screen_recorder", "Screen Recorder")

    companion object {
        val bottomNavItems by lazy { listOf(Songs, Videos, Playlists, Network, Search) }

        fun playlistDetailRoute(id: Long, name: String) = "playlist_detail/$id/$name"

        fun trimmerRoute(mediaUri: String, isVideo: Boolean) =
            "tools/trimmer/${java.net.URLEncoder.encode(mediaUri, "UTF-8")}/$isVideo"
    }
}
