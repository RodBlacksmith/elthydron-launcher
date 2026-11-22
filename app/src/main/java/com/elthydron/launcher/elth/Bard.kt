package com.elthydron.launcher.elth

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap

data class BardSong(val title: String, val artist: String, val art: ImageBitmap?, val playing: Boolean)

/**
 * Bardic Inspiration: what Spotify is playing, with its controls. Reading another app's player
 * needs the same notification access Vyr uses for ravens.
 */
class Bard(private val ctx: Context) {

    var song by mutableStateOf<BardSong?>(null)
        private set

    private val sessions = ctx.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager
    private val listenerComponent = ComponentName(ctx, RavenListener::class.java)
    private val main = Handler(Looper.getMainLooper())
    private var controller: MediaController? = null
    private var started = false

    private val playerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = update()
        override fun onPlaybackStateChanged(state: PlaybackState?) = update()
        override fun onSessionDestroyed() {
            controller = null
            update()
        }
    }

    private val sessionsListener = MediaSessionManager.OnActiveSessionsChangedListener { list -> pick(list) }

    /** Safe to call often: does nothing until notification access is granted, and only once after. */
    fun start() {
        if (started || !RavenListener.isEnabled(ctx)) return
        try {
            sessions.addOnActiveSessionsChangedListener(sessionsListener, listenerComponent, main)
            pick(sessions.getActiveSessions(listenerComponent))
            started = true
        } catch (e: SecurityException) {
            // Access not granted yet.
        }
    }

    fun stop() {
        try {
            sessions.removeOnActiveSessionsChangedListener(sessionsListener)
        } catch (e: Exception) {
        }
        controller?.unregisterCallback(playerCallback)
        controller = null
        started = false
    }

    private fun pick(list: List<MediaController>?) {
        val spotify = list?.firstOrNull { it.packageName == SPOTIFY }
        if (spotify?.sessionToken != controller?.sessionToken) {
            controller?.unregisterCallback(playerCallback)
            controller = spotify
            spotify?.registerCallback(playerCallback, main)
        }
        update()
    }

    private fun update() {
        val c = controller
        if (c == null) {
            song = null
            return
        }
        val md = c.metadata
        val title = md?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
        val artist = md?.getString(MediaMetadata.METADATA_KEY_ARTIST)
            ?: md?.getString(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
            ?: ""
        val art = md?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: md?.getBitmap(MediaMetadata.METADATA_KEY_ART)
        val playing = c.playbackState?.state == PlaybackState.STATE_PLAYING
        song = if (title.isEmpty() && artist.isEmpty()) null else BardSong(title, artist, art?.asImageBitmap(), playing)
    }

    fun playPause() {
        val c = controller
        if (c == null) {
            openSpotify()
            return
        }
        if (song?.playing == true) c.transportControls.pause() else c.transportControls.play()
    }

    fun next() {
        controller?.transportControls?.skipToNext() ?: openSpotify()
    }

    fun previous() {
        controller?.transportControls?.skipToPrevious() ?: openSpotify()
    }

    fun openSpotify() {
        val launch = ctx.packageManager.getLaunchIntentForPackage(SPOTIFY) ?: return
        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            ctx.startActivity(launch)
        } catch (e: Exception) {
        }
    }

    companion object {
        const val SPOTIFY = "com.spotify.music"
    }
}
