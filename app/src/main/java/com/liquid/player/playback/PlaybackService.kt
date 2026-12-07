package com.liquid.player.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.common.Player
import com.liquid.player.widget.LiquidPlayerWidget
import com.liquid.player.MainActivity

class PlaybackService : MediaSessionService() {

    private var session: MediaSession? = null
    private var widgetListener: Player.Listener? = null

    override fun onCreate() {
        super.onCreate()
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val player = PlayerHolder.get(this)
        session = MediaSession.Builder(this, player)
            .setSessionActivity(openApp)
            .build()
        widgetListener = object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) = LiquidPlayerWidget.refresh(this@PlaybackService)
            override fun onMediaItemTransition(mediaItem: androidx.media3.common.MediaItem?, reason: Int) =
                LiquidPlayerWidget.refresh(this@PlaybackService)
            override fun onPlaybackStateChanged(playbackState: Int) = LiquidPlayerWidget.refresh(this@PlaybackService)
        }.also(player::addListener)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        val p = session?.player
        if (p == null || !p.playWhenReady || p.mediaItemCount == 0) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        // The player itself lives in PlayerHolder; only drop the session.
        widgetListener?.let { PlayerHolder.peek()?.removeListener(it) }
        widgetListener = null
        session?.release()
        session = null
        super.onDestroy()
    }
}
