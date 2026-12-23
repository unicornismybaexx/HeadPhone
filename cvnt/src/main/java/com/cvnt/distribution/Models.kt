package com.cvnt.distribution

data class Artist(
    val id: String,
    val username: String,
    val role: String,
    val artistName: String?,
    val bio: String?,
    val avatarUrl: String?,
    val bannerUrl: String?,
    val logoUrl: String?,
    val verified: Boolean,
) {
    val displayName: String get() = artistName?.takeIf { it.isNotBlank() } ?: username
}

data class Track(
    val id: String,
    val releaseId: String,
    val artistId: String,
    val trackNumber: Int,
    val title: String,
    val audioUrl: String,
    val durationMs: Long,
    val explicit: Boolean,
    val playCount: Long,
    val releaseTitle: String = "",
    val coverUrl: String? = null,
)

data class Release(
    val id: String,
    val artistId: String,
    val title: String,
    val releaseType: String,
    val coverUrl: String?,
    val animatedCoverUrl: String?,
    val genre: String?,
    val releaseDate: String?,
    val status: String,
    val adminNote: String?,
    val createdAt: String,
    val tracks: List<Track>,
)

data class DraftTrack(
    val uri: String,
    val title: String,
    val durationMs: Long,
    val explicit: Boolean,
)
