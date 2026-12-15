package fr.ibdjournal.app

import android.app.Activity
import android.os.Bundle
import android.util.TypedValue
import android.widget.FrameLayout
import android.widget.LinearLayout
import fr.ibdjournal.app.domain.DayStats
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.widget.weekWidgetViews
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.minus

/** Debug-only: renders both widget sizes with demo data so they can be screenshotted. */
class WidgetPreviewActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val density = resources.displayMetrics.density
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            val pad = (24 * density).toInt()
            setPadding(pad, pad, pad, pad)
        }
        val now = today()
        val counts = intArrayOf(2, 1, 0, 2, 3, 1, 2, 1, 0, 3, 2, 4, 1, 2)
        val blood = booleanArrayOf(false, false, false, true, false, false, false, false, false, true, false, true, false, false)
        // Average Bristol per day: hard, normal, liquid… so every bar colour shows.
        val avgBristol = intArrayOf(2, 4, 0, 3, 6, 4, 3, 1, 0, 6, 5, 7, 3, 4)
        val stats = (13 downTo 0).map { back ->
            val i = 13 - back
            DayStats(now.minus(back, DateTimeUnit.DAY), counts[i], blood[i], counts[i] * avgBristol[i])
        }
        listOf(false to 110, true to 240).forEach { (large, heightDp) ->
            val host = FrameLayout(this)
            host.addView(weekWidgetViews(this, stats, large).apply(this, host))
            root.addView(
                host,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, heightDp.toFloat(), resources.displayMetrics).toInt(),
                ).apply { bottomMargin = (16 * density).toInt() },
            )
        }
        setContentView(root)
    }
}
