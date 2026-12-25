package io.github.testertanim.pulsewave.ui

import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.ui.about.AboutScreen
import io.github.testertanim.pulsewave.ui.common.MainActions
import io.github.testertanim.pulsewave.ui.detail.CollectionActions
import io.github.testertanim.pulsewave.ui.detail.CollectionScreen
import io.github.testertanim.pulsewave.ui.detail.CollectionViewModel
import io.github.testertanim.pulsewave.ui.folders.FoldersRoute
import io.github.testertanim.pulsewave.ui.home.HomeScreen
import io.github.testertanim.pulsewave.ui.home.HomeViewModel
import io.github.testertanim.pulsewave.ui.library.Access
import io.github.testertanim.pulsewave.ui.library.BrowseViewModel
import io.github.testertanim.pulsewave.ui.library.GateActions
import io.github.testertanim.pulsewave.ui.library.LibraryActions
import io.github.testertanim.pulsewave.ui.library.LibraryScreen
import io.github.testertanim.pulsewave.ui.library.LibraryState
import io.github.testertanim.pulsewave.ui.library.LibraryViewModel
import io.github.testertanim.pulsewave.ui.library.rememberMusicAccess
import io.github.testertanim.pulsewave.ui.player.NowPlayingScreen
import io.github.testertanim.pulsewave.ui.search.SearchActions
import io.github.testertanim.pulsewave.ui.search.SearchScreen
import io.github.testertanim.pulsewave.ui.search.SearchViewModel

