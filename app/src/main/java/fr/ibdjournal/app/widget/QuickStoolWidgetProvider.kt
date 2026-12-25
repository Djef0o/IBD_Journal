package fr.ibdjournal.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.Context
import android.widget.RemoteViews
import fr.ibdjournal.app.QuickEntry
import fr.ibdjournal.app.R
import fr.ibdjournal.app.inAppLanguage

/**
 * One button: opens the app on the quick stool entry (after the PIN if the journal is locked).
 * It shows no data.
 */
class QuickStoolWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = PendingIntent.getActivity(
            context, REQUEST_CODE, QuickEntry.STOOL.intent(context), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val views = RemoteViews(context.packageName, R.layout.widget_quick_stool).apply {
            setOnClickPendingIntent(R.id.widget_quick_root, pending)
            setTextViewText(R.id.widget_quick_label, context.inAppLanguage().getString(R.string.widget_quick_stool_label))
        }
        appWidgetIds.forEach { manager.updateAppWidget(it, views) }
    }

    private companion object {
        const val REQUEST_CODE = 1
    }
}
