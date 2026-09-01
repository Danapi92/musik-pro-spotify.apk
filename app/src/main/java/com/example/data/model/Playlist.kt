package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "playlists")
data class Playlist(
    @PrimaryKey val id: String,
    val title: String,
    val description: String,
    val coverResName: String = "hero_music_banner_1788279272725",
    val customCoverUri: String? = null, // Custom image selected from gallery!
    val isCollaborative: Boolean = false,
    val shareCode: String? = null, // e.g. "HARM-7721" for joining real-time sessions
    val hostName: String = "You",
    val isOfflineDownloaded: Boolean = false,
    val createdTimestamp: Long = System.currentTimeMillis(),
    val gradientColorIndex: Int = 0
)

@Entity(tableName = "playlist_tracks", primaryKeys = ["playlistId", "trackId"])
data class PlaylistTrackCrossRef(
    val playlistId: String,
    val trackId: String,
    val addedBy: String = "You",
    val addedTimestamp: Long = System.currentTimeMillis(),
    val upvotes: Int = 0,
    val orderIndex: Int = 0
)

data class CollaborativePlaylistWithTracks(
    val playlist: Playlist,
    val tracks: List<Track>,
    val collaborators: List<Collaborator>,
    val activityLogs: List<CollabEvent>
)
