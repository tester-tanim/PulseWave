package io.github.testertanim.pulsewave.ui

import android.util.Log
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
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
import io.github.testertanim.pulsewave.BuildConfig
import io.github.testertanim.pulsewave.R
import io.github.testertanim.pulsewave.core.model.SongId
import io.github.testertanim.pulsewave.playback.PlaybackProblem
import io.github.testertanim.pulsewave.playback.PlayerController
import io.github.testertanim.pulsewave.ui.about.AboutScreen
import io.github.testertanim.pulsewave.ui.common.ActionMessage
import io.github.testertanim.pulsewave.ui.common.ActionsViewModel
import io.github.testertanim.pulsewave.ui.common.MainActions
import io.github.testertanim.pulsewave.ui.common.MenuTarget
import io.github.testertanim.pulsewave.ui.common.NameDialog
import io.github.testertanim.pulsewave.ui.common.PlaylistPicker
import io.github.testertanim.pulsewave.ui.common.SongSheet
import io.github.testertanim.pulsewave.ui.common.SongSheetActions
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
import io.github.testertanim.pulsewave.ui.lyrics.LyricsActions
import io.github.testertanim.pulsewave.ui.lyrics.LyricsScreen
import io.github.testertanim.pulsewave.ui.lyrics.LyricsSearchScreen
import io.github.testertanim.pulsewave.ui.lyrics.LyricsSearchViewModel
import io.github.testertanim.pulsewave.ui.lyrics.LyricsViewModel
import io.github.testertanim.pulsewave.ui.player.NowPlayingActions
import io.github.testertanim.pulsewave.ui.player.NowPlayingLookViewModel
import io.github.testertanim.pulsewave.ui.player.NowPlayingScreen
import io.github.testertanim.pulsewave.ui.playlist.PlaylistActions
import io.github.testertanim.pulsewave.ui.playlist.PlaylistScreen
import io.github.testertanim.pulsewave.ui.playlist.PlaylistViewModel
import io.github.testertanim.pulsewave.ui.queue.QueueActions
import io.github.testertanim.pulsewave.ui.queue.QueueScreen
import io.github.testertanim.pulsewave.ui.search.SearchActions
import io.github.testertanim.pulsewave.ui.search.SearchScreen
import io.github.testertanim.pulsewave.ui.search.SearchViewModel
import io.github.testertanim.pulsewave.ui.services.JellyfinScreen
import io.github.testertanim.pulsewave.ui.services.JellyfinViewModel
import io.github.testertanim.pulsewave.ui.services.LastFmScreen
import io.github.testertanim.pulsewave.ui.services.LastFmViewModel
import io.github.testertanim.pulsewave.ui.settings.BackupScreen
import io.github.testertanim.pulsewave.ui.settings.BackupViewModel
import io.github.testertanim.pulsewave.ui.settings.BatteryScreen
import io.github.testertanim.pulsewave.ui.settings.CrashScreen
import io.github.testertanim.pulsewave.ui.settings.CrashViewModel
import io.github.testertanim.pulsewave.ui.settings.SettingsActions
import io.github.testertanim.pulsewave.ui.settings.SettingsScreen
import io.github.testertanim.pulsewave.ui.settings.SettingsViewModel
import io.github.testertanim.pulsewave.ui.settings.SoundScreen
import io.github.testertanim.pulsewave.ui.settings.SoundViewModel
import io.github.testertanim.pulsewave.ui.settings.UpdateScreen
import io.github.testertanim.pulsewave.ui.settings.UpdateViewModel
import io.github.testertanim.pulsewave.ui.tags.TagsRoute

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
    // Songs can be added to lists from every screen, so their menus live here.
    val actions: ActionsViewModel = hiltViewModel()
    val playlists by actions.playlists.collectAsStateWithLifecycle()
    val favourites by actions.favourites.collectAsStateWithLifecycle()
    ReportActions(actions, snackbar)
    // One for the whole app, so that a download goes on while other screens are open.
    val updates: UpdateViewModel = hiltViewModel()
    val update by updates.state.collectAsStateWithLifecycle()
    var menu by remember { mutableStateOf<MenuTarget?>(null) }
    // The songs waiting for a playlist to be chosen, or named.
    var picking by remember { mutableStateOf<List<SongId>?>(null) }
    var naming by remember { mutableStateOf<List<SongId>?>(null) }
    val more = { target: MenuTarget -> menu = target }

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
    val back: () -> Unit = { navigation.navigateUp() }
    AnnounceUpdate(updates, snackbar, onView = { open(Routes.UPDATE) })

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
            MainActions(onOpenFolders = openFolders, onOpenSettings = { open(Routes.SETTINGS) })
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
                    playlists = playlists,
                    favouriteCount = favourites.size,
                    currentSong = currentSong,
                    actions = LibraryActions(
                        play = player::play,
                        openAlbum = openAlbum,
                        openArtist = openArtist,
                        openGenre = openGenre,
                        sort = browse::sort,
                        retryList = browse::retry,
                        gate = gate,
                        more = more,
                        openPlaylist = { open(Routes.playlist(it)) },
                        openFavourites = { open(Routes.FAVOURITES) },
                        createPlaylist = { actions.create(it) },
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
                        more = more,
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
                            back = back,
                            retry = collection::retry,
                            more = more,
                        ),
                    )
                }
            }
            listOf(Routes.PLAYLIST, Routes.FAVOURITES).forEach { pattern ->
                composable(pattern) {
                    val playlist: PlaylistViewModel = hiltViewModel()
                    val page by playlist.page.collectAsStateWithLifecycle()
                    PlaylistScreen(
                        page = page,
                        currentSong = currentSong,
                        actions = PlaylistActions(
                            play = player::play,
                            more = more,
                            rename = actions::rename,
                            delete = actions::delete,
                            reorder = actions::reorder,
                            back = back,
                            retry = playlist::retry,
                        ),
                    )
                }
            }
            composable(Routes.NOW_PLAYING) {
                val looks: NowPlayingLookViewModel = hiltViewModel()
                val look by looks.look.collectAsStateWithLifecycle()
                val failed = stringResource(R.string.message_save_failed)
                LaunchedEffect(looks) {
                    looks.saveFailed.collect { snackbar.showSnackbar(failed) }
                }
                NowPlayingScreen(
                    player,
                    snackbar,
                    favourites,
                    NowPlayingActions(
                        back = back,
                        openQueue = { open(Routes.QUEUE) },
                        setFavourite = actions::setFavourite,
                        addToPlaylist = { picking = listOf(it) },
                        openLyrics = { open(Routes.LYRICS) },
                    ),
                    look = look ?: return@composable,
                    onChangeLook = looks::set,
                )
            }
            composable(Routes.LYRICS) {
                val lyrics: LyricsViewModel = hiltViewModel()
                val page by lyrics.page.collectAsStateWithLifecycle()
                val style by lyrics.style.collectAsStateWithLifecycle()
                val failed = stringResource(R.string.message_save_failed)
                LaunchedEffect(lyrics) {
                    lyrics.saveFailed.collect { snackbar.showSnackbar(failed) }
                }
                LyricsScreen(
                    page = page,
                    style = style,
                    state = playerState,
                    positionMs = { player.positionMs },
                    snackbar = snackbar,
                    actions = LyricsActions(
                        back = back,
                        retry = lyrics::retry,
                        seekTo = player::seekTo,
                        togglePlayPause = player::togglePlayPause,
                        next = player::next,
                        openNowPlaying = back,
                        findOnline = { open(Routes.lyricsSearch(it)) },
                        setStyle = lyrics::setStyle,
                        setOffset = lyrics::setOffset,
                        removeSaved = lyrics::removeSaved,
                    ),
                )
            }
            composable(Routes.LYRICS_SEARCH) {
                val search: LyricsSearchViewModel = hiltViewModel()
                val query by search.query.collectAsStateWithLifecycle()
                val stage by search.stage.collectAsStateWithLifecycle()
                val failed = stringResource(R.string.message_save_failed)
                LaunchedEffect(search) {
                    search.chosen.collect { saved ->
                        if (saved) back() else snackbar.showSnackbar(failed)
                    }
                }
                LyricsSearchScreen(
                    query = query,
                    stage = stage,
                    snackbar = snackbar,
                    onEdit = search::edit,
                    onSearch = search::search,
                    onChoose = search::choose,
                    onBack = back,
                )
            }
            composable(Routes.QUEUE) {
                val queue by player.queue.collectAsStateWithLifecycle()
                QueueScreen(
                    queue = queue,
                    currentKey = playerState.current?.queueKey,
                    actions = QueueActions(
                        play = player::playFromQueue,
                        move = player::moveInQueue,
                        remove = player::removeFromQueue,
                        back = back,
                    ),
                )
            }
            composable(Routes.FOLDERS) {
                FoldersRoute(hiltViewModel(), snackbar, onBack = { navigation.navigateUp() })
            }
            composable(Routes.ABOUT) {
                AboutScreen(onBack = back)
            }
            composable(Routes.SETTINGS) {
                val settings: SettingsViewModel = hiltViewModel()
                val appearance by settings.appearance.collectAsStateWithLifecycle()
                val checkForUpdates by settings.checkForUpdates.collectAsStateWithLifecycle()
                val onlineLyrics by settings.onlineLyrics.collectAsStateWithLifecycle()
                val androidAuto by settings.androidAuto.collectAsStateWithLifecycle()
                val failed = stringResource(R.string.message_save_failed)
                LaunchedEffect(settings) {
                    settings.saveFailed.collect { snackbar.showSnackbar(failed) }
                }
                SettingsScreen(
                    appearance = appearance,
                    checkForUpdates = checkForUpdates,
                    onlineLyrics = onlineLyrics,
                    androidAuto = androidAuto,
                    snackbar = snackbar,
                    actions = SettingsActions(
                        back = back,
                        setTheme = settings::setTheme,
                        setWallpaperColours = settings::setWallpaperColours,
                        setCheckForUpdates = settings::setCheckForUpdates,
                        setOnlineLyrics = settings::setOnlineLyrics,
                        setAndroidAuto = settings::setAndroidAuto,
                        openJellyfin = { open(Routes.JELLYFIN) },
                        openLastFm = { open(Routes.LASTFM) }.takeIf { settings.offersLastFm },
                        openFolders = openFolders,
                        openSound = { open(Routes.SOUND) },
                        openBackup = { open(Routes.BACKUP) },
                        openBattery = { open(Routes.BATTERY) },
                        openUpdate = { open(Routes.UPDATE) },
                        openCrashes = { open(Routes.CRASHES) },
                        openAbout = { open(Routes.ABOUT) },
                    ),
                )
            }
            composable(Routes.JELLYFIN) {
                val jellyfin: JellyfinViewModel = hiltViewModel()
                val page by jellyfin.page.collectAsStateWithLifecycle()
                JellyfinScreen(
                    page = page,
                    onSignIn = jellyfin::signIn,
                    onSignOut = jellyfin::signOut,
                    onUpdate = jellyfin::update,
                    onBack = back,
                )
            }
            composable(Routes.LASTFM) {
                val lastFm: LastFmViewModel = hiltViewModel()
                val status by lastFm.status.collectAsStateWithLifecycle()
                val browser = LocalUriHandler.current
                val failed = stringResource(R.string.message_save_failed)
                val noBrowser = stringResource(R.string.lastfm_no_browser)
                LaunchedEffect(lastFm) {
                    lastFm.saveFailed.collect { snackbar.showSnackbar(failed) }
                }
                LaunchedEffect(lastFm) {
                    lastFm.open.collect { page ->
                        try {
                            browser.openUri(page)
                        } catch (error: IllegalArgumentException) {
                            Log.w("PulseWave", "No browser to sign in with", error)
                            snackbar.showSnackbar(noBrowser)
                        }
                    }
                }
                LastFmScreen(
                    status = status,
                    snackbar = snackbar,
                    onConnect = lastFm::connect,
                    onDisconnect = lastFm::disconnect,
                    onBack = back,
                )
            }
            composable(Routes.SOUND) {
                val sound: SoundViewModel = hiltViewModel()
                val choices by sound.sound.collectAsStateWithLifecycle()
                val failed = stringResource(R.string.message_save_failed)
                LaunchedEffect(sound) {
                    sound.saveFailed.collect { snackbar.showSnackbar(failed) }
                }
                SoundScreen(choices, snackbar, onChange = sound::change, onBack = back)
            }
            composable(Routes.BACKUP) {
                val backup: BackupViewModel = hiltViewModel()
                val stage by backup.stage.collectAsStateWithLifecycle()
                BackupScreen(
                    stage = stage,
                    snackbar = snackbar,
                    onSave = backup::save,
                    onRestore = backup::restore,
                    onBack = back,
                )
            }
            composable(Routes.TAGS) {
                TagsRoute(hiltViewModel(), snackbar, onBack = back)
            }
            composable(Routes.BATTERY) {
                BatteryScreen(onBack = back, snackbar = snackbar)
            }
            composable(Routes.UPDATE) {
                UpdateScreen(
                    state = update,
                    currentVersion = BuildConfig.VERSION_NAME,
                    snackbar = snackbar,
                    onBack = back,
                    onCheck = updates::check,
                    onDownload = updates::download,
                )
            }
            composable(Routes.CRASHES) {
                val crashes: CrashViewModel = hiltViewModel()
                val reports by crashes.reports.collectAsStateWithLifecycle()
                CrashScreen(
                    reports = reports,
                    snackbar = snackbar,
                    onBack = back,
                    onRetry = crashes::load,
                    onClear = crashes::clear,
                )
            }
        }
    }

    menu?.let { target ->
        SongSheet(
            target = target,
            favourites = favourites,
            actions = SongSheetActions(
                playNext = actions::playNext,
                addToQueue = actions::addToQueue,
                addToPlaylist = { picking = it },
                setFavourite = actions::setFavourite,
                removeFromPlaylist = actions::remove,
                editTags = { open(Routes.tags(it)) },
            ),
            onDismiss = { menu = null },
        )
    }
    picking?.let { songs ->
        PlaylistPicker(
            playlists = playlists,
            onPick = {
                actions.addTo(it, songs)
                picking = null
            },
            onNew = {
                naming = songs
                picking = null
            },
            onDismiss = { picking = null },
        )
    }
    naming?.let { songs ->
        NameDialog(
            title = stringResource(R.string.new_playlist),
            confirm = stringResource(R.string.create),
            onConfirm = {
                actions.create(it, songs)
                naming = null
            },
            onDismiss = { naming = null },
        )
    }
}

