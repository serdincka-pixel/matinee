package com.tcltv.sahne.system

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** What the TV is playing right now, as much as the playing app shares on its media session. */
data class NowPlayingState(
    val packageName: String,
    val appLabel: String,
    val title: String,
    val subtitle: String?,
    val isPlaying: Boolean,
    val art: ImageBitmap?,
)

/**
 * Watches the TV's active media sessions through the notification listener and offers transport controls for
 * whatever is playing. Spotify, YouTube and the other players publish to these sessions; the same permission that
 * powers Continue watching is all this needs.
 */
class NowPlayingController(context: Context, private val listener: ComponentName) {

    private val appContext = context.applicationContext
    private val sessionManager = appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val handler = Handler(Looper.getMainLooper())
    private val watched = mutableMapOf<MediaController, MediaController.Callback>()
    private val labels = mutableMapOf<String, String>()
    private var started = false
    private var active: MediaController? = null
    private var artCacheKey: String? = null
    private var artCache: ImageBitmap? = null

    private val _state = MutableStateFlow<NowPlayingState?>(null)
    val state: StateFlow<NowPlayingState?> = _state.asStateFlow()

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { controllers ->
        sync(controllers.orEmpty())
    }

    fun start() {
        if (started) return
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsListener, listener, handler)
            started = true
            sync(sessionManager.getActiveSessions(listener))
        } catch (e: SecurityException) {
            // Notification access isn't granted yet; refresh() tries again when the user comes back.
            runCatching { sessionManager.removeOnActiveSessionsChangedListener(sessionsListener) }
            started = false
        }
    }

    /** Retries after notification access may have been granted, or republishes the current session. */
    fun refresh() {
        if (!started) {
            start()
            return
        }
        try {
            sync(sessionManager.getActiveSessions(listener))
        } catch (e: SecurityException) {
            stop()
        }
    }

    fun stop() {
        if (started) runCatching { sessionManager.removeOnActiveSessionsChangedListener(sessionsListener) }
        started = false
        watched.forEach { (controller, callback) -> controller.unregisterCallback(callback) }
        watched.clear()
        active = null
        _state.value = null
    }

    fun togglePlayPause() {
        val controller = active ?: return
        val controls = controller.transportControls ?: return
        if (controller.playbackState?.state == PlaybackState.STATE_PLAYING) controls.pause() else controls.play()
    }

    fun skipNext() {
        active?.transportControls?.skipToNext()
    }

    fun skipPrevious() {
        active?.transportControls?.skipToPrevious()
    }

    private fun sync(controllers: List<MediaController>) {
        val tokens = controllers.map { it.sessionToken }.toSet()
        watched.keys.filter { it.sessionToken !in tokens }.forEach { gone ->
            watched.remove(gone)?.let { gone.unregisterCallback(it) }
        }
        controllers
            .filter { it.packageName != appContext.packageName && watched.keys.none { w -> w.sessionToken == it.sessionToken } }
            .forEach { controller ->
                val callback = object : MediaController.Callback() {
                    override fun onMetadataChanged(metadata: MediaMetadata?) = publish()
                    override fun onPlaybackStateChanged(state: PlaybackState?) = publish()
                    override fun onSessionDestroyed() = publish()
                }
                controller.registerCallback(callback, handler)
                watched[controller] = callback
            }
        publish()
    }

    private fun publish() {
        val candidates = watched.keys.mapNotNull { controller -> read(controller)?.let { controller to it } }
        // Prefer whatever is actually playing; a paused session still shows so playback can resume from home.
        val chosen = candidates.firstOrNull { it.second.isPlaying } ?: candidates.firstOrNull()
        active = chosen?.first
        _state.value = chosen?.second
    }

    private fun read(controller: MediaController): NowPlayingState? {
        val metadata = controller.metadata ?: return null
        val title = metadata.text(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
            ?: metadata.text(MediaMetadata.METADATA_KEY_TITLE)
            ?: return null
        val subtitle = metadata.text(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)
            ?: metadata.text(MediaMetadata.METADATA_KEY_ARTIST)
            ?: metadata.text(MediaMetadata.METADATA_KEY_ALBUM)
        val playing = controller.playbackState?.state == PlaybackState.STATE_PLAYING
        return NowPlayingState(
            packageName = controller.packageName,
            appLabel = appLabel(controller.packageName),
            title = title,
            subtitle = subtitle,
            isPlaying = playing,
            art = art(controller.packageName, title, metadata),
        )
    }

    /** Album art is scaled once per track and kept, so the frequent playback state updates stay cheap. */
    private fun art(packageName: String, title: String, metadata: MediaMetadata): ImageBitmap? {
        val key = "$packageName|$title"
        if (key == artCacheKey) return artCache
        val source = metadata.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        val image = source?.let(::scaleArt)
        artCacheKey = key
        artCache = image
        return image
    }

    private fun scaleArt(source: Bitmap): ImageBitmap? = runCatching {
        val longest = maxOf(source.width, source.height)
        val scaled = if (longest > ART_PX) {
            val factor = ART_PX.toFloat() / longest
            Bitmap.createScaledBitmap(source, (source.width * factor).toInt().coerceAtLeast(1), (source.height * factor).toInt().coerceAtLeast(1), true)
        } else {
            source
        }
        scaled.asImageBitmap()
    }.getOrNull()

    private fun appLabel(packageName: String): String = labels.getOrPut(packageName) {
        try {
            val info = appContext.packageManager.getApplicationInfo(packageName, 0)
            appContext.packageManager.getApplicationLabel(info).toString()
        } catch (e: PackageManager.NameNotFoundException) {
            packageName
        }
    }

    private fun MediaMetadata.text(key: String): String? = getString(key)?.trim()?.takeIf { it.isNotEmpty() }

    private companion object {
        const val ART_PX = 96
    }
}
