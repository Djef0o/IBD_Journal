package fr.ibdjournal.app.ui.calendar

import android.net.Uri
import fr.ibdjournal.app.data.DeletedMeal
import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.MealType
import fr.ibdjournal.app.data.model.Product
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.localDateTimeAt
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.toEpochMillis
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime

/**
 * Meal editor draft. Separate from [CalendarUiState]: typing in the
 * description only recomposes the sheet, without regrouping meals and stools.
 */
data class MealEditorState(
    val date: LocalDate,
    val editingMeal: Meal?,
    val type: MealType,
    val description: String = "",
    /** Newly picked photo (picker URI), not yet copied into the app. */
    val newPhotoUri: Uri? = null,
    val removePhoto: Boolean = false,
    val product: Product? = null,
    /** Saved photo, decrypted (or legacy URI); null while loading or without photo. */
    val savedPhoto: Any? = null,
    /** Reopened from a draft: the sheet offers to start over. */
    val restored: Boolean = false,
) {
    /** Something typed or picked would be lost. For an addition, the meal time alone does not count. */
    val hasChanges: Boolean
        get() = newPhotoUri != null ||
            description != editingMeal?.description.orEmpty() ||
            product != editingMeal?.product ||
            (editingMeal != null && (type != editingMeal.type || (removePhoto && editingMeal.photoUri != null)))
}

/** Fields of the full stool sheet; [at] is the day and time of the stool. */
data class StoolForm(
    val at: LocalDateTime,
    val bristolType: Int = 4,
    val bloodLevel: Int = 0,
    val mucusLevel: Int = 0,
    val painLevel: Int = 0,
    val fatigueLevel: Int = 0,
    val comment: String = "",
    val urgency: Boolean = false,
    val nocturnal: Boolean = false,
    val falseUrge: Boolean = false,
) {
    fun toStool(existing: Stool?) = Stool(
        id = existing?.id ?: 0,
        date = at.date,
        bristolType = if (falseUrge) 0 else bristolType,
        bloodLevel = bloodLevel,
        mucusLevel = mucusLevel,
        painLevel = painLevel,
        fatigueLevel = fatigueLevel,
        comment = comment,
        createdAt = at.toEpochMillis(),
        urgency = urgency,
        nocturnal = nocturnal,
        falseUrge = falseUrge,
    )

    companion object {
        /** New stool: now when [day] is today, otherwise noon, a neutral time to correct. */
        fun new(day: LocalDate): StoolForm {
            val now = now()
            return StoolForm(at = if (day == now.date) now else LocalDateTime(day, LocalTime(12, 0)))
        }

        /** The recorded day wins: older entries added afterwards kept the time of the typing. */
        fun of(stool: Stool) = StoolForm(
            at = LocalDateTime(stool.date, localDateTimeAt(stool.createdAt).time),
            // A false urge is saved as type 0: switching it back to a stool restarts from type 4.
            bristolType = if (stool.falseUrge) 4 else stool.bristolType,
            bloodLevel = stool.bloodLevel,
            mucusLevel = stool.mucusLevel,
            painLevel = stool.painLevel,
            fatigueLevel = stool.fatigueLevel,
            comment = stool.comment,
            urgency = stool.urgency,
            nocturnal = stool.nocturnal,
            falseUrge = stool.falseUrge,
        )
    }
}

/** Open stool entry sheet, for the day [day]; [stool] is null for an addition. */
data class StoolEditorState(
    val stool: Stool?,
    val day: LocalDate,
    val initial: StoolForm,
    val form: StoolForm = initial,
    /** Reopened from a draft: the sheet offers to start over. */
    val restored: Boolean = false,
) {
    val hasChanges: Boolean get() = form != initial
}

/** Short message under the diary, with its way back. Only the latest one is shown. */
sealed interface DiaryNotice {
    class StoolSaved(val stool: Stool) : DiaryNotice
    class StoolDeleted(val stool: Stool) : DiaryNotice
    class MealSaved(val meal: Meal) : DiaryNotice
    class MealDeleted(val deleted: DeletedMeal) : DiaryNotice
    class StoolDraftKept(val draft: StoolEditorState) : DiaryNotice
    class MealDraftKept(val draft: MealEditorState) : DiaryNotice
}

/**
 * Entries closed without saving, offered again for the same day or the same item. In memory
 * only: health data is never written outside the encrypted journal.
 */
@Singleton
class DiaryDrafts @Inject constructor() {
    var meal: MealEditorState? = null
    var stool: StoolEditorState? = null

    fun clear() {
        meal = null
        stool = null
    }
}
