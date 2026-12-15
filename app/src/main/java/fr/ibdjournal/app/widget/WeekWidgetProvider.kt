package fr.ibdjournal.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.RemoteViews
import dagger.hilt.android.AndroidEntryPoint
import fr.ibdjournal.app.MainActivity
import fr.ibdjournal.app.R
import fr.ibdjournal.app.domain.DayStats
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.domain.weekView
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus
import kotlinx.datetime.toJavaLocalDate

/**
 * "Last 7 days". Two sizes: a compact card (big today count + a strip of Bristol-coloured
 * squares) and, once the widget is grown, a detailed card with one thick bar per day. Both show
 * blood dots, today highlighted, and a summary line with the trend versus the previous week.
 */
@AndroidEntryPoint
class WeekWidgetProvider : AppWidgetProvider() {

    @Inject
    lateinit var source: WidgetSource

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        val stats = source.load()
        appWidgetIds.forEach { id ->
            manager.updateAppWidget(id, weekWidgetViews(context, stats, isLarge(manager.getAppWidgetOptions(id))))
        }
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        manager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle,
    ) {
        manager.updateAppWidget(appWidgetId, weekWidgetViews(context, source.load(), isLarge(newOptions)))
    }

    companion object {
        /** Asks every placed "last 7 days" widget to redraw. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val component = ComponentName(context, WeekWidgetProvider::class.java)
            val ids = manager.getAppWidgetIds(component)
            if (ids.isEmpty()) return
            context.sendBroadcast(
                Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE).setComponent(component)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }
}

/** Two rows of widget (~4x2) or more get the detailed bars; smaller gets the compact card. */
private fun isLarge(options: Bundle): Boolean =
    options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0) >= LARGE_MIN_HEIGHT_DP

private const val LARGE_MIN_HEIGHT_DP = 150

