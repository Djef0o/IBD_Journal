package fr.ibdjournal.app.ui.analysis

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import fr.ibdjournal.app.data.CareRepository
import fr.ibdjournal.app.data.DiaryRepository
import fr.ibdjournal.app.data.model.Flare
import fr.ibdjournal.app.domain.AnalysisPeriod
import fr.ibdjournal.app.domain.AnalysisSummary
import fr.ibdjournal.app.domain.FoodAnalysis
import fr.ibdjournal.app.domain.foodSymptomLinks
import fr.ibdjournal.app.domain.WellbeingLink
import fr.ibdjournal.app.domain.wellbeingLinks
import fr.ibdjournal.app.domain.analyze
import fr.ibdjournal.app.domain.startFrom
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.report.ReportGenerator
import javax.inject.Inject
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.datetime.LocalDate

/** Trends screen: calculations are in the shared module ([analyze]). */
@HiltViewModel
class AnalysisViewModel @Inject constructor(
    repository: DiaryRepository,
    careRepository: CareRepository,
    private val reportGenerator: ReportGenerator,
) : ViewModel() {

    private val today = today()
    private val period = MutableStateFlow(AnalysisPeriod.LAST_30)

    private val stools = repository.observeAllStools()

    /** All meals: the comparison period starts before the displayed one. */
    private val meals = repository.observeMeals(LocalDate.fromEpochDays(0), today)

    /** Null until computed: "0 stools" would be wrong. */
    val uiState: StateFlow<AnalysisSummary?> = combine(period, stools, meals) { selected, history, meals ->
        analyze(history, meals, today, selected)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Foods of the period followed by bad days; null until computed. */
    val foods: StateFlow<FoodAnalysis?> = combine(period, stools, meals) { selected, stools, meals ->
        foodSymptomLinks(meals.filter { selected.includes(it.date) }, stools)
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Sleep, stress, mood or period that came with bad days over the period. */
    val wellbeingLinks: StateFlow<List<WellbeingLink>> = combine(
        period,
        careRepository.wellbeing,
        stools,
    ) { selected, days, stools -> wellbeingLinks(days.filter { selected.includes(it.date) }, stools) }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Flare periods, chronological: shaded behind the daily stool chart. */
    val flares: StateFlow<List<Flare>> = careRepository.flares
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private fun AnalysisPeriod.includes(date: LocalDate): Boolean = startFrom(today)?.let { date >= it } ?: true

    fun setPeriod(selected: AnalysisPeriod) {
        period.value = selected
    }

    private val _exportingReport = MutableStateFlow(false)

    /** True while the PDF report is being generated. */
    val exportingReport: StateFlow<Boolean> = _exportingReport.asStateFlow()

    private val reportResults = Channel<Result<Uri>>(Channel.BUFFERED)

    /** Reports ready to share (FileProvider URI) or failures, consumed only once. */
    val reports: Flow<Result<Uri>> = reportResults.receiveAsFlow()

    /** Report for the doctor over the displayed period. */
    fun exportReport() {
        if (_exportingReport.value) return
        _exportingReport.value = true
        val selected = period.value
        viewModelScope.launch {
            val result = try {
                Result.success(reportGenerator.generate(selected))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            } finally {
                _exportingReport.value = false
            }
            reportResults.send(result)
        }
    }
}
