package fr.ibdjournal.app.widget

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent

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
