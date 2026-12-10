package app.sahayak.quickaccess

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.RemoteViews
import app.sahayak.R
import app.sahayak.ui.AssistantViewModel
import app.sahayak.ui.QuickAssistActivity

/** Tile and widget open the quick sheet over whatever is on screen, already listening. */
private fun listenIntent(context: Context) = Intent(context, QuickAssistActivity::class.java)
    .setAction(AssistantViewModel.ACTION_LISTEN)
    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

/**
 * Quick Settings tile: opens the assistant and starts listening. The microphone is only
 * opened by the visible activity after this explicit user tap, never in the background.
 */
class AssistantTileService : TileService() {
    override fun onStartListening() {
        qsTile?.apply { state = Tile.STATE_INACTIVE; label = getString(R.string.tile_label); updateTile() }
    }

    override fun onClick() {
        val i = listenIntent(this)
        if (Build.VERSION.SDK_INT >= 34) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 1, i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
        } else {
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(i)
        }
    }
}

/** Home-screen widget: one big "बोलिए" button that opens the assistant ready to listen. */
class AssistantWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pi = PendingIntent.getActivity(context, 2, listenIntent(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val views = RemoteViews(context.packageName, R.layout.widget_assistant).apply { setOnClickPendingIntent(R.id.widget_root, pi) }
        ids.forEach { manager.updateAppWidget(it, views) }
    }
}
