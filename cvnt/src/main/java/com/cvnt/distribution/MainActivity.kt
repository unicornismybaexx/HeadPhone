package com.cvnt.distribution

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ExitToApp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        CvntSupabase.init(applicationContext)
        setContent {
            CvntTheme {
                CvntRoot()
            }
        }
    }
}

private enum class CvntScreen { AUTH, DASHBOARD, PROFILE, NEW_RELEASE }

private fun saveSession(context: Context, artist: Artist?) {
    val prefs = context.getSharedPreferences("cvnt_session", Context.MODE_PRIVATE)
    if (artist == null) {
        prefs.edit().remove("user").apply()
        return
    }
    val json = JSONObject().apply {
        put("id", artist.id)
        put("username", artist.username)
        put("role", artist.role)
        put("artist_name", artist.artistName ?: "")
        put("bio", artist.bio ?: "")
        put("avatar_url", artist.avatarUrl ?: "")
        put("banner_url", artist.bannerUrl ?: "")
        put("logo_url", artist.logoUrl ?: "")
        put("verified", artist.verified)
    }
    prefs.edit().putString("user", json.toString()).apply()
}

private fun loadSession(context: Context): Artist? {
    val raw = context.getSharedPreferences("cvnt_session", Context.MODE_PRIVATE).getString("user", null) ?: return null
    return try {
        val json = JSONObject(raw)
        Artist(
            id = json.optString("id"),
            username = json.optString("username"),
            role = json.optString("role", "artist"),
            artistName = json.optString("artist_name").takeIf { it.isNotBlank() },
            bio = json.optString("bio").takeIf { it.isNotBlank() },
            avatarUrl = json.optString("avatar_url").takeIf { it.isNotBlank() },
            bannerUrl = json.optString("banner_url").takeIf { it.isNotBlank() },
            logoUrl = json.optString("logo_url").takeIf { it.isNotBlank() },
            verified = json.optBoolean("verified", false)
        ).takeIf { it.id.isNotBlank() }
    } catch (_: Throwable) {
        null
    }
}

private fun displayName(context: Context, uri: Uri): String {
    var name = uri.lastPathSegment ?: "file"
    try {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) cursor.getString(index)?.let { name = it }
            }
        }
    } catch (_: Throwable) {
    }
    return name
}

private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase()) {
    "png" -> "image/png"
    "webp" -> "image/webp"
    "gif" -> "image/gif"
    "jpg", "jpeg" -> "image/jpeg"
    "mp3" -> "audio/mpeg"
    "wav" -> "audio/wav"
    "flac" -> "audio/flac"
    "m4a" -> "audio/mp4"
    "mp4" -> "video/mp4"
    "webm" -> "video/webm"
    "mov" -> "video/quicktime"
    else -> "application/octet-stream"
}

private fun mimeFor(context: Context, uri: Uri): String {
    val fromResolver = context.contentResolver.getType(uri)
    return fromResolver?.takeIf { it.isNotBlank() } ?: guessMime(displayName(context, uri))
}

private fun extensionFor(mime: String, name: String): String {
    return when {
        mime.contains("png") -> "png"
        mime.contains("webp") -> "webp"
        mime.contains("gif") -> "gif"
        mime.contains("jpeg") || mime.contains("jpg") -> "jpg"
        mime.contains("mpeg") || mime.contains("mp3") -> "mp3"
        mime.contains("wav") -> "wav"
        mime.contains("flac") -> "flac"
        mime.contains("mp4") && mime.startsWith("audio") -> "m4a"
        mime.contains("mp4") -> "mp4"
        mime.contains("webm") -> "webm"
        else -> name.substringAfterLast('.', "bin").ifBlank { "bin" }
    }
}

private fun readBytes(context: Context, uri: Uri): ByteArray {
    return context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
        ?: throw CvntException("Could not read the selected file")
}

private fun durationOf(context: Context, uri: Uri): Long {
    return try {
        val retriever = MediaMetadataRetriever()
        retriever.setDataSource(context, uri)
        val value = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
        retriever.release()
        value
    } catch (_: Throwable) {
        0L
    }
}

