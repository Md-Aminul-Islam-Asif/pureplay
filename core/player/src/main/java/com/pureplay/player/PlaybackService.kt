package com.pureplay.player

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import androidx.media3.common.*
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.session.*
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

private const val AUDIO_TRACK = "com.pureplay.audioTrack"

fun MediaItem.Builder.withAudioTrack(url: String?): MediaItem.Builder {
    if (url == null) return this
    val extras = android.os.Bundle().apply { putString(AUDIO_TRACK,url) }
    return setRequestMetadata(MediaItem.RequestMetadata.Builder().setExtras(extras).build())
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
private class PlaybackSources(private val base: MediaSource.Factory) : MediaSource.Factory by base {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val primary = base.createMediaSource(mediaItem)
        val url = mediaItem.requestMetadata.extras?.getString(AUDIO_TRACK) ?: return primary
        val uri = android.net.Uri.parse(url)
        if (uri.scheme != "https" || uri.host?.endsWith(".googlevideo.com") != true) return primary
        val audio = MediaItem.Builder().setUri(uri).setMimeType(MimeTypes.AUDIO_MP4).build()
        return MergingMediaSource(primary,base.createMediaSource(audio))
    }
}

@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(PlaybackSources(DefaultMediaSourceFactory(this)))
            .setAudioAttributes(AudioAttributes.DEFAULT, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
        player.trackSelectionParameters = player.trackSelectionParameters.buildUpon()
            .setPreferredAudioMimeTypes(MimeTypes.AUDIO_OPUS, MimeTypes.AUDIO_AAC)
            .setMaxVideoSize(3840,2160).setMaxVideoFrameRate(60).build()
        val intent = packageManager.getLaunchIntentForPackage(packageName)!!
        val launch = PendingIntent.getActivity(this,0,intent,PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        session = MediaSession.Builder(this,player).setSessionActivity(launch).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo) = session
    override fun onDestroy() {
        session?.run { player.release(); release() }
        session = null
        super.onDestroy()
    }
}

suspend fun connectPlayer(context: Context): MediaController =
    suspendCancellableCoroutine { continuation ->
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val pending = MediaController.Builder(context,token).buildAsync()
        continuation.invokeOnCancellation { MediaController.releaseFuture(pending) }
        pending.addListener({
            if (continuation.isActive) {
                try { continuation.resume(pending.get()) }
                catch (e: Exception) { continuation.resumeWithException(e) }
            }
        }, androidx.core.content.ContextCompat.getMainExecutor(context))
    }

fun Player.limitHeight(height: Int) {
    trackSelectionParameters = trackSelectionParameters.buildUpon()
        .setMaxVideoSize(Int.MAX_VALUE, if (height == 0) 2160 else height).build()
}
