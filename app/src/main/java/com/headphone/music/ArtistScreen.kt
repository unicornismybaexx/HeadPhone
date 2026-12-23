package com.headphone.music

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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage

@Composable
fun ArtistScreen(
    artist: Artist,
    releases: List<Release>,
    onBack: () -> Unit,
    onPlay: (Track, List<Track>, Release) -> Unit,
) {
    val artistReleases = releases.filter { it.artistId == artist.id }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 180.dp)
    ) {
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
                    .background(
                        Brush.verticalGradient(listOf(Color(0xFF2B2147), Color(0xFF10101C)))
                    )
            ) {
                if (!artist.bannerUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = artist.bannerUrl,
                        contentDescription = "Artist banner",
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0x33000000), Color(0x22000000), Color(0xEE0A0A12))
                            )
                        )
                )
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .statusBarsPadding()
                        .padding(12.dp)
                        .size(42.dp)
                        .glass(21.dp)
                ) {
                    Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
                }
            }
        }
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(CircleShape)
                        .background(Color(0x33FFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        artist.displayName.take(1).uppercase(),
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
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
                Spacer(Modifier.height(14.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        artist.displayName,
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )
                    if (artist.verified) {
                        Spacer(Modifier.width(8.dp))
                        VerifiedBadge(Modifier.size(24.dp))
                    }
                }
                if (!artist.bio.isNullOrBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(
                        artist.bio,
                        style = MaterialTheme.typography.bodyMedium,
                        color = GlassMuted,
                        textAlign = TextAlign.Center
                    )
                }
                if (!artist.logoUrl.isNullOrBlank()) {
                    Spacer(Modifier.height(16.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .glass(24.dp, tint = Color(0x14FFFFFF))
                            .padding(vertical = 12.dp, horizontal = 8.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        LogoImage(artist.logoUrl, height = 132.dp)
                    }
                }
                Spacer(Modifier.height(22.dp))
            }
        }
        if (artistReleases.isEmpty()) {
            item { EmptyState("No approved releases yet.") }
        }
        items(artistReleases.size) { index ->
            val release = artistReleases[index]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .glass(24.dp, tint = Color(0x14FFFFFF))
                    .padding(12.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            val first = release.tracks.firstOrNull()
                            if (first != null) onPlay(first, release.tracks, release)
                        }
                ) {
                    CoverArt(release.coverUrl, Modifier.size(68.dp), corner = 16.dp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            release.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            listOfNotNull(
                                release.releaseType,
                                release.genre,
                                release.releaseDate
                            ).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = GlassMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(Color(0x2EFFFFFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Rounded.PlayArrow,
                            contentDescription = "Play ${release.title}",
                            tint = Color.White
                        )
                    }
                }
                if (release.tracks.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        release.tracks.forEach { track ->
                            TrackRow(
                                track = track,
                                onClick = { onPlay(track, release.tracks, release) },
                                showCover = true
                            )
                        }
                    }
                }
            }
        }
    }
}
