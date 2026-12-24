package fr.ibdjournal.app.data.local

import androidx.room.deferredTransaction
import androidx.room.immediateTransaction
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import fr.ibdjournal.app.data.model.BackupData

/** Consistent snapshot of all the data to back up (read in a transaction). */
suspend fun AppDatabase.snapshot(): BackupData = useReaderConnection { connection ->
    connection.deferredTransaction {
        BackupData(
            meals = mealDao().getAll().map { it.toMeal() },
            stools = stoolDao().getAll().map { it.toStool() },
            profile = profileDao().get()?.toProfile(),
            medications = medicationDao().getAll().map { it.toMedication() },
            checkups = checkupDao().getAll().map { it.toCheckup() },
            labResults = labResultDao().getAll().map { it.toLabResult() },
            doseLogs = doseLogDao().getAll().map { it.toDoseLog() },
            exams = examDao().getAll().map { it.toExam() },
            weights = weightDao().getAll().map { it.toWeight() },
            flares = flareDao().getAll().map { it.toFlare() },
            vaccinations = vaccinationDao().getAll().map { it.toVaccination() },
            steroidCourses = steroidCourseDao().getAll().map { it.toSteroidCourse() },
            emergencyInfo = emergencyDao().get()?.toEmergencyInfo(),
            extraSymptoms = extraSymptomDao().getAll().map { it.toExtraSymptomsDay() },
            doctorQuestions = doctorQuestionDao().getAll().map { it.toDoctorQuestion() },
            appointments = appointmentDao().getAll().map { it.toAppointment() },
            wellbeing = wellbeingDao().getAll().map { it.toWellbeingDay() },
        )
    }
}

/**
 * Replaces the journal with [backup], in one transaction. Sections missing from earlier
 * backups (profile, treatments, checkups, results, doses, exams, weights) are kept.
 * Treatment ids are kept: confirmed doses stay linked to them.
 */
suspend fun AppDatabase.restore(backup: BackupData) {
    useWriterConnection { connection ->
        connection.immediateTransaction {
            backup.meals.restoreInto(mealDao()::deleteAll, mealDao()::insertAll) { it.toMealEntity() }
            backup.stools.restoreInto(stoolDao()::deleteAll, stoolDao()::insertAll) { it.toStoolEntity() }
            backup.profile?.let { profileDao().upsert(it.toProfileEntity()) }
            backup.medications.restoreInto(medicationDao()::deleteAll, medicationDao()::insertAll) { it.toMedicationEntity() }
            backup.checkups.restoreInto(checkupDao()::deleteAll, checkupDao()::insertAll) { it.toCheckupEntity() }
            backup.labResults.restoreInto(labResultDao()::deleteAll, labResultDao()::insertAll) { it.toLabResultEntity() }
            backup.doseLogs.restoreInto(doseLogDao()::deleteAll, doseLogDao()::insertAll) { it.toDoseLogEntity() }
            backup.exams.restoreInto(examDao()::deleteAll, examDao()::insertAll) { it.toExamEntity() }
            backup.weights.restoreInto(weightDao()::deleteAll, weightDao()::insertAll) { it.toWeightEntity() }
            backup.flares.restoreInto(flareDao()::deleteAll, flareDao()::insertAll) { it.toFlareEntity() }
            backup.vaccinations.restoreInto(vaccinationDao()::deleteAll, vaccinationDao()::insertAll) { it.toVaccinationEntity() }
            backup.steroidCourses.restoreInto(steroidCourseDao()::deleteAll, steroidCourseDao()::insertAll) { it.toSteroidCourseEntity() }
            backup.emergencyInfo?.let { emergencyDao().upsert(it.toEmergencyEntity()) }
            backup.extraSymptoms.restoreInto(extraSymptomDao()::deleteAll, extraSymptomDao()::insertAll) { it.toExtraSymptomEntity() }
            backup.doctorQuestions.restoreInto(doctorQuestionDao()::deleteAll, doctorQuestionDao()::insertAll) { it.toDoctorQuestionEntity() }
            backup.appointments.restoreInto(appointmentDao()::deleteAll, appointmentDao()::insertAll) { it.toAppointmentEntity() }
            backup.wellbeing.restoreInto(wellbeingDao()::deleteAll, wellbeingDao()::insertAll) { it.toWellbeingEntity() }
        }
    }
}

/** Replaces a table with a backup section; a section absent from the backup leaves the table as is. */
private suspend fun <M, E> List<M>?.restoreInto(
    deleteAll: suspend () -> Unit,
    insertAll: suspend (List<E>) -> Unit,
    toEntity: (M) -> E,
) {
    val list = this ?: return
    deleteAll()
    insertAll(list.map(toEntity))
}
