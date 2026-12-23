package com.headphone.music

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LibraryMusic
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Supabase.init(applicationContext)
        setContent {
            HeadPhoneTheme {
                HeadPhoneRoot()
            }
        }
    }
}

private fun loadRecentIds(context: Context): List<String> {
    val raw = context.getSharedPreferences("headphone_prefs", Context.MODE_PRIVATE)
        .getString("recent_ids", "[]") ?: "[]"
    return try {
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { array.optString(it).takeIf { s -> s.isNotBlank() } }
    } catch (_: Throwable) {
        emptyList()
    }
}

private fun saveRecentIds(context: Context, ids: List<String>) {
    val array = JSONArray()
    ids.forEach { array.put(it) }
    context.getSharedPreferences("headphone_prefs", Context.MODE_PRIVATE)
        .edit().putString("recent_ids", array.toString()).apply()
}

@Composable
fun HeadPhoneRoot() {
    val context = LocalContext.current
    var releases by remember { mutableStateOf<List<Release>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }
    var tab by rememberSaveable { mutableStateOf(0) }
    var query by rememberSaveable { mutableStateOf("") }
    var selectedArtist by remember { mutableStateOf<Artist?>(null) }
    var showAdmin by remember { mutableStateOf(false) }
    var showNowPlaying by remember { mutableStateOf(false) }
    var recentIds by remember { mutableStateOf(loadRecentIds(context)) }

    LaunchedEffect(Unit) {
        MusicPlayer.connect(context)
    }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        try {
            releases = Supabase.fetchApprovedReleases()
        } catch (e: Throwable) {
            error = e.message ?: "Could not reach the HeadPhone catalog"
        } finally {
            loading = false
        }
    }

    val currentTrack = MusicPlayer.currentTrack
    LaunchedEffect(currentTrack?.id) {
        if (currentTrack != null) {
            val updated = listOf(currentTrack.id) + recentIds.filter { it != currentTrack.id }
            recentIds = updated.take(20)
            saveRecentIds(context, recentIds)
        }
    }

    val allTracks = releases.flatMap { it.tracks }
    val artists = releases.mapNotNull { it.artist }.distinctBy { it.id }
        .sortedByDescending { it.verified }
    val recentTracks = recentIds.mapNotNull { id -> allTracks.firstOrNull { it.id == id } }
    val topTracks = allTracks.sortedByDescending { it.playCount }.take(12)

    val play: (Track, List<Track>, Release?) -> Unit = { track, queue, release ->
        MusicPlayer.play(track, queue, release)
        showNowPlaying = true
    }

    val artist = selectedArtist
    val adminVisible = showAdmin && BuildConfig.IS_ADMIN

    BackHandler(enabled = artist != null || adminVisible || tab != 0 || showNowPlaying) {
        when {
            showNowPlaying -> showNowPlaying = false
            artist != null -> selectedArtist = null
            adminVisible -> showAdmin = false
            tab != 0 -> tab = 0
        }
    }

    LiquidGlassBackdrop {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            when {
                artist != null -> {
                    ArtistScreen(
                        artist = artist,
                        releases = releases,
                        onBack = { selectedArtist = null },
                        onPlay = { track, queue, release -> play(track, queue, release) }
                    )
                }
                adminVisible -> {
                    AdminApprovalScreen(
                        onClose = { showAdmin = false },
                        onChanged = { reloadKey++ }
                    )
                }
                else -> {
                    val adminClick: (() -> Unit)? = if (BuildConfig.IS_ADMIN) { { showAdmin = true } } else null
                    TopBar(onAdmin = adminClick)
                    Box(Modifier.weight(1f)) {
                        when (tab) {
                            0 -> HomeTab(
                                releases = releases,
                                artists = artists,
                                recentTracks = recentTracks,
                                topTracks = topTracks,
                                loading = loading,
                                error = error,
                                onRetry = { reloadKey++ },
                                onArtist = { selectedArtist = it },
                                onPlay = { track, release -> play(track, release.tracks, release) }
                            )
                            1 -> SearchTab(
                                query = query,
                                onQueryChange = { query = it },
                                releases = releases,
                                artists = artists,
                                onArtist = { selectedArtist = it },
                                onPlay = { track, release -> play(track, release.tracks, release) }
                            )
                            else -> LibraryTab(
                                recentTracks = recentTracks,
                                releases = releases,
                                topTracks = topTracks,
                                onArtist = { selectedArtist = it },
                                onPlay = { track, release -> play(track, release.tracks, release) }
                            )
                        }
                    }
                }
            }

            if (artist == null && !adminVisible) {
                currentTrack?.let { track ->
                    MiniPlayer(
                        track = track,
                        onClick = { showNowPlaying = true }
                    )
                }
                BottomNavBar(
                    tab = tab,
                    onSelect = { tab = it }
                )
            }
        }

        if (showNowPlaying && currentTrack != null) {
            NowPlayingSheet(
                track = currentTrack,
                release = MusicPlayer.currentRelease ?: releases.firstOrNull { it.tracks.any { t -> t.id == currentTrack.id } },
                onDismiss = { showNowPlaying = false }
            )
        }
    }
}