@Composable
private fun CvntRoot() {
    val context = LocalContext.current
    var user by remember { mutableStateOf(loadSession(context)) }
    var screen by remember { mutableStateOf(if (user != null) CvntScreen.DASHBOARD else CvntScreen.AUTH) }

    BackHandler(enabled = user != null && screen != CvntScreen.DASHBOARD) {
        screen = CvntScreen.DASHBOARD
    }

    CvntBackdrop {
        when {
            user == null -> AuthScreen(onAuthed = { artist ->
                saveSession(context, artist)
                user = artist
                screen = CvntScreen.DASHBOARD
            })
            screen == CvntScreen.PROFILE -> ProfileScreen(
                user = user!!,
                onBack = { screen = CvntScreen.DASHBOARD },
                onSaved = { updated ->
                    saveSession(context, updated)
                    user = updated
                    screen = CvntScreen.DASHBOARD
                }
            )
            screen == CvntScreen.NEW_RELEASE -> NewReleaseScreen(
                user = user!!,
                onBack = { screen = CvntScreen.DASHBOARD },
                onSubmitted = { screen = CvntScreen.DASHBOARD }
            )
            else -> DashboardScreen(
                user = user!!,
                onRefreshUser = { fresh ->
                    if (fresh != null) {
                        saveSession(context, fresh)
                        user = fresh
                    }
                },
                onProfile = { screen = CvntScreen.PROFILE },
                onNewRelease = { screen = CvntScreen.NEW_RELEASE },
                onSignOut = {
                    saveSession(context, null)
                    user = null
                    screen = CvntScreen.AUTH
                }
            )
        }
    }
}

