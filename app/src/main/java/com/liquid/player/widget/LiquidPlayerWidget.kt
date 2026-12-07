package com.liquid.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.liquid.player.MainActivity
import com.liquid.player.R
import com.liquid.player.playback.PlayerHolder

/** Compact home-screen controller. Playback itself remains owned by MediaSession/ExoPlayer. */
class LiquidPlayerWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        ids.forEach { updateOne(context, manager, it) }
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // A widget refresh must not create a second, empty ExoPlayer after process recreation.
        val player = PlayerHolder.peek()
        when (intent.action) {
            ACTION_PLAY_PAUSE -> player?.let {
                if (it.isPlaying) it.pause() else if (it.mediaItemCount > 0) it.play()
            }
            ACTION_NEXT -> player?.let { if (it.hasNextMediaItem()) it.seekToNextMediaItem() }
        }
        if (intent.action == ACTION_PLAY_PAUSE || intent.action == ACTION_NEXT || intent.action == AppWidgetManager.ACTION_APPWIDGET_UPDATE) {
            refresh(context)
        }
    }

    companion object {
        private const val ACTION_PLAY_PAUSE = "com.liquid.player.widget.PLAY_PAUSE"
        private const val ACTION_NEXT = "com.liquid.player.widget.NEXT"

        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, LiquidPlayerWidget::class.java))
            ids.forEach { updateOne(context, manager, it) }
        }

        private fun updateOne(context: Context, manager: AppWidgetManager, id: Int) {
            // Keep widget rendering lightweight: no player/audio session is created just to draw UI.
            val player = PlayerHolder.peek()
            val metadata = player?.currentMediaItem?.mediaMetadata
            val title = metadata?.title?.toString()?.takeIf { it.isNotBlank() } ?: "LiquidPlayer"
            val artist = metadata?.artist?.toString()?.takeIf { it.isNotBlank() }
                ?: "Твоя музыка — всегда под рукой"
            val playing = player?.isPlaying == true
            val views = RemoteViews(context.packageName, R.layout.widget_liquid_player).apply {
                setTextViewText(R.id.widget_title, title)
                setTextViewText(R.id.widget_artist, artist)
                setTextViewText(R.id.widget_status, if (playing) "СЕЙЧАС ИГРАЕТ" else "LIQUID PLAYER")
                setTextViewText(R.id.widget_play_pause, if (playing) "Ⅱ" else "▶")
                setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(
                    context, 100, Intent(context, MainActivity::class.java),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
                ))
                setOnClickPendingIntent(R.id.widget_play_pause, actionPendingIntent(context, ACTION_PLAY_PAUSE, 101))
                setOnClickPendingIntent(R.id.widget_next, actionPendingIntent(context, ACTION_NEXT, 102))
            }
            manager.updateAppWidget(id, views)
        }

        private fun actionPendingIntent(context: Context, action: String, requestCode: Int): PendingIntent {
            val intent = Intent(context, LiquidPlayerWidget::class.java).setAction(action)
            return PendingIntent.getBroadcast(
                context, requestCode, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }
    }
}
