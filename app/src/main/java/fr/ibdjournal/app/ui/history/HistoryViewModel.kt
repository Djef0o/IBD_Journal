package fr.ibdjournal.app.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.ibdjournal.app.data.CareRepository
import fr.ibdjournal.app.data.DiaryRepository
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.data.model.Stool
import fr.ibdjournal.app.domain.today
import javax.inject.Inject
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.YearMonth
import kotlinx.datetime.minus
import kotlinx.datetime.plus
import kotlinx.datetime.yearMonth

/** Months read on each side of the one shown, so that a swipe finds them ready. */
private const val MONTHS_AROUND = 3

data class HistoryUiState(
    /** Months [stoolsByDay] covers, null until read: elsewhere, a day without stools would be wrong. */
    val loadedMonths: ClosedRange<YearMonth>? = null,
    val stoolsByDay: Map<LocalDate, List<Stool>> = emptyMap(),
    /** All flares, chronological: the calendar marks the days they cover. */
    val flares: List<Flare> = emptyList(),
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: DiaryRepository,
    careRepository: CareRepository,
) : ViewModel() {

    private val shownMonth = MutableStateFlow(today().yearMonth)

    val uiState: StateFlow<HistoryUiState> = shownMonth
        .flatMapLatest { month ->
            val first = month.minus(MONTHS_AROUND, DateTimeUnit.MONTH)
            val last = month.plus(MONTHS_AROUND, DateTimeUnit.MONTH)
            combine(
                repository.observeStools(first.firstDay, last.lastDay),
                careRepository.flares,
            ) { stools, flares ->
                HistoryUiState(loadedMonths = first..last, stoolsByDay = stools.groupBy { it.date }, flares = flares)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), HistoryUiState())

    fun showMonth(month: YearMonth) {
        shownMonth.value = month
    }
}