@Composable
private fun TopBar(onAdmin: (() -> Unit)?) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                "HeadPhone",
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.W800
            )
            Text(
                "Powered by CVNT",
                style = MaterialTheme.typography.labelSmall,
                color = GlassMuted,
                letterSpacing = 1.4.sp
            )
        }
        if (onAdmin != null) {
            IconButton(
                onClick = onAdmin,
                modifier = Modifier
                    .size(44.dp)
                    .glass(22.dp, tint = Color(0x2AF5C451), borderColor = Color(0x55F5C451))
            ) {
                Icon(Icons.Rounded.Shield, contentDescription = "CVNT approval dashboard", tint = CVNTGold)
            }
        }
    }
}

@Composable
private fun HomeTab(
    releases: List<Release>,
    artists: List<Artist>,
    recentTracks: List<Track>,
    topTracks: List<Track>,
    loading: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onArtist: (Artist) -> Unit,
    onPlay: (Track, Release) -> Unit,
) {
    if (loading && releases.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
        return
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        if (error != null) {
            item {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    Text(error, color = Color(0xFFFF9B9B), style = MaterialTheme.typography.bodyMedium)
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "Tap to retry",
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clickable { onRetry() }
                    )
                }
            }
        }
        if (releases.isEmpty() && error == null) {
            item { EmptyState("No approved releases yet. CVNT is reviewing new music.") }
        }
        if (releases.isNotEmpty()) {
            item { SectionTitle("New Releases") }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    items(releases.size) { index ->
                        val release = releases[index]
                        ReleaseCard(
                            release = release,
                            onClick = {
                                val first = release.tracks.firstOrNull()
                                if (first != null) onPlay(first, release)
                                else release.artist?.let(onArtist)
                            }
                        )
                    }
                }
            }
        }
        if (artists.isNotEmpty()) {
            item {
                Spacer(Modifier.height(10.dp))
                SectionTitle("Featured Artists")
            }
            item {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(artists.size) { index ->
                        ArtistAvatar(artist = artists[index], onClick = { onArtist(artists[index]) })
                    }
                }
            }
        }
        if (recentTracks.isNotEmpty()) {
            item {
                Spacer(Modifier.height(10.dp))
                SectionTitle("Recently Played")
            }
            items(recentTracks.size) { index ->
                val track = recentTracks[index]
                val release = releases.firstOrNull { it.id == track.releaseId } ?: releases.firstOrNull { r -> r.tracks.any { it.id == track.id } }
                TrackRow(
                    track = track,
                    onClick = { if (release != null) onPlay(track, release) },
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
            }
        }
        if (topTracks.isNotEmpty()) {
            item {
                Spacer(Modifier.height(10.dp))
                SectionTitle("Top Tracks")
            }
            items(topTracks.size) { index ->
                val track = topTracks[index]
                val release = releases.firstOrNull { it.id == track.releaseId } ?: releases.firstOrNull { r -> r.tracks.any { it.id == track.id } }
                TrackRow(
                    track = track,
                    onClick = { if (release != null) onPlay(track, release) },
                    showCover = true,
                    modifier = Modifier.padding(horizontal = 10.dp),
                    trailing = {
                        Text(
                            "${formatCount(track.playCount)} plays",
                            color = GlassMuted,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                )
            }
        }
    }
}

@Composable
private fun SearchTab(
    query: String,
    onQueryChange: (String) -> Unit,
    releases: List<Release>,
    artists: List<Artist>,
    onArtist: (Artist) -> Unit,
    onPlay: (Track, Release) -> Unit,
) {
    val q = query.trim().lowercase()
    val matchedArtists = if (q.isBlank()) emptyList() else artists.filter {
        it.displayName.lowercase().contains(q) || it.username.lowercase().contains(q)
    }
    val matchedReleases = if (q.isBlank()) emptyList() else releases.filter {
        it.title.lowercase().contains(q) || (it.genre?.lowercase()?.contains(q) == true) ||
            (it.artist?.displayName?.lowercase()?.contains(q) == true) ||
            it.tracks.any { t -> t.title.lowercase().contains(q) }
    }
    val matchedTracks = if (q.isBlank()) emptyList() else releases.flatMap { release ->
        release.tracks.filter { it.title.lowercase().contains(q) }.map { it to release }
    }

    Column(Modifier.fillMaxSize()) {
        TextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text("Artists, albums, tracks", color = GlassMuted) },
            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null, tint = GlassMuted) },
            singleLine = true,
            shape = RoundedCornerShape(18.dp),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color(0x1FFFFFFF),
                unfocusedContainerColor = Color(0x14FFFFFF),
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = Color.White
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
        )
        if (q.isBlank()) {
            EmptyState("Search every CVNT-approved artist, release and track.")
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                if (matchedArtists.isNotEmpty()) {
                    item { SectionTitle("Artists") }
                    items(matchedArtists.size) { index ->
                        val a = matchedArtists[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onArtist(a) }
                                .padding(horizontal = 18.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ArtistAvatar(artist = a, size = 46.dp, onClick = { onArtist(a) })
                            Spacer(Modifier.width(10.dp))
                            Text(a.displayName, color = Color.White, style = MaterialTheme.typography.titleSmall)
                            if (a.verified) {
                                Spacer(Modifier.width(6.dp))
                                VerifiedBadge()
                            }
                        }
                    }
                }
                if (matchedReleases.isNotEmpty()) {
                    item { SectionTitle("Releases") }
                    items(matchedReleases.size) { index ->
                        val release = matchedReleases[index]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    release.tracks.firstOrNull()?.let { onPlay(it, release) }
                                }
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CoverArt(release.coverUrl, Modifier.size(58.dp), corner = 14.dp)
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(release.title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    "${release.releaseType} · ${release.artist?.displayName ?: "CVNT Artist"}",
                                    color = GlassMuted,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                if (matchedTracks.isNotEmpty()) {
                    item { SectionTitle("Tracks") }
                    items(matchedTracks.size) { index ->
                        val (track, release) = matchedTracks[index]
                        TrackRow(
                            track = track,
                            onClick = { onPlay(track, release) },
                            modifier = Modifier.padding(horizontal = 10.dp)
                        )
                    }
                }
                if (matchedArtists.isEmpty() && matchedReleases.isEmpty() && matchedTracks.isEmpty()) {
                    item { EmptyState("No results for \"$query\"") }
                }
            }
        }
    }
}

