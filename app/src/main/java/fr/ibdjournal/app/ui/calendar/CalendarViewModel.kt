package fr.ibdjournal.app.ui.calendar

import android.net.Uri
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.ibdjournal.app.data.AppPrefs
import fr.ibdjournal.app.data.CareRepository
import fr.ibdjournal.app.data.DiaryRepository
import fr.ibdjournal.app.data.NotificationSettings
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Meal
import fr.ibdjournal.app.data.model.MealType
import fr.ibdjournal.app.data.model.Product
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.RECENT_MEAL_DAYS
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.recentMeals
import fr.ibdjournal.app.domain.today
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Displayed data: changes only with the database, the date or the settings. */
data class CalendarUiState(
    /** Days covered by the maps below; a day outside is not loaded yet, not empty. */
    val loadedDays: ClosedRange<LocalDate>? = null,
    val mealsByDay: Map<LocalDate, List<Meal>> = emptyMap(),
    val stoolsByDay: Map<LocalDate, List<Stool>> = emptyMap(),
    val reminder: NotificationSettings = NotificationSettings(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendarViewModel @Inject constructor(
    private val repository: DiaryRepository,
    appPrefs: AppPrefs,
    careRepository: CareRepository,
    private val drafts: DiaryDrafts,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    /** Open day: `day/{date}` navigation argument (epoch day), otherwise today. */
    private val selectedDate = MutableStateFlow(
        savedStateHandle.get<String>(ARG_DATE)?.toLongOrNull()?.let { LocalDate.fromEpochDays(it) }
            ?: today()
    )

    /** Day to show when the screen opens. */
    val openedDay: LocalDate get() = selectedDate.value

    private val _mealEditor = MutableStateFlow<MealEditorState?>(null)
    val mealEditor: StateFlow<MealEditorState?> = _mealEditor.asStateFlow()

    private val _stoolEditor = MutableStateFlow<StoolEditorState?>(null)
    val stoolEditor: StateFlow<StoolEditorState?> = _stoolEditor.asStateFlow()

    private val _notice = MutableStateFlow<DiaryNotice?>(null)
    val notice: StateFlow<DiaryNotice?> = _notice.asStateFlow()

    private val _showScanner = MutableStateFlow(false)
    val showScanner: StateFlow<Boolean> = _showScanner.asStateFlow()

    /**
     * A single subscription per date: the date and its data are emitted together,
     * never a new date with the data of the old range.
     * The ±7 day margin covers the home weekly summary and the swipe from day to day.
     */
    val uiState: StateFlow<CalendarUiState> = selectedDate
        .flatMapLatest { date ->
            val from = date.minus(7, DateTimeUnit.DAY)
            val to = date.plus(7, DateTimeUnit.DAY)
            combine(
                repository.observeMeals(from, to),
                repository.observeStools(from, to),
                appPrefs.notificationSettings,
            ) { meals, stools, reminder ->
                CalendarUiState(
                    loadedDays = from..to,
                    mealsByDay = meals.groupBy { it.date },
                    stoolsByDay = stools.groupBy { it.date },
                    reminder = reminder,
                )
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CalendarUiState())

    /** Flare periods, chronological: Home and the day screen mark the days they cover. */
    val flares: StateFlow<List<Flare>> = careRepository.flares
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Meals the open editor offers to log again in one tap. Only while adding, and only as long
     * as nothing is entered: a tap would drop what was typed.
     */
    val recentMeals: StateFlow<List<Meal>> = _mealEditor
        .map { editor -> editor?.takeIf { it.editingMeal == null && !it.hasChanges }?.type }
        .distinctUntilChanged()
        .flatMapLatest { type ->
            if (type == null) return@flatMapLatest flowOf(emptyList())
            val today = today()
            repository.observeMeals(today.minus(RECENT_MEAL_DAYS, DateTimeUnit.DAY), today)
                .map { recentMeals(it, type) }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // --- Navigation ---

    fun showDay(day: LocalDate) {
        selectedDate.value = day
    }

    // --- Meals ---

    /** Adds a meal on [date]; the draft left for that day comes back. */
    fun addMeal(date: LocalDate) = addMeal(date, uiState.value.mealsByDay[date].orEmpty())

    /**
     * Adds a meal today, asked from outside the app: the screen may not have loaded the day yet,
     * and another entry may be open. An unfinished one is kept as a draft.
     */
    fun addMealNow() {
        val today = today()
        val open = _mealEditor.value
        if (open != null && open.editingMeal == null && open.date == today) return
        closeMealEditor()
        closeStoolSheet()
        viewModelScope.launch { addMeal(today, repository.observeMeals(today, today).first()) }
    }

    private fun addMeal(date: LocalDate, recorded: List<Meal>) {
        val draft = drafts.meal?.takeIf { it.editingMeal == null && it.date == date }
        openMealEditor(
            draft?.copy(restored = true)
                ?: MealEditorState(date = date, editingMeal = null, type = suggestedMealType(date, recorded))
        )
    }

    fun editMeal(meal: Meal) {
        val draft = drafts.meal?.takeIf { it.editingMeal == meal }
        openMealEditor(
            draft?.copy(restored = true)
                ?: MealEditorState(
                    date = meal.date,
                    editingMeal = meal,
                    type = meal.type,
                    description = meal.description,
                    product = meal.product,
                )
        )
    }

    private fun openMealEditor(editor: MealEditorState) {
        _notice.value = null
        _mealEditor.value = editor
        val meal = editor.editingMeal ?: return
        val path = meal.photoUri ?: return
        viewModelScope.launch {
            // Photo stored encrypted, except for very old meals pointing to a URI.
            val photo: Any? = if ("://" in path) path else repository.readPhoto(path)
            _mealEditor.update { open -> open?.takeIf { it.editingMeal?.id == meal.id }?.copy(savedPhoto = photo) ?: open }
        }
    }

    /**
     * Today: the meal of the current hour. Another day: the first one not recorded yet.
     * A snack when that meal is already recorded.
     */
    private fun suggestedMealType(date: LocalDate, meals: List<Meal>): MealType {
        val recorded = meals.map { it.type }
        val now = now()
        val meal = if (date == now.date) {
            when (now.hour) {
                in 4..10 -> MealType.BREAKFAST
                in 11..15 -> MealType.LUNCH
                in 16..17 -> MealType.SNACK
                else -> MealType.DINNER
            }
        } else {
            MealType.entries.firstOrNull { it != MealType.SNACK && it !in recorded }
        }
        return meal?.takeIf { it !in recorded } ?: MealType.SNACK
    }

    /** Closes without saving: what was typed is kept as a draft. */
    fun closeMealEditor() {
        val editor = _mealEditor.value ?: return
        _mealEditor.value = null
        if (editor.hasChanges) {
            drafts.meal = editor
            _notice.value = DiaryNotice.MealDraftKept(editor)
        } else if (editor.restored) {
            drafts.meal = null
        }
    }

    /** Drops the reopened draft and starts again from the saved meal, or from an empty one. */
    fun restartMeal() {
        val editor = _mealEditor.value ?: return
        drafts.meal = null
        if (editor.editingMeal != null) editMeal(editor.editingMeal) else addMeal(editor.date)
    }

    fun onEditorDescriptionChanged(description: String) {
        _mealEditor.update { it?.copy(description = description) }
    }

    fun onEditorTypeChanged(type: MealType) {
        _mealEditor.update { it?.copy(type = type) }
    }

    fun onEditorPhotoPicked(uri: Uri) {
        _mealEditor.update { it?.copy(newPhotoUri = uri, removePhoto = false) }
    }

    /** Removes the displayed photo: the new one if it exists, otherwise the one already saved. */
    fun onEditorPhotoRemoved() {
        _mealEditor.update { it?.copy(newPhotoUri = null, removePhoto = true) }
    }

    fun onEditorProductChanged(product: Product?) {
        _mealEditor.update { it?.copy(product = product) }
    }

    fun saveMeal() {
        val editor = _mealEditor.value ?: return
        // Closed at once: a second tap on Save must not record the meal twice.
        _mealEditor.value = null
        if (editor.restored) drafts.meal = null
        viewModelScope.launch {
            val existingPath = editor.editingMeal?.photoUri
            // Copies the picked photo into the app storage: the picker URI
            // loses its access rights when the process restarts.
            val importedPath = editor.newPhotoUri?.let { repository.importPhoto(it) }
            val photoPath = when {
                importedPath != null -> importedPath
                editor.removePhoto -> null
                else -> existingPath
            }
            if (existingPath != null && existingPath != photoPath) {
                repository.deletePhoto(existingPath)
            }
            repository.saveMeal(
                Meal(
                    id = editor.editingMeal?.id ?: 0,
                    date = editor.date,
                    type = editor.type,
                    description = editor.description,
                    photoUri = photoPath,
                    product = editor.product,
                )
            )
        }
    }

    /**
     * One-tap entry: logs the content of [meal] again, for the day and type of the open editor.
     * Without its photo, which shows another plate. The message that follows allows undoing it.
     */
    fun saveRecentMeal(meal: Meal) {
        val editor = _mealEditor.value ?: return
        // Closed at once: a second tap must not record the meal twice.
        _mealEditor.value = null
        if (editor.restored) drafts.meal = null
        val copy = Meal(
            date = editor.date,
            type = editor.type,
            description = meal.description.trim(),
            product = meal.product,
        )
        viewModelScope.launch {
            val id = repository.saveMeal(copy)
            _notice.value = DiaryNotice.MealSaved(copy.copy(id = id))
        }
    }

    fun deleteMeal(meal: Meal) {
        _mealEditor.value = null
        if (drafts.meal?.editingMeal?.id == meal.id) drafts.meal = null
        viewModelScope.launch {
            _notice.value = DiaryNotice.MealDeleted(repository.deleteMeal(meal))
        }
    }

    // --- Stools ---

    /** Adds a stool on [day]; the draft left for that day comes back. */
    fun addStool(day: LocalDate) {
        _notice.value = null
        val draft = drafts.stool?.takeIf { it.stool == null && it.day == day }
        _stoolEditor.value = draft?.copy(restored = true)
            ?: StoolEditorState(stool = null, day = day, initial = StoolForm.new(day))
    }

    fun editStool(stool: Stool) {
        _notice.value = null
        val draft = drafts.stool?.takeIf { it.stool == stool }
        _stoolEditor.value = draft?.copy(restored = true)
            ?: StoolEditorState(stool = stool, day = stool.date, initial = StoolForm.of(stool))
    }

    fun onStoolFormChanged(form: StoolForm) {
        _stoolEditor.update { it?.copy(form = form) }
    }

    /** Closes without saving: what was entered is kept as a draft. */
    fun closeStoolSheet() {
        val editor = _stoolEditor.value ?: return
        _stoolEditor.value = null
        if (editor.hasChanges) {
            drafts.stool = editor
            _notice.value = DiaryNotice.StoolDraftKept(editor)
        } else if (editor.restored) {
            drafts.stool = null
        }
    }

    /** Drops the reopened draft and starts again from the saved stool, or from an empty one. */
    fun restartStool() {
        val editor = _stoolEditor.value ?: return
        drafts.stool = null
        if (editor.stool != null) editStool(editor.stool) else addStool(editor.day)
    }

    fun saveStool() {
        val editor = _stoolEditor.value ?: return
        // Closed at once: a second tap on Save must not record the stool twice.
        _stoolEditor.value = null
        if (editor.restored) drafts.stool = null
        viewModelScope.launch { repository.saveStool(editor.form.toStool(editor.stool)) }
    }

    /** One-tap entry, dated now. The message that follows allows undoing or adding details. */
    fun saveQuickStool(bristolType: Int, falseUrge: Boolean) {
        val stool = StoolForm(at = now(), bristolType = bristolType, falseUrge = falseUrge).toStool(existing = null)
        viewModelScope.launch {
            val id = repository.saveStool(stool)
            _notice.value = DiaryNotice.StoolSaved(stool.copy(id = id))
        }
    }

    fun deleteStool(stool: Stool) {
        _stoolEditor.value = null
        if (drafts.stool?.stool?.id == stool.id) drafts.stool = null
        viewModelScope.launch {
            repository.deleteStool(stool)
            _notice.value = DiaryNotice.StoolDeleted(stool)
        }
    }

    // --- Message with a way back ---

    /** Main action of the message: undo, or resume the draft. */
    fun onNoticeAction(notice: DiaryNotice) {
        dismissNotice(notice)
        when (notice) {
            is DiaryNotice.StoolSaved -> viewModelScope.launch { repository.deleteStool(notice.stool) }
            is DiaryNotice.StoolDeleted -> viewModelScope.launch { repository.saveStool(notice.stool) }
            is DiaryNotice.MealSaved -> viewModelScope.launch { repository.deleteMeal(notice.meal) }
            is DiaryNotice.MealDeleted -> viewModelScope.launch { repository.restoreMeal(notice.deleted) }
            is DiaryNotice.StoolDraftKept -> _stoolEditor.value = notice.draft.copy(restored = true)
            is DiaryNotice.MealDraftKept -> openMealEditor(notice.draft.copy(restored = true))
        }
    }

    /** Hides [notice], unless a newer message has replaced it. */
    fun dismissNotice(notice: DiaryNotice) {
        _notice.compareAndSet(notice, null)
    }

    // --- Scanner ---

    fun openScanner() {
        _showScanner.value = true
    }

    fun closeScanner() {
        _showScanner.value = false
    }

    fun onScannedProduct(product: Product) {
        onEditorProductChanged(product)
        _showScanner.value = false
    }

    companion object {
        /** Name of the `day/{date}` route argument. */
        const val ARG_DATE = "date"
    }
}
