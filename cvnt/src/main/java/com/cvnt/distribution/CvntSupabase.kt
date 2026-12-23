package com.cvnt.distribution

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

class CvntException(message: String) : Exception(message)

object CvntSupabase {
    @Volatile private var configured = false
    private var baseUrl: String = BuildConfig.SUPABASE_URL
    private var anonKey: String = BuildConfig.SUPABASE_ANON_KEY

    private val jsonType = "application/json; charset=utf-8".toMediaType()

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(25, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .writeTimeout(120, TimeUnit.SECONDS)
            .build()
    }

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
                // BuildConfig already carries the live credentials.
            }
            configured = true
        }
    }

    fun sha256(value: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(value.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8").replace("+", "%20")

    private fun request(method: String, path: String, body: String? = null, prefer: String? = null, contentType: String = "application/json; charset=utf-8"): String {
        val builder = Request.Builder()
            .url("$baseUrl/rest/v1/$path")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("Accept", "application/json")
        if (prefer != null) builder.header("Prefer", prefer)
        val requestBody = when {
            body != null -> body.toRequestBody(contentType.toMediaType())
            method == "POST" || method == "PATCH" -> "{}".toRequestBody(jsonType)
            else -> null
        }
        builder.method(method, requestBody)
        client.newCall(builder.build()).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw CvntException("CVNT request failed (${response.code}): ${text.take(300)}")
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

    private fun parseReleases(array: JSONArray): List<Release> {
        val out = ArrayList<Release>()
        for (i in 0 until array.length()) {
            val obj = array.optJSONObject(i) ?: continue
            val tracks = ArrayList<Track>()
            val trackArray = obj.optJSONArray("tracks")
            if (trackArray != null) {
                for (j in 0 until trackArray.length()) {
                    val t = trackArray.optJSONObject(j) ?: continue
                    tracks.add(
                        Track(
                            id = t.optString("id"),
                            releaseId = t.strOrNull("release_id") ?: obj.optString("id"),
                            artistId = t.strOrNull("artist_id") ?: obj.optString("artist_id"),
                            trackNumber = t.optInt("track_number", 1),
                            title = t.optString("title"),
                            audioUrl = t.optString("audio_url"),
                            durationMs = t.optLong("duration_ms", 0L),
                            explicit = t.optBoolean("explicit", false),
                            playCount = t.optLong("play_count", 0L),
                            releaseTitle = obj.optString("title"),
                            coverUrl = obj.strOrNull("cover_url")
                        )
                    )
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
                    tracks = tracks
                )
            )
        }
        return out
    }

    suspend fun signUp(username: String, password: String, artistName: String): Artist = withContext(Dispatchers.IO) {
        val existing = request("GET", "users?username=eq.${enc(username)}&select=id")
        if (JSONArray(existing).length() > 0) throw CvntException("Username already taken")
        val body = JSONObject().apply {
            put("username", username)
            put("password_hash", sha256(password))
            put("role", "artist")
            put("artist_name", artistName)
        }
        val created = request("POST", "users", body.toString(), prefer = "return=representation")
        parseArtist(JSONArray(created).getJSONObject(0))
    }

    suspend fun signIn(username: String, password: String): Artist = withContext(Dispatchers.IO) {
        val body = request("GET", "users?username=eq.${enc(username)}&select=*")
        val array = JSONArray(body)
        if (array.length() == 0) throw CvntException("No account with that username")
        val row = array.getJSONObject(0)
        if (row.optString("password_hash") != sha256(password)) throw CvntException("Wrong password")
        parseArtist(row)
    }

    suspend fun fetchUser(userId: String): Artist? = withContext(Dispatchers.IO) {
        val body = request("GET", "users?id=eq.${enc(userId)}&select=*")
        val array = JSONArray(body)
        if (array.length() == 0) null else parseArtist(array.getJSONObject(0))
    }

    suspend fun updateUser(userId: String, fields: JSONObject): Artist = withContext(Dispatchers.IO) {
        val body = request("PATCH", "users?id=eq.${enc(userId)}", fields.toString(), prefer = "return=representation")
        parseArtist(JSONArray(body).getJSONObject(0))
    }

    suspend fun fetchArtistReleases(artistId: String): List<Release> = withContext(Dispatchers.IO) {
        val body = request("GET", "releases?artist_id=eq.${enc(artistId)}&select=*,tracks(*)&order=created_at.desc")
        parseReleases(JSONArray(body))
    }

    /** Uploads raw bytes to a public storage bucket without re-encoding them. */
    suspend fun uploadBytes(bucket: String, path: String, bytes: ByteArray, contentType: String): String = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url("$baseUrl/storage/v1/object/$bucket/$path")
            .header("apikey", anonKey)
            .header("Authorization", "Bearer $anonKey")
            .header("x-upsert", "true")
            .header("cache-control", "3600")
            .post(bytes.toRequestBody(contentType.toMediaType()))
            .build()
        client.newCall(request).execute().use { response ->
            val text = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw CvntException("Upload to $bucket failed (${response.code}): ${text.take(300)}")
            }
        }
        "$baseUrl/storage/v1/object/public/$bucket/$path"
    }

    suspend fun createRelease(
        artistId: String,
        title: String,
        releaseType: String,
        coverUrl: String?,
        animatedCoverUrl: String?,
        genre: String,
        releaseDate: String,
        tracks: List<DraftTrack>,
        audioUrls: List<String>,
    ): Release = withContext(Dispatchers.IO) {
        val releaseBody = JSONObject().apply {
            put("artist_id", artistId)
            put("title", title)
            put("release_type", releaseType)
            if (coverUrl != null) put("cover_url", coverUrl)
            if (animatedCoverUrl != null) put("animated_cover_url", animatedCoverUrl)
            put("genre", genre)
            put("release_date", releaseDate)
            put("status", "pending")
        }
        val created = request("POST", "releases", releaseBody.toString(), prefer = "return=representation")
        val releaseId = JSONArray(created).getJSONObject(0).optString("id")
        val trackArray = JSONArray()
        tracks.forEachIndexed { index, draft ->
            trackArray.put(
                JSONObject().apply {
                    put("release_id", releaseId)
                    put("artist_id", artistId)
                    put("track_number", index + 1)
                    put("title", draft.title)
                    put("audio_url", audioUrls.getOrElse(index) { "" })
                    put("duration_ms", draft.durationMs)
                    put("explicit", draft.explicit)
                    put("play_count", 0)
                }
            )
        }
        if (trackArray.length() > 0) {
            request("POST", "tracks", trackArray.toString(), prefer = "return=minimal")
        }
        val refreshed = request("GET", "releases?id=eq.${enc(releaseId)}&select=*,tracks(*)")
        parseReleases(JSONArray(refreshed)).firstOrNull()
            ?: Release(releaseId, artistId, title, releaseType, coverUrl, animatedCoverUrl, genre, releaseDate, "pending", null, "", emptyList())
    }
}
