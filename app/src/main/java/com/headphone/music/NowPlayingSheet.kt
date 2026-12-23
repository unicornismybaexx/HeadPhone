package com.headphone.music

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingSheet(
    track: Track,
    release: Release?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = Color.Transparent,
        dragHandle = null
    ) {
        NowPlayingContent(track = track, release = release, onClose = onDismiss)
    }
}

@Composable
fun NowPlayingContent(track: Track, release: Release?, onClose: (() -> Unit)? = null) {
    var positionMs by remember { mutableLongStateOf(0L) }
    var dragFraction by remember { mutableFloatStateOf(-1f) }
    val duration = MusicPlayer.duration().coerceAtLeast(track.durationMs)

    LaunchedEffect(track.id) {
        while (true) {
            if (dragFraction < 0f) positionMs = MusicPlayer.currentPosition()
            delay(400)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(topStart = 32.dp, topEnd = 32.dp))
            .background(
                Brush.verticalGradient(listOf(Color(0xF21C1830), Color(0xFA0B0B12)))
            )
            .navigationBarsPadding()
            .padding(horizontal = 22.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (onClose != null) {
                IconButton(onClick = onClose) {
                    Icon(Icons.Rounded.ExpandMore, contentDescription = "Close now playing", tint = Color.White)
                }
            }
            Text(
                "NOW PLAYING",
                style = MaterialTheme.typography.labelSmall,
                color = GlassMuted,
                modifier = Modifier.weight(1f),
                fontWeight = FontWeight.W700
            )
            if (release != null && release.releaseType.isNotBlank()) {
                Text(release.releaseType.uppercase(), style = MaterialTheme.typography.labelSmall, color = GlassMuted)
            }
        }
        Spacer(Modifier.height(10.dp))
        AnimatedOrStaticCover(
            animatedUrl = release?.animatedCoverUrl ?: track.animatedCoverUrl,
            coverUrl = release?.coverUrl ?: track.coverUrl,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
            corner = 28.dp
        )
        Spacer(Modifier.height(18.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    track.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    "${release?.artist?.displayName ?: track.artistName.ifBlank { "CVNT Artist" }} · ${release?.title ?: track.releaseTitle}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = GlassMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (track.explicit) {
                Box(
                    Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0x33FFFFFF))
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text("EXPLICIT", color = GlassMuted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        val total = duration.coerceAtLeast(1L)
        val fraction = if (dragFraction >= 0f) dragFraction else (positionMs.toFloat() / total).coerceIn(0f, 1f)
        Slider(
            value = fraction,
            onValueChange = { dragFraction = it },
            onValueChangeFinished = {
                if (dragFraction >= 0f) {
                    val target = (dragFraction * total).toLong()
                    MusicPlayer.seekTo(target)
                    positionMs = target
                }
                dragFraction = -1f
            },
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = Color.White,
                inactiveTrackColor = Color(0x44FFFFFF)
            )
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            val shown = if (dragFraction >= 0f) (dragFraction * total).toLong() else positionMs
            Text(formatDuration(shown), color = GlassMuted, style = MaterialTheme.typography.labelSmall)
            Text(formatDuration(duration), color = GlassMuted, style = MaterialTheme.typography.labelSmall)
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = { MusicPlayer.skipPrevious() }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipPrevious, contentDescription = "Previous", tint = Color.White, modifier = Modifier.size(38.dp))
            }
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(Color(0x33FFFFFF)),
                contentAlignment = Alignment.Center
            ) {
                IconButton(onClick = { MusicPlayer.togglePlayPause() }) {
                    Icon(
                        imageVector = if (MusicPlayer.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (MusicPlayer.isPlaying) "Pause" else "Play",
                        tint = Color.White,
                        modifier = Modifier.size(42.dp)
                    )
                }
            }
            IconButton(onClick = { MusicPlayer.skipNext() }, modifier = Modifier.size(56.dp)) {
                Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White, modifier = Modifier.size(38.dp))
            }
        }
        Spacer(Modifier.height(14.dp))
    }
}
