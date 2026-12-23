package com.headphone.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import kotlinx.coroutines.launch

@Composable
fun AdminApprovalScreen(
    onClose: () -> Unit,
    onChanged: () -> Unit,
) {
    var pending by remember { mutableStateOf<List<Release>>(emptyList()) }
    var users by remember { mutableStateOf<List<Artist>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var rejectTarget by remember { mutableStateOf<Release?>(null) }
    var rejectNote by remember { mutableStateOf("") }
    var busyId by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        try {
            pending = Supabase.fetchPendingReleases()
            users = Supabase.fetchAllUsers()
        } catch (e: Throwable) {
            error = e.message ?: "Could not load the CVNT approval queue"
        } finally {
            loading = false
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onClose,
                modifier = Modifier
                    .size(42.dp)
                    .glass(21.dp)
            ) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Icon(Icons.Rounded.Shield, contentDescription = null, tint = CVNTGold)
            Spacer(Modifier.width(8.dp))
            Column {
                Text("CVNT Label Approval", style = MaterialTheme.typography.titleMedium, color = Color.White)
                Text("Pending queue · ${pending.size} waiting", style = MaterialTheme.typography.bodySmall, color = GlassMuted)
            }
        }

        if (error != null) {
            Text(
                error!!,
                color = Color(0xFFFF8A8A),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
            )
        }

        when {
            loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Color.White)
            }
            pending.isEmpty() -> LazyColumn(Modifier.fillMaxSize()) {
                item { EmptyState("No pending releases. The queue is clear.") }
                item {
                    ArtistVerificationSection(
                        users = users,
                        onToggle = { user, verified ->
                            scope.launch {
                                try {
                                    Supabase.setVerified(user.id, verified)
                                    reloadKey++
                                    onChanged()
                                } catch (e: Throwable) {
                                    error = e.message
                                }
                            }
                        }
                    )
                }
            }
            else -> LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 160.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                items(pending.size) { index ->
                    val release = pending[index]
                    val artist = release.artist
                    PendingReleaseCard(
                        release = release,
                        busy = busyId == release.id,
                        onPlay = { track -> MusicPlayer.play(track, release.tracks, release) },
                        onApprove = {
                            busyId = release.id
                            scope.launch {
                                try {
                                    Supabase.approveRelease(release.id)
                                    reloadKey++
                                    onChanged()
                                } catch (e: Throwable) {
                                    error = e.message
                                } finally {
                                    busyId = null
                                }
                            }
                        },
                        onReject = {
                            rejectTarget = release
                            rejectNote = ""
                        },
                        verified = artist?.verified == true,
                        onToggleVerified = {
                            if (artist != null) {
                                scope.launch {
                                    try {
                                        Supabase.setVerified(artist.id, !artist.verified)
                                        reloadKey++
                                        onChanged()
                                    } catch (e: Throwable) {
                                        error = e.message
                                    }
                                }
                            }
                        }
                    )
                }
                item {
                    ArtistVerificationSection(
                        users = users,
                        onToggle = { user, verified ->
                            scope.launch {
                                try {
                                    Supabase.setVerified(user.id, verified)
                                    reloadKey++
                                    onChanged()
                                } catch (e: Throwable) {
                                    error = e.message
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    val target = rejectTarget
    if (target != null) {
        AlertDialog(
            onDismissRequest = { rejectTarget = null },
            containerColor = Color(0xFF171722),
            titleContentColor = Color.White,
            textContentColor = GlassMuted,
            title = { Text("Reject \"${target.title}\"") },
            text = {
                OutlinedTextField(
                    value = rejectNote,
                    onValueChange = { rejectNote = it },
                    label = { Text("Note for the artist") },
                    minLines = 3
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    busyId = target.id
                    val note = rejectNote.ifBlank { "Rejected by CVNT" }
                    rejectTarget = null
                    scope.launch {
                        try {
                            Supabase.rejectRelease(target.id, note)
                            reloadKey++
                            onChanged()
                        } catch (e: Throwable) {
                            error = e.message
                        } finally {
                            busyId = null
                        }
                    }
                }) { Text("Reject with Note", color = Color(0xFFFF8A8A)) }
            },
            dismissButton = {
                TextButton(onClick = { rejectTarget = null }) { Text("Cancel", color = Color.White) }
            }
        )
    }
}

@Composable
private fun PendingReleaseCard(
    release: Release,
    busy: Boolean,
    onPlay: (Track) -> Unit,
    onApprove: () -> Unit,
    onReject: () -> Unit,
    verified: Boolean,
    onToggleVerified: () -> Unit,
) {
    val artist = release.artist
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .glass(26.dp, tint = Color(0x18FFFFFF))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(Color(0x33FFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                Text((artist?.displayName ?: "A").take(1).uppercase(), color = Color.White)
                if (!artist?.avatarUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = artist!!.avatarUrl,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        artist?.displayName ?: "Unknown Artist",
                        color = Color.White,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.W700
                    )
                    if (artist?.verified == true) {
                        Spacer(Modifier.width(6.dp))
                        VerifiedBadge()
                    }
                }
                Text("@${artist?.username ?: "artist"}", color = GlassMuted, style = MaterialTheme.typography.bodySmall)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text("Verified Artist", color = GlassMuted, style = MaterialTheme.typography.labelSmall)
                Switch(
                    checked = verified,
                    onCheckedChange = { onToggleVerified() },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF4DA3FF),
                        uncheckedThumbColor = Color(0xFFB0B0BC),
                        uncheckedTrackColor = Color(0x44FFFFFF)
                    )
                )
            }
        }

        Row(verticalAlignment = Alignment.CenterVertically) {
            CoverArt(release.coverUrl, Modifier.size(96.dp), corner = 18.dp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(release.title, style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(
                    listOfNotNull(release.releaseType, release.genre, release.releaseDate).joinToString(" · "),
                    style = MaterialTheme.typography.bodySmall,
                    color = GlassMuted
                )
                Spacer(Modifier.height(6.dp))
                StatusBadge(release.status)
                if (!release.adminNote.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text("Note: ${release.adminNote}", style = MaterialTheme.typography.bodySmall, color = GlassMuted)
                }
            }
        }

        if (!release.animatedCoverUrl.isNullOrBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Animated cover", color = GlassMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(112.dp))
                AnimatedOrStaticCover(
                    animatedUrl = release.animatedCoverUrl,
                    coverUrl = release.coverUrl,
                    modifier = Modifier.size(128.dp),
                    corner = 18.dp
                )
            }
        }
        if (!artist?.bannerUrl.isNullOrBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Artist banner", color = GlassMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(112.dp))
                Box(
                    Modifier
                        .size(width = 190.dp, height = 80.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(Color(0x22FFFFFF))
                ) {
                    AsyncImage(
                        model = artist!!.bannerUrl,
                        contentDescription = "Banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }
        if (!artist?.logoUrl.isNullOrBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Artist logo", color = GlassMuted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.width(112.dp))
                Box(
                    Modifier
                        .glass(16.dp, tint = Color(0x14FFFFFF))
                        .padding(8.dp)
                ) {
                    Box(Modifier.size(width = 190.dp, height = 84.dp), contentAlignment = Alignment.Center) {
                        AsyncImage(
                            model = artist!!.logoUrl,
                            contentDescription = "Transparent logo",
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            release.tracks.forEach { track ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onPlay(track) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = "Preview", tint = Color.White, modifier = Modifier.size(22.dp))
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text(track.title, color = Color.White, style = MaterialTheme.typography.titleSmall)
                        Text(
                            listOfNotNull(
                                formatDuration(track.durationMs).ifBlank { null },
                                if (track.explicit) "Explicit" else null
                            ).joinToString(" · ").ifBlank { "Track ${track.trackNumber}" },
                            color = GlassMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = Color(0x33FFFFFF), modifier = Modifier.size(18.dp))
                }
            }
        }

        if (busy) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onApprove,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF163D2B),
                        contentColor = Color(0xFF6EF2A4)
                    ),
                    contentPadding = PaddingValues(vertical = 13.dp)
                ) {
                    Text("Approve & Publish to HeadPhone", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.W700)
                }
                OutlinedButton(
                    onClick = onReject,
                    shape = RoundedCornerShape(16.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, Color(0x66F87171)),
                    contentPadding = PaddingValues(vertical = 13.dp, horizontal = 12.dp)
                ) {
                    Text("Reject with Note", color = Color(0xFFFF9B9B), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ArtistVerificationSection(
    users: List<Artist>,
    onToggle: (Artist, Boolean) -> Unit,
) {
    val artists = users.filter { it.role != "cvnt_admin" }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp)
            .glass(24.dp, tint = Color(0x12FFFFFF))
            .navigationBarsPadding()
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text("Artist Verification", color = Color.White, style = MaterialTheme.typography.titleMedium)
        if (artists.isEmpty()) {
            Text("No artists yet.", color = GlassMuted, style = MaterialTheme.typography.bodySmall)
        }
        artists.forEach { user ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "${user.displayName}  @${user.username}",
                    color = Color.White,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.weight(1f)
                )
                if (user.verified) VerifiedBadge()
                Spacer(Modifier.width(6.dp))
                Switch(
                    checked = user.verified,
                    onCheckedChange = { onToggle(user, it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = Color(0xFF4DA3FF),
                        uncheckedThumbColor = Color(0xFFB0B0BC),
                        uncheckedTrackColor = Color(0x44FFFFFF)
                    )
                )
            }
        }
    }
}