/** Every screen of the app, and the ways between them. */
@Composable
fun PulseWaveNavigation(player: PlayerController) {
    val navigation = rememberNavController()
    val snackbar = remember { SnackbarHostState() }
    // One for the whole app: it looks for new music each time the app comes to the front.
    val library: LibraryViewModel = hiltViewModel()
    val state by library.state.collectAsStateWithLifecycle()
    val music = rememberMusicAccess(onAvailable = library::load)
    val playerState by player.state.collectAsStateWithLifecycle()
    ReportPlaybackProblems(player, snackbar)
    ReportScanFailure(state, snackbar)

    val entry by navigation.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: Routes.HOME
    // A page opened from a tab keeps that tab marked.
    var lastTab by rememberSaveable { mutableStateOf(MainTab.Home) }
    val tab = MainTab.entries.find { it.route == route } ?: lastTab
    SideEffect { lastTab = tab }

    fun open(to: String) = navigation.navigate(to) { launchSingleTop = true }
    val openNowPlaying = { open(Routes.NOW_PLAYING) }
    val openFolders = { open(Routes.FOLDERS) }
    val openAlbum = { id: String -> open(Routes.album(id)) }
    val openArtist = { id: String -> open(Routes.artist(id)) }
    val openGenre = { name: String -> open(Routes.genre(name)) }

    val gate = GateActions(
        allowAccess = music.request,
        openSettings = music.openSettings,
        retry = library::load,
        chooseFolders = openFolders,
    )
    val currentSong = playerState.current?.id

    MainShell(
        framed = route in Routes.browsing,
        // Nothing to move between until there is a library.
        showTabs = music.access == Access.Granted &&
            (state is LibraryState.Ready || state is LibraryState.Loading),
        tab = tab,
        onSelectTab = { chosen ->
            navigation.select(chosen, isCurrent = chosen == tab)
            lastTab = chosen
        },
        playerState = playerState,
        player = MiniPlayerActions(player::togglePlayPause, player::next, openNowPlaying),
        snackbar = snackbar,
    ) { padding ->
        val buttons: @Composable () -> Unit = {
            MainActions(onOpenFolders = openFolders, onOpenAbout = { open(Routes.ABOUT) })
        }
        NavHost(
            navigation,
            startDestination = Routes.HOME,
            modifier = Modifier
                .padding(padding)
                .consumeWindowInsets(padding),
        ) {
            composable(Routes.HOME) {
                val home: HomeViewModel = hiltViewModel()
                val sections by home.sections.collectAsStateWithLifecycle()
                HomeScreen(
                    access = music.access,
                    state = state,
                    sections = sections,
                    currentSong = currentSong,
                    onPlay = player::play,
                    onRetry = home::retry,
                    gate = gate,
                    buttons = { buttons() },
                )
            }
            composable(Routes.LIBRARY) {
                val browse: BrowseViewModel = hiltViewModel()
                val albums by browse.albums.collectAsStateWithLifecycle()
                val artists by browse.artists.collectAsStateWithLifecycle()
                val genres by browse.genres.collectAsStateWithLifecycle()
                val sorting by browse.sorting.collectAsStateWithLifecycle()
                val failed = stringResource(R.string.sort_save_failed)
                LaunchedEffect(browse) {
                    browse.saveFailed.collect { snackbar.showSnackbar(failed) }
                }
                LibraryScreen(
                    access = music.access,
                    state = state,
                    albums = albums,
                    artists = artists,
                    genres = genres,
                    sorting = sorting,
                    currentSong = currentSong,
                    actions = LibraryActions(
                        play = player::play,
                        openAlbum = openAlbum,
                        openArtist = openArtist,
                        openGenre = openGenre,
                        sort = browse::sort,
                        retryList = browse::retry,
                        gate = gate,
                    ),
                    buttons = { buttons() },
                )
            }
            composable(Routes.SEARCH) {
                val search: SearchViewModel = hiltViewModel()
                val results by search.results.collectAsStateWithLifecycle()
                SearchScreen(
                    access = music.access,
                    state = state,
                    results = results,
                    currentSong = currentSong,
                    actions = SearchActions(
                        search = search::search,
                        play = player::play,
                        openAlbum = openAlbum,
                        openArtist = openArtist,
                        retry = search::retry,
                        gate = gate,
                    ),
                )
            }
            listOf(Routes.ALBUM, Routes.ARTIST, Routes.GENRE).forEach { pattern ->
                composable(pattern) {
                    val collection: CollectionViewModel = hiltViewModel()
                    val page by collection.page.collectAsStateWithLifecycle()
                    CollectionScreen(
                        page = page,
                        currentSong = currentSong,
                        actions = CollectionActions(
                            play = player::play,
                            openAlbum = openAlbum,
                            back = { navigation.navigateUp() },
                            retry = collection::retry,
                        ),
                    )
                }
            }
            composable(Routes.NOW_PLAYING) {
                NowPlayingScreen(player, snackbar, onBack = { navigation.navigateUp() })
            }
            composable(Routes.FOLDERS) {
                FoldersRoute(hiltViewModel(), snackbar, onBack = { navigation.navigateUp() })
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = { navigation.navigateUp() })
            }
        }
    }
}

/**
 * Goes to a tab, keeping what was open in the others. Choosing the tab you are already in
 * goes back to its first screen.
 */
private fun NavHostController.select(tab: MainTab, isCurrent: Boolean) {
    if (isCurrent) {
        popBackStack(tab.route, inclusive = false)
        return
    }
    navigate(tab.route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

@Composable
private fun ReportScanFailure(state: LibraryState, snackbar: SnackbarHostState) {
    if ((state as? LibraryState.Ready)?.scanFailed != true) return
    val message = stringResource(R.string.library_scan_failed)
    LaunchedEffect(message) { snackbar.showSnackbar(message) }
}

@Composable
private fun ReportPlaybackProblems(player: PlayerController, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    LaunchedEffect(player, lifecycleOwner) {
        lifecycleOwner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            player.problems.collect { problem ->
                val message = when (problem) {
                    is PlaybackProblem.Skipped ->
                        context.getString(R.string.problem_skipped, problem.title)
                    is PlaybackProblem.Stopped ->
                        context.getString(R.string.problem_stopped, problem.title)
                    PlaybackProblem.NotConnected -> context.getString(R.string.problem_no_player)
                }
                snackbar.showSnackbar(message)
            }
        }
    }
}