@Composable
private fun StudioField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true,
    password: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        singleLine = singleLine,
        visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
        shape = RoundedCornerShape(16.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedBorderColor = CvntCyan,
            unfocusedBorderColor = CvntLine,
            focusedLabelColor = CvntCyan,
            unfocusedLabelColor = CvntMuted,
            cursorColor = CvntCyan,
            focusedContainerColor = Color(0x14FFFFFF),
            unfocusedContainerColor = Color(0x0CFFFFFF)
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun AuthScreen(onAuthed: (Artist) -> Unit) {
    val scope = rememberCoroutineScope()
    var mode by remember { mutableStateOf(0) } // 0 sign in, 1 sign up
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var artistName by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 24.dp, vertical = 28.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            "CVNT",
            style = MaterialTheme.typography.headlineLarge,
            color = Color.White,
            fontWeight = FontWeight.W800
        )
        Text(
            "Artist distribution studio. Username + password only — no email.",
            style = MaterialTheme.typography.bodyMedium,
            color = CvntMuted
        )
        Spacer(Modifier.height(28.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .studioCard(16.dp, tint = Color(0x14FFFFFF))
                .padding(4.dp)
        ) {
            listOf("Sign In", "Sign Up").forEachIndexed { index, label ->
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(13.dp))
                        .background(if (mode == index) Color(0x33FFFFFF) else Color.Transparent)
                        .clickable { mode = index; error = null }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(label, color = if (mode == index) Color.White else CvntMuted, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
        Spacer(Modifier.height(18.dp))

        if (mode == 1) {
            StudioField(value = artistName, onChange = { artistName = it }, label = "Artist display name")
            Spacer(Modifier.height(12.dp))
        }
        StudioField(value = username, onChange = { username = it }, label = "Username")
        Spacer(Modifier.height(12.dp))
        StudioField(value = password, onChange = { password = it }, label = "Password", password = true)

        if (error != null) {
            Spacer(Modifier.height(12.dp))
            Text(error!!, color = CvntRed, style = MaterialTheme.typography.bodyMedium)
        }
        Spacer(Modifier.height(20.dp))
        Button(
            onClick = {
                val u = username.trim()
                val p = password
                if (u.isBlank() || p.isBlank()) {
                    error = "Enter a username and password"
                    return@Button
                }
                if (mode == 1 && artistName.trim().isBlank()) {
                    error = "Enter your artist display name"
                    return@Button
                }
                busy = true
                error = null
                scope.launch {
                    try {
                        val artist = if (mode == 1) {
                            CvntSupabase.signUp(u, p, artistName.trim())
                        } else {
                            CvntSupabase.signIn(u, p)
                        }
                        onAuthed(artist)
                    } catch (e: Throwable) {
                        error = e.message ?: "Could not sign in"
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = !busy,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = CvntCyan,
                contentColor = Color(0xFF04131A)
            ),
            contentPadding = PaddingValues(vertical = 15.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (busy) {
                CircularProgressIndicator(color = Color(0xFF04131A), modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text(if (mode == 1) "Create Artist Account" else "Sign In to CVNT", style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(14.dp))
        Text(
            "Your music goes live on HeadPhone after CVNT approves the release.",
            style = MaterialTheme.typography.bodySmall,
            color = CvntMuted
        )
    }
}

@Composable
private fun StatusBadge(status: String) {
    val (label, color) = when (status.lowercase()) {
        "approved" -> "Approved & Live on HeadPhone" to CvntGreen
        "rejected" -> "Rejected" to CvntRed
        else -> "Pending Review" to CvntGold
    }
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = 0.16f))
            .border(1.dp, color.copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(label, color = color, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.W700)
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .studioCard(18.dp, tint = Color(0x14FFFFFF))
            .padding(14.dp)
    ) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = Color.White)
        Text(label, style = MaterialTheme.typography.labelMedium, color = CvntMuted)
    }
}

@Composable
private fun DashboardScreen(
    user: Artist,
    onRefreshUser: (Artist?) -> Unit,
    onProfile: () -> Unit,
    onNewRelease: () -> Unit,
    onSignOut: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var releases by remember { mutableStateOf<List<Release>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf<String?>(null) }
    var reloadKey by remember { mutableStateOf(0) }

    LaunchedEffect(reloadKey) {
        loading = true
        error = null
        try {
            releases = CvntSupabase.fetchArtistReleases(user.id)
            onRefreshUser(CvntSupabase.fetchUser(user.id))
        } catch (e: Throwable) {
            error = e.message ?: "Could not load your dashboard"
        } finally {
            loading = false
        }
    }

    val totalStreams = releases.sumOf { r -> r.tracks.sumOf { it.playCount } }
    val liveCount = releases.count { it.status == "approved" }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding(),
        contentPadding = PaddingValues(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(CircleShape)
                        .background(Color(0x33FFFFFF)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(user.displayName.take(1).uppercase(), color = Color.White, style = MaterialTheme.typography.titleMedium)
                    if (!user.avatarUrl.isNullOrBlank()) {
                        AsyncImage(
                            model = user.avatarUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text("CVNT Studio", style = MaterialTheme.typography.labelSmall, color = CvntCyan, letterSpacing = 1.6.sp)
                    Text(
                        user.displayName,
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = { reloadKey++ }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Refresh", tint = Color.White)
                }
                IconButton(onClick = onProfile) {
                    Icon(Icons.Rounded.Person, contentDescription = "Artist Profile Studio", tint = Color.White)
                }
                IconButton(onClick = onSignOut) {
                    Icon(Icons.Rounded.ExitToApp, contentDescription = "Sign out", tint = CvntMuted)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                StatCard("Total Streams", totalStreams.toString(), Modifier.weight(1f))
                StatCard("Releases", releases.size.toString(), Modifier.weight(1f))
                StatCard("Live on HeadPhone", liveCount.toString(), Modifier.weight(1f))
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onProfile,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0x22FFFFFF), contentColor = Color.White),
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Artist Profile Studio", style = MaterialTheme.typography.labelMedium)
                }
                Button(
                    onClick = onNewRelease,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = CvntCyan, contentColor = Color(0xFF04131A)),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New Release", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.W700)
                }
            }
        }
        if (error != null) {
            item {
                Column(Modifier.studioCard(18.dp, tint = Color(0x22F87171)).padding(14.dp)) {
                    Text(error!!, color = Color(0xFFFFB0B0), style = MaterialTheme.typography.bodyMedium)
                    TextButton(onClick = { reloadKey++ }) { Text("Retry", color = Color.White) }
                }
            }
        }
        if (loading) {
            item {
                Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = CvntCyan)
                }
            }
        }
        if (!loading && releases.isEmpty() && error == null) {
            item {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .studioCard(22.dp)
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = CvntMuted, modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text("No releases yet", style = MaterialTheme.typography.titleMedium, color = Color.White)
                    Text(
                        "Tap + New Release to submit your first Single, EP or Album to CVNT.",
                        style = MaterialTheme.typography.bodySmall,
                        color = CvntMuted
                    )
                }
            }
        }
        items(releases.size) { index ->
            val release = releases[index]
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .studioCard(22.dp)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color(0x22FFFFFF)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = Color(0x55FFFFFF))
                        if (!release.coverUrl.isNullOrBlank()) {
                            AsyncImage(
                                model = release.coverUrl,
                                contentDescription = release.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        }
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(release.title, style = MaterialTheme.typography.titleMedium, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            listOfNotNull(release.releaseType, release.genre, release.releaseDate).joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = CvntMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(5.dp))
                        StatusBadge(release.status)
                    }
                }
                if (!release.adminNote.isNullOrBlank()) {
                    Text(
                        "CVNT note: ${release.adminNote}",
                        style = MaterialTheme.typography.bodySmall,
                        color = if (release.status == "rejected") Color(0xFFFFB0B0) else CvntMuted
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    val plays = release.tracks.sumOf { it.playCount }
                    Text(
                        "${release.tracks.size} track${if (release.tracks.size == 1) "" else "s"} · $plays streams",
                        style = MaterialTheme.typography.labelMedium,
                        color = CvntCyan
                    )
                }
                release.tracks.forEach { track ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${track.trackNumber}. ${track.title}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (track.explicit) {
                            Text(" E ", style = MaterialTheme.typography.labelSmall, color = CvntMuted)
                        }
                        Text(
                            "${formatDuration(track.durationMs)} · ${track.playCount} plays",
                            style = MaterialTheme.typography.labelSmall,
                            color = CvntMuted
                        )
                    }
                }
            }
        }
        item { Spacer(Modifier.navigationBarsPadding().height(10.dp)) }
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0) return "--:--"
    val totalSeconds = ms / 1000
    return "%d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

