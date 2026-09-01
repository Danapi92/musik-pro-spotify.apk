package com.example.data.model

data class AiMusicRecommendation(
    val title: String,
    val artist: String,
    val genre: String,
    val bpm: Int,
    val mood: String,
    val reasonWhyYouWillLoveIt: String,
    val suggestedCoverStyle: String = "Neon Cyber"
)

data class AiDjSessionResult(
    val playlistName: String,
    val playlistDescription: String,
    val djIntroMessage: String,
    val recommendations: List<AiMusicRecommendation>
)

data class AiSongInsight(
    val trackTitle: String,
    val artist: String,
    val vibeSummary: String,
    val keyAndTempo: String,
    val deepMeaning: String,
    val similarArtistSuggestions: List<String>
)
