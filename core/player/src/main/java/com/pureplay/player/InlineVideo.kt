package com.pureplay.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer

fun inlineVideo(context: Context, url: String, hls: Boolean, audioOnly: Boolean): Player {
    val item = MediaItem.Builder().setUri(url)
        .setMimeType(when {
            hls -> MimeTypes.APPLICATION_M3U8
            audioOnly -> MimeTypes.AUDIO_MP4
            else -> MimeTypes.VIDEO_MP4
        })
        .build()
    return ExoPlayer.Builder(context.applicationContext)
        .setAudioAttributes(AudioAttributes.DEFAULT, true)
        .setHandleAudioBecomingNoisy(true)
        .build().apply { setMediaItem(item) }
}
