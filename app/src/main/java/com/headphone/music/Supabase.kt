package com.headphone.music

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class SupabaseException(message: String) : Exception(message)

object Supabase {
    @Volatile private var configured = false
    private var baseUrl: String = BuildConfig.SUPABASE_URL
    private var anonKey: String = BuildConfig.SUPABASE_ANON_KEY

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(30, TimeUnit.SECONDS)
            .build()
    }

    /** Loads the central config from assets/supabase.json (falls back to BuildConfig). */
    fun init(context: Context) {
        if (configured) return
        synchronized(this) {
            if (configured) return
            try {
                val text = context.assets.open("supabase.json").bufferedReader().use { it.readText() }
                val json = JSONObject(text)
                json.optString("SUPABASE_URL").takeIf { it.isNotBlank() }?.let { baseUrl = it.trimEnd('/') }
                json.optString("SUPABASE_ANON_KEY").takeIf { it.isNotBlank() }?.let { anonKey = it }
            } catch (_: Throwable) {
                // BuildConfig values already hold the same live credentials.
            }
            configured = true
        }
    }

    fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun request(method: String, path: String, body: JSONObject? = null, prefer: String? = null): String {
        val builder = Request.Builder()
            .url("$baseUrl/rest/v1/$path")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Accept", "application/json")
        if (prefer != null) builder.header("Prefer", prefer)
        val requestBody = when {
            body != null -> body.toString().toRequestBody(jsonType)
            method == "POST" || method == "PATCH" -> "{}".toRequestBody(jsonType)
            else -> null
        }
        builder.method(method, requestBody)
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw SupabaseException("Supabase $method $path failed (${response.code}): ${text.take(300)}")
            }
            return text
        }
    }

    private fun JSONObject.strOrNull(name: String): String? {
        if (!has(name) || isNull(name)) return null
        val value = optString(name, "")
        return value.takeIf { it.isNotEmpty() && it != "null" }
    }

    private fun parseArtist(json: JSONObject): Artist = Artist(
        id = json.optString("id"),
        username = json.optString("username"),
        role = json.optString("role", "artist"),
        artistName = json.strOrNull("artist_name"),
        bio = json.strOrNull("bio"),
        avatarUrl = json.strOrNull("avatar_url"),
        bannerUrl = json.strOrNull("banner_url"),
        logoUrl = json.strOrNull("logo_url"),
        verified = json.optBoolean("verified", false),
    )

    private fun parseTrack(json: JSONObject, release: JSONObject?, artist: Artist?): Track {
        val releaseId = json.strOrNull("release_id") ?: release?.optString("id") ?: ""
        return Track(
            id = json.optString("id"),
            releaseId = releaseId,
            artistId = json.strOrNull("artist_id") ?: release?.optString("artist_id") ?: "",
            trackNumber = json.optInt("track_number", 1),
            title = json.optString("title"),
            audioUrl = json.optString("audio_url"),
            durationMs = json.optLong("duration_ms", 0L),
            explicit = json.optBoolean("explicit", false),
            playCount = json.optLong("play_count", 0L),
            releaseTitle = release?.optString("title") ?: "",
            coverUrl = release?.strOrNull("cover_url"),
            animatedCoverUrl = release?.strOrNull("animated_cover_url"),
            artistName = artist?.displayName ?: "",
        )
    }

    private fun parseReleases(array: JSONArray, includeTracks: Boolean = true): List<Release> {
        val out = ArrayList<Release>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val artist = obj.optJSONObject("users")?.let { parseArtist(it) }
            val tracks = ArrayList<Track>()
            if (includeTracks) {
                val trackArray = obj.optJSONArray("tracks")
                if (trackArray != null) {
                    for (j in 0 until trackArray.length()) {
                        trackArray.optJSONObject(j)?.let { tracks.add(parseTrack(it, obj, artist)) }
                    }
                }
            }
            tracks.sortBy { it.trackNumber }
            out.add(
                Release(
                    id = obj.optString("id"),
                    artistId = obj.optString("artist_id"),
                    title = obj.optString("title"),
                    releaseType = obj.optString("release_type", "Single"),
                    coverUrl = obj.strOrNull("cover_url"),
                    animatedCoverUrl = obj.strOrNull("animated_cover_url"),
                    genre = obj.strOrNull("genre"),
                    releaseDate = obj.strOrNull("release_date"),
                    status = obj.optString("status", "pending"),
                    adminNote = obj.strOrNull("admin_note"),
                    createdAt = obj.optString("created_at"),
                    tracks = tracks,
                    artist = artist,
                )
            )
        }
        return out
    }

    suspend fun signUp(
        username: String,
        password: String,
        artistName: String,
        bio: String,
        avatarUrl: String? = null,
        bannerUrl: String? = null,
        logoUrl: String? = null,
    ): Artist = withContext(Dispatchers.IO) {
        val existing = request("GET", "users?username=eq.${enc(username)}&select=id")
        if (JSONArray(existing).length() > 0) throw SupabaseException("Username already taken")
        val body = JSONObject().apply {
            put("username", username)
            put("password_hash", sha256(password))
            put("role", "artist")
            put("artist_name", artistName)
            put("bio", bio)
            if (avatarUrl != null) put("avatar_url", avatarUrl)
            if (bannerUrl != null) put("banner_url", bannerUrl)
            if (logoUrl != null) put("logo_url", logoUrl)
        }
        val created = request("POST", "users", body, prefer = "return=representation")
        parseArtist(JSONArray(created).getJSONObject(0))
    }

    suspend fun signIn(username: String, password: String): Artist = withContext(Dispatchers.IO) {
        val body = request("GET", "users?username=eq.${enc(username)}&select=*")
        val array = JSONArray(body)
        if (array.length() == 0) throw SupabaseException("No account with that username")
        val row = array.getJSONObject(0)
        if (row.optString("password_hash") != sha256(password)) throw SupabaseException("Wrong password")
        parseArtist(row)
    }

    suspend fun fetchApprovedReleases(): List<Release> = withContext(Dispatchers.IO) {
        val body = request(
            "GET",
            "releases?status=eq.approved&select=*,tracks(*),users(*)&order=created_at.desc"
        )
        parseReleases(JSONArray(body))
    }

    suspend fun fetchArtistReleases(artistId: String): List<Release> = withContext(Dispatchers.IO) {
        val body = request(
            "GET",
            "releases?artist_id=eq.${enc(artistId)}&status=eq.approved&select=*,tracks(*),users(*)&order=created_at.desc"
        )
        parseReleases(JSONArray(body))
    }

    suspend fun fetchPendingReleases(): List<Release> = withContext(Dispatchers.IO) {
        val body = request(
            "GET",
            "releases?status=eq.pending&select=*,tracks(*),users(*)&order=created_at.desc"
        )
        parseReleases(JSONArray(body))
    }

    suspend fun fetchAllReleases(): List<Release> = withContext(Dispatchers.IO) {
        val body = request(
            "GET",
            "releases?select=*,tracks(*),users(*)&order=created_at.desc"
        )
        parseReleases(JSONArray(body))
    }

    suspend fun fetchAllUsers(): List<Artist> = withContext(Dispatchers.IO) {
        val body = request("GET", "users?select=*&order=created_at.asc")
        val array = JSONArray(body)
        val out = ArrayList<Artist>()
        for (i in 0 until array.length()) out.add(parseArtist(array.getJSONObject(i)))
        out
    }

    suspend fun approveRelease(releaseId: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("status", "approved")
            put("admin_note", JSONObject.NULL)
        }
        request("PATCH", "releases?id=eq.${enc(releaseId)}", body, prefer = "return=minimal")
        Unit
    }

    suspend fun rejectRelease(releaseId: String, note: String) = withContext(Dispatchers.IO) {
        val body = JSONObject().apply {
            put("status", "rejected")
            put("admin_note", note)
        }
        request("PATCH", "releases?id=eq.${enc(releaseId)}", body, prefer = "return=minimal")
        Unit
    }

    suspend fun setVerified(userId: String, verified: Boolean) = withContext(Dispatchers.IO) {
        val body = JSONObject().put("verified", verified)
        request("PATCH", "users?id=eq.${enc(userId)}", body, prefer = "return=minimal")
        Unit
    }

    suspend fun incrementPlayCount(trackId: String) = withContext(Dispatchers.IO) {
        try {
            request("POST", "rpc/increment_play_count", JSONObject().put("track_id", trackId), prefer = "return=minimal")
        } catch (_: Throwable) {
            // Playback must never stop because a counter failed.
        }
        Unit
    }
}