/** Builds the widget for [stats] (null = empty state), in the compact or the detailed layout. */
internal fun weekWidgetViews(context: Context, stats: List<DayStats>?, large: Boolean): RemoteViews {
    val views = RemoteViews(context.packageName, if (large) R.layout.widget_week_large else R.layout.widget_week)
    val open = PendingIntent.getActivity(
        context, 0, Intent(context, MainActivity::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
    views.setOnClickPendingIntent(R.id.week_root, open)

    val empty = stats == null
    views.setViewVisibility(R.id.week_empty, if (empty) View.VISIBLE else View.GONE)
    views.setViewVisibility(R.id.week_columns, if (empty) View.GONE else View.VISIBLE)
    views.setViewVisibility(R.id.week_summary, if (empty) View.GONE else View.VISIBLE)
    if (stats == null) return views

    val now = today()
    val week = weekView(stats, now)
    val previous = weekView(stats, now.minus(7, DateTimeUnit.DAY))
    val locale = Locale.getDefault()
    val summary = summary(context, week.stools, week.bloodDays, previous.stools)

    if (large) {
        views.setViewVisibility(R.id.week_today, View.VISIBLE)
        views.setTextViewText(R.id.week_today, context.getString(R.string.widget_week_today, week.days[TODAY].stools))
        week.days.forEachIndexed { i, day ->
            views.setTextViewText(LABELS[i], day.date.toJavaLocalDate().dayOfWeek.getDisplayName(TextStyle.NARROW, locale))
            views.setViewVisibility(BLOODS[i], if (day.blood) View.VISIBLE else View.INVISIBLE)
            val level = minOf(day.stools, LEVELS)
            val fill = bristolSegment(day)
            for (s in 0 until LEVELS) {
                views.setInt(SEGS[i][s], "setBackgroundResource", if (s < level) fill else 0)
            }
        }
    } else {
        views.setViewVisibility(R.id.week_today_count, View.VISIBLE)
        views.setViewVisibility(R.id.week_today_label, View.VISIBLE)
        views.setTextViewText(R.id.week_today_count, week.days[TODAY].stools.toString())
        week.days.forEachIndexed { i, day ->
            views.setViewVisibility(BLOODS[i], if (day.blood) View.VISIBLE else View.INVISIBLE)
            views.setInt(SQUARES[i], "setBackgroundResource", bristolSquare(day, i == TODAY))
        }
    }

    views.setTextViewText(R.id.week_summary, summary)
    return views
}

/** The bar colour for a day: the Bristol palette of the app's stool chart, by average type. */
private fun bristolCategory(day: DayStats): Int {
    if (day.stools == 0) return -1
    return when (day.bristolSum.toDouble() / day.stools) {
        in Double.NEGATIVE_INFINITY..0.9 -> 0
        in 1.0..2.9 -> 1
        in 3.0..4.9 -> 2
        else -> 3
    }
}

private val SEGMENTS = intArrayOf(
    R.drawable.widget_seg_red, R.drawable.widget_seg_brown,
    R.drawable.widget_seg_green, R.drawable.widget_seg_orange,
)
private val SQUARES_FILL = intArrayOf(
    R.drawable.widget_sq_red, R.drawable.widget_sq_brown,
    R.drawable.widget_sq_green, R.drawable.widget_sq_orange,
)
private val SQUARES_RING = intArrayOf(
    R.drawable.widget_sq_ring_red, R.drawable.widget_sq_ring_brown,
    R.drawable.widget_sq_ring_green, R.drawable.widget_sq_ring_orange,
)

private fun bristolSegment(day: DayStats): Int {
    val category = bristolCategory(day)
    return if (category < 0) 0 else SEGMENTS[category]
}

private fun bristolSquare(day: DayStats, isToday: Boolean): Int {
    val category = bristolCategory(day)
    if (category < 0) return R.drawable.widget_sq_empty
    return if (isToday) SQUARES_RING[category] else SQUARES_FILL[category]
}

private fun summary(context: Context, stools: Int, bloodDays: Int, previousStools: Int): String {
    if (stools == 0) return context.getString(R.string.widget_week_summary_none)
    val parts = mutableListOf(
        "${stools} " + context.resources.getQuantityString(R.plurals.stools_label, stools),
    )
    if (bloodDays > 0) parts += "$bloodDays " + context.getString(R.string.widget_week_blood_word)
    // U+FE0E forces the text (non-emoji) presentation of the arrows on every launcher.
    parts += when {
        stools > previousStools -> "↗︎"
        stools < previousStools -> "↘︎"
        else -> "→︎"
    }
    return parts.joinToString(" · ")
}

private const val TODAY = 6
private const val LEVELS = 4
private val LABELS = intArrayOf(
    R.id.week_label_0, R.id.week_label_1, R.id.week_label_2, R.id.week_label_3,
    R.id.week_label_4, R.id.week_label_5, R.id.week_label_6,
)
private val BLOODS = intArrayOf(
    R.id.week_blood_0, R.id.week_blood_1, R.id.week_blood_2, R.id.week_blood_3,
    R.id.week_blood_4, R.id.week_blood_5, R.id.week_blood_6,
)
private val SQUARES = intArrayOf(
    R.id.week_sq_0, R.id.week_sq_1, R.id.week_sq_2, R.id.week_sq_3,
    R.id.week_sq_4, R.id.week_sq_5, R.id.week_sq_6,
)
// [day][level], level 0 at the bottom of the bar (detailed layout only).
private val SEGS = arrayOf(
    intArrayOf(R.id.week_seg_0_0, R.id.week_seg_0_1, R.id.week_seg_0_2, R.id.week_seg_0_3),
    intArrayOf(R.id.week_seg_1_0, R.id.week_seg_1_1, R.id.week_seg_1_2, R.id.week_seg_1_3),
    intArrayOf(R.id.week_seg_2_0, R.id.week_seg_2_1, R.id.week_seg_2_2, R.id.week_seg_2_3),
    intArrayOf(R.id.week_seg_3_0, R.id.week_seg_3_1, R.id.week_seg_3_2, R.id.week_seg_3_3),
    intArrayOf(R.id.week_seg_4_0, R.id.week_seg_4_1, R.id.week_seg_4_2, R.id.week_seg_4_3),
    intArrayOf(R.id.week_seg_5_0, R.id.week_seg_5_1, R.id.week_seg_5_2, R.id.week_seg_5_3),
    intArrayOf(R.id.week_seg_6_0, R.id.week_seg_6_1, R.id.week_seg_6_2, R.id.week_seg_6_3),
)
