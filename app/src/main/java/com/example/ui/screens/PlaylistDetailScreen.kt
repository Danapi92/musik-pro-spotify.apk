package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.CollabEvent
import com.example.data.model.Collaborator
import com.example.data.model.Playlist
import com.example.data.model.Track
import com.example.ui.components.CollabMemberRow
import com.example.ui.components.TrackArtImage
import com.example.ui.components.TrackListItem
import com.example.ui.theme.AccentIndigo
import com.example.ui.theme.AccentPurple
import com.example.ui.theme.FlacBlue
import com.example.ui.theme.ObsidianBlack
import com.example.ui.theme.SpotifyGreen
import com.example.ui.theme.SurfaceCard
import com.example.ui.theme.SurfaceDark
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHighlight
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun PlaylistDetailScreen(
    playlist: Playlist,
    tracks: List<Track>,
    collaborators: List<Collaborator>,
    collabEvents: List<CollabEvent>,
    currentTrack: Track?,
    isPlaying: Boolean,
    onBackClick: () -> Unit,
    onTrackClick: (Track) -> Unit,
    onPlayAllClick: () -> Unit,
    onShuffleAllClick: () -> Unit,
    onToggleFavorite: (Track) -> Unit,
    onToggleDownload: (Track) -> Unit,
    onDownloadPlaylist: () -> Unit,
    onUpvoteTrack: (Track) -> Unit,
    onRemoveTrack: (Track) -> Unit,
    onSimulateCollab: () -> Unit,
    onUpdateCoverUri: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    var showActivityFeed by remember { mutableStateOf(false) }

    // Photo picker to change playlist cover from gallery
    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        if (uri != null) {
            onUpdateCoverUri(uri.toString())
        }
    }

    val totalDurationSeconds = tracks.sumOf { it.durationSeconds }
    val durationText = "%d menit %d detik".format(totalDurationSeconds / 60, totalDurationSeconds % 60)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianBlack),
        contentPadding = PaddingValues(bottom = 140.dp)
    ) {
        // Gradient Hero Header
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(
                            listOf(
                                if (playlist.isCollaborative) SpotifyGreen.copy(alpha = 0.4f) else AccentPurple.copy(alpha = 0.4f),
                                AccentIndigo.copy(alpha = 0.2f),
                                ObsidianBlack
                            )
                        )
                    )
                    .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Column {
                    // Back & Action Row
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(onClick = onBackClick) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Kembali",
                                tint = TextPrimary
                            )
                        }

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (playlist.isCollaborative) {
                                IconButton(onClick = { showActivityFeed = !showActivityFeed }) {
                                    Icon(
                                        imageVector = Icons.Default.History,
                                        contentDescription = "Aktivitas Kolaborasi",
                                        tint = if (showActivityFeed) SpotifyGreen else TextPrimary
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Playlist Artwork with Gallery Change Button
                    Box(
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        contentAlignment = Alignment.BottomEnd
                    ) {
                        TrackArtImage(
                            coverResName = playlist.coverResName,
                            customCoverUri = playlist.customCoverUri,
                            contentDescription = playlist.title,
                            modifier = Modifier
                                .size(190.dp)
                                .clip(RoundedCornerShape(14.dp)),
                            cornerRadius = 14.dp
                        )

                        // Floating button to pick cover from gallery
                        IconButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .padding(8.dp)
                                .size(36.dp)
                                .clip(CircleShape)
                                .background(ObsidianBlack.copy(alpha = 0.85f))
                        ) {
                            Icon(
                                imageVector = Icons.Default.AddPhotoAlternate,
                                contentDescription = "Ganti Sampul dari Galeri",
                                tint = SpotifyGreen,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    // Playlist Title & Description
                    Text(
                        text = playlist.title,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary
                    )

                    if (playlist.description.isNotBlank()) {
                        Text(
                            text = playlist.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 6.dp)
                    ) {
                        Text(
                            text = "${playlist.hostName} • ${tracks.size} lagu, $durationText",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted
                        )
                    }
                }
            }
        }

        // Collaborative Real-Time Panel
        if (playlist.isCollaborative) {
            item {
                Box(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                    CollabMemberRow(
                        shareCode = playlist.shareCode,
                        collaborators = collaborators,
                        onInviteClick = { /* Share code feedback handled */ },
                        onSimulateActivity = onSimulateCollab
                    )
                }
            }
        }

        // Activity Feed Drawer Toggle
        if (playlist.isCollaborative && showActivityFeed) {
            item {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp)
                        .clip(RoundedCornerShape(12.dp)),
                    color = SurfaceDark
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text(
                            text = "⚡ AKTIVITAS REAL-TIME TERBARU",
                            style = MaterialTheme.typography.labelSmall,
                            color = SpotifyGreen,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        if (collabEvents.isEmpty()) {
                            Text(
                                text = "Belum ada aktivitas baru di room ini.",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextMuted
                            )
                        } else {
                            collabEvents.take(5).forEach { event ->
                                Text(
                                    text = "• ${event.userName}: ${event.actionType.name.replace("_", " ")} \"${event.targetTitle}\"",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                    fontSize = 11.sp,
                                    modifier = Modifier.padding(vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Control Buttons Row (Download, Play All, Shuffle)
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onDownloadPlaylist) {
                        Icon(
                            imageVector = if (playlist.isOfflineDownloaded) Icons.Default.CheckCircle else Icons.Default.Download,
                            contentDescription = "Unduh Semua Lagu",
                            tint = if (playlist.isOfflineDownloaded) SpotifyGreen else TextPrimary,
                            modifier = Modifier.size(28.dp)
                        )
                    }

                    Spacer(modifier = Modifier.width(6.dp))

                    Surface(
                        color = SurfaceCard,
                        shape = RoundedCornerShape(20.dp),
                        modifier = Modifier.clickable { onShuffleAllClick() }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Shuffle,
                                contentDescription = "Acak Semua",
                                tint = SpotifyGreen,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = "Putar Acak",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = TextPrimary
                            )
                        }
                    }
                }

                // Play Button (Large Spotify Green Circle)
                IconButton(
                    onClick = onPlayAllClick,
                    modifier = Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(SpotifyGreen)
                ) {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = "Putar Semua",
                        tint = ObsidianBlack,
                        modifier = Modifier.size(34.dp)
                    )
                }
            }
        }

        // Tracks List with Real-time Upvotes
        if (tracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(40.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = "Belum ada lagu di playlist ini.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary
                        )
                        Text(
                            text = "Tambahkan lagu dari Beranda atau fitur AI DJ!",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextMuted,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }
        } else {
            items(tracks) { track ->
                Box(modifier = Modifier.padding(horizontal = 12.dp)) {
                    TrackListItem(
                        track = track,
                        isPlaying = isPlaying,
                        isCurrentTrack = currentTrack?.id == track.id,
                        onTrackClick = { onTrackClick(track) },
                        onFavoriteClick = { onToggleFavorite(track) },
                        onDownloadClick = { onToggleDownload(track) },
                        onOptionsClick = { onRemoveTrack(track) },
                        isCollabMode = playlist.isCollaborative,
                        upvotes = 12,
                        onUpvoteClick = { onUpvoteTrack(track) }
                    )
                }
            }
        }
    }
}
