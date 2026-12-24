package fr.ibdjournal.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * Redraws the widgets when the phone's language changes or, from Android 13, the language chosen
 * for the app: their texts are set by the app.
 */
class WidgetLanguageReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_LOCALE_CHANGED) refreshAllWidgets(context)
    }
}

fun refreshAllWidgets(context: Context) {
    refreshWidget<QuickStoolWidgetProvider>(context)
    refreshWidget<WeekWidgetProvider>(context)
}

/** Asks every placed widget of this kind to redraw. */
inline fun <reified T : AppWidgetProvider> refreshWidget(context: Context) {
    val component = ComponentName(context, T::class.java)
    val ids = AppWidgetManager.getInstance(context).getAppWidgetIds(component)
    if (ids.isEmpty()) return
    context.sendBroadcast(
        Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(component)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
    )
}
