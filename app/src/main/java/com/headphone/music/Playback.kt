package com.headphone.music

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaController
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionToken
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PlaybackService : MediaSessionService() {
    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val attributes = AudioAttributes.Builder()
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .setUsage(C.USAGE_MEDIA)
            .build()
        val exoPlayer = ExoPlayer.Builder(this)
            .setAudioAttributes(attributes, true)
            .setHandleAudioBecomingNoisy(true)
            .build()
        player = exoPlayer
        mediaSession = MediaSession.Builder(this, exoPlayer).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: android.content.Intent?) {
        val p = player
        if (p == null || !p.playWhenReady) stopSelf()
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        player?.release()
        player = null
        super.onDestroy()
    }
}

object MusicPlayer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var controller: MediaController? = null
    private var pendingPlay: Triple<List<MediaItem>, Int, Track>? = null

    var currentTrack by mutableStateOf<Track?>(null)
    var currentRelease by mutableStateOf<Release?>(null)
    var queue by mutableStateOf<List<Track>>(emptyList())
    var isPlaying by mutableStateOf(false)
    var isBuffering by mutableStateOf(false)

    fun connect(context: Context) {
        if (controller != null) return
        val app = context.applicationContext
        val token = SessionToken(app, ComponentName(app, PlaybackService::class.java))
        val future = MediaController.Builder(app, token).buildAsync()
        future.addListener({
            try {
                val c = future.get()
                controller = c
                c.addListener(object : Player.Listener {
                    override fun onIsPlayingChanged(playing: Boolean) {
                        isPlaying = playing
                    }

                    override fun onPlaybackStateChanged(state: Int) {
                        isBuffering = state == Player.STATE_BUFFERING
                    }

                    override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                        val id = mediaItem?.mediaId
                        currentTrack = queue.firstOrNull { it.id == id } ?: currentTrack
                    }
                })
                pendingPlay?.let { (items, index, track) ->
                    pendingPlay = null
                    c.setMediaItems(items, index, 0L)
                    c.prepare()
                    c.play()
                    currentTrack = track
                }
            } catch (_: Throwable) {
                // Controller unavailable; the UI stays usable without playback.
            }
        }, MoreExecutors.directExecutor())
    }

    private fun mediaItem(track: Track, release: Release?): MediaItem {
        val artwork = release?.coverUrl ?: track.coverUrl
        val metadata = MediaMetadata.Builder()
            .setTitle(track.title)
            .setArtist(release?.artist?.displayName ?: track.artistName)
            .setAlbumTitle(release?.title ?: track.releaseTitle)
            .apply { if (!artwork.isNullOrBlank()) setArtworkUri(Uri.parse(artwork)) }
            .build()
        return MediaItem.Builder()
            .setMediaId(track.id)
            .setUri(track.audioUrl)
            .setMediaMetadata(metadata)
            .build()
    }

    fun play(track: Track, queue: List<Track>, release: Release?) {
        val items = queue.map { mediaItem(it, release) }
        val index = queue.indexOfFirst { it.id == track.id }.coerceAtLeast(0)
        this.queue = queue
        currentRelease = release
        currentTrack = track
        val c = controller
        if (c == null) {
            pendingPlay = Triple(items, index, track)
        } else {
            c.setMediaItems(items, index, 0L)
            c.prepare()
            c.play()
        }
        scope.launch { Supabase.incrementPlayCount(track.id) }
    }

    fun togglePlayPause() {
        val c = controller ?: return
        if (c.isPlaying) c.pause() else c.play()
    }

    fun skipNext() {
        val c = controller ?: return
        if (c.hasNextMediaItem()) {
            c.seekToNextMediaItem()
            c.play()
        }
    }

    fun skipPrevious() {
        val c = controller ?: return
        if (c.currentPosition > 3500) {
            c.seekTo(0)
        } else if (c.hasPreviousMediaItem()) {
            c.seekToPreviousMediaItem()
            c.play()
        } else {
            c.seekTo(0)
        }
    }

    fun seekTo(positionMs: Long) {
        controller?.seekTo(positionMs.coerceAtLeast(0L))
    }

    fun currentPosition(): Long = controller?.currentPosition ?: 0L

    fun duration(): Long {
        val c = controller ?: return currentTrack?.durationMs ?: 0L
        val d = c.duration
        return if (d > 0) d else (currentTrack?.durationMs ?: 0L)
    }

    fun hasNext(): Boolean = controller?.hasNextMediaItem() ?: false
}
