package com.example.widget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.service.MusaPlaybackService

class MusaWidgetActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_PLAY_PAUSE = "com.example.widget.PLAY_PAUSE"
        const val ACTION_NEXT = "com.example.widget.NEXT"
        const val ACTION_PREV = "com.example.widget.PREV"
    }

    override fun onReceive(context: Context, intent: Intent) {
        val serviceAction = when (intent.action) {
            ACTION_PLAY_PAUSE -> MusaPlaybackService.ACTION_WIDGET_PLAY_PAUSE
            ACTION_NEXT -> MusaPlaybackService.ACTION_WIDGET_NEXT
            ACTION_PREV -> MusaPlaybackService.ACTION_WIDGET_PREVIOUS
            else -> return
        }
        val serviceIntent = Intent(context, MusaPlaybackService::class.java).apply {
            action = serviceAction
        }
        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }.onFailure {
            runCatching { context.startService(serviceIntent) }
        }
    }
}
