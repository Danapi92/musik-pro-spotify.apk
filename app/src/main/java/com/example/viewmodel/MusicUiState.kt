package com.example.viewmodel

import com.example.data.model.AiDjSessionResult
import com.example.data.model.AiSongInsight
import com.example.data.model.AudioQuality
import com.example.data.model.CollabEvent
import com.example.data.model.Collaborator
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.player.EqualizerPreset
import com.example.player.RepeatMode

data class MusicUiState(
    val tracks: List<Track> = emptyList(),
    val downloadedTracks: List<Track> = emptyList(),
    val favoriteTracks: List<Track> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val collaborativePlaylists: List<Playlist> = emptyList(),
    val searchQuery: String = "",
    val searchResults: List<Track> = emptyList(),
    val isSearchingOnline: Boolean = false,
    val searchFilter: com.example.data.remote.SearchFilterType = com.example.data.remote.SearchFilterType.ALL,
    val searchSuggestions: List<String> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val searchErrorMessage: String? = null,
    val isOfflineModeOnly: Boolean = false,
    val selectedGenre: String? = null,

    // Current Playing Track & Engine State
    val currentTrack: Track? = null,
    val isPlaying: Boolean = false,
    val currentPositionMs: Long = 0L,
    val durationMs: Long = 180_000L,
    val isShuffle: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.ALL,
    val playbackSpeed: Float = 1.0f,
    val audioQuality: AudioQuality = AudioQuality.LOSSLESS,
    val equalizerPreset: EqualizerPreset = EqualizerPreset.BALANCED,
    val visualizerFrequencies: FloatArray = FloatArray(16) { 0.1f },
    val isNowPlayingSheetExpanded: Boolean = false,
    val activeNowPlayingTab: Int = 0, // 0 = Player/Visualizer, 1 = Lyrics, 2 = Queue, 3 = AI Song Insight

    // Active Playlist Detail Screen State
    val selectedPlaylist: Playlist? = null,
    val selectedPlaylistTracks: List<Track> = emptyList(),
    val selectedPlaylistCollaborators: List<Collaborator> = emptyList(),
    val selectedPlaylistEvents: List<CollabEvent> = emptyList(),

    // AI DJ State
    val isAiDjGenerating: Boolean = false,
    val aiDjResult: AiDjSessionResult? = null,
    val aiDjErrorMessage: String? = null,
    val selectedAiMood: String = "Santai Chill Senja",
    val aiCustomPrompt: String = "",
    val activeSongInsight: AiSongInsight? = null,
    val isInsightLoading: Boolean = false,
    val songInsightErrorMessage: String? = null,

    // Dialogs / Sheet States
    val showCreatePlaylistDialog: Boolean = false,
    val showJoinCollabDialog: Boolean = false,
    val showQualitySelectorDialog: Boolean = false,
    val showEqualizerDialog: Boolean = false,
    val showDeveloperSupportDialog: Boolean = false,
    val showAddToPlaylistDialogForTrack: Track? = null,
    val snackbarMessage: String? = null
)
