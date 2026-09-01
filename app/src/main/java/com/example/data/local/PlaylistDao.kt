package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import com.example.data.model.Playlist
import com.example.data.model.PlaylistTrackCrossRef
import com.example.data.model.Track
import kotlinx.coroutines.flow.Flow

@Dao
interface PlaylistDao {
    @Query("SELECT * FROM playlists ORDER BY createdTimestamp DESC")
    fun getAllPlaylists(): Flow<List<Playlist>>

    @Query("SELECT * FROM playlists WHERE isCollaborative = 1 ORDER BY createdTimestamp DESC")
    fun getCollaborativePlaylists(): Flow<List<Playlist>>

    @Query("SELECT * FROM playlists WHERE id = :id")
    fun getPlaylistById(id: String): Flow<Playlist?>

    @Query("SELECT * FROM playlists WHERE shareCode = :code LIMIT 1")
    suspend fun getPlaylistByShareCode(code: String): Playlist?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylist(playlist: Playlist)

    @Update
    suspend fun updatePlaylist(playlist: Playlist)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPlaylistTrackCrossRef(crossRef: PlaylistTrackCrossRef)

    @Query("DELETE FROM playlist_tracks WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun removeTrackFromPlaylist(playlistId: String, trackId: String)

    @Query("""
        SELECT t.* FROM tracks t
        INNER JOIN playlist_tracks pt ON t.id = pt.trackId
        WHERE pt.playlistId = :playlistId
        ORDER BY pt.upvotes DESC, pt.orderIndex ASC, pt.addedTimestamp ASC
    """)
    fun getTracksForPlaylist(playlistId: String): Flow<List<Track>>

    @Query("UPDATE playlist_tracks SET upvotes = upvotes + 1 WHERE playlistId = :playlistId AND trackId = :trackId")
    suspend fun upvoteTrackInPlaylist(playlistId: String, trackId: String)

    @Query("UPDATE playlists SET customCoverUri = :customUri WHERE id = :playlistId")
    suspend fun updatePlaylistCover(playlistId: String, customUri: String?)

    @Query("UPDATE playlists SET isOfflineDownloaded = :isDownloaded WHERE id = :playlistId")
    suspend fun updatePlaylistOfflineStatus(playlistId: String, isDownloaded: Boolean)
}
