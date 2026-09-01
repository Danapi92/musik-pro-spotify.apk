package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.CollabEvent
import com.example.data.model.Collaborator
import kotlinx.coroutines.flow.Flow

@Dao
interface CollabDao {
    @Query("SELECT * FROM collaborators WHERE playlistId = :playlistId")
    fun getCollaboratorsForPlaylist(playlistId: String): Flow<List<Collaborator>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollaborator(collaborator: Collaborator)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCollaborators(collaborators: List<Collaborator>)

    @Query("SELECT * FROM collab_events WHERE playlistId = :playlistId ORDER BY timestamp DESC LIMIT 30")
    fun getEventsForPlaylist(playlistId: String): Flow<List<CollabEvent>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEvent(event: CollabEvent)

    @Query("UPDATE collaborators SET isOnline = :isOnline, lastActiveText = :status WHERE id = :memberId")
    suspend fun updateMemberStatus(memberId: String, isOnline: Boolean, status: String)
}
