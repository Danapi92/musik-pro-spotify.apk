package com.example.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.model.AiMusicRecommendation
import com.example.data.model.AudioQuality
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.data.remote.GeminiClient
import com.example.data.repository.MusicRepository
import com.example.player.AudioPlayerEngine
import com.example.player.EqualizerPreset
import com.example.player.RepeatMode
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class MusicViewModel(application: Application) : AndroidViewModel(application) {

    private val database = AppDatabase.getDatabase(application)
    private val repository = MusicRepository(database, viewModelScope)
    val playerEngine = AudioPlayerEngine.getInstance()
    private val sharedPrefs = application.getSharedPreferences("harmoniq_prefs", Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(MusicUiState())
    val uiState: StateFlow<MusicUiState> = _uiState.asStateFlow()

    private var playlistObserverJob: Job? = null
    private var searchJob: Job? = null
    private var suggestionJob: Job? = null

    init {
        loadRecentSearches()
        checkFirstLaunchDeveloperSupport()
        observeRepositoryData()
        observeAudioEngine()
    }

    private fun loadRecentSearches() {
        val raw = sharedPrefs.getString("recent_music_searches", "").orEmpty()
        val list = raw.split("\n").map { it.trim() }.filter { it.isNotBlank() }.distinct().take(10)
        _uiState.update { it.copy(recentSearches = list) }
    }

    private fun persistRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        val updated = (listOf(trimmed) + _uiState.value.recentSearches.filterNot {
            it.equals(trimmed, ignoreCase = true)
        }).take(10)
        _uiState.update { it.copy(recentSearches = updated) }
        sharedPrefs.edit().putString("recent_music_searches", updated.joinToString("\n")).apply()
    }

    private fun checkFirstLaunchDeveloperSupport() {
        val hasShown = sharedPrefs.getBoolean("developer_support_first_shown", false)
        if (!hasShown) {
            _uiState.update { it.copy(showDeveloperSupportDialog = true) }
        }
    }

    private fun observeRepositoryData() {
        viewModelScope.launch {
            repository.allTracks.collectLatest { tracks ->
                _uiState.update { it.copy(tracks = tracks) }
                if (_uiState.value.currentTrack == null && tracks.isNotEmpty()) {
                    playerEngine.prepareQueue(tracks, tracks.first().id)
                }
            }
        }

        viewModelScope.launch {
            repository.downloadedTracks.collectLatest { downloaded ->
                _uiState.update { it.copy(downloadedTracks = downloaded) }
            }
        }

        viewModelScope.launch {
            repository.favoriteTracks.collectLatest { favs ->
                _uiState.update { it.copy(favoriteTracks = favs) }
            }
        }

        viewModelScope.launch {
            repository.allPlaylists.collectLatest { playlists ->
                _uiState.update { it.copy(playlists = playlists) }
            }
        }

        viewModelScope.launch {
            repository.collaborativePlaylists.collectLatest { collabs ->
                _uiState.update { it.copy(collaborativePlaylists = collabs) }
            }
        }
    }

    private fun observeAudioEngine() {
        viewModelScope.launch {
            playerEngine.currentTrack.collectLatest { track ->
                _uiState.update { it.copy(currentTrack = track) }
            }
        }
        viewModelScope.launch {
            playerEngine.isPlaying.collectLatest { playing ->
                _uiState.update { it.copy(isPlaying = playing) }
                if (playing) {
                    com.example.player.MusicPlaybackService.startService(getApplication())
                }
            }
        }
        viewModelScope.launch {
            playerEngine.currentPositionMs.collectLatest { pos ->
                _uiState.update { it.copy(currentPositionMs = pos) }
            }
        }
        viewModelScope.launch {
            playerEngine.durationMs.collectLatest { dur ->
                _uiState.update { it.copy(durationMs = dur) }
            }
        }
        viewModelScope.launch {
            playerEngine.isShuffle.collectLatest { shuffle ->
                _uiState.update { it.copy(isShuffle = shuffle) }
            }
        }
        viewModelScope.launch {
            playerEngine.repeatMode.collectLatest { mode ->
                _uiState.update { it.copy(repeatMode = mode) }
            }
        }
        viewModelScope.launch {
            playerEngine.playbackSpeed.collectLatest { speed ->
                _uiState.update { it.copy(playbackSpeed = speed) }
            }
        }
        viewModelScope.launch {
            playerEngine.currentQuality.collectLatest { quality ->
                _uiState.update { it.copy(audioQuality = quality) }
            }
        }
        viewModelScope.launch {
            playerEngine.equalizerPreset.collectLatest { eq ->
                _uiState.update { it.copy(equalizerPreset = eq) }
            }
        }
        viewModelScope.launch {
            playerEngine.visualizerFrequencies.collectLatest { freqs ->
                _uiState.update { it.copy(visualizerFrequencies = freqs) }
            }
        }
    }

    // --- Audio Control Functions ---

    fun togglePlayPause() {
        playerEngine.togglePlayPause()
    }

    fun nextTrack() {
        playerEngine.next()
    }

    fun previousTrack() {
        playerEngine.previous()
    }

    fun seekTo(positionMs: Long) {
        playerEngine.seekTo(positionMs)
    }

    fun toggleShuffle() {
        playerEngine.toggleShuffle()
        val isNowShuffled = playerEngine.isShuffle.value
        _uiState.update {
            it.copy(
                snackbarMessage = if (isNowShuffled) "🔀 Mode Acak Aktif: Lagu akan berpindah secara acak" else "➡️ Mode Acak Mati: Pemutaran berurutan"
            )
        }
    }

    fun shuffleAll(customTracks: List<Track>? = null) {
        val pool = customTracks ?: (if (_uiState.value.searchResults.isNotEmpty()) _uiState.value.searchResults else _uiState.value.tracks)
        if (pool.isEmpty()) return
        playerEngine.shuffleAll(pool)
        _uiState.update {
            it.copy(
                snackbarMessage = "🔀 Memutar ${pool.size} lagu secara acak (Shuffle All)"
            )
        }
    }

    fun cycleRepeatMode() {
        playerEngine.cycleRepeatMode()
    }

    fun setQuality(quality: AudioQuality) {
        playerEngine.setQuality(quality)
        _uiState.update { it.copy(showQualitySelectorDialog = false, snackbarMessage = "Kualitas audio diubah ke ${quality.displayName}") }
    }

    fun setEqualizer(preset: EqualizerPreset) {
        playerEngine.setEqualizer(preset)
        _uiState.update { it.copy(showEqualizerDialog = false, snackbarMessage = "Preset Equalizer: ${preset.title}") }
    }

    fun setPlaybackSpeed(speed: Float) {
        playerEngine.setPlaybackSpeed(speed)
    }

    fun setNowPlayingExpanded(expanded: Boolean) {
        _uiState.update { it.copy(isNowPlayingSheetExpanded = expanded) }
    }

    fun setNowPlayingTab(tabIndex: Int) {
        _uiState.update { it.copy(activeNowPlayingTab = tabIndex) }
        if (tabIndex == 3) {
            loadSongInsight()
        }
    }

    // --- Search & Filter ---

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query, searchErrorMessage = null) }
        searchJob?.cancel()
        suggestionJob?.cancel()

        if (query.isBlank()) {
            _uiState.update {
                it.copy(
                    searchResults = emptyList(),
                    searchSuggestions = emptyList(),
                    isSearchingOnline = false,
                    searchErrorMessage = null
                )
            }
            return
        }

        suggestionJob = viewModelScope.launch {
            kotlinx.coroutines.delay(120)
            val suggestions = com.example.data.remote.OnlineMusicSearchClient.fetchSearchSuggestions(query)
            _uiState.update { it.copy(searchSuggestions = suggestions) }
        }

        searchJob = viewModelScope.launch {
            val instant = repository.getInstantSearchMatches(query, _uiState.value.searchFilter)
            _uiState.update {
                it.copy(
                    searchResults = if (instant.isNotEmpty()) instant else it.searchResults.filter { t ->
                        t.title.contains(query, ignoreCase = true) || t.artist.contains(query, ignoreCase = true)
                    },
                    isSearchingOnline = true
                )
            }
            kotlinx.coroutines.delay(150)
            executeSearch(query, _uiState.value.searchFilter)
        }
    }

    fun submitSearch(query: String, saveHistory: Boolean = true) {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            onSearchQueryChanged("")
            return
        }
        searchJob?.cancel()
        suggestionJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = trimmed,
                isSearchingOnline = true,
                searchErrorMessage = null,
                searchSuggestions = emptyList()
            )
        }
        if (saveHistory) {
            persistRecentSearch(trimmed)
        }
        searchJob = viewModelScope.launch {
            val instant = repository.getInstantSearchMatches(trimmed, _uiState.value.searchFilter)
            if (instant.isNotEmpty()) {
                _uiState.update { it.copy(searchResults = instant) }
            }
            executeSearch(trimmed, _uiState.value.searchFilter)
        }
    }

    fun onSearchFilterChanged(filter: com.example.data.remote.SearchFilterType) {
        _uiState.update { it.copy(searchFilter = filter) }
        val currentQuery = _uiState.value.searchQuery.trim()
        if (currentQuery.isNotBlank()) {
            searchJob?.cancel()
            _uiState.update { it.copy(isSearchingOnline = true, searchErrorMessage = null) }
            searchJob = viewModelScope.launch {
                executeSearch(currentQuery, filter)
            }
        }
    }

    fun removeRecentSearch(query: String) {
        val updated = _uiState.value.recentSearches.filterNot { it == query }
        _uiState.update { it.copy(recentSearches = updated) }
        sharedPrefs.edit().putString("recent_music_searches", updated.joinToString("\n")).apply()
    }

    fun clearRecentSearches() {
        _uiState.update { it.copy(recentSearches = emptyList()) }
        sharedPrefs.edit().remove("recent_music_searches").apply()
    }

    private suspend fun executeSearch(query: String, filter: com.example.data.remote.SearchFilterType) {
        try {
            repository.searchOnlineAndLocalFlow(query, filter).collect { results ->
                _uiState.update {
                    it.copy(
                        searchResults = results,
                        searchErrorMessage = null
                    )
                }
            }
            _uiState.update { it.copy(isSearchingOnline = false) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.update {
                it.copy(
                    isSearchingOnline = false,
                    searchErrorMessage = e.localizedMessage ?: "Gagal mencari lagu. Silakan coba lagi."
                )
            }
        }
    }

    fun playTrack(track: Track, fromQueue: List<Track>? = null) {
        viewModelScope.launch {
            // If it's an online track, persist it in the local database so it can be referenced in history/playlists
            repository.saveTrack(track)
        }
        val queue = fromQueue ?: (if (_uiState.value.searchResults.isNotEmpty()) _uiState.value.searchResults else _uiState.value.tracks)
        playerEngine.setQueue(queue, track.id)
    }

    fun replayFromBeginning() {
        playerEngine.replayFromBeginning()
    }

    fun setSelectedGenre(genre: String?) {
        _uiState.update { it.copy(selectedGenre = genre) }
    }

    fun toggleOfflineModeOnly() {
        _uiState.update {
            val nextState = !it.isOfflineModeOnly
            it.copy(
                isOfflineModeOnly = nextState,
                snackbarMessage = if (nextState) "Mode Offline Aktif: Menampilkan lagu yang sudah diunduh" else "Mode Online Aktif"
            )
        }
    }

    // --- Playlist & Collaborative Session ---

    fun openPlaylistDetail(playlist: Playlist) {
        _uiState.update { it.copy(selectedPlaylist = playlist) }
        playlistObserverJob?.cancel()
        playlistObserverJob = viewModelScope.launch {
            launch {
                repository.getTracksForPlaylist(playlist.id).collectLatest { tracks ->
                    _uiState.update { it.copy(selectedPlaylistTracks = tracks) }
                }
            }
            if (playlist.isCollaborative) {
                launch {
                    repository.getCollaboratorsForPlaylist(playlist.id).collectLatest { collabs ->
                        _uiState.update { it.copy(selectedPlaylistCollaborators = collabs) }
                    }
                }
                launch {
                    repository.getEventsForPlaylist(playlist.id).collectLatest { events ->
                        _uiState.update { it.copy(selectedPlaylistEvents = events) }
                    }
                }
            }
        }
    }

    fun closePlaylistDetail() {
        playlistObserverJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPlaylist = null,
                selectedPlaylistTracks = emptyList(),
                selectedPlaylistCollaborators = emptyList(),
                selectedPlaylistEvents = emptyList()
            )
        }
    }

    fun createPlaylist(
        title: String,
        description: String,
        isCollaborative: Boolean,
        customCoverUri: String? = null
    ) {
        viewModelScope.launch {
            val newId = repository.createPlaylist(title, description, isCollaborative, customCoverUri)
            _uiState.update {
                it.copy(
                    showCreatePlaylistDialog = false,
                    snackbarMessage = if (isCollaborative) "Ruang Kolaborasi \"$title\" berhasil dibuat!" else "Playlist \"$title\" berhasil dibuat!"
                )
            }
        }
    }

    fun updatePlaylistCoverImage(playlistId: String, uriString: String?) {
        viewModelScope.launch {
            repository.updatePlaylistCover(playlistId, uriString)
            _uiState.update {
                it.copy(snackbarMessage = "Sampul kustom berhasil diperbarui dari galeri!")
            }
        }
    }

    fun addTrackToPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.addTrackToPlaylist(playlistId, trackId, "You")
            _uiState.update {
                it.copy(
                    showAddToPlaylistDialogForTrack = null,
                    snackbarMessage = "Lagu ditambahkan ke playlist!"
                )
            }
        }
    }

    fun upvoteTrackInPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.upvoteTrackInPlaylist(playlistId, trackId, "You")
            _uiState.update { it.copy(snackbarMessage = "Upvote berhasil! Lagu naik di antrean.") }
        }
    }

    fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        viewModelScope.launch {
            repository.removeTrackFromPlaylist(playlistId, trackId)
            _uiState.update { it.copy(snackbarMessage = "Lagu dihapus dari playlist.") }
        }
    }

    fun joinCollabWithCode(code: String) {
        viewModelScope.launch {
            val joined = repository.joinCollabRoom(code.trim().uppercase(), "You")
            if (joined != null) {
                _uiState.update {
                    it.copy(
                        showJoinCollabDialog = false,
                        snackbarMessage = "Berhasil bergabung ke room: ${joined.title}!"
                    )
                }
                openPlaylistDetail(joined)
            } else {
                _uiState.update {
                    it.copy(snackbarMessage = "Kode room kolaborasi tidak ditemukan. Silakan cek kembali.")
                }
            }
        }
    }

    fun simulateCollabActivity(playlistId: String) {
        viewModelScope.launch {
            repository.simulateCollabFriendActivity(playlistId)
        }
    }

    // --- Offline Download & Favorite ---

    fun toggleFavorite(track: Track) {
        viewModelScope.launch {
            repository.toggleFavorite(track.id, track.isFavorite)
            _uiState.update {
                it.copy(
                    snackbarMessage = if (!track.isFavorite) "Ditambahkan ke Lagu Favorit ❤️" else "Dihapus dari Favorit"
                )
            }
        }
    }

    fun toggleTrackDownload(track: Track) {
        viewModelScope.launch {
            val willDownload = !track.isDownloaded
            _uiState.update {
                it.copy(
                    snackbarMessage = if (willDownload) "Mengunduh ${track.title} dalam kualitas ${track.quality.badgeLabel}..." else "Lagu dihapus dari penyimpanan offline"
                )
            }
            repository.updateTrackDownload(track.id, track.isDownloaded)
        }
    }

    fun downloadEntirePlaylist(playlistId: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(snackbarMessage = "Mengunduh seluruh lagu dalam playlist untuk pemutaran offline...") }
            repository.downloadEntirePlaylist(playlistId)
            _uiState.update { it.copy(snackbarMessage = "Playlist siap diputar secara offline!") }
        }
    }

    // --- AI DJ & Smart Recommendations ---

    fun setAiMood(mood: String) {
        _uiState.update { it.copy(selectedAiMood = mood) }
    }

    fun setAiCustomPrompt(prompt: String) {
        _uiState.update { it.copy(aiCustomPrompt = prompt) }
    }

    fun generateAiDjRecommendations() {
        viewModelScope.launch {
            _uiState.update { it.copy(isAiDjGenerating = true, aiDjErrorMessage = null) }
            val result = GeminiClient.generateAiDjRecommendations(
                moodVibe = _uiState.value.selectedAiMood,
                favoriteGenres = listOf("Pop Indo", "Synthwave", "Indie Folk"),
                customPrompt = _uiState.value.aiCustomPrompt
            )
            result.onSuccess { sessionResult ->
                _uiState.update {
                    it.copy(
                        isAiDjGenerating = false,
                        aiDjResult = sessionResult,
                        aiDjErrorMessage = null,
                        snackbarMessage = "Harmoniq AI DJ selesai meracik tracklist spesial!"
                    )
                }
            }.onFailure { error ->
                val message = error.localizedMessage?.takeIf { it.isNotBlank() }
                    ?: "Gagal terhubung ke Harmoniq AI DJ. Periksa koneksi internet dan coba lagi."
                _uiState.update {
                    it.copy(
                        isAiDjGenerating = false,
                        aiDjErrorMessage = message,
                        snackbarMessage = message
                    )
                }
            }
        }
    }

    fun saveAiRecommendationsToPlaylist() {
        val result = _uiState.value.aiDjResult ?: return
        viewModelScope.launch {
            val playlistId = repository.createPlaylist(
                title = result.playlistName,
                description = result.playlistDescription,
                isCollaborative = false
            )
            result.recommendations.forEach { rec ->
                val track = repository.addCustomTrackFromAi(
                    title = rec.title,
                    artist = rec.artist,
                    genre = rec.genre,
                    bpm = rec.bpm,
                    mood = rec.mood
                )
                repository.addTrackToPlaylist(playlistId, track.id, "AI DJ")
            }
            _uiState.update {
                it.copy(snackbarMessage = "Playlist AI \"${result.playlistName}\" tersimpan di Koleksi!")
            }
        }
    }

    fun playAiRecommendation(rec: AiMusicRecommendation) {
        viewModelScope.launch {
            val track = repository.addCustomTrackFromAi(
                title = rec.title,
                artist = rec.artist,
                genre = rec.genre,
                bpm = rec.bpm,
                mood = rec.mood
            )
            playerEngine.setQueue(listOf(track) + _uiState.value.tracks, track.id)
        }
    }

    fun loadSongInsight() {
        val current = _uiState.value.currentTrack ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isInsightLoading = true, songInsightErrorMessage = null) }
            val insightResult = GeminiClient.analyzeSongInsight(current.title, current.artist)
            insightResult.onSuccess { insight ->
                _uiState.update {
                    it.copy(
                        activeSongInsight = insight,
                        isInsightLoading = false,
                        songInsightErrorMessage = null
                    )
                }
            }.onFailure { error ->
                _uiState.update {
                    it.copy(
                        isInsightLoading = false,
                        songInsightErrorMessage = error.localizedMessage?.takeIf { msg -> msg.isNotBlank() }
                            ?: "Gagal memuat analisis AI untuk lagu ini."
                    )
                }
            }
        }
    }

    // --- Dialog Toggles ---

    fun setShowCreatePlaylistDialog(show: Boolean) {
        _uiState.update { it.copy(showCreatePlaylistDialog = show) }
    }

    fun setShowJoinCollabDialog(show: Boolean) {
        _uiState.update { it.copy(showJoinCollabDialog = show) }
    }

    fun setShowQualitySelector(show: Boolean) {
        _uiState.update { it.copy(showQualitySelectorDialog = show) }
    }

    fun setShowEqualizerDialog(show: Boolean) {
        _uiState.update { it.copy(showEqualizerDialog = show) }
    }

    fun setShowAddToPlaylistDialog(track: Track?) {
        _uiState.update { it.copy(showAddToPlaylistDialogForTrack = track) }
    }

    fun setShowDeveloperSupport(show: Boolean) {
        _uiState.update { it.copy(showDeveloperSupportDialog = show) }
    }

    fun dismissDeveloperSupport(dontShowAgain: Boolean) {
        _uiState.update { it.copy(showDeveloperSupportDialog = false) }
        sharedPrefs.edit().putBoolean("developer_support_first_shown", true).apply()
        if (dontShowAgain) {
            sharedPrefs.edit().putBoolean("developer_support_never_show_startup", true).apply()
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(snackbarMessage = null) }
    }

    override fun onCleared() {
        super.onCleared()
        playerEngine.release()
    }
}
