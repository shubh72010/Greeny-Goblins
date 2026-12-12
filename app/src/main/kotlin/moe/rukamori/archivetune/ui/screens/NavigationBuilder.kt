/*
 * JusPlayer (2026)
 * © Følius — github.com/rukamori
 * GPL-3.0 License | Contributors: see git history
 * Do not remove or alter this notice. - Per GPL-3.0 Section 4 & Section 5
 */

package moe.rukamori.archivetune.ui.screens

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.TopAppBarScrollBehavior
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import moe.rukamori.archivetune.BuildConfig
import moe.rukamori.archivetune.constants.UpdateChannel
import moe.rukamori.archivetune.defaultUpdateChannel
import moe.rukamori.archivetune.musicrecognition.MusicRecognitionRoute
import moe.rukamori.archivetune.ui.screens.BrowseScreen
import moe.rukamori.archivetune.ui.screens.artist.ArtistAlbumsScreen
import moe.rukamori.archivetune.ui.screens.artist.ArtistItemsScreen
import moe.rukamori.archivetune.ui.screens.artist.ArtistScreen
import moe.rukamori.archivetune.ui.screens.artist.ArtistSongsScreen
import moe.rukamori.archivetune.ui.screens.library.LibraryScreen
import moe.rukamori.archivetune.ui.screens.library.LocalSongScreen
import moe.rukamori.archivetune.ui.screens.library.SubsonicAlbumScreen
import moe.rukamori.archivetune.ui.screens.library.SubsonicPlaylistScreen
import moe.rukamori.archivetune.ui.screens.musicrecognition.MusicRecognitionScreen
import moe.rukamori.archivetune.ui.screens.playlist.AutoPlaylistScreen
import moe.rukamori.archivetune.ui.screens.playlist.CachePlaylistScreen
import moe.rukamori.archivetune.ui.screens.playlist.LocalPlaylistScreen
import moe.rukamori.archivetune.ui.screens.playlist.OnlinePlaylistScreen
import moe.rukamori.archivetune.ui.screens.playlist.SpotifyPlaylistScreen
import moe.rukamori.archivetune.ui.screens.playlist.TopPlaylistScreen
import moe.rukamori.archivetune.ui.screens.search.OnlineSearchResult
import moe.rukamori.archivetune.ui.screens.search.OnlineSearchResultArgument
import moe.rukamori.archivetune.ui.screens.search.OnlineSearchResultRoute
import moe.rukamori.archivetune.ui.screens.search.OnlineSearchResultRoutePrefix
import moe.rukamori.archivetune.ui.screens.search.SearchScreen
import moe.rukamori.archivetune.ui.screens.settings.AboutScreen
import moe.rukamori.archivetune.ui.screens.settings.AccountSettings
import moe.rukamori.archivetune.ui.screens.settings.AiIntegrationSettings
import moe.rukamori.archivetune.ui.screens.settings.AodCustomizedScreen
import moe.rukamori.archivetune.ui.screens.settings.AppearanceSettings
import moe.rukamori.archivetune.ui.screens.settings.BackupAndRestore
import moe.rukamori.archivetune.ui.screens.settings.ChangelogScreen
import moe.rukamori.archivetune.ui.screens.settings.ChiperSettings
import moe.rukamori.archivetune.ui.screens.settings.ContentSettings
import moe.rukamori.archivetune.ui.screens.settings.CustomizeBackground
import moe.rukamori.archivetune.ui.screens.settings.DebugSettings
import moe.rukamori.archivetune.ui.screens.settings.DiscordSettings
import moe.rukamori.archivetune.ui.screens.settings.HiddenPlaylistsScreen
import moe.rukamori.archivetune.ui.screens.settings.MusicIntelligenceScreen
import moe.rukamori.archivetune.ui.screens.settings.IconScreen
import moe.rukamori.archivetune.ui.screens.settings.IntegrationScreen
import moe.rukamori.archivetune.ui.screens.settings.InternetSettings
import moe.rukamori.archivetune.ui.screens.settings.LastFMSettings
import moe.rukamori.archivetune.ui.screens.settings.LogcatScreen
import moe.rukamori.archivetune.ui.screens.settings.LyricsAnimationSettings
import moe.rukamori.archivetune.ui.screens.settings.LyricsSettings
import moe.rukamori.archivetune.ui.screens.settings.MusicTogetherScreen
import moe.rukamori.archivetune.ui.screens.settings.PalettePickerScreen
import moe.rukamori.archivetune.ui.screens.settings.PlayerSettings
import moe.rukamori.archivetune.ui.screens.settings.WatchPlayerSettings
import moe.rukamori.archivetune.ui.screens.settings.PoTokenScreen
import moe.rukamori.archivetune.ui.screens.settings.PrivacySettings
import moe.rukamori.archivetune.ui.screens.settings.SettingsScreen
import moe.rukamori.archivetune.ui.screens.settings.StorageSettings
import moe.rukamori.archivetune.ui.screens.settings.SubsonicSettings
import moe.rukamori.archivetune.ui.screens.settings.ThemeCreatorScreen
import moe.rukamori.archivetune.ui.screens.settings.UpdateScreen
import moe.rukamori.archivetune.ui.screens.smartskip.HyprMixScreen
import moe.rukamori.archivetune.ui.utils.Motion

