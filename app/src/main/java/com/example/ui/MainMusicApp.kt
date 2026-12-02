package com.example.ui

import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LibraryMusic
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LibraryMusic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.ui.components.AddToPlaylistDialog
import com.example.ui.components.DeveloperSupportDialog
import com.example.ui.components.EqualizerDialog
import com.example.ui.components.ExitConfirmDialog
import com.example.ui.components.MiniPlayer
import com.example.ui.components.NowPlayingDialog
import com.example.ui.components.QualitySelectorDialog
import com.example.ui.screens.AiDjScreen
import com.example.ui.screens.CreatePlaylistDialog
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.JoinCollabDialog
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.PlaylistDetailScreen
import com.example.ui.screens.SearchScreen
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.viewmodel.MusicViewModel

import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.outlined.Person
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.UserProfile
import com.example.ui.screens.ProfileScreen
import com.example.viewmodel.ProfileViewModel
import com.example.viewmodel.UiState
import com.google.firebase.auth.FirebaseUser

data class BottomNavItem(
    val title: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@Composable
fun MainMusicApp(
    viewModel: MusicViewModel,
    profileViewModel: ProfileViewModel,
    currentUser: FirebaseUser,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val profileUiState by profileViewModel.profileState.collectAsStateWithLifecycle()
    val syncedProfile = (profileUiState as? UiState.Success<UserProfile?>)?.data
    val activeUserName = syncedProfile?.displayName?.takeIf { it.isNotBlank() }
        ?: currentUser.displayName
        ?: currentUser.email?.substringBefore("@")
    val activeUserPhotoUrl = syncedProfile?.photoUrl?.takeIf { it.isNotBlank() }
        ?: currentUser.photoUrl?.toString()

    var selectedNavIndex by remember { mutableIntStateOf(0) }
    var showExitConfirmDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Intelligent Back Navigation & Exit Confirmation
    BackHandler(enabled = true) {
        when {
            state.isNowPlayingSheetExpanded -> {
                viewModel.setNowPlayingExpanded(false)
            }
            state.selectedPlaylist != null -> {
                viewModel.closePlaylistDetail()
            }
            state.showCreatePlaylistDialog -> {
                viewModel.setShowCreatePlaylistDialog(false)
            }
            state.showJoinCollabDialog -> {
                viewModel.setShowJoinCollabDialog(false)
            }
            state.showQualitySelectorDialog -> {
                viewModel.setShowQualitySelector(false)
            }
            state.showEqualizerDialog -> {
                viewModel.setShowEqualizerDialog(false)
            }
            state.showDeveloperSupportDialog -> {
                viewModel.setShowDeveloperSupport(false)
            }
            state.showAddToPlaylistDialogForTrack != null -> {
                viewModel.setShowAddToPlaylistDialog(null)
            }
            selectedNavIndex != 0 -> {
                selectedNavIndex = 0
            }
            else -> {
                // At root Home screen -> Prompt exit confirmation dialog with "Iya" & "Tidak"
                showExitConfirmDialog = true
            }
        }
    }

    val navItems = listOf(
        BottomNavItem("Beranda", Icons.Filled.Home, Icons.Outlined.Home),
        BottomNavItem("Cari", Icons.Filled.Search, Icons.Outlined.Search),
        BottomNavItem("AI DJ", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome),
        BottomNavItem("Koleksi", Icons.Filled.LibraryMusic, Icons.Outlined.LibraryMusic),
        BottomNavItem("Profil", Icons.Filled.Person, Icons.Outlined.Person)
    )

    LaunchedEffect(state.snackbarMessage) {
        state.snackbarMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearSnackbar()
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets.statusBars,
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(ObsidianBlack)
                    .navigationBarsPadding()
            ) {
                // Persistent Floating MiniPlayer (Spotify Style)
                if (state.currentTrack != null) {
                    MiniPlayer(
                        track = state.currentTrack,
                        isPlaying = state.isPlaying,
                        currentPositionMs = state.currentPositionMs,
                        durationMs = state.durationMs,
                        quality = state.audioQuality,
                        onExpandClick = { viewModel.setNowPlayingExpanded(true) },
                        onPlayPauseClick = { viewModel.togglePlayPause() },
                        onNextClick = { viewModel.nextTrack() },
                        onFavoriteClick = { state.currentTrack?.let { viewModel.toggleFavorite(it) } }
                    )
                }

                // Spotify Bottom Navigation Bar
                NavigationBar(
                    containerColor = SurfaceElevated.copy(alpha = 0.96f),
                    tonalElevation = 8.dp,
                    windowInsets = WindowInsets(0, 0, 0, 0),
                    modifier = Modifier.height(64.dp)
                ) {
                    navItems.forEachIndexed { index, item ->
                        val isSelected = selectedNavIndex == index && state.selectedPlaylist == null
                        NavigationBarItem(
                            selected = isSelected,
                            onClick = {
                                viewModel.closePlaylistDetail()
                                selectedNavIndex = index
                            },
                            icon = {
                                Icon(
                                    imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                                    contentDescription = item.title,
                                    tint = if (isSelected) SpotifyGreen else TextMuted
                                )
                            },
                            label = {
                                Text(
                                    text = item.title,
                                    color = if (isSelected) SpotifyGreen else TextMuted,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    fontSize = 10.sp
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                indicatorColor = Color.Transparent
                            )
                        )
                    }
                }
            }
        },
        containerColor = ObsidianBlack,
        modifier = modifier.fillMaxSize()
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            if (state.selectedPlaylist != null) {
                // Active Playlist Detail View
                PlaylistDetailScreen(
                    playlist = state.selectedPlaylist!!,
                    tracks = state.selectedPlaylistTracks,
                    collaborators = state.selectedPlaylistCollaborators,
                    collabEvents = state.selectedPlaylistEvents,
                    currentTrack = state.currentTrack,
                    isPlaying = state.isPlaying,
                    onBackClick = { viewModel.closePlaylistDetail() },
                    onTrackClick = { track ->
                        viewModel.playTrack(track, fromQueue = state.selectedPlaylistTracks)
                    },
                    onPlayAllClick = {
                        if (state.selectedPlaylistTracks.isNotEmpty()) {
                            viewModel.playTrack(state.selectedPlaylistTracks.first(), fromQueue = state.selectedPlaylistTracks)
                        }
                    },
                    onShuffleAllClick = {
                        if (state.selectedPlaylistTracks.isNotEmpty()) {
                            viewModel.shuffleAll(state.selectedPlaylistTracks)
                        }
                    },
                    onToggleFavorite = { track -> viewModel.toggleFavorite(track) },
                    onToggleDownload = { track -> viewModel.toggleTrackDownload(track) },
                    onDownloadPlaylist = { viewModel.downloadEntirePlaylist(state.selectedPlaylist!!.id) },
                    onUpvoteTrack = { track -> viewModel.upvoteTrackInPlaylist(state.selectedPlaylist!!.id, track.id) },
                    onRemoveTrack = { track -> viewModel.removeTrackFromPlaylist(state.selectedPlaylist!!.id, track.id) },
                    onSimulateCollab = { viewModel.simulateCollabActivity(state.selectedPlaylist!!.id) },
                    onUpdateCoverUri = { uri -> viewModel.updatePlaylistCoverImage(state.selectedPlaylist!!.id, uri) }
                )
            } else {
                when (selectedNavIndex) {
                    0 -> HomeScreen(
                        tracks = state.tracks,
                        playlists = state.playlists,
                        collaborativePlaylists = state.collaborativePlaylists,
                        currentTrack = state.currentTrack,
                        isPlaying = state.isPlaying,
                        audioQuality = state.audioQuality,
                        isOfflineOnly = state.isOfflineModeOnly,
                        selectedGenre = state.selectedGenre,
                        onTrackClick = { track -> viewModel.playTrack(track) },
                        onPlaylistClick = { playlist -> viewModel.openPlaylistDetail(playlist) },
                        onOpenAiDj = { selectedNavIndex = 2 },
                        onToggleFavorite = { track -> viewModel.toggleFavorite(track) },
                        onToggleDownload = { track -> viewModel.toggleTrackDownload(track) },
                        onOptionsClick = { track -> viewModel.setShowAddToPlaylistDialog(track) },
                        onToggleOfflineMode = { viewModel.toggleOfflineModeOnly() },
                        onSelectGenre = { genre -> viewModel.setSelectedGenre(genre) },
                        onOpenQualitySelector = { viewModel.setShowQualitySelector(true) },
                        onOpenEqualizer = { viewModel.setShowEqualizerDialog(true) },
                        onShuffleAllClick = { viewModel.shuffleAll(state.tracks) },
                        onOpenDeveloperSupport = { viewModel.setShowDeveloperSupport(true) },
                        onOpenExitDialog = { showExitConfirmDialog = true },
                        userPhotoUrl = activeUserPhotoUrl,
                        userName = activeUserName,
                        onOpenProfile = { selectedNavIndex = 4 },
                        onOpenSearch = { selectedNavIndex = 1 }
                    )

                    1 -> SearchScreen(
                        searchQuery = state.searchQuery,
                        searchResults = state.searchResults,
                        allTracks = state.tracks,
                        currentTrack = state.currentTrack,
                        isPlaying = state.isPlaying,
                        isSearchingOnline = state.isSearchingOnline,
                        searchFilter = state.searchFilter,
                        searchSuggestions = state.searchSuggestions,
                        recentSearches = state.recentSearches,
                        searchErrorMessage = state.searchErrorMessage,
                        onSearchQueryChanged = { q -> viewModel.onSearchQueryChanged(q) },
                        onSubmitSearch = { q -> viewModel.submitSearch(q) },
                        onSearchFilterChanged = { filter -> viewModel.onSearchFilterChanged(filter) },
                        onRemoveRecentSearch = { q -> viewModel.removeRecentSearch(q) },
                        onClearRecentSearches = { viewModel.clearRecentSearches() },
                        onTrackClick = { track -> viewModel.playTrack(track, fromQueue = if (state.searchResults.isNotEmpty()) state.searchResults else state.tracks) },
                        onFavoriteClick = { track -> viewModel.toggleFavorite(track) },
                        onDownloadClick = { track -> viewModel.toggleTrackDownload(track) },
                        onOptionsClick = { track -> viewModel.setShowAddToPlaylistDialog(track) },
                        onShuffleResultsClick = {
                            val pool = if (state.searchResults.isNotEmpty()) state.searchResults else state.tracks
                            viewModel.shuffleAll(pool)
                        }
                    )

                    2 -> AiDjScreen(
                        isGenerating = state.isAiDjGenerating,
                        djResult = state.aiDjResult,
                        selectedMood = state.selectedAiMood,
                        customPrompt = state.aiCustomPrompt,
                        onMoodSelected = { mood -> viewModel.setAiMood(mood) },
                        onCustomPromptChanged = { prompt -> viewModel.setAiCustomPrompt(prompt) },
                        onGenerateClicked = { viewModel.generateAiDjRecommendations() },
                        onSaveToPlaylist = { viewModel.saveAiRecommendationsToPlaylist() },
                        onPlayRecommendation = { rec -> viewModel.playAiRecommendation(rec) },
                        errorMessage = state.aiDjErrorMessage
                    )

                    3 -> LibraryScreen(
                        playlists = state.playlists,
                        collaborativePlaylists = state.collaborativePlaylists,
                        favoriteTracks = state.favoriteTracks,
                        downloadedTracks = state.downloadedTracks,
                        isOfflineOnly = state.isOfflineModeOnly,
                        onPlaylistClick = { playlist -> viewModel.openPlaylistDetail(playlist) },
                        onCreatePlaylistClick = { viewModel.setShowCreatePlaylistDialog(true) },
                        onJoinCollabClick = { viewModel.setShowJoinCollabDialog(true) },
                        onOpenFavoritesClick = {
                            if (state.favoriteTracks.isNotEmpty()) {
                                viewModel.playTrack(state.favoriteTracks.first(), fromQueue = state.favoriteTracks)
                            }
                        },
                        onOpenDownloadsClick = {
                            if (state.downloadedTracks.isNotEmpty()) {
                                viewModel.playTrack(state.downloadedTracks.first(), fromQueue = state.downloadedTracks)
                            }
                        },
                        onToggleOfflineMode = { viewModel.toggleOfflineModeOnly() },
                        onShuffleFavoritesClick = {
                            if (state.favoriteTracks.isNotEmpty()) {
                                viewModel.shuffleAll(state.favoriteTracks)
                            }
                        },
                        onShuffleDownloadsClick = {
                            if (state.downloadedTracks.isNotEmpty()) {
                                viewModel.shuffleAll(state.downloadedTracks)
                            }
                        },
                        onOpenDeveloperSupport = { viewModel.setShowDeveloperSupport(true) },
                        userPhotoUrl = activeUserPhotoUrl,
                        userName = activeUserName,
                        onOpenProfile = { selectedNavIndex = 4 }
                    )

                    4 -> ProfileScreen(
                        firebaseUser = currentUser,
                        profileUiState = profileUiState,
                        favoriteCount = state.favoriteTracks.size,
                        downloadedCount = state.downloadedTracks.size,
                        playlistCount = state.playlists.size,
                        onOpenDeveloperSupport = { viewModel.setShowDeveloperSupport(true) },
                        onLogoutClick = onLogout
                    )
                }
            }
        }
    }

    // Modal Sheet: Fullscreen Now Playing View
    if (state.isNowPlayingSheetExpanded && state.currentTrack != null) {
        NowPlayingDialog(
            track = state.currentTrack,
            isPlaying = state.isPlaying,
            currentPositionMs = state.currentPositionMs,
            durationMs = state.durationMs,
            quality = state.audioQuality,
            equalizerPreset = state.equalizerPreset,
            playbackSpeed = state.playbackSpeed,
            isShuffle = state.isShuffle,
            repeatMode = state.repeatMode,
            visualizerFrequencies = state.visualizerFrequencies,
            activeTab = state.activeNowPlayingTab,
            queueTracks = state.tracks,
            songInsight = state.activeSongInsight,
            isInsightLoading = state.isInsightLoading,
            songInsightError = state.songInsightErrorMessage,
            onRetryInsight = { viewModel.loadSongInsight() },
            onTabSelected = { tab -> viewModel.setNowPlayingTab(tab) },
            onDismiss = { viewModel.setNowPlayingExpanded(false) },
            onPlayPause = { viewModel.togglePlayPause() },
            onNext = { viewModel.nextTrack() },
            onPrevious = { viewModel.previousTrack() },
            onSeek = { pos -> viewModel.seekTo(pos) },
            onToggleShuffle = { viewModel.toggleShuffle() },
            onCycleRepeat = { viewModel.cycleRepeatMode() },
            onToggleFavorite = { state.currentTrack?.let { viewModel.toggleFavorite(it) } },
            onToggleDownload = { state.currentTrack?.let { viewModel.toggleTrackDownload(it) } },
            onOpenQualitySelector = { viewModel.setShowQualitySelector(true) },
            onOpenEqualizer = { viewModel.setShowEqualizerDialog(true) },
            onSelectSpeed = { speed -> viewModel.setPlaybackSpeed(speed) },
            onPlayTrackFromQueue = { track -> viewModel.playTrack(track) }
        )
    }

    // Dialog: Create Playlist (with gallery cover picker)
    if (state.showCreatePlaylistDialog) {
        CreatePlaylistDialog(
            onDismiss = { viewModel.setShowCreatePlaylistDialog(false) },
            onCreate = { title, description, isCollab, coverUri ->
                viewModel.createPlaylist(title, description, isCollab, coverUri)
            }
        )
    }

    // Dialog: Join Collab Room
    if (state.showJoinCollabDialog) {
        JoinCollabDialog(
            onDismiss = { viewModel.setShowJoinCollabDialog(false) },
            onJoin = { code -> viewModel.joinCollabWithCode(code) }
        )
    }

    // Dialog: Select Audio Quality
    if (state.showQualitySelectorDialog) {
        QualitySelectorDialog(
            currentQuality = state.audioQuality,
            onQualitySelected = { q -> viewModel.setQuality(q) },
            onDismiss = { viewModel.setShowQualitySelector(false) }
        )
    }

    // Dialog: Equalizer Presets
    if (state.showEqualizerDialog) {
        EqualizerDialog(
            currentPreset = state.equalizerPreset,
            onPresetSelected = { p -> viewModel.setEqualizer(p) },
            onDismiss = { viewModel.setShowEqualizerDialog(false) }
        )
    }

    // Dialog: Add Track to Playlist
    if (state.showAddToPlaylistDialogForTrack != null) {
        AddToPlaylistDialog(
            track = state.showAddToPlaylistDialogForTrack!!,
            playlists = state.playlists,
            onPlaylistSelected = { playlist ->
                viewModel.addTrackToPlaylist(playlist.id, state.showAddToPlaylistDialogForTrack!!.id)
            },
            onDismiss = { viewModel.setShowAddToPlaylistDialog(null) }
        )
    }

    // Dialog: Developer Support & Contact Links
    if (state.showDeveloperSupportDialog) {
        DeveloperSupportDialog(
            onDismiss = { dontShowAgain ->
                viewModel.dismissDeveloperSupport(dontShowAgain)
            }
        )
    }

    // Dialog: Exit Confirmation with Iya & Tidak (Continuous Background Music Playback)
    if (showExitConfirmDialog) {
        ExitConfirmDialog(
            currentTrack = state.currentTrack,
            isPlaying = state.isPlaying,
            onDismiss = {
                showExitConfirmDialog = false
            },
            onConfirmExit = { keepPlayingInBackground ->
                showExitConfirmDialog = false
                if (!keepPlayingInBackground) {
                    viewModel.playerEngine.pause()
                    com.example.player.MusicPlaybackService.stopService(context)
                }
                val activity = context as? Activity
                activity?.moveTaskToBack(true)
            }
        )
    }
}
