package com.headphone.music

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.foundation.Image
import coil3.compose.AsyncImage
import coil3.compose.rememberAsyncImagePainter
import android.net.Uri
import android.widget.VideoView

fun formatDuration(ms: Long): String {
    if (ms <= 0) return ""
    val totalSeconds = ms / 1000
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

fun formatCount(count: Long): String = when {
    count >= 1_000_000 -> "%.1fM".format(count / 1_000_000.0)
    count >= 1_000 -> "%.1fK".format(count / 1_000.0)
    else -> count.toString()
}

@Composable
fun CoverArt(
    url: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 16.dp,
    contentScale: ContentScale = ContentScale.Crop,
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(corner))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color(0xFF2A2344), Color(0xFF171827))
                )
            )
            .border(1.dp, Color(0x22FFFFFF), RoundedCornerShape(corner)),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = Icons.Rounded.LibraryMusic,
            contentDescription = null,
            tint = Color(0x55FFFFFF),
            modifier = Modifier.size(34.dp)
        )
        if (!url.isNullOrBlank()) {
            AsyncImage(
                model = url,
                contentDescription = "Cover art",
                contentScale = contentScale,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

fun isVideoUrl(url: String?): Boolean {
    val u = url?.lowercase() ?: return false
    return u.endsWith(".mp4") || u.endsWith(".webm") || u.endsWith(".mov") || u.endsWith(".m4v")
}

/** Plays a looping muted MP4/WebM animated cover inline. */
@Composable
fun VideoCover(url: String, modifier: Modifier = Modifier) {
    AndroidView(
        factory = { ctx ->
            VideoView(ctx).apply {
                setVideoURI(Uri.parse(url))
                setOnPreparedListener { mp ->
                    mp.isLooping = true
                    mp.setVolume(0f, 0f)
                    start()
                }
            }
        },
        modifier = modifier
    )
}

/** Animated cover: GIF/WebP via Coil, video via ExoPlayer, falling back to static art. */
@Composable
fun AnimatedOrStaticCover(
    animatedUrl: String?,
    coverUrl: String?,
    modifier: Modifier = Modifier,
    corner: Dp = 24.dp,
) {
    val mediaUrl = animatedUrl?.takeIf { it.isNotBlank() } ?: coverUrl
    if (isVideoUrl(mediaUrl)) {
        Box(
            modifier = modifier
                .clip(RoundedCornerShape(corner))
                .background(Color.Black)
                .border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(corner))
        ) {
            VideoCover(url = mediaUrl!!, modifier = Modifier.fillMaxSize())
        }
    } else {
        CoverArt(url = mediaUrl, modifier = modifier, corner = corner)
    }
}

@Composable
fun StatusBadge(status: String) {
    val (label, color) = when (status.lowercase()) {
        "approved" -> "Approved & Live on HeadPhone" to Color(0xFF4ADE80)
        "rejected" -> "Rejected" to Color(0xFFF87171)
        else -> "Pending Review" to CVNTGold
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(text = label, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.W700)
    }
}

@Composable
fun VerifiedBadge(modifier: Modifier = Modifier, tint: Color = Color(0xFF4DA3FF)) {
    Icon(
        imageVector = Icons.Rounded.Verified,
        contentDescription = "Verified artist",
        tint = tint,
        modifier = modifier.size(18.dp)
    )
}

@Composable
fun ArtistAvatar(artist: Artist, size: Dp = 96.dp, onClick: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .width(110.dp)
            .clickable(onClick = onClick)
    ) {
        Box(
            modifier = Modifier
                .size(size)
                .clip(CircleShape)
                .background(Color(0x33FFFFFF))
                .border(1.dp, Color(0x33FFFFFF), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = artist.displayName.take(1).uppercase(),
                color = Color.White,
                style = MaterialTheme.typography.headlineMedium
            )
            if (!artist.avatarUrl.isNullOrBlank()) {
                AsyncImage(
                    model = artist.avatarUrl,
                    contentDescription = artist.displayName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
            Text(
                text = artist.displayName,
                color = Color.White,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
            if (artist.verified) {
                Spacer(Modifier.width(3.dp))
                VerifiedBadge(Modifier.size(13.dp))
            }
        }
    }
}

@Composable
fun ReleaseCard(release: Release, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .width(148.dp)
            .clickable(onClick = onClick)
    ) {
        Box {
            CoverArt(release.coverUrl, Modifier.size(148.dp), corner = 20.dp)
            if (!release.animatedCoverUrl.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(8.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Color(0xAA000000))
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                ) {
                    Text("LIVE COVER", color = Color.White, style = MaterialTheme.typography.labelSmall, fontSize = 8.sp)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            release.title,
            color = Color.White,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            "${release.releaseType} · ${release.artist?.displayName ?: "CVNT Artist"}",
            color = GlassMuted,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun TrackRow(
    track: Track,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    showCover: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (showCover) {
            CoverArt(track.coverUrl, Modifier.size(52.dp), corner = 12.dp)
            Spacer(Modifier.width(12.dp))
        } else {
            Text(
                track.trackNumber.toString(),
                color = GlassMuted,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.width(26.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    track.title,
                    color = Color.White,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (track.explicit) {
                    Spacer(Modifier.width(6.dp))
                    Box(
                        Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0x33FFFFFF))
                            .padding(horizontal = 4.dp, vertical = 1.dp)
                    ) {
                        Text("E", color = GlassMuted, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
            Text(
                track.artistName.ifBlank { "CVNT Artist" },
                color = GlassMuted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        if (trailing != null) {
            trailing()
        } else {
            val duration = formatDuration(track.durationMs)
            if (duration.isNotEmpty()) {
                Text(duration, color = GlassMuted, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}

@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            title,
            color = Color.White,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.weight(1f)
        )
        action?.invoke()
    }
}

@Composable
fun EmptyState(text: String, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = GlassMuted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun LogoImage(url: String?, modifier: Modifier = Modifier, height: Dp = 120.dp) {
    if (!url.isNullOrBlank()) {
        Image(
            painter = rememberAsyncImagePainter(model = url),
            contentDescription = "Artist logo",
            contentScale = ContentScale.Fit,
            filterQuality = FilterQuality.None,
            modifier = modifier
                .height(height.coerceIn(84.dp, 156.dp))
                .widthIn(max = 340.dp)
                .padding(horizontal = 4.dp)
        )
    }
}