@Composable
private fun PickerRow(
    label: String,
    hint: String,
    imageUrl: String?,
    pickedUri: Uri?,
    onClick: () -> Unit,
    tall: Boolean = false,
    checker: Boolean = false,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall, color = Color.White)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(width = if (tall) 210.dp else 92.dp, height = if (tall) 92.dp else 92.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .then(
                        if (checker) Modifier.background(
                            Brush.linearGradient(
                                listOf(Color(0xFF2A2A36), Color(0xFF3A3A48), Color(0xFF2A2A36), Color(0xFF3A3A48))
                            )
                        ) else Modifier.background(Color(0x22FFFFFF))
                    )
                    .border(1.dp, CvntLine, RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (pickedUri != null || !imageUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = pickedUri ?: imageUrl,
                        contentDescription = label,
                        contentScale = if (checker) ContentScale.Fit else ContentScale.Crop,
                        modifier = Modifier.fillMaxSize().padding(if (checker) 6.dp else 0.dp)
                    )
                } else {
                    Text("Empty", style = MaterialTheme.typography.labelSmall, color = CvntMuted)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(hint, style = MaterialTheme.typography.bodySmall, color = CvntMuted)
                Spacer(Modifier.height(6.dp))
                OutlinedButton(
                    onClick = onClick,
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CvntLine)
                ) {
                    Text("Choose file", color = Color.White, style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
private fun ProfileScreen(user: Artist, onBack: () -> Unit, onSaved: (Artist) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var displayName by remember { mutableStateOf(user.artistName ?: "") }
    var bio by remember { mutableStateOf(user.bio ?: "") }
    var avatarUri by remember { mutableStateOf<Uri?>(null) }
    var bannerUri by remember { mutableStateOf<Uri?>(null) }
    var logoUri by remember { mutableStateOf<Uri?>(null) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    val avatarPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) avatarUri = uri }
    val bannerPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) bannerUri = uri }
    val logoPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) logoUri = uri }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.studioCard(21.dp, tint = Color(0x22FFFFFF)).size(42.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Artist Profile Studio", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text("Uploads keep PNG, WebP and GIF transparency intact.", style = MaterialTheme.typography.bodySmall, color = CvntMuted)
            }
        }

        Column(Modifier.studioCard(22.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            StudioField(value = displayName, onChange = { displayName = it }, label = "Artist display name")
            StudioField(value = bio, onChange = { bio = it }, label = "Bio", singleLine = false)
        }

        Column(Modifier.studioCard(22.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PickerRow(
                label = "Profile Avatar",
                hint = "Square portrait shown on your artist page.",
                imageUrl = user.avatarUrl,
                pickedUri = avatarUri,
                onClick = { avatarPicker.launch(arrayOf("image/*")) }
            )
            PickerRow(
                label = "Artist Banner",
                hint = "Wide header image for your HeadPhone artist page.",
                imageUrl = user.bannerUrl,
                pickedUri = bannerUri,
                onClick = { bannerPicker.launch(arrayOf("image/*")) },
                tall = true
            )
            PickerRow(
                label = "Large Transparent Artist Logo",
                hint = "PNG, transparent WebP or transparent GIF. Raw bytes are uploaded without re-encoding.",
                imageUrl = user.logoUrl,
                pickedUri = logoUri,
                onClick = { logoPicker.launch(arrayOf("image/png", "image/webp", "image/gif", "image/*")) },
                tall = true,
                checker = true
            )
        }

        if (error != null) Text(error!!, color = CvntRed, style = MaterialTheme.typography.bodyMedium)
        if (status != null) Text(status!!, color = CvntGreen, style = MaterialTheme.typography.bodyMedium)

        Button(
            onClick = {
                saving = true
                error = null
                status = null
                scope.launch {
                    try {
                        val updated = withContext(Dispatchers.IO) {
                            val fields = JSONObject()
                            fields.put("artist_name", displayName.trim())
                            fields.put("bio", bio.trim())
                            val stamp = System.currentTimeMillis()
                            avatarUri?.let { uri ->
                                val mime = mimeFor(context, uri)
                                val ext = extensionFor(mime, displayName(context, uri))
                                val url = CvntSupabase.uploadBytes("avatars", "${user.id}/avatar_$stamp.$ext", readBytes(context, uri), mime)
                                fields.put("avatar_url", url)
                            }
                            bannerUri?.let { uri ->
                                val mime = mimeFor(context, uri)
                                val ext = extensionFor(mime, displayName(context, uri))
                                val url = CvntSupabase.uploadBytes("banners", "${user.id}/banner_$stamp.$ext", readBytes(context, uri), mime)
                                fields.put("banner_url", url)
                            }
                            logoUri?.let { uri ->
                                val mime = mimeFor(context, uri)
                                val ext = extensionFor(mime, displayName(context, uri))
                                val url = CvntSupabase.uploadBytes("logos", "${user.id}/logo_$stamp.$ext", readBytes(context, uri), mime)
                                fields.put("logo_url", url)
                            }
                            CvntSupabase.updateUser(user.id, fields)
                        }
                        onSaved(updated)
                    } catch (e: Throwable) {
                        error = e.message ?: "Could not save your profile"
                    } finally {
                        saving = false
                    }
                }
            },
            enabled = !saving,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CvntCyan, contentColor = Color(0xFF04131A)),
            contentPadding = PaddingValues(vertical = 15.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (saving) {
                CircularProgressIndicator(color = Color(0xFF04131A), modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text("Save Profile", style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun NewReleaseScreen(user: Artist, onBack: () -> Unit, onSubmitted: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var releaseType by remember { mutableStateOf("Single") }
    var title by remember { mutableStateOf("") }
    var genre by remember { mutableStateOf("") }
    var releaseDate by remember { mutableStateOf(SimpleDateFormat("yyyy-MM-dd", Locale.US).format(Date())) }
    var coverUri by remember { mutableStateOf<Uri?>(null) }
    var animatedUri by remember { mutableStateOf<Uri?>(null) }
    val tracks = remember { mutableStateListOf<DraftTrack>() }
    var submitting by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }

    val coverPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) coverUri = uri }
    val animatedPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) animatedUri = uri }
    val audioPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        if (uris.isNotEmpty()) {
            scope.launch {
                val added = withContext(Dispatchers.IO) {
                    uris.mapNotNull { uri ->
                        runCatching {
                            val rawName = displayName(context, uri)
                            val cleanTitle = rawName.substringBeforeLast('.').ifBlank { "Untitled track" }
                            val duration = durationOf(context, uri)
                            DraftTrack(uri.toString(), cleanTitle, duration, false)
                        }.getOrNull()
                    }
                }
                tracks.addAll(added)
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack, modifier = Modifier.studioCard(21.dp, tint = Color(0x22FFFFFF)).size(42.dp)) {
                Icon(Icons.Rounded.ArrowBack, contentDescription = "Back", tint = Color.White)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("New Release", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text("Submit to CVNT for review", style = MaterialTheme.typography.bodySmall, color = CvntMuted)
            }
        }

        Column(Modifier.studioCard(22.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Release type", style = MaterialTheme.typography.titleSmall, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Single", "EP", "Album").forEach { type ->
                    val selected = releaseType == type
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(14.dp))
                            .background(if (selected) CvntCyan.copy(alpha = 0.22f) else Color(0x14FFFFFF))
                            .border(1.dp, if (selected) CvntCyan else CvntLine, RoundedCornerShape(14.dp))
                            .clickable { releaseType = type }
                            .padding(vertical = 12.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(type, color = if (selected) CvntCyan else Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
            StudioField(value = title, onChange = { title = it }, label = "Release title")
            StudioField(value = genre, onChange = { genre = it }, label = "Genre")
            StudioField(value = releaseDate, onChange = { releaseDate = it }, label = "Release date (YYYY-MM-DD)")
        }

        Column(Modifier.studioCard(22.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            PickerRow(
                label = "Square Cover Art",
                hint = "Required. Square JPG/PNG/WebP artwork.",
                imageUrl = null,
                pickedUri = coverUri,
                onClick = { coverPicker.launch(arrayOf("image/*")) }
            )
            PickerRow(
                label = "Animated Cover (optional)",
                hint = "GIF, animated WebP or looping muted MP4/WebM.",
                imageUrl = null,
                pickedUri = animatedUri,
                onClick = { animatedPicker.launch(arrayOf("image/gif", "image/webp", "image/*", "video/mp4", "video/webm")) }
            )
        }

        Column(Modifier.studioCard(22.dp).padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Tracks", style = MaterialTheme.typography.titleMedium, color = Color.White, modifier = Modifier.weight(1f))
                OutlinedButton(
                    onClick = { audioPicker.launch(arrayOf("audio/*")) },
                    shape = RoundedCornerShape(14.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, CvntCyan.copy(alpha = 0.6f))
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, tint = CvntCyan, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Audio Files", color = CvntCyan, style = MaterialTheme.typography.labelMedium)
                }
            }
            Text("MP3, WAV, FLAC or M4A. Files upload as-is to Supabase Storage.", style = MaterialTheme.typography.bodySmall, color = CvntMuted)
            if (tracks.isEmpty()) {
                Text("No tracks added yet.", style = MaterialTheme.typography.bodySmall, color = CvntMuted)
            }
            tracks.forEachIndexed { index, draft ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .studioCard(16.dp, tint = Color(0x10FFFFFF))
                        .padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelLarge,
                            color = CvntCyan,
                            modifier = Modifier.width(24.dp)
                        )
                        Text(
                            formatDuration(draft.durationMs),
                            style = MaterialTheme.typography.labelSmall,
                            color = CvntMuted,
                            modifier = Modifier.weight(1f)
                        )
                        Text("Explicit", style = MaterialTheme.typography.labelMedium, color = Color.White)
                        Spacer(Modifier.width(6.dp))
                        Switch(
                            checked = draft.explicit,
                            onCheckedChange = { checked -> tracks[index] = draft.copy(explicit = checked) },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = CvntCyan,
                                uncheckedThumbColor = Color(0xFFB0B0BC),
                                uncheckedTrackColor = Color(0x44FFFFFF)
                            )
                        )
                        IconButton(onClick = { tracks.removeAt(index) }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Remove track", tint = CvntRed)
                        }
                    }
                    StudioField(
                        value = draft.title,
                        onChange = { newTitle -> tracks[index] = draft.copy(title = newTitle) },
                        label = "Track ${index + 1} title"
                    )
                }
            }
        }

        if (error != null) Text(error!!, color = CvntRed, style = MaterialTheme.typography.bodyMedium)
        if (submitting && progress.isNotEmpty()) {
            Text(progress, color = CvntCyan, style = MaterialTheme.typography.bodySmall)
        }

        Button(
            onClick = {
                if (title.trim().isBlank()) {
                    error = "Enter a release title"
                    return@Button
                }
                if (coverUri == null) {
                    error = "Pick square cover art"
                    return@Button
                }
                if (tracks.isEmpty()) {
                    error = "Add at least one audio track"
                    return@Button
                }
                submitting = true
                error = null
                progress = "Uploading cover art..."
                val draftTracks = tracks.toList()
                val chosenCover = coverUri
                val chosenAnimated = animatedUri
                scope.launch {
                    try {
                        val created = withContext(Dispatchers.IO) {
                            val stamp = System.currentTimeMillis()
                            val cover = chosenCover!!
                            val coverMime = mimeFor(context, cover)
                            val coverExt = extensionFor(coverMime, displayName(context, cover))
                            val coverUrl = CvntSupabase.uploadBytes(
                                "covers",
                                "${user.id}/cover_${stamp}_$releaseType.$coverExt".replace(" ", "_"),
                                readBytes(context, cover),
                                coverMime
                            )
                            var animatedUrl: String? = null
                            chosenAnimated?.let { uri ->
                                val mime = mimeFor(context, uri)
                                val ext = extensionFor(mime, displayName(context, uri))
                                animatedUrl = CvntSupabase.uploadBytes(
                                    "covers",
                                    "${user.id}/animated_${stamp}.$ext",
                                    readBytes(context, uri),
                                    mime
                                )
                            }
                            val audioUrls = ArrayList<String>()
                            draftTracks.forEachIndexed { index, draft ->
                                val uri = Uri.parse(draft.uri)
                                val mime = mimeFor(context, uri)
                                val ext = extensionFor(mime, displayName(context, uri))
                                audioUrls.add(
                                    CvntSupabase.uploadBytes(
                                        "audio",
                                        "${user.id}/audio_${stamp}_${index + 1}.$ext",
                                        readBytes(context, uri),
                                        mime
                                    )
                                )
                            }
                            CvntSupabase.createRelease(
                                artistId = user.id,
                                title = title.trim(),
                                releaseType = releaseType,
                                coverUrl = coverUrl,
                                animatedCoverUrl = animatedUrl,
                                genre = genre.trim(),
                                releaseDate = releaseDate.trim(),
                                tracks = draftTracks,
                                audioUrls = audioUrls
                            )
                        }
                        progress = "Submitted! \"${created.title}\" is pending CVNT review."
                        onSubmitted()
                    } catch (e: Throwable) {
                        error = e.message ?: "Could not submit the release"
                    } finally {
                        submitting = false
                    }
                }
            },
            enabled = !submitting,
            shape = RoundedCornerShape(18.dp),
            colors = ButtonDefaults.buttonColors(containerColor = CvntCyan, contentColor = Color(0xFF04131A)),
            contentPadding = PaddingValues(vertical = 16.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            if (submitting) {
                CircularProgressIndicator(color = Color(0xFF04131A), modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
            } else {
                Text("Submit to CVNT", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.W800)
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}
