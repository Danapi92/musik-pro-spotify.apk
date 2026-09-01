package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "collaborators")
data class Collaborator(
    @PrimaryKey val id: String,
    val playlistId: String,
    val name: String,
    val avatarColorHex: String = "#1DB954",
    val isHost: Boolean = false,
    val isOnline: Boolean = true,
    val lastActiveText: String = "Online sekarang",
    val currentListeningTrackId: String? = null
)

@Entity(tableName = "collab_events")
data class CollabEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val playlistId: String,
    val userName: String,
    val actionType: CollabActionType,
    val targetTitle: String,
    val timestamp: Long = System.currentTimeMillis()
)

enum class CollabActionType {
    ADDED_SONG,
    UPVOTED_SONG,
    REMOVED_SONG,
    JOINED_ROOM,
    NOW_PLAYING,
    REACTION_HEART,
    REACTION_FIRE
}