@OptIn(ExperimentalMaterial3Api::class)
fun NavGraphBuilder.navigationBuilder(
    navController: NavHostController,
    scrollBehavior: TopAppBarScrollBehavior,
    latestVersionName: () -> String,
    disableAnimations: Boolean = false,
    onClearUpdateBadge: () -> Unit = {},
    homeScrollConnection: NestedScrollConnection? = null,
    searchScrollConnection: NestedScrollConnection? = null,
) {
    composable(Screens.Home.route) {
        HomeScreen(navController, headerScrollConnection = homeScrollConnection)
    }
    composable(
        Screens.Library.route,
    ) {
        LibraryScreen(navController)
    }
    composable(Screens.Search.route) {
        SearchScreen(
            navController = navController,
            onSearchClick = {
                navController.currentBackStackEntry
                    ?.savedStateHandle
                    ?.set("openSearch", true)
            },
            headerScrollConnection = searchScrollConnection,
        )
    }
    composable("local_songs") {
        LocalSongScreen(navController)
    }
    composable("history") {
        HistoryScreen(navController)
    }
    composable("stats") {
        StatsScreen(navController)
    }
    composable("hyprmix") {
        HyprMixScreen(navController)
    }
    composable("news") {
        NewsScreen(navController)
    }
    composable(
        route = "view_news/{newsId}",
        arguments =
            listOf(
                navArgument("newsId") { type = NavType.StringType },
            ),
    ) {
        ViewNewsScreen(navController)
    }
    composable(
        route = "year_in_music?year={year}",
        arguments =
            listOf(
                navArgument("year") {
                    type = NavType.IntType
                    defaultValue = -1
                },
            ),
    ) { backStackEntry ->
        val selectedYear = backStackEntry.arguments?.getInt("year")?.takeIf { it > 0 }
        YearInMusicScreen(
            navController = navController,
            initialYear = selectedYear,
        )
    }
    composable(MusicRecognitionRoute) {
        MusicRecognitionScreen(navController)
    }
    composable(Screens.MoodAndGenres.route) {
        MoodAndGenresScreen(navController)
    }
    composable("account") {
        AccountScreen(navController, scrollBehavior)
    }
    composable("new_release") {
        NewReleaseScreen(navController, scrollBehavior)
    }
    composable("charts_screen") {
        ChartsScreen(navController)
    }
    composable(
        route = "browse/{browseId}",
        arguments =
            listOf(
                navArgument("browseId") {
                    type = NavType.StringType
                },
            ),
    ) {
        BrowseScreen(
            navController,
            scrollBehavior,
            it.arguments?.getString("browseId"),
        )
    }
    composable(
        route = OnlineSearchResultRoute,
        arguments =
            listOf(
                navArgument(OnlineSearchResultArgument) {
                    type = NavType.StringType
                },
            ),
        enterTransition = {
            if (disableAnimations) {
                fadeIn(tween(0))
            } else {
                fadeIn(Motion.push())
            }
        },
        exitTransition = {
            if (disableAnimations) {
                fadeOut(tween(0))
            } else if (targetState.destination.route?.startsWith(OnlineSearchResultRoutePrefix) == true) {
                fadeOut(Motion.push())
            } else {
                fadeOut(Motion.push()) + slideOutHorizontally(Motion.push()) { -it / 2 }
            }
        },
        popEnterTransition = {
            if (disableAnimations) {
                fadeIn(tween(0))
            } else if (initialState.destination.route?.startsWith(OnlineSearchResultRoutePrefix) == true) {
                fadeIn(Motion.push())
            } else {
                fadeIn(Motion.push()) + slideInHorizontally(Motion.push()) { -it / 2 }
            }
        },
        popExitTransition = {
            if (disableAnimations) {
                fadeOut(tween(0))
            } else {
                fadeOut(Motion.push())
            }
        },
    ) {
        OnlineSearchResult(navController)
    }
    composable(
        route = "album/{albumId}",
        arguments =
            listOf(
                navArgument("albumId") {
                    type = NavType.StringType
                },
            ),
    ) {
        AlbumScreen(navController, scrollBehavior)
    }
    composable(
        route = "subsonic_album/{encodedAlbumId}",
        arguments =
            listOf(
                navArgument("encodedAlbumId") {
                    type = NavType.StringType
                },
            ),
    ) { backStackEntry ->
        SubsonicAlbumScreen(
            navController = navController,
            encodedAlbumId = backStackEntry.arguments?.getString("encodedAlbumId"),
        )
    }
    composable(
        route = "subsonic_playlist/{encodedPlaylistId}",
        arguments =
            listOf(
                navArgument("encodedPlaylistId") {
                    type = NavType.StringType
                },
            ),
    ) { backStackEntry ->
        SubsonicPlaylistScreen(
            navController = navController,
            encodedPlaylistId = backStackEntry.arguments?.getString("encodedPlaylistId"),
        )
    }
    composable(
        route = "artist/{artistId}",
        arguments =
            listOf(
                navArgument("artistId") {
                    type = NavType.StringType
                },
            ),
    ) {
        ArtistScreen(navController, scrollBehavior)
    }
    composable(
        route = "artist/{artistId}/songs",
        arguments =
            listOf(
                navArgument("artistId") {
                    type = NavType.StringType
                },
            ),
    ) {
        ArtistSongsScreen(navController, scrollBehavior)
    }
    composable(
        route = "artist/{artistId}/albums",
        arguments =
            listOf(
                navArgument("artistId") {
                    type = NavType.StringType
                },
            ),
    ) {
        ArtistAlbumsScreen(navController, scrollBehavior)
    }
    composable(
        route = "artist/{artistId}/items?browseId={browseId}&params={params}",
        arguments =
            listOf(
                navArgument("artistId") {
                    type = NavType.StringType
                },
                navArgument("browseId") {
                    type = NavType.StringType
                    nullable = true
                },
                navArgument("params") {
                    type = NavType.StringType
                    nullable = true
                },
            ),
    ) {
        ArtistItemsScreen(navController, scrollBehavior)
    }
    composable(
        route = "online_playlist/{playlistId}",
        arguments =
            listOf(
                navArgument("playlistId") {
                    type = NavType.StringType
                },
            ),
    ) {
        OnlinePlaylistScreen(navController, scrollBehavior)
    }
    composable(
        route = "local_playlist/{playlistId}",
        arguments =
            listOf(
                navArgument("playlistId") {
                    type = NavType.StringType
                },
            ),
    ) {
        LocalPlaylistScreen(navController, scrollBehavior)
    }
    composable(
        route = "spotify_playlist/{playlistId}",
        arguments =
            listOf(
                navArgument("playlistId") {
                    type = NavType.StringType
                },
            ),
    ) {
        SpotifyPlaylistScreen(navController, scrollBehavior)
    }
    composable(
        route = "auto_playlist/{playlist}",
        arguments =
            listOf(
                navArgument("playlist") {
                    type = NavType.StringType
                },
            ),
    ) {
        AutoPlaylistScreen(navController, scrollBehavior)
    }
    composable(
        route = "cache_playlist/{playlist}",
        arguments =
            listOf(
                navArgument("playlist") {
                    type = NavType.StringType
                },
            ),
    ) {
        CachePlaylistScreen(navController, scrollBehavior)
    }
    composable(
        route = "top_playlist/{top}",
        arguments =
            listOf(
                navArgument("top") {
                    type = NavType.StringType
                },
            ),
    ) {
        TopPlaylistScreen(navController, scrollBehavior)
    }
    composable(
        route = "youtube_browse/{browseId}?params={params}",
        arguments =
            listOf(
                navArgument("browseId") {
                    type = NavType.StringType
                    nullable = true
                },
                navArgument("params") {
                    type = NavType.StringType
                    nullable = true
                },
            ),
    ) {
        YouTubeBrowseScreen(navController)
    }
    composable("settings") {
        SettingsScreen(navController, latestVersionName())
    }
    composable("settings/account") {
        AccountSettings(navController, latestVersionName())
    }
    composable("settings/hidden_playlists") {
        HiddenPlaylistsScreen(navController)
    }
    composable("settings/music_intelligence") {
        MusicIntelligenceScreen(navController)
    }
    composable(
        route = "settings/appearance?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry ->
        AppearanceSettings(navController, highlight = backStackEntry.arguments?.getString("highlight"))
    }
    composable("settings/appearance/icon") {
        IconScreen(navController)
    }
    composable(
        route = "settings/appearance/aod_customized?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry ->
        AodCustomizedScreen(navController, highlight = backStackEntry.arguments?.getString("highlight"))
    }
    composable("settings/appearance/palette_picker") {
        PalettePickerScreen(navController)
    }
    composable(
        route = "settings/appearance/lyrics_animations?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry ->
        LyricsAnimationSettings(navController, highlight = backStackEntry.arguments?.getString("highlight"))
    }
    composable("settings/appearance/theme_creator") {
        ThemeCreatorScreen(navController)
    }
    composable(
        route = "settings/content?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> ContentSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/lyrics?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> LyricsSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/internet?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> InternetSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/player?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> PlayerSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/player/chiper?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry ->
        ChiperSettings(navController, highlight = backStackEntry.arguments?.getString("highlight"))
    }
    composable(
        route = "settings/watch-player?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> WatchPlayerSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/storage?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> StorageSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/privacy?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> PrivacySettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/backup_restore?highlight={highlight}&amazon_url={amazon_url}",
        arguments = listOf(
            navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null },
            navArgument("amazon_url") { type = NavType.StringType; nullable = true; defaultValue = null },
        ),
    ) { backStackEntry ->
        BackupAndRestore(
            navController = navController,
            highlight = backStackEntry.arguments?.getString("highlight"),
            amazonUrl = backStackEntry.arguments?.getString("amazon_url"),
        )
    }
    composable(
        route = "settings/discord?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> DiscordSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/integration?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> IntegrationScreen(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable(
        route = "settings/ai_integration?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> AiIntegrationSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable("settings/music_together") {
        MusicTogetherScreen(navController)
    }
    composable(
        route = "settings/lastfm?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry ->
        LastFMSettings(navController, highlight = backStackEntry.arguments?.getString("highlight"))
    }
    composable(
        route = "settings/subsonic?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry ->
        SubsonicSettings(navController, highlight = backStackEntry.arguments?.getString("highlight"))
    }
    composable(
        route = "settings/discord/experimental?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry ->
        moe.rukamori.archivetune.ui.screens.settings
            .DiscordExperimental(navController, highlight = backStackEntry.arguments?.getString("highlight"))
    }
    composable(
        route = "settings/misc?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry -> DebugSettings(navController, highlight = backStackEntry.arguments?.getString("highlight")) }
    composable("settings/logcat") {
        LogcatScreen(navController)
    }
    if (BuildConfig.UPDATER_AVAILABLE) {
        composable("settings/update") {
            UpdateScreen(navController, onUpToDate = onClearUpdateBadge)
        }
    }
    composable(
        route = "settings/changelog?channel={channel}",
        arguments =
            listOf(
                navArgument("channel") {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        val channelName = backStackEntry.arguments?.getString("channel")
        val channel = UpdateChannel.fromStoredName(channelName, defaultUpdateChannel)
        ChangelogScreen(navController, channel = channel)
    }
    composable("settings/about") {
        AboutScreen(navController)
    }
    composable(
        route = "settings/po_token?highlight={highlight}",
        arguments = listOf(navArgument("highlight") { type = NavType.StringType; nullable = true; defaultValue = null }),
    ) { backStackEntry ->
        PoTokenScreen(navController, highlight = backStackEntry.arguments?.getString("highlight"))
    }
    composable("customize_background") {
        CustomizeBackground(navController)
    }
    composable(
        route = "$LOGIN_ROUTE?$LOGIN_URL_ARGUMENT={$LOGIN_URL_ARGUMENT}",
        arguments =
            listOf(
                navArgument(LOGIN_URL_ARGUMENT) {
                    type = NavType.StringType
                    nullable = true
                    defaultValue = null
                },
            ),
    ) { backStackEntry ->
        LoginScreen(
            navController,
            startUrl = backStackEntry.arguments?.getString(LOGIN_URL_ARGUMENT)?.let(Uri::decode),
        )
    }
}
