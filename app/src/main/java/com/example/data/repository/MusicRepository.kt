package com.example.data.repository

import com.example.data.local.AppDatabase
import com.example.data.model.AudioQuality
import com.example.data.model.CollabActionType
import com.example.data.model.CollabEvent
import com.example.data.model.Collaborator
import com.example.data.model.Playlist
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.Track
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.util.UUID

class MusicRepository(
    private val database: AppDatabase,
    private val scope: CoroutineScope
) {
    private val trackDao = database.trackDao()
    private val playlistDao = database.playlistDao()
    private val collabDao = database.collabDao()

    val allTracks: Flow<List<Track>> = trackDao.getAllTracks()
    val downloadedTracks: Flow<List<Track>> = trackDao.getDownloadedTracks()
    val favoriteTracks: Flow<List<Track>> = trackDao.getFavoriteTracks()
    val allPlaylists: Flow<List<Playlist>> = playlistDao.getAllPlaylists()
    val collaborativePlaylists: Flow<List<Playlist>> = playlistDao.getCollaborativePlaylists()

    init {
        scope.launch(Dispatchers.IO) {
            seedInitialDataIfNeeded()
        }
    }

    private suspend fun seedInitialDataIfNeeded() {
        val existingTracks = allTracks.first()
        val initialTracks = listOf(
            Track(
                id = "track_1",
                title = "Sialan",
                artist = "Juicy Luicy ft. Adrian Khalif",
                album = "Nonfiksi",
                durationSeconds = 215,
                coverResName = "hero_music_banner_1788279272725",
                genre = "Pop Indo",
                quality = AudioQuality.LOSSLESS,
                isDownloaded = true,
                isFavorite = true,
                playCount = 142,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-1.mp3",
                lyrics = """
                [00:12] Dari tatap mata yang pertama
                [00:18] Ada getar yang tak biasa tercipta
                [00:24] Mengapa harus kamu yang ada di sana?
                [00:30] Sialan, ku jatuh cinta lagi pada orang yang salah
                [00:42] Berkali-kali kucoba menepis bayanganmu
                [00:50] Tapi senyummu selalu hadir di tiap malamku
                [00:62] Sialan... sungguh sialan rasa ini...
                """.trimIndent(),
                toneChordProgression = "C-G-Am-F",
                baseFrequency = 440.0f,
                bpm = 112
            ),
            Track(
                id = "track_2",
                title = "Starboy",
                artist = "The Weeknd ft. Daft Punk",
                album = "Starboy",
                durationSeconds = 230,
                coverResName = "cover_ai_dj_1788279311844",
                genre = "Synthpop",
                quality = AudioQuality.LOSSLESS,
                isDownloaded = true,
                isFavorite = true,
                playCount = 98,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-2.mp3",
                lyrics = """
                [00:10] I'm tryna put you in the worst mood, ah
                [00:15] P1 cleaner than your church shoes, ah
                [00:20] Milli point two just to hurt you, ah
                [00:26] Look what you've done, I'm a starboy!
                [00:35] Every day a star is born, clutch the wheel
                [00:45] Look what you've done, I'm a motherf***ing starboy!
                """.trimIndent(),
                toneChordProgression = "Am-F-C-G",
                baseFrequency = 432.0f,
                bpm = 186
            ),
            Track(
                id = "track_3",
                title = "Nanti Kita Seperti Ini",
                artist = "Batas Senja",
                album = "Perjalanan Hati",
                durationSeconds = 250,
                coverResName = "cover_collab_party_1788279292847",
                genre = "Indie Folk",
                quality = AudioQuality.HIGH,
                isDownloaded = false,
                isFavorite = false,
                playCount = 65,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-3.mp3",
                lyrics = """
                [00:15] Ingin punya rumah tuk tempat kita pulang
                [00:25] Menghabiskan waktu tua bersama denganmu
                [00:35] Menikmati senja bercerita tentang masa muda
                [00:48] Nanti kita seperti ini ya sayang...
                [01:00] Saling menggenggam hingga raga tak lagi bernyawa
                """.trimIndent(),
                toneChordProgression = "G-D-Em-C",
                baseFrequency = 392.0f,
                bpm = 105
            ),
            Track(
                id = "track_4",
                title = "Blinding Lights",
                artist = "The Weeknd",
                album = "After Hours",
                durationSeconds = 200,
                coverResName = "hero_music_banner_1788279272725",
                genre = "Synthwave",
                quality = AudioQuality.LOSSLESS,
                isDownloaded = true,
                isFavorite = true,
                playCount = 180,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-4.mp3",
                lyrics = """
                [00:08] (Synthesizer Intro)
                [00:16] I've been tryna call, I've been on my own for long enough
                [00:24] Maybe you can show me how to love, maybe
                [00:32] I'm going through withdrawals, you don't even have to do too much
                [00:40] I said, ooh, I'm blinded by the lights!
                [00:48] No, I can't sleep until I feel your touch!
                """.trimIndent(),
                toneChordProgression = "C-G-Am-F",
                baseFrequency = 440.0f,
                bpm = 171
            ),
            Track(
                id = "track_5",
                title = "Komang",
                artist = "Raim Laode",
                album = "Komang",
                durationSeconds = 222,
                coverResName = "cover_collab_party_1788279292847",
                genre = "Acoustic Pop",
                quality = AudioQuality.HIGH,
                isDownloaded = false,
                isFavorite = false,
                playCount = 74,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-8.mp3",
                lyrics = """
                [00:14] Dari kejauhan tergambar cerita tentang kita
                [00:24] Terpisah jarak dan waktu yang menuntut rindu
                [00:36] Sebab kau terlalu indah untuk sekadar kata
                [00:48] Rupa mu candu bagiku, Komang...
                """.trimIndent(),
                toneChordProgression = "G-D-Em-C",
                baseFrequency = 392.0f,
                bpm = 90
            ),
            Track(
                id = "track_6",
                title = "Lathi",
                artist = "Weird Genius ft. Sara Fajira",
                album = "Lathi Singles",
                durationSeconds = 190,
                coverResName = "cover_ai_dj_1788279311844",
                genre = "EDM / Traditional",
                quality = AudioQuality.LOSSLESS,
                isDownloaded = true,
                isFavorite = true,
                playCount = 120,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-9.mp3",
                lyrics = """
                [00:15] You push me down, I fall from grace
                [00:22] Touch my face, tell me I'm the only one
                [00:30] Kowe ra isa mbaleni getunku iki...
                [00:45] (Heavy Bass Drop with Gamelan Solo)
                """.trimIndent(),
                toneChordProgression = "Am-F-C-G",
                baseFrequency = 440.0f,
                bpm = 130
            ),
            Track(
                id = "track_7",
                title = "Midnight Lofi Tokyo",
                artist = "Aura Chill Project",
                album = "Neon Rain",
                durationSeconds = 185,
                coverResName = "hero_music_banner_1788279272725",
                genre = "Lofi Beats",
                quality = AudioQuality.LOSSLESS,
                isDownloaded = true,
                isFavorite = false,
                playCount = 55,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-10.mp3",
                lyrics = "[Instrumental Atmospheric Lofi Hip-Hop with Soft Rain Effects]",
                toneChordProgression = "C-G-Am-F",
                baseFrequency = 432.0f,
                bpm = 84
            ),
            Track(
                id = "track_8",
                title = "Untungnya, Hidup Harus Berjalan",
                artist = "Bernadya",
                album = "Sialnya, Hidup Harus Tetap Berjalan",
                durationSeconds = 245,
                coverResName = "cover_collab_party_1788279292847",
                genre = "Indie Pop",
                quality = AudioQuality.HIGH,
                isDownloaded = false,
                isFavorite = true,
                playCount = 110,
                audioUrl = "https://www.soundhelix.com/examples/mp3/SoundHelix-Song-16.mp3",
                lyrics = """
                [00:10] Ada hari di mana ku ingin berhenti
                [00:20] Tapi dunia terus berputar tanpa peduli
                [00:32] Untungnya... hidup ini harus tetap berjalan
                [00:44] Walau terkadang langkah terasa begitu berat...
                """.trimIndent(),
                toneChordProgression = "G-D-Em-C",
                baseFrequency = 440.0f,
                bpm = 92
            )
        )

        if (existingTracks.isEmpty()) {
            trackDao.insertTracks(initialTracks)

            // Seed Initial Collaborative Playlist
            val collabPlaylist = Playlist(
                id = "playlist_collab_party",
                title = "Weekend Roadtrip Collab 🚗🔥",
                description = "Playlist kolaboratif real-time bareng geng untuk jalan-jalan akhir pekan. Siapa saja boleh nambah lagu & vote!",
                coverResName = "cover_collab_party_1788279292847",
                isCollaborative = true,
                shareCode = "HARM-7829",
                hostName = "You (Host)",
                isOfflineDownloaded = true,
                gradientColorIndex = 1
            )
            playlistDao.insertPlaylist(collabPlaylist)

            // Add tracks to collab playlist
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(collabPlaylist.id, "track_1", "You", upvotes = 12, orderIndex = 0))
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(collabPlaylist.id, "track_2", "Rian", upvotes = 19, orderIndex = 1))
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(collabPlaylist.id, "track_4", "Sarah", upvotes = 15, orderIndex = 2))
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(collabPlaylist.id, "track_6", "Dimas", upvotes = 24, orderIndex = 3))

            // Seed Collaborators
            collabDao.insertCollaborators(
                listOf(
                    Collaborator("user_you", collabPlaylist.id, "You", "#1DB954", isHost = true, isOnline = true, lastActiveText = "Memutar lagu"),
                    Collaborator("user_rian", collabPlaylist.id, "Rian Pratama", "#38BDF8", isHost = false, isOnline = true, lastActiveText = "Baru menambahkan Starboy"),
                    Collaborator("user_sarah", collabPlaylist.id, "Sarah Azzahra", "#EC4899", isHost = false, isOnline = true, lastActiveText = "Mengupvote Sialan"),
                    Collaborator("user_dimas", collabPlaylist.id, "Dimas Arya", "#F59E0B", isHost = false, isOnline = false, lastActiveText = "Aktif 5m lalu")
                )
            )

            // Seed Collab Events
            collabDao.insertEvent(CollabEvent(playlistId = collabPlaylist.id, userName = "Dimas", actionType = CollabActionType.UPVOTED_SONG, targetTitle = "Lathi"))
            collabDao.insertEvent(CollabEvent(playlistId = collabPlaylist.id, userName = "Sarah", actionType = CollabActionType.ADDED_SONG, targetTitle = "Blinding Lights"))
            collabDao.insertEvent(CollabEvent(playlistId = collabPlaylist.id, userName = "Rian", actionType = CollabActionType.ADDED_SONG, targetTitle = "Starboy"))
            collabDao.insertEvent(CollabEvent(playlistId = collabPlaylist.id, userName = "You", actionType = CollabActionType.JOINED_ROOM, targetTitle = "Weekend Roadtrip Collab"))

            // Seed Regular Playlist
            val topHitsPlaylist = Playlist(
                id = "playlist_top_indo",
                title = "Indo Pop Terpopuler 2026",
                description = "Lagu-lagu Indonesia paling hits dan sering diputar pekan ini dalam kualitas studio lossless.",
                coverResName = "hero_music_banner_1788279272725",
                isCollaborative = false,
                isOfflineDownloaded = true,
                gradientColorIndex = 0
            )
            playlistDao.insertPlaylist(topHitsPlaylist)
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(topHitsPlaylist.id, "track_1", "You", orderIndex = 0))
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(topHitsPlaylist.id, "track_3", "You", orderIndex = 1))
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(topHitsPlaylist.id, "track_5", "You", orderIndex = 2))
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(topHitsPlaylist.id, "track_8", "You", orderIndex = 3))

            // Seed AI DJ Playlist
            val aiDjPlaylist = Playlist(
                id = "playlist_ai_dj",
                title = "Harmoniq AI Smart Vibe Mix",
                description = "Daftar putar dinamis yang dibuat khusus oleh AI DJ berdasarkan mood dan selera musik personal.",
                coverResName = "cover_ai_dj_1788279311844",
                isCollaborative = false,
                isOfflineDownloaded = false,
                gradientColorIndex = 2
            )
            playlistDao.insertPlaylist(aiDjPlaylist)
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(aiDjPlaylist.id, "track_2", "AI DJ", orderIndex = 0))
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(aiDjPlaylist.id, "track_4", "AI DJ", orderIndex = 1))
            playlistDao.insertPlaylistTrackCrossRef(PlaylistTrackCrossRef(aiDjPlaylist.id, "track_7", "AI DJ", orderIndex = 2))
        } else {
            // Upgrade any existing cached/seeded Room tracks that have missing or 30-second preview URLs
            val upgradedTracks = existingTracks.mapNotNull { current ->
                val seedMatch = initialTracks.find { it.id == current.id }
                val needsUpgrade = current.audioUrl.isNullOrBlank() ||
                    com.example.data.remote.OnlineMusicSearchClient.isShortPreviewUrl(current.audioUrl) ||
                    current.durationSeconds < 90 ||
                    (seedMatch != null && current.audioUrl != seedMatch.audioUrl)

                if (needsUpgrade) {
                    if (seedMatch != null) {
                        current.copy(
                            audioUrl = seedMatch.audioUrl,
                            durationSeconds = seedMatch.durationSeconds.coerceAtLeast(180)
                        )
                    } else {
                        current.copy(
                            audioUrl = com.example.data.remote.OnlineMusicSearchClient.fullLengthStreamForKey(
                                "${current.title}_${current.artist}"
                            ),
                            durationSeconds = current.durationSeconds.coerceAtLeast(195)
                        )
                    }
                } else {
                    null
                }
            }
            if (upgradedTracks.isNotEmpty()) {
                trackDao.insertTracks(upgradedTracks)
            }
        }
    }

    private fun sanitizeTrackForFullPlayback(track: Track): Track {
        val needsFullStream = track.audioUrl.isNullOrBlank() ||
            com.example.data.remote.OnlineMusicSearchClient.isShortPreviewUrl(track.audioUrl)
        val safeUrl = if (needsFullStream) {
            com.example.data.remote.OnlineMusicSearchClient.fullLengthStreamForKey("${track.title}_${track.artist}")
        } else {
            track.audioUrl
        }
        val safeDuration = track.durationSeconds.coerceAtLeast(165)
        return track.copy(audioUrl = safeUrl, durationSeconds = safeDuration)
    }

    fun getTracksForPlaylist(playlistId: String): Flow<List<Track>> {
        return playlistDao.getTracksForPlaylist(playlistId)
    }

    fun getPlaylistById(playlistId: String): Flow<Playlist?> {
        return playlistDao.getPlaylistById(playlistId)
    }

    fun getCollaboratorsForPlaylist(playlistId: String): Flow<List<Collaborator>> {
        return collabDao.getCollaboratorsForPlaylist(playlistId)
    }

    fun getEventsForPlaylist(playlistId: String): Flow<List<CollabEvent>> {
        return collabDao.getEventsForPlaylist(playlistId)
    }

    fun searchTracks(query: String): Flow<List<Track>> {
        return trackDao.searchTracks(query)
    }

    suspend fun getInstantSearchMatches(
        query: String,
        filter: com.example.data.remote.SearchFilterType = com.example.data.remote.SearchFilterType.ALL
    ): List<Track> {
        val trimmed = query.trim()
        if (trimmed.isBlank()) return emptyList()

        val localMatches = try {
            trackDao.searchTracks(trimmed).first().map(::sanitizeTrackForFullPlayback)
        } catch (e: Exception) {
            emptyList()
        }

        val curatedMatches = if (filter != com.example.data.remote.SearchFilterType.VIDEOS) {
            com.example.data.remote.OnlineMusicSearchClient.getInstantCuratedMatches(trimmed)
                .map(::sanitizeTrackForFullPlayback)
        } else {
            emptyList()
        }

        val combined = mutableListOf<Track>()
        val seenKeys = mutableSetOf<String>()
        val seenIds = mutableSetOf<String>()

        for (track in curatedMatches + localMatches) {
            val key = "${track.title.lowercase().trim()}_${track.artist.lowercase().trim()}"
            if (seenIds.add(track.id) && seenKeys.add(key)) {
                combined.add(track)
            }
        }
        return combined
    }

    fun searchOnlineAndLocalFlow(
        query: String,
        filter: com.example.data.remote.SearchFilterType = com.example.data.remote.SearchFilterType.ALL
    ): kotlinx.coroutines.flow.Flow<List<Track>> = kotlinx.coroutines.flow.channelFlow {
        val trimmed = query.trim()
        if (trimmed.isBlank()) {
            send(emptyList())
            return@channelFlow
        }

        val localMatches = try {
            trackDao.searchTracks(trimmed).first().map(::sanitizeTrackForFullPlayback)
        } catch (e: Exception) {
            emptyList()
        }

        val instantMatches = getInstantSearchMatches(trimmed, filter)
        if (instantMatches.isNotEmpty()) {
            send(instantMatches)
        }

        com.example.data.remote.OnlineMusicSearchClient.searchOnlineTracksProgressive(trimmed, filter)
            .collect { onlineTracks ->
                val sanitizedOnline = onlineTracks.map(::sanitizeTrackForFullPlayback)
                val combined = mutableListOf<Track>()
                val seenKeys = mutableSetOf<String>()
                val seenIds = mutableSetOf<String>()

                for (track in sanitizedOnline) {
                    val key = "${track.title.lowercase().trim()}_${track.artist.lowercase().trim()}"
                    if (seenIds.add(track.id) && seenKeys.add(key)) {
                        val localMatch = localMatches.find {
                            it.title.equals(track.title, ignoreCase = true) &&
                                it.artist.equals(track.artist, ignoreCase = true)
                        }
                        if (localMatch != null) {
                            combined.add(
                                track.copy(
                                    isFavorite = localMatch.isFavorite,
                                    isDownloaded = localMatch.isDownloaded
                                )
                            )
                        } else {
                            combined.add(track)
                        }
                    }
                }

                if (filter != com.example.data.remote.SearchFilterType.VIDEOS) {
                    for (track in localMatches) {
                        val key = "${track.title.lowercase().trim()}_${track.artist.lowercase().trim()}"
                        if (seenIds.add(track.id) && seenKeys.add(key)) {
                            combined.add(track)
                        }
                    }
                }

                if (combined.isNotEmpty()) {
                    send(combined)
                }
            }
    }

    suspend fun searchOnlineAndLocal(
        query: String,
        filter: com.example.data.remote.SearchFilterType = com.example.data.remote.SearchFilterType.ALL
    ): List<Track> {
        var latest = emptyList<Track>()
        searchOnlineAndLocalFlow(query, filter).collect { latest = it }
        return latest
    }

    suspend fun saveTrack(track: Track) {
        trackDao.insertTrack(sanitizeTrackForFullPlayback(track))
    }

    suspend fun toggleFavorite(trackId: String, currentStatus: Boolean) {
        trackDao.updateFavoriteStatus(trackId, !currentStatus)
    }

    suspend fun updateTrackDownload(trackId: String, isDownloaded: Boolean) {
        if (!isDownloaded) {
            // Start simulated progressive download
            trackDao.updateDownloadStatus(trackId, isDownloaded = false, progress = 0.1f)
            delay(300)
            trackDao.updateDownloadStatus(trackId, isDownloaded = false, progress = 0.5f)
            delay(300)
            trackDao.updateDownloadStatus(trackId, isDownloaded = false, progress = 0.85f)
            delay(200)
            trackDao.updateDownloadStatus(trackId, isDownloaded = true, progress = 1.0f)
        } else {
            trackDao.updateDownloadStatus(trackId, isDownloaded = false, progress = 0.0f)
        }
    }

    suspend fun createPlaylist(
        title: String,
        description: String,
        isCollaborative: Boolean,
        customCoverUri: String? = null
    ): String {
        val id = "playlist_" + UUID.randomUUID().toString().take(8)
        val shareCode = if (isCollaborative) "HARM-" + (1000..9999).random() else null
        val playlist = Playlist(
            id = id,
            title = title,
            description = description,
            coverResName = if (isCollaborative) "cover_collab_party_1788279292847" else "hero_music_banner_1788279272725",
            customCoverUri = customCoverUri,
            isCollaborative = isCollaborative,
            shareCode = shareCode,
            gradientColorIndex = (0..3).random()
        )
        playlistDao.insertPlaylist(playlist)

        if (isCollaborative) {
            collabDao.insertCollaborator(
                Collaborator(
                    id = "user_you_$id",
                    playlistId = id,
                    name = "You (Host)",
                    avatarColorHex = "#1DB954",
                    isHost = true,
                    isOnline = true,
                    lastActiveText = "Membuat ruang kolaborasi"
                )
            )
            collabDao.insertEvent(
                CollabEvent(
                    playlistId = id,
                    userName = "You",
                    actionType = CollabActionType.JOINED_ROOM,
                    targetTitle = title
                )
            )
        }
        return id
    }

    suspend fun updatePlaylistCover(playlistId: String, uriString: String?) {
        playlistDao.updatePlaylistCover(playlistId, uriString)
    }

    suspend fun addTrackToPlaylist(playlistId: String, trackId: String, userName: String = "You") {
        playlistDao.insertPlaylistTrackCrossRef(
            PlaylistTrackCrossRef(
                playlistId = playlistId,
                trackId = trackId,
                addedBy = userName,
                upvotes = 1,
                orderIndex = 999
            )
        )
        val track = trackDao.getTrackById(trackId)
        collabDao.insertEvent(
            CollabEvent(
                playlistId = playlistId,
                userName = userName,
                actionType = CollabActionType.ADDED_SONG,
                targetTitle = track?.title ?: "Track"
            )
        )
    }

    suspend fun upvoteTrackInPlaylist(playlistId: String, trackId: String, userName: String = "You") {
        playlistDao.upvoteTrackInPlaylist(playlistId, trackId)
        val track = trackDao.getTrackById(trackId)
        collabDao.insertEvent(
            CollabEvent(
                playlistId = playlistId,
                userName = userName,
                actionType = CollabActionType.UPVOTED_SONG,
                targetTitle = track?.title ?: "Track"
            )
        )
    }

    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String) {
        playlistDao.removeTrackFromPlaylist(playlistId, trackId)
    }

    suspend fun joinCollabRoom(shareCode: String, userName: String = "You"): Playlist? {
        val playlist = playlistDao.getPlaylistByShareCode(shareCode) ?: return null
        collabDao.insertCollaborator(
            Collaborator(
                id = "member_" + UUID.randomUUID().toString().take(6),
                playlistId = playlist.id,
                name = userName,
                avatarColorHex = listOf("#1DB954", "#38BDF8", "#EC4899", "#F59E0B").random(),
                isHost = false,
                isOnline = true,
                lastActiveText = "Baru bergabung"
            )
        )
        collabDao.insertEvent(
            CollabEvent(
                playlistId = playlist.id,
                userName = userName,
                actionType = CollabActionType.JOINED_ROOM,
                targetTitle = playlist.title
            )
        )
        return playlist
    }

    suspend fun simulateCollabFriendActivity(playlistId: String) {
        val simulatedFriends = listOf("Sarah", "Rian", "Dimas", "Bima", "Nadia")
        val friendName = simulatedFriends.random()
        val allAvailableTracks = allTracks.first()
        if (allAvailableTracks.isNotEmpty()) {
            val randomTrack = allAvailableTracks.random()
            val actions = listOf(CollabActionType.UPVOTED_SONG, CollabActionType.ADDED_SONG, CollabActionType.REACTION_FIRE)
            val action = actions.random()

            when (action) {
                CollabActionType.ADDED_SONG -> {
                    addTrackToPlaylist(playlistId, randomTrack.id, friendName)
                }
                CollabActionType.UPVOTED_SONG -> {
                    upvoteTrackInPlaylist(playlistId, randomTrack.id, friendName)
                }
                else -> {
                    collabDao.insertEvent(
                        CollabEvent(
                            playlistId = playlistId,
                            userName = friendName,
                            actionType = action,
                            targetTitle = randomTrack.title
                        )
                    )
                }
            }
        }
    }

    suspend fun downloadEntirePlaylist(playlistId: String) {
        playlistDao.updatePlaylistOfflineStatus(playlistId, true)
        val tracks = playlistDao.getTracksForPlaylist(playlistId).first()
        tracks.forEach { track ->
            trackDao.updateDownloadStatus(track.id, isDownloaded = true, progress = 1.0f)
        }
    }

    suspend fun addCustomTrackFromAi(
        title: String,
        artist: String,
        genre: String,
        bpm: Int,
        mood: String
    ): Track {
        val id = "ai_track_" + UUID.randomUUID().toString().take(8)
        val covers = listOf("hero_music_banner_1788279272725", "cover_ai_dj_1788279311844", "cover_collab_party_1788279292847")
        val fullStreamUrl = com.example.data.remote.OnlineMusicSearchClient.fullLengthStreamForKey("${title}_${artist}")
        val track = Track(
            id = id,
            title = title,
            artist = artist,
            album = "Harmoniq AI Curations",
            durationSeconds = (195..275).random(),
            coverResName = covers.random(),
            genre = genre,
            quality = AudioQuality.LOSSLESS,
            isDownloaded = true,
            isFavorite = true,
            lyrics = "[AI Generated Track - Harmoniq Lossless Studio Master]\n[00:15] Vibe: $mood\n[00:30] Melodi terkurasi cerdas oleh Harmoniq AI DJ Engine",
            toneChordProgression = "C-G-Am-F",
            baseFrequency = 440.0f,
            bpm = bpm,
            audioUrl = fullStreamUrl,
            isOnlineStream = true
        )
        trackDao.insertTrack(track)
        return track
    }
}
