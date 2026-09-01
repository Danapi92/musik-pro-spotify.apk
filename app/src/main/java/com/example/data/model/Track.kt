package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tracks")
data class Track(
    @PrimaryKey val id: String,
    val title: String,
    val artist: String,
    val album: String,
    val durationSeconds: Int,
    val coverResName: String, // e.g. "hero_music_banner_1788279272725", "cover_ai_dj_1788279311844", "cover_collab_party_1788279292847"
    val coverUri: String? = null, // Custom cover image Uri picked from gallery
    val genre: String,
    val quality: AudioQuality = AudioQuality.LOSSLESS,
    val isDownloaded: Boolean = false,
    val downloadProgress: Float = 1.0f, // 1.0 = downloaded, 0.0 - 0.99 = downloading
    val isFavorite: Boolean = false,
    val playCount: Int = 0,
    val lyrics: String = "",
    val toneChordProgression: String = "C-G-Am-F", // Chord progression used by AudioEngine to synthesize real music playback
    val baseFrequency: Float = 440.0f,
    val bpm: Int = 120,
    val audioUrl: String? = null, // Online streaming audio preview URL (e.g. from online catalogue/stream)
    val isOnlineStream: Boolean = false
) {
    val durationFormatted: String
        get() {
            val minutes = durationSeconds / 60
            val seconds = durationSeconds % 60
            return "%d:%02d".format(minutes, seconds)
        }
}
