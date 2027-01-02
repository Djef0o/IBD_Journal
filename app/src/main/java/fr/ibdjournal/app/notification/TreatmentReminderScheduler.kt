package fr.ibdjournal.app.notification

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.app.NotificationCompat
import androidx.core.app.RemoteInput
import androidx.core.app.NotificationManagerCompat
import dagger.hilt.android.qualifiers.ApplicationContext
import fr.ibdjournal.app.MainActivity
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.model.Checkup
import fr.ibdjournal.app.data.model.Medication
import fr.ibdjournal.app.data.model.ReminderSchedule
import fr.ibdjournal.app.data.model.RefillBasis
import fr.ibdjournal.app.data.model.Exam
import fr.ibdjournal.app.data.model.Appointment
import fr.ibdjournal.app.data.model.Vaccination
import fr.ibdjournal.app.domain.RefillAlert
import fr.ibdjournal.app.domain.isBackupOverdue
import fr.ibdjournal.app.domain.nextBackupReminder
import fr.ibdjournal.app.domain.nextReminder
import fr.ibdjournal.app.domain.nextWeighIn
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.domain.ExamStep
import fr.ibdjournal.app.domain.ExamStepTime
import fr.ibdjournal.app.domain.refillAlertAt
import fr.ibdjournal.app.domain.refillAlertGiven
import fr.ibdjournal.app.domain.reminderAt
import fr.ibdjournal.app.domain.steps
import fr.ibdjournal.app.domain.localDateTimeAt
import fr.ibdjournal.app.domain.now
import fr.ibdjournal.app.domain.occurrencesBetween
import fr.ibdjournal.app.domain.toEpochMillis
import fr.ibdjournal.app.inAppLanguage
import fr.ibdjournal.app.textLocale
import fr.ibdjournal.app.ui.DateFormats
import fr.ibdjournal.app.ui.care.nameRes
import fr.ibdjournal.app.ui.labelRes
import kotlinx.coroutines.flow.first
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.atTime
import kotlinx.datetime.plus
import javax.inject.Inject
import javax.inject.Singleton
import fr.ibdjournal.app.calendar.CalendarSync
import fr.ibdjournal.app.data.AppPrefs

/**
 * Reminders for taking treatments, reordering, check-ups (blood test, stool test)
 * and exam steps (colonoscopy, rectosigmoidoscopy).
 *
 * Two modes, chosen in the settings:
 * - app notifications: one alarm per reminder, identified by the URI of its intent
 *   (`ibdjournal://reminder/medication/12`); only the next occurrence is set, the
 *   following one is computed when it fires ([onAlarm]), at startup and on time
 *   changes ([rescheduleAll]);
 * - phone calendar ([CalendarSync]): one event per reminder, no app alarm.
 *   If the calendar permission is removed, the app resumes its notifications at the
 *   next startup rather than letting reminders get lost.
 */