@Composable
private fun LibraryTab(
    recentTracks: List<Track>,
    releases: List<Release>,
    topTracks: List<Track>,
    onArtist: (Artist) -> Unit,
    onPlay: (Track, Release) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(bottom = 24.dp)
    ) {
        item {
            Text(
                "Library",
                style = MaterialTheme.typography.headlineLarge,
                color = Color.White,
                modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp)
            )
        }
        if (recentTracks.isNotEmpty()) {
            item { SectionTitle("Recently Played") }
            items(recentTracks.size) { index ->
                val track = recentTracks[index]
                val release = releases.firstOrNull { it.id == track.releaseId } ?: releases.firstOrNull { r -> r.tracks.any { it.id == track.id } }
                TrackRow(
                    track = track,
                    onClick = { if (release != null) onPlay(track, release) },
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
            }
        }
        item { SectionTitle("Artists") }
        items(releases.mapNotNull { it.artist }.distinctBy { it.id }.size) { index ->
            val a = releases.mapNotNull { it.artist }.distinctBy { it.id }[index]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onArtist(a) }
                    .padding(horizontal = 18.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                ArtistAvatar(artist = a, size = 48.dp, onClick = { onArtist(a) })
                Spacer(Modifier.width(8.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(a.displayName, color = Color.White, style = MaterialTheme.typography.titleSmall)
                        if (a.verified) {
                            Spacer(Modifier.width(6.dp))
                            VerifiedBadge()
                        }
                    }
                    Text("Artist", color = GlassMuted, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        item { SectionTitle("All Approved Releases") }
        items(releases.size) { index ->
            val release = releases[index]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { release.tracks.firstOrNull()?.let { onPlay(it, release) } }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CoverArt(release.coverUrl, Modifier.size(54.dp), corner = 14.dp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(release.title, color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${release.releaseType} · ${release.tracks.size} track${if (release.tracks.size == 1) "" else "s"}",
                        color = GlassMuted,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
        if (topTracks.isNotEmpty()) {
            item { SectionTitle("Top Tracks") }
            items(topTracks.size) { index ->
                val track = topTracks[index]
                val release = releases.firstOrNull { it.id == track.releaseId } ?: releases.firstOrNull { r -> r.tracks.any { it.id == track.id } }
                TrackRow(
                    track = track,
                    onClick = { if (release != null) onPlay(track, release) },
                    trailing = {
                        Text("${formatCount(track.playCount)} plays", color = GlassMuted, style = MaterialTheme.typography.bodySmall)
                    },
                    modifier = Modifier.padding(horizontal = 10.dp)
                )
            }
        }
        if (releases.isEmpty() && recentTracks.isEmpty()) {
            item { EmptyState("Your library is empty. Play approved CVNT releases to fill it.") }
        }
    }
}

@Composable
private fun MiniPlayer(track: Track, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .glass(22.dp, tint = Color(0x2AFFFFFF))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CoverArt(track.coverUrl, Modifier.size(44.dp), corner = 12.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.title,
                color = Color.White,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                track.artistName.ifBlank { "CVNT Artist" },
                color = GlassMuted,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconButton(onClick = { MusicPlayer.togglePlayPause() }) {
            Icon(
                imageVector = if (MusicPlayer.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                contentDescription = if (MusicPlayer.isPlaying) "Pause" else "Play",
                tint = Color.White
            )
        }
        IconButton(onClick = { MusicPlayer.skipNext() }) {
            Icon(Icons.Rounded.SkipNext, contentDescription = "Next", tint = Color.White)
        }
    }
}

@Composable
private fun BottomNavBar(tab: Int, onSelect: (Int) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 14.dp, vertical = 8.dp)
            .glass(28.dp, tint = Color(0x30FFFFFF))
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val items = listOf(
            Triple("Home", Icons.Rounded.Home, 0),
            Triple("Search", Icons.Rounded.Search, 1),
            Triple("Library", Icons.Rounded.LibraryMusic, 2)
        )
        items.forEach { (label, icon, index) ->
            val selected = tab == index
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier
                    .weight(1f)
                    .clickable { onSelect(index) }
                    .padding(vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .then(if (selected) Modifier.glass(23.dp, tint = Color(0x33FFFFFF)) else Modifier),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        icon,
                        contentDescription = label,
                        tint = if (selected) Color.White else GlassMuted
                    )
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    label,
                    color = if (selected) Color.White else GlassMuted,
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }
    }
}
