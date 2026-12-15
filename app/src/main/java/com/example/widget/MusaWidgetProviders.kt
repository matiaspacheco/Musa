package com.example.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RectF
import android.net.Uri
import android.widget.RemoteViews
import com.example.MainActivity
import com.example.R

object MusaWidgetUpdater {
    private const val PREFS_NAME = "musa_widget_state"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ART_URI = "art_uri"
    private const val KEY_PLAYING = "playing"

    fun updateAllWidgets(
        context: Context,
        title: String,
        artist: String,
        artworkUri: String?,
        isPlaying: Boolean
    ) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_TITLE, title)
            .putString(KEY_ARTIST, artist)
            .putString(KEY_ART_URI, artworkUri)
            .putBoolean(KEY_PLAYING, isPlaying)
            .apply()

        val manager = AppWidgetManager.getInstance(context)
        val compactIds = manager.getAppWidgetIds(ComponentName(context, MusaCompactWidgetProvider::class.java))
        if (compactIds.isNotEmpty()) {
            val views = buildViews(context, R.layout.widget_musa_compact, title, artist, artworkUri, isPlaying)
            manager.updateAppWidget(compactIds, views)
        }

        val expandedIds = manager.getAppWidgetIds(ComponentName(context, MusaExpandedWidgetProvider::class.java))
        if (expandedIds.isNotEmpty()) {
            val views = buildViews(context, R.layout.widget_musa_expanded, title, artist, artworkUri, isPlaying)
            manager.updateAppWidget(expandedIds, views)
        }
    }

    fun updateForIds(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
        layoutId: Int
    ) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val title = prefs.getString(KEY_TITLE, context.getString(R.string.app_name)) ?: context.getString(R.string.app_name)
        val artist = prefs.getString(KEY_ARTIST, "Listo para reproducir") ?: "Listo para reproducir"
        val artUri = prefs.getString(KEY_ART_URI, null)
        val isPlaying = prefs.getBoolean(KEY_PLAYING, false)

        val views = buildViews(context, layoutId, title, artist, artUri, isPlaying)
        appWidgetManager.updateAppWidget(appWidgetIds, views)
    }

    private fun buildViews(
        context: Context,
        layoutId: Int,
        title: String,
        artist: String,
        artworkUri: String?,
        isPlaying: Boolean
    ): RemoteViews {
        val views = RemoteViews(context.packageName, layoutId)
        views.setTextViewText(R.id.widget_title, title)
        views.setTextViewText(R.id.widget_artist, artist)
        views.setImageViewResource(
            R.id.widget_play_pause,
            if (isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
        )

        val roundedBitmap = loadRoundedArtwork(context, artworkUri)
        if (roundedBitmap != null) {
            views.setImageViewBitmap(R.id.widget_cover, roundedBitmap)
        } else {
            views.setImageViewResource(R.id.widget_cover, R.drawable.img_default_cover)
        }

        // Abrir app al pulsar tarjeta
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPending = PendingIntent.getActivity(
            context, 10, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_root, openAppPending)
        views.setOnClickPendingIntent(R.id.widget_cover, openAppPending)

        // Controles multimedia
        views.setOnClickPendingIntent(
            R.id.widget_prev,
            actionPendingIntent(context, MusaWidgetActionReceiver.ACTION_PREV, 21)
        )
        views.setOnClickPendingIntent(
            R.id.widget_play_pause,
            actionPendingIntent(context, MusaWidgetActionReceiver.ACTION_PLAY_PAUSE, 22)
        )
        views.setOnClickPendingIntent(
            R.id.widget_next,
            actionPendingIntent(context, MusaWidgetActionReceiver.ACTION_NEXT, 23)
        )
        return views
    }

    private fun actionPendingIntent(context: Context, action: String, reqCode: Int): PendingIntent {
        val intent = Intent(context, MusaWidgetActionReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context, reqCode, intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun loadRoundedArtwork(context: Context, artworkUri: String?): Bitmap? {
        val raw = runCatching {
            if (!artworkUri.isNullOrBlank() && (artworkUri.startsWith("file://") || artworkUri.startsWith("content://"))) {
                context.contentResolver.openInputStream(Uri.parse(artworkUri))?.use { stream ->
                    BitmapFactory.decodeStream(stream)
                }
            } else {
                null
            }
        }.getOrNull() ?: BitmapFactory.decodeResource(context.resources, R.drawable.img_default_cover)

        return raw?.let { toRoundedBitmap(it, 160, 28f) }
    }

    private fun toRoundedBitmap(src: Bitmap, targetSize: Int, cornerRadius: Float): Bitmap {
        val scaled = Bitmap.createScaledBitmap(src, targetSize, targetSize, true)
        val out = Bitmap.createBitmap(targetSize, targetSize, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        val rect = RectF(0f, 0f, targetSize.toFloat(), targetSize.toFloat())
        canvas.drawRoundRect(rect, cornerRadius, cornerRadius, paint)
        paint.xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
        canvas.drawBitmap(scaled, 0f, 0f, paint)
        return out
    }
}

class MusaCompactWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        MusaWidgetUpdater.updateForIds(context, appWidgetManager, appWidgetIds, R.layout.widget_musa_compact)
    }
}

class MusaExpandedWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        MusaWidgetUpdater.updateForIds(context, appWidgetManager, appWidgetIds, R.layout.widget_musa_expanded)
    }
}
