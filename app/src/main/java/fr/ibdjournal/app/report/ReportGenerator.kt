package fr.ibdjournal.app.report

import android.content.Context
import android.content.res.Configuration
import android.net.Uri
import android.os.LocaleList
import androidx.core.content.FileProvider
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.ibdjournal.app.data.CareRepository
import fr.ibdjournal.app.data.DiaryRepository
import fr.ibdjournal.app.data.ProfileRepository
import fr.ibdjournal.app.domain.AnalysisPeriod
import fr.ibdjournal.app.domain.now
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.datetime.LocalDate

/** Cache folder shared by the FileProvider (see res/xml/report_paths.xml). */
private const val REPORTS_DIR = "reports"

/**
 * Generates the PDF report for a period in the cache and returns the shareable URI
 * (FileProvider) of the file.
 */
@Singleton
class ReportGenerator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val diaryRepository: DiaryRepository,
    private val profileRepository: ProfileRepository,
    private val careRepository: CareRepository,
) {

    suspend fun generate(period: AnalysisPeriod): Uri {
        val now = now()
        val data = reportData(
            period = period,
            now = now,
            profile = profileRepository.profile.first(),
            stools = diaryRepository.observeAllStools().first(),
            // All meals: the comparison period starts before the reported one.
            meals = diaryRepository.observeMeals(LocalDate.fromEpochDays(0), now.date).first(),
            medications = profileRepository.medications.first(),
            doseLogs = profileRepository.doseLogs.first(),
            labResults = profileRepository.labResults.first(),
            checkups = profileRepository.checkups.first(),
            exams = profileRepository.exams.first(),
            flares = careRepository.flares.first(),
            steroidCourses = careRepository.steroidCourses.first(),
            vaccinations = careRepository.vaccinations.first(),
            extraSymptoms = careRepository.extraSymptoms.first(),
            doctorQuestions = careRepository.doctorQuestions.first(),
            appointments = careRepository.appointments.first(),
            wellbeing = careRepository.wellbeing.first(),
        )
        return withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, REPORTS_DIR).apply { mkdirs() }
            // One report at a time: previous ones have already been shared.
            dir.listFiles()?.forEach { it.delete() }
            val file = File(dir, "ibd-journal-report-${data.to}.pdf")
            file.outputStream().use { ReportPdfBuilder(localizedContext()).write(data, it) }
            FileProvider.getUriForFile(context, fileProviderAuthority(context), file)
        }
    }

    /**
     * The application context does not follow the language chosen in the app before Android 13
     * (AppCompat only applies it to activities). The default locales do, and dates and numbers
     * are written with them: the PDF texts must use the same ones. The setting itself can be
     * ahead of them, when it is changed in the phone's settings while the app is stopped.
     */
    private fun localizedContext(): Context {
        val configuration = Configuration(context.resources.configuration).apply {
            setLocales(LocaleList.getDefault())
        }
        return context.createConfigurationContext(configuration)
    }
}

/** Authority of the FileProvider declared in the manifest. */
private fun fileProviderAuthority(context: Context): String = "${context.packageName}.fileprovider"
