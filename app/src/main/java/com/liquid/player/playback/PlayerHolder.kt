package com.liquid.player.playback

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.ExoPlayer

/** One ExoPlayer shared by the UI and the background MediaSessionService. */
@androidx.annotation.OptIn(UnstableApi::class)
object PlayerHolder {
    @Volatile
    private var player: ExoPlayer? = null

    /** Returns the shared player only when it already exists; never allocates audio resources. */
    fun peek(): ExoPlayer? = player

    fun get(context: Context): ExoPlayer {
        player?.let { return it }
        synchronized(this) {
            player?.let { return it }
            val ctx = context.applicationContext
            val renderers = object : DefaultRenderersFactory(ctx) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioTrackPlaybackParams: Boolean,
                ): AudioSink? =
                    DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(arrayOf<AudioProcessor>(AudioFx.bassDsp))
                        .build()
            }
            val p = ExoPlayer.Builder(ctx, renderers)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                        .build(),
                    /* handleAudioFocus = */ true
                )
                // Pause when headphones are unplugged / Bluetooth speaker disconnects.
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_LOCAL)
                .build()
            AudioFx.init(context)
            p.addListener(object : Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    AudioFx.attach(audioSessionId)
                }
            })
            AudioFx.attach(p.audioSessionId)
            AudioFx.bindPlayer(p)
            player = p
            return p
        }
    }
}
