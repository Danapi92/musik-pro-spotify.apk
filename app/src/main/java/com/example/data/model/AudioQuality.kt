package com.example.data.model

enum class AudioQuality(
    val displayName: String,
    val bitrateText: String,
    val badgeLabel: String,
    val description: String,
    val sampleRate: String,
    val estimatedSizePerSongMb: Float
) {
    LOSSLESS(
        displayName = "Ultra Lossless (FLAC)",
        bitrateText = "1411 kbps",
        badgeLabel = "FLAC 24-bit / 96kHz",
        description = "Kualitas audio studio tanpa kompresi, detail instrumen maksimal",
        sampleRate = "96.0 kHz",
        estimatedSizePerSongMb = 34.5f
    ),
    HIGH(
        displayName = "Hi-Fi High Quality",
        bitrateText = "320 kbps AAC",
        badgeLabel = "Hi-Fi 320k",
        description = "Kualitas streaming tertinggi dengan suara jernih dan bass bertenaga",
        sampleRate = "48.0 kHz",
        estimatedSizePerSongMb = 9.2f
    ),
    NORMAL(
        displayName = "Standard",
        bitrateText = "160 kbps MP3",
        badgeLabel = "160k MP3",
        description = "Hemat kuota dan ruang penyimpanan memori perangkat",
        sampleRate = "44.1 kHz",
        estimatedSizePerSongMb = 4.1f
    )
}