@Singleton
class TreatmentReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val reminderSource: ReminderSource,
    private val notificationHelper: NotificationHelper,
    private val calendarSync: CalendarSync,
    private val prefs: AppPrefs,
) {

    enum class Kind(val path: String) {
        MEDICATION("medication"), REFILL("refill"), CHECKUP("checkup"),
        EXAM_ANESTHESIA("exam-anesthesia"), EXAM_DIET("exam-diet"),
        EXAM_PREP_FIRST("exam-prep-first"), EXAM_PREP_SECOND("exam-prep-second"), EXAM("exam"),
        VACCINE("vaccine"), APPOINTMENT("appointment"), BACKUP("backup"), WEIGH_IN("weigh-in"), STOCK("stock"),
    }

    /** Reminder for each exam step. */
    private val EXAM_KINDS = mapOf(
        ExamStep.ANESTHESIA to Kind.EXAM_ANESTHESIA,
        ExamStep.DIET to Kind.EXAM_DIET,
        ExamStep.PREP_FIRST to Kind.EXAM_PREP_FIRST,
        ExamStep.PREP_SECOND to Kind.EXAM_PREP_SECOND,
        ExamStep.EXAM to Kind.EXAM,
    )

    /** Intake reminder and reorder alert: two distinct reminders per treatment. */
    suspend fun schedule(medication: Medication, after: LocalDateTime = now()) {
        val last = prefs.refillAlerts.first()[medication.id]
        val given = medication.refillAlertGiven(last, after)
        val refillAt = medication.refillAlertAt(last, after)
        val inCalendar = calendarSync.isActive()
        if (inCalendar) {
            cancelAlarms(Kind.MEDICATION, medication.id)
            cancelAlarms(Kind.REFILL, medication.id)
            calendarSync.syncDose(medication)
            // Once its time has come, the event stays: deleting it would dismiss the phone's alert.
            if (!given || !medication.refillAlert) calendarSync.syncRefill(medication, refillAt)
        } else {
            schedule(Kind.MEDICATION, medication.id, medication.schedule.nextIfEnabled(after))
            schedule(Kind.REFILL, medication.id, refillAt)
        }
        // The calendar alerts by itself: the alert counts as given once its time has passed. A
        // notification only counts when it is shown (see onAlarm).
        val left = medication.stockDoses?.takeIf { medication.hasCountedStock }
        val alert = when {
            left == null -> null
            given -> last?.copy(stock = left)
            inCalendar && refillAt != null -> RefillAlert(left, refillAt)
            else -> null
        }
        if (alert != last) prefs.setRefillAlert(medication.id, alert)
    }

    suspend fun schedule(checkup: Checkup, after: LocalDateTime = now()) {
        if (calendarSync.isActive()) {
            cancelAlarms(Kind.CHECKUP, checkup.id)
            calendarSync.sync(checkup)
        } else {
            schedule(Kind.CHECKUP, checkup.id, checkup.schedule.nextIfEnabled(after))
        }
    }

    suspend fun cancelMedication(id: Long) {
        cancelAlarms(Kind.MEDICATION, id)
        cancelAlarms(Kind.REFILL, id)
        calendarSync.removeMedication(id)
        prefs.setRefillAlert(id, null)
    }

    suspend fun cancelCheckup(id: Long) {
        cancelAlarms(Kind.CHECKUP, id)
        calendarSync.removeCheckup(id)
    }

    /**
     * One alarm per exam step (anesthesia appointment, start of the diet, bowel prep
     * doses, exam); only steps still to come are set.
     */
    suspend fun schedule(exam: Exam, after: LocalDateTime = now()) {
        if (calendarSync.isActive()) {
            EXAM_KINDS.values.forEach { cancelAlarms(it, exam.id) }
            calendarSync.sync(exam)
            return
        }
        val reminders = if (exam.remindersEnabled) exam.steps().associate { it.step to it.reminderAt() } else emptyMap()
        EXAM_KINDS.forEach { (step, kind) ->
            schedule(kind, exam.id, reminders[step]?.takeIf { it > after })
        }
    }

    suspend fun cancelExam(id: Long) {
        EXAM_KINDS.values.forEach { cancelAlarms(it, id) }
        calendarSync.removeExam(id)
    }

    /**
     * Vaccine reminders always use app notifications, whatever the reminder mode: a week before the
     * planned date, then on the day.
     */
    fun schedule(vaccination: Vaccination, after: LocalDateTime = now()) {
        schedule(Kind.VACCINE, vaccination.id, vaccination.nextReminder(after))
    }

    fun cancelVaccination(id: Long) = cancelAlarms(Kind.VACCINE, id)

    /** Appointment reminders use app notifications too: the evening before, then shortly before. */
    fun schedule(appointment: Appointment, after: LocalDateTime = now()) {
        schedule(Kind.APPOINTMENT, appointment.id, appointment.nextReminder(after))
    }

    fun cancelAppointment(id: Long) = cancelAlarms(Kind.APPOINTMENT, id)

    /**
     * Encrypted-backup reminder, always an app notification: a month after the last backup (or after
     * the first use), then every week until a backup is exported. Call again after a backup or when the
     * switch changes.
     */
    suspend fun scheduleBackupReminder() {
        val settings = prefs.backupSettings.first()
        if (!settings.reminderEnabled) {
            cancelAlarms(Kind.BACKUP, 0)
            return
        }
        val since = settings.since ?: prefs.ensureBackupSince(today())
        schedule(Kind.BACKUP, 0, nextBackupReminder(settings.lastBackup, since, now()))
    }

    /** Weekly weigh-in reminder, an app notification at [WEIGH_IN_HOUR] on the chosen weekday. */
    suspend fun scheduleWeighIn() {
        val settings = prefs.weighIn.first()
        if (!settings.enabled) {
            cancelAlarms(Kind.WEIGH_IN, 0)
            return
        }
        schedule(Kind.WEIGH_IN, 0, nextWeighIn(settings.day, now()))
    }

    private fun cancelAlarms(kind: Kind, id: Long) {
        notificationHelper.cancelAlarm(alarmIntent(kind, id, triggerAtMillis = null))
        NotificationManagerCompat.from(context).cancel(kind.path, id.toInt())
    }

    suspend fun rescheduleAll() {
        val data = reminderSource.current()
        data.medications.forEach { schedule(it) }
        data.checkups.forEach { schedule(it) }
        data.exams.forEach { schedule(it) }
        data.vaccinations.forEach { schedule(it) }
        data.appointments.forEach { schedule(it) }
        scheduleBackupReminder()
        scheduleWeighIn()
    }

    suspend fun cancelAll() {
        val data = reminderSource.current()
        data.medications.forEach { cancelMedication(it.id) }
        data.checkups.forEach { cancelCheckup(it.id) }
        data.exams.forEach { cancelExam(it.id) }
        data.vaccinations.forEach { cancelVaccination(it.id) }
        data.appointments.forEach { cancelAppointment(it.id) }
        cancelAlarms(Kind.BACKUP, 0)
        cancelAlarms(Kind.WEIGH_IN, 0)
    }

    /**
     * Switches between calendar and notifications. When leaving the calendar, the events
     * created by the app are deleted: reminders must not arrive twice.
     */
    suspend fun setCalendarMode(enabled: Boolean) {
        prefs.setCalendarSyncEnabled(enabled)
        if (!enabled) calendarSync.removeAll()
        rescheduleAll()
    }

    /** Language change: the events already in the calendar are rewritten in the new language. */
    suspend fun refreshCalendarEvents() {
        if (calendarSync.isActive()) rescheduleAll()
    }

    /** Calendar change: events are recreated in the new calendar. */
    suspend fun setCalendar(calendarId: Long) {
        calendarSync.removeAll()
        prefs.setCalendarId(calendarId)
        rescheduleAll()
    }

    /** Alarm fired: notifies, then sets the next occurrence. */
    suspend fun onAlarm(intent: Intent) {
        val segments = intent.data?.pathSegments ?: return
        val kind = Kind.entries.firstOrNull { it.path == segments.getOrNull(0) } ?: return
        val id = segments.getOrNull(1)?.toLongOrNull() ?: return
        // Marker: the scheduled occurrence, to never reschedule it if the alarm rings early.
        val firedAt = localDateTimeAt(
            maxOf(System.currentTimeMillis(), intent.getLongExtra(EXTRA_TRIGGER_AT, 0L))
        )
        if (kind == Kind.VACCINE) {
            onVaccineAlarm(id, firedAt)
            return
        }
        if (kind == Kind.APPOINTMENT) {
            onAppointmentAlarm(id, firedAt)
            return
        }
        if (kind == Kind.BACKUP) {
            onBackupAlarm(firedAt)
            return
        }
        if (kind == Kind.WEIGH_IN) {
            onWeighInAlarm(firedAt)
            return
        }
        // Alarm set before switching to the calendar: the calendar already notifies.
        if (calendarSync.isActive()) return

        val data = reminderSource.current()
        when (kind) {
            Kind.MEDICATION -> {
                val medication = data.medications.firstOrNull { it.id == id } ?: return
                if (!medication.schedule.enabled) return
                schedule(kind, id, medication.schedule.nextOccurrence(firedAt))
                // Intake key: the exact scheduled occurrence (that of the "Today's treatments"
                // card), not the actual trigger instant, off by a few milliseconds.
                val planned = medication.schedule.occurrencesBetween(firedAt.date, firedAt.date)
                    .lastOrNull { it <= firedAt } ?: firedAt
                showMedication(medication, planned.toEpochMillis())
            }
            Kind.REFILL -> {
                val medication = data.medications.firstOrNull { it.id == id } ?: return
                // Also set again by the rescheduling at process start, which this alarm triggers.
                if (!medication.refillAlert || medication.refillAlertGiven(prefs.refillAlerts.first()[id], firedAt)) return
                val given = medication.stockDoses?.takeIf { medication.hasCountedStock }?.let { RefillAlert(it, firedAt) }
                if (given != null) prefs.setRefillAlert(id, given)
                schedule(kind, id, medication.refillAlertAt(given, firedAt))
                showRefill(medication, firedAt)
            }
            Kind.CHECKUP -> {
                val checkup = data.checkups.firstOrNull { it.id == id } ?: return
                if (!checkup.schedule.enabled) return
                schedule(kind, id, checkup.schedule.nextOccurrence(firedAt))
                showCheckup(checkup)
            }
            else -> {
                // Exam step: one-off reminder, nothing to reschedule. The exam may have changed
                // since the alarm was set: only notify for the step still planned.
                val step = EXAM_KINDS.entries.firstOrNull { it.value == kind }?.key ?: return
                val exam = data.exams.firstOrNull { it.id == id }?.takeIf { it.remindersEnabled } ?: return
                val stepTime = exam.steps().firstOrNull { it.step == step } ?: return
                showExamStep(exam, stepTime, kind)
            }
        }
    }

    /** Sets the following vaccine reminder, then notifies if the reminder is still wanted. */
    private suspend fun onVaccineAlarm(id: Long, firedAt: LocalDateTime) {
        val vaccination = reminderSource.current().vaccinations.firstOrNull { it.id == id } ?: return
        schedule(Kind.VACCINE, id, vaccination.nextReminder(firedAt))
        val due = vaccination.nextDue?.takeIf { vaccination.reminderEnabled } ?: return
        showVaccine(vaccination, due)
    }

    /** Sets the following appointment reminder, then notifies if the appointment still wants one. */
    private suspend fun onAppointmentAlarm(id: Long, firedAt: LocalDateTime) {
        val appointment = reminderSource.current().appointments.firstOrNull { it.id == id } ?: return
        schedule(Kind.APPOINTMENT, id, appointment.nextReminder(firedAt))
        if (!appointment.remindersEnabled || appointment.at <= firedAt) return
        showAppointment(appointment)
    }

    /** Sets the following backup reminder (weekly until a backup is made), then notifies if one is due. */
    private suspend fun onBackupAlarm(firedAt: LocalDateTime) {
        val settings = prefs.backupSettings.first()
        if (!settings.reminderEnabled) return
        val since = settings.since ?: prefs.ensureBackupSince(firedAt.date)
        schedule(Kind.BACKUP, 0, nextBackupReminder(settings.lastBackup, since, firedAt))
        if (isBackupOverdue(settings.lastBackup, firedAt.date)) showBackup(settings.lastBackup)
    }

    /** Sets the following weigh-in reminder (a week later), then notifies. */
    private suspend fun onWeighInAlarm(firedAt: LocalDateTime) {
        val settings = prefs.weighIn.first()
        if (!settings.enabled) return
        schedule(Kind.WEIGH_IN, 0, nextWeighIn(settings.day, firedAt))
        showWeighIn()
    }

    private fun ReminderSchedule.nextIfEnabled(after: LocalDateTime) = takeIf { it.enabled }?.nextOccurrence(after)

    private fun schedule(kind: Kind, id: Long, next: LocalDateTime?) {
        if (next == null) {
            notificationHelper.cancelAlarm(alarmIntent(kind, id, triggerAtMillis = null))
            return
        }
        val triggerAt = next.toEpochMillis()
        notificationHelper.setReminderAlarm(triggerAt, alarmIntent(kind, id, triggerAt))
    }

    private fun alarmIntent(kind: Kind, id: Long, triggerAtMillis: Long?): PendingIntent {
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            action = ACTION_TREATMENT_REMINDER
            data = Uri.parse("ibdjournal://reminder/${kind.path}/$id")
            setPackage(context.packageName)
            if (triggerAtMillis != null) putExtra(EXTRA_TRIGGER_AT, triggerAtMillis)
        }
        return PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun showMedication(medication: Medication, scheduledAt: Long) {
        val texts = context.inAppLanguage()
        val text = if (medication.dosage.isBlank()) {
            texts.getString(R.string.medication_reminder_text, medication.name)
        } else {
            texts.getString(
                R.string.medication_reminder_text_dosage,
                medication.name,
                medication.dosage,
            )
        }
        notify(
            kind = Kind.MEDICATION,
            id = medication.id,
            channelId = CHANNEL_MEDICATION,
            channelName = texts.getString(R.string.medication_reminder_channel),
            title = texts.getString(R.string.medication_reminder_title),
            text = text,
            actions = listOf(
                doseAction(medication.id, scheduledAt, ACTION_DOSE_TAKEN, texts.getString(R.string.dose_taken)),
                doseAction(medication.id, scheduledAt, ACTION_DOSE_MISSED, texts.getString(R.string.dose_missed)),
            ),
        )
    }

    /** URI specific to the intake and status: without it, the PendingIntents would replace each other. */
    private fun doseAction(medicationId: Long, scheduledAt: Long, action: String, label: String): NotificationCompat.Action {
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            this.action = action
            data = Uri.parse("ibdjournal://dose/$medicationId/$scheduledAt/$action")
            setPackage(context.packageName)
            putExtra(EXTRA_MEDICATION_ID, medicationId)
            putExtra(EXTRA_SCHEDULED_AT, scheduledAt)
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Action.Builder(0, label, pendingIntent).build()
    }

    /** Removes the intake notification once the answer is given. */
    fun cancelMedicationNotification(medicationId: Long) {
        NotificationManagerCompat.from(context).cancel(Kind.MEDICATION.path, medicationId.toInt())
    }

    private fun showCheckup(checkup: Checkup) {
        val texts = context.inAppLanguage()
        notify(
            kind = Kind.CHECKUP,
            id = checkup.id,
            channelId = CHANNEL_CHECKUP,
            channelName = texts.getString(R.string.checkup_reminder_channel),
            title = texts.getString(checkup.type.labelRes),
            text = checkup.note.ifBlank { texts.getString(R.string.checkup_reminder_text) },
        )
    }

    private fun showExamStep(exam: Exam, step: ExamStepTime, kind: Kind) {
        val texts = context.inAppLanguage()
        notify(
            kind = kind,
            id = exam.id,
            channelId = CHANNEL_EXAM,
            channelName = texts.getString(R.string.exam_reminder_channel),
            title = examStepTitle(texts, exam, step.step),
            text = examStepText(texts, exam, step.step, step.at),
        )
    }

    /** Vaccine reminder: names the vaccine and its planned date (a week before, then on the day). */
    private fun showVaccine(vaccination: Vaccination, due: LocalDate) {
        val texts = context.inAppLanguage()
        notify(
            kind = Kind.VACCINE,
            id = vaccination.id,
            channelId = CHANNEL_VACCINE,
            channelName = texts.getString(R.string.vaccine_reminder_channel),
            title = texts.getString(R.string.vaccine_reminder_title),
            text = texts.getString(
                R.string.vaccine_reminder_text,
                texts.getString(vaccination.type.nameRes()),
                DateFormats.weekdayDayMonth(due, texts.textLocale),
            ),
        )
    }

    /** Appointment reminder: the kind of doctor, the day and time, and the place if given. */
    private fun showAppointment(appointment: Appointment) {
        val texts = context.inAppLanguage()
        val text = texts.getString(
            R.string.appointment_reminder_text,
            texts.getString(appointment.kind.nameRes()),
            DateFormats.weekdayDayMonth(appointment.at.date, texts.textLocale),
            DateFormats.time(appointment.at.hour, appointment.at.minute, texts.textLocale),
        )
        notify(
            kind = Kind.APPOINTMENT,
            id = appointment.id,
            channelId = CHANNEL_APPOINTMENT,
            channelName = texts.getString(R.string.appointment_reminder_channel),
            title = texts.getString(R.string.appointment_reminder_title),
            text = if (appointment.place.isBlank()) text else "$text\n${appointment.place}",
        )
    }

    /** Backup reminder: how old the last encrypted backup is, or that none was ever made. */
    private fun showBackup(lastBackup: LocalDate?) {
        val texts = context.inAppLanguage()
        notify(
            kind = Kind.BACKUP,
            id = 0,
            channelId = CHANNEL_BACKUP,
            channelName = texts.getString(R.string.backup_reminder_channel),
            title = texts.getString(R.string.backup_reminder_title),
            text = if (lastBackup == null) {
                texts.getString(R.string.backup_reminder_text_never)
            } else {
                texts.getString(R.string.backup_reminder_text, DateFormats.dayMonthYear(lastBackup, texts.textLocale))
            },
        )
    }

    /**
     * Weigh-in reminder: the weight is typed in the notification itself (RemoteInput) and
     * written to the journal, or kept until the next unlock. After an answer that is not a
     * weight ([retry]), it says so and asks again.
     */
    fun showWeighIn(retry: Boolean = false) {
        val texts = context.inAppLanguage()
        val input = RemoteInput.Builder(KEY_WEIGHT_INPUT)
            .setLabel(texts.getString(R.string.weigh_in_input_hint))
            .build()
        val intent = Intent(context, NotificationReceiver::class.java).apply {
            action = ACTION_RECORD_WEIGHT
            setPackage(context.packageName)
        }
        // RemoteInput fills the intent in: it must be mutable.
        val pendingIntent = PendingIntent.getBroadcast(
            context, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE,
        )
        val action = NotificationCompat.Action.Builder(0, texts.getString(R.string.weigh_in_action), pendingIntent)
            .addRemoteInput(input)
            .build()
        notify(
            kind = Kind.WEIGH_IN,
            id = 0,
            channelId = CHANNEL_WEIGH_IN,
            channelName = texts.getString(R.string.weigh_in_channel),
            title = texts.getString(R.string.weigh_in_title),
            text = texts.getString(if (retry) R.string.weigh_in_invalid else R.string.weigh_in_text),
            actions = listOf(action),
        ) { setOnlyAlertOnce(retry) }
    }

    /**
     * Confirms the weight in place of the weigh-in reminder, then goes away by itself. Simply
     * cancelling would not do: Android keeps a notification answered by typing in the shade,
     * with its input field, until the app replaces it.
     */
    fun showWeightRecorded(kg: Double) {
        val texts = context.inAppLanguage()
        notify(
            kind = Kind.WEIGH_IN,
            id = 0,
            channelId = CHANNEL_WEIGH_IN,
            channelName = texts.getString(R.string.weigh_in_channel),
            title = texts.getString(R.string.weigh_in_title),
            text = texts.getString(R.string.weigh_in_recorded, kg),
        ) {
            setOnlyAlertOnce(true)
            setTimeoutAfter(WEIGHT_RECORDED_MILLIS)
        }
    }

    /** "Remember to reorder": before the stock runs out at the posology, before the next intake or before the entered end date. */
    private fun showRefill(medication: Medication, after: LocalDateTime) {
        val texts = context.inAppLanguage()
        // From the start of the day: at the dose hour, today's dose is still to be taken.
        val text = medication.stockOutAt(after.date.atTime(0, 0))?.let { end ->
            texts.getString(R.string.refill_reminder_text_stock, medication.name, DateFormats.weekdayDayMonth(end.date, texts.textLocale))
        } ?: when (medication.refillBasis) {
            // The dose to order for, which is not the next one when the alert comes long before.
            RefillBasis.BEFORE_DOSE -> medication.nextBoxDose(
                after.date.plus(medication.refillLeadDays - 1, DateTimeUnit.DAY).atTime(after.time)
            )?.let { dose ->
                texts.getString(
                    R.string.refill_reminder_text_dose,
                    medication.name,
                    DateFormats.weekdayDayMonth(dose.date, texts.textLocale),
                )
            }
            RefillBasis.STOCK_END -> medication.stockEndDate?.let { end ->
                texts.getString(R.string.refill_reminder_text_stock, medication.name, DateFormats.weekdayDayMonth(end, texts.textLocale))
            }
        } ?: medication.name
        notify(
            kind = Kind.REFILL,
            id = medication.id,
            channelId = CHANNEL_MEDICATION,
            channelName = texts.getString(R.string.medication_reminder_channel),
            title = texts.getString(R.string.refill_reminder_title),
            text = text,
        )
    }

    /** Low-stock alert: the treatment and how many intakes are left. */
    fun showLowStock(medication: Medication) {
        val left = medication.stockDoses ?: return
        val texts = context.inAppLanguage()
        notify(
            kind = Kind.STOCK,
            id = medication.id,
            channelId = CHANNEL_STOCK,
            channelName = texts.getString(R.string.stock_channel),
            title = texts.getString(R.string.stock_notification_title),
            text = texts.getString(
                R.string.stock_notification_text,
                medication.name,
                texts.resources.getQuantityString(R.plurals.stock_intakes, left, left),
            ),
        )
    }

    private fun notify(
        kind: Kind,
        id: Long,
        channelId: String,
        channelName: String,
        title: String,
        text: String,
        actions: List<NotificationCompat.Action> = emptyList(),
        configure: NotificationCompat.Builder.() -> Unit = {},
    ) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_HIGH)
        )
        if (!manager.areNotificationsEnabled()) return

        val contentIntent = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_stat_reminder)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .apply { actions.forEach { addAction(it) } }
            .apply(configure)
            .build()
        try {
            manager.notify(kind.path, id.toInt(), notification)
        } catch (_: SecurityException) {
            // Notification permission removed between the check and the send.
        }
    }

    companion object {
        const val ACTION_TREATMENT_REMINDER = "fr.ibdjournal.app.ACTION_TREATMENT_REMINDER"
        private const val EXTRA_TRIGGER_AT = "extra_trigger_at"
        const val ACTION_DOSE_TAKEN = "fr.ibdjournal.app.ACTION_DOSE_TAKEN"
        const val ACTION_DOSE_MISSED = "fr.ibdjournal.app.ACTION_DOSE_MISSED"
        const val EXTRA_MEDICATION_ID = "extra_medication_id"
        const val EXTRA_SCHEDULED_AT = "extra_scheduled_at"
        private const val CHANNEL_MEDICATION = "medication_reminder"
        private const val CHANNEL_CHECKUP = "checkup_reminder"
        private const val CHANNEL_EXAM = "exam_reminder"
        private const val CHANNEL_VACCINE = "vaccine_reminder"
        private const val CHANNEL_APPOINTMENT = "appointment_reminder"
        private const val CHANNEL_BACKUP = "backup_reminder"
        private const val CHANNEL_WEIGH_IN = "weigh_in_reminder"
        private const val CHANNEL_STOCK = "stock_reminder"
        const val ACTION_RECORD_WEIGHT = "fr.ibdjournal.app.ACTION_RECORD_WEIGHT"
        const val KEY_WEIGHT_INPUT = "weight_input"
        private const val WEIGHT_RECORDED_MILLIS = 10_000L
    }
}