/** Says once that the app has found a newer version of itself. */
@Composable
private fun AnnounceUpdate(updates: UpdateViewModel, snackbar: SnackbarHostState, onView: () -> Unit) {
    val context = LocalContext.current
    val view by rememberUpdatedState(onView)
    LaunchedEffect(updates) {
        updates.found.collect { version ->
            val result = snackbar.showSnackbar(
                message = context.getString(R.string.update_available, version.toString()),
                actionLabel = context.getString(R.string.update_view),
                duration = SnackbarDuration.Long,
            )
            if (result == SnackbarResult.ActionPerformed) view()
        }
    }
}

@Composable
private fun ReportActions(actions: ActionsViewModel, snackbar: SnackbarHostState) {
    val context = LocalContext.current
    LaunchedEffect(actions) {
        actions.messages.collect { message ->
            val text = when (message) {
                ActionMessage.PlayingNext -> context.getString(R.string.message_playing_next)
                ActionMessage.AddedToQueue -> context.getString(R.string.message_added_to_queue)
                is ActionMessage.AddedTo ->
                    context.getString(R.string.message_added_to, message.playlist)
                is ActionMessage.AlreadyIn ->
                    context.getString(R.string.message_already_in, message.playlist)
                ActionMessage.SaveFailed -> context.getString(R.string.message_save_failed)
            }
            snackbar.showSnackbar(text)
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
