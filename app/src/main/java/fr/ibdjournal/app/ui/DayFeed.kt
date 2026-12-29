package fr.ibdjournal.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.MealPhoto
import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.MealType
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.localDateTimeAt
import fr.ibdjournal.app.ui.calendar.BristolIcon
import fr.ibdjournal.app.ui.calendar.stoolSummary
import fr.ibdjournal.app.ui.calendar.stoolTitle

private sealed interface FeedEntry {
    /** Minutes since midnight; a meal has no time of its own, only a usual one. */
    val sortKey: Int

    data class MealEntry(val meal: Meal) : FeedEntry {
        override val sortKey: Int
            get() = when (meal.type) {
                MealType.BREAKFAST -> 8 * 60
                MealType.LUNCH -> 13 * 60
                MealType.SNACK -> 16 * 60
                MealType.DINNER -> 19 * 60 + 30
            }
    }

    data class StoolEntry(val stool: Stool) : FeedEntry {
        override val sortKey: Int
            get() {
                val time = localDateTimeAt(stool.createdAt)
                return time.hour * 60 + time.minute
            }
    }
}

/** Meals and stools of one day along a line, in order; a tap opens the entry, where it can be deleted. */
@Composable
internal fun DayFeed(
    meals: List<Meal>,
    stools: List<Stool>,
    onEditMeal: (Meal) -> Unit,
    onEditStool: (Stool) -> Unit,
) {
    val entries: List<FeedEntry> =
        (meals.map { FeedEntry.MealEntry(it) } + stools.map { FeedEntry.StoolEntry(it) })
            .sortedBy { it.sortKey }

    Box {
        if (entries.size > 1) {
            Box(
                Modifier
                    .matchParentSize()
                    .padding(start = 9.dp, top = 18.dp, bottom = 46.dp),
            ) {
                Box(
                    Modifier
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.outlineVariant),
                )
            }
        }
        Column {
            entries.forEach { entry ->
                FeedRow(
                    entry = entry,
                    onClick = {
                        when (entry) {
                            is FeedEntry.MealEntry -> onEditMeal(entry.meal)
                            is FeedEntry.StoolEntry -> onEditStool(entry.stool)
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun FeedRow(entry: FeedEntry, onClick: () -> Unit) {
    val dotColor = when (entry) {
        is FeedEntry.MealEntry -> MaterialTheme.colorScheme.tertiary
        is FeedEntry.StoolEntry -> MaterialTheme.colorScheme.primary
    }

    Row(modifier = Modifier.height(IntrinsicSize.Min)) {
        Box(
            modifier = Modifier
                .width(20.dp)
                .fillMaxHeight(),
        ) {
            Box(
                Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 14.dp)
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
        }

        Row(
            modifier = Modifier
                .weight(1f)
                .clickable(onClick = onClick)
                .padding(bottom = 18.dp)
                .padding(start = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = when (entry) {
                        is FeedEntry.MealEntry -> stringResource(entry.meal.type.labelRes)
                        is FeedEntry.StoolEntry -> stoolTitle(entry.stool)
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val subtitle = when (entry) {
                    is FeedEntry.MealEntry -> entry.meal.summaryText()
                    is FeedEntry.StoolEntry -> stoolSummary(entry.stool)
                }
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (entry is FeedEntry.StoolEntry) {
                Text(
                    text = DateFormats.time(entry.stool.createdAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.width(10.dp))
            val photo = (entry as? FeedEntry.MealEntry)?.meal?.photoUri
            Box(
                modifier = Modifier
                    .size(if (photo == null) 36.dp else 60.dp)
                    .clip(RoundedCornerShape(if (photo == null) 10.dp else 14.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                when (entry) {
                    // Stays visible below the photo while it loads, or when it cannot be read.
                    is FeedEntry.MealEntry -> Icon(
                        Icons.Outlined.Restaurant,
                        contentDescription = null,
                        modifier = Modifier.size(17.dp),
                        tint = MaterialTheme.colorScheme.tertiary,
                    )
                    is FeedEntry.StoolEntry -> BristolIcon(entry.stool.bristolType, Modifier.size(26.dp))
                }
                if (photo != null) {
                    AsyncImage(
                        // Very old meals point to a URI instead of an encrypted file.
                        model = if ("://" in photo) photo else MealPhoto(photo),
                        contentDescription = stringResource(R.string.photo),
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                    )
                }
            }
            Spacer(Modifier.width(6.dp))
            Icon(
                Icons.Outlined.Edit,
                contentDescription = stringResource(R.string.edit),
                modifier = Modifier.size(15.dp),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
            )
        }
    }
}
