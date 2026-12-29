package fr.ibdjournal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.ui.theme.bristolColor
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus

/** Categories stacked from bottom to top; type 0 ("no stool") is not a stool. */
internal enum class StoolCategory(val types: IntRange, val legendRes: Int) {
    HARD(1..2, R.string.analysis_legend_hard),
    NORMAL(3..4, R.string.analysis_legend_normal),
    LOOSE(5..7, R.string.analysis_legend_loose);

    /**
     * Color of the bars, striped for loose stools: green and orange look alike to some color-blind
     * people. [density] sets the width of the stripes.
     */
    fun brush(density: Density): Brush {
        val color = bristolColor(types.first)
        if (this != LOOSE) return SolidColor(color)
        val stripe = lerp(color, Color.White, 0.5f)
        val period = with(density) { 4.dp.toPx() }
        return Brush.linearGradient(
            0f to color,
            0.65f to color,
            0.65f to stripe,
            1f to stripe,
            start = Offset.Zero,
            end = Offset(period, period),
            tileMode = TileMode.Repeated,
        )
    }
}

private val BAR_HEIGHT = 56.dp

/** Height of the bars in stools, at least: a week of single stools does not look like a full one. */
private const val MIN_SCALE = 4

/**
 * The 7 days ending on [lastDay]: one block per stool, colored by consistency, its count above and a
 * red dot when blood was reported. A tap opens the day.
 */
@Composable
internal fun WeekBars(
    stoolsByDay: Map<LocalDate, List<Stool>>,
    today: LocalDate,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    lastDay: LocalDate = today,
) {
    val days = (6 downTo 0).map { lastDay.minus(it, DateTimeUnit.DAY) }
    val categories = days.map { date ->
        val types = stoolsByDay[date].orEmpty().map { it.bristolType }
        StoolCategory.entries.flatMap { category -> List(types.count { it in category.types }) { category } }
    }
    val scale = categories.maxOf { it.size }.coerceAtLeast(MIN_SCALE)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        days.forEachIndexed { index, date ->
            DayColumn(
                date = date,
                stools = categories[index],
                scale = scale,
                logged = !stoolsByDay[date].isNullOrEmpty(),
                blood = stoolsByDay[date].orEmpty().any { it.bloodLevel > 0 },
                isToday = date == today,
                onClick = { onOpenDay(date) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DayColumn(
    date: LocalDate,
    stools: List<StoolCategory>,
    scale: Int,
    logged: Boolean,
    blood: Boolean,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val typography = MaterialTheme.typography
    val description = listOfNotNull(
        DateFormats.fullDate(date),
        if (logged) pluralStringResource(R.plurals.stools_count, stools.size, stools.size)
        else stringResource(R.string.history_no_entry),
        if (blood) stringResource(R.string.stool_flag_blood) else null,
    ).joinToString(", ")
    val track = colors.surfaceVariant.copy(alpha = 0.55f)
    val ring = colors.primary
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .semantics { contentDescription = description }
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(Modifier.clearAndSetSemantics {}, horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    // Nothing logged is not "no stool".
                    text = if (logged) stools.size.toString() else "–",
                    style = typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (stools.isEmpty()) colors.onSurfaceVariant else colors.onSurface,
                )
                if (blood) Box(Modifier.size(6.dp).background(bristolColor(0), CircleShape))
            }
            Box(
                Modifier
                    .padding(horizontal = 6.dp, vertical = 4.dp)
                    .fillMaxWidth()
                    .height(BAR_HEIGHT)
                    .drawBehind {
                        val radius = CornerRadius(5.dp.toPx())
                        drawRoundRect(track, cornerRadius = radius)
                        val unit = size.height / scale
                        // Many stools: no gap left to separate the blocks.
                        val gap = 2.dp.toPx().coerceAtMost(unit / 4)
                        val brushes = StoolCategory.entries.map { it.brush(this) }
                        stools.forEachIndexed { index, category ->
                            drawRoundRect(
                                brush = brushes[category.ordinal],
                                topLeft = Offset(0f, size.height - (index + 1) * unit + gap),
                                size = Size(size.width, unit - gap),
                                cornerRadius = CornerRadius(3.dp.toPx().coerceAtMost(unit / 3)),
                            )
                        }
                        if (isToday) {
                            val outset = 2.5.dp.toPx()
                            drawRoundRect(
                                color = ring,
                                topLeft = Offset(-outset, -outset),
                                size = Size(size.width + 2 * outset, size.height + 2 * outset),
                                cornerRadius = CornerRadius(7.dp.toPx()),
                                style = Stroke(1.5.dp.toPx()),
                            )
                        }
                    },
            )
            // On two lines: a large font leaves no room for both side by side.
            Text(
                text = "${DateFormats.weekdayNarrow(date.dayOfWeek)}\n${date.day}",
                style = typography.labelSmall,
                fontWeight = if (isToday) FontWeight.Bold else null,
                color = if (isToday) colors.primary else colors.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
