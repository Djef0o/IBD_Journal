package fr.ibdjournal.app.notification

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.RemoteInput
import dagger.hilt.android.AndroidEntryPoint
import fr.ibdjournal.app.R
import fr.ibdjournal.app.data.AppPrefs
import fr.ibdjournal.app.data.model.DoseStatus
import fr.ibdjournal.app.domain.parseWeightKg
import fr.ibdjournal.app.domain.today
import fr.ibdjournal.app.inAppLanguage
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Receiver triggered by the exact alarm or by interaction with the notification. */
@AndroidEntryPoint
class NotificationReceiver : BroadcastReceiver() {

    @Inject
    lateinit var appPrefs: AppPrefs

    @Inject
    lateinit var notificationHelper: NotificationHelper

    @Inject
    lateinit var treatmentReminders: TreatmentReminderScheduler

    @Inject
    lateinit var pendingActions: PendingActions

    override fun onReceive(context: Context, intent: Intent) {
        val pendingResult = goAsync()

        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    ACTION_RECORD_STOOL -> recordStool(context, intent)
                    ACTION_RECORD_LEVEL -> recordLevel(context, intent)
                    TreatmentReminderScheduler.ACTION_RECORD_WEIGHT -> recordWeight(context, intent)
                    NotificationHelper.ACTION_ALARM_REMINDER -> onReminderAlarm(context, intent)
                    TreatmentReminderScheduler.ACTION_TREATMENT_REMINDER -> treatmentReminders.onAlarm(intent)
                    TreatmentReminderScheduler.ACTION_DOSE_TAKEN -> logDose(intent, DoseStatus.TAKEN)
                    TreatmentReminderScheduler.ACTION_DOSE_MISSED -> logDose(intent, DoseStatus.MISSED)
                }
            } catch (_: Throwable) {
                // Never let an error (database, preferences…) break the reminder chain.
            } finally {
                pendingResult.finish()
            }
        }
    }

    /** "Taken" / "Forgotten" answer from the notification: it is logged, then removed. */
    private suspend fun logDose(intent: Intent, status: DoseStatus) {
        val medicationId = intent.getLongExtra(TreatmentReminderScheduler.EXTRA_MEDICATION_ID, -1L)
        val scheduledAt = intent.getLongExtra(TreatmentReminderScheduler.EXTRA_SCHEDULED_AT, -1L)
        if (medicationId < 0 || scheduledAt < 0) return
        treatmentReminders.cancelMedicationNotification(medicationId)
        pendingActions.logDose(medicationId, scheduledAt, status)
    }

    /**
     * Stool type chosen in the notification: a single stool per reminder, corrected if
     * the user changes their mind, along with the pain and fatigue already given.
     */
    private suspend fun recordStool(context: Context, intent: Intent) {
        val bristolType = intent.getIntExtra(EXTRA_BRISTOL_TYPE, 4)
        val updated = appPrefs.dailyCheckIn(today().toEpochDays()).copy(bristolType = bristolType)
        appPrefs.saveDailyCheckIn(updated)
        pendingActions.recordCheckIn(updated)
        notificationHelper.showDailyCheckIn(updated)
        toast(context) {
            if (bristolType == 0) getString(R.string.stool_recorded_type_0)
            else getString(R.string.stool_recorded_format, bristolType)
        }
    }

    /** Pain or fatigue chosen in the notification: carried by the reminder's stool, or waiting for it. */
    private suspend fun recordLevel(context: Context, intent: Intent) {
        val scale = intent.getStringExtra(EXTRA_SCALE)
            ?.let { name -> CheckInScale.entries.firstOrNull { it.name == name } } ?: return
        val level = intent.getIntExtra(EXTRA_LEVEL, 0)
        val updated = scale.answered(appPrefs.dailyCheckIn(today().toEpochDays()), level)
        appPrefs.saveDailyCheckIn(updated)
        pendingActions.recordCheckIn(updated)
        notificationHelper.showDailyCheckIn(updated)
        toast(context) { getString(scale.recordedFormat, level) }
    }

    /**
     * Weight typed in the weigh-in notification. Implausible or unreadable: the notification is
     * shown again (otherwise it would stay on its "sending" spinner) with a message.
     */
    private suspend fun recordWeight(context: Context, intent: Intent) {
        val typed = RemoteInput.getResultsFromIntent(intent)
            ?.getCharSequence(TreatmentReminderScheduler.KEY_WEIGHT_INPUT)?.toString().orEmpty()
        val kg = parseWeightKg(typed)
        if (kg == null) {
            treatmentReminders.showWeighIn()
            toast(context) { getString(R.string.weigh_in_invalid) }
            return
        }
        pendingActions.logWeight(today(), kg)
        treatmentReminders.cancelWeighInNotification()
        toast(context) { getString(R.string.weigh_in_recorded, kg) }
    }

    private suspend fun toast(context: Context, message: Context.() -> String) {
        val text = context.inAppLanguage().message()
        withContext(Dispatchers.Main) { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
    }

    private suspend fun onReminderAlarm(context: Context, intent: Intent) {
        val settings = runCatching { appPrefs.notificationSettings.first() }.getOrNull()

        if (settings != null && !settings.enabled) {
            notificationHelper.cancelDailyReminder()
            return
        }

        // Reschedule BEFORE displaying: if display fails, tomorrow's reminder
        // stays scheduled. Use the saved time (source of truth) and not the
        // alarm extras, which may date from an old schedule.
        val hour = settings?.hour
            ?: intent.getIntExtra(NotificationHelper.EXTRA_HOUR, DEFAULT_HOUR)
        val minute = settings?.minute
            ?: intent.getIntExtra(NotificationHelper.EXTRA_MINUTE, DEFAULT_MINUTE)
        notificationHelper.scheduleDailyReminder(hour, minute)

        notificationHelper.startDailyCheckIn()
        if (NotificationManagerCompat.from(context).areNotificationsEnabled()) {
            runCatching { appPrefs.markReminderShown() }
        }
    }

    companion object {
        const val ACTION_RECORD_STOOL = "fr.ibdjournal.app.ACTION_RECORD_STOOL"
        const val EXTRA_BRISTOL_TYPE = "extra_bristol_type"
        const val ACTION_RECORD_LEVEL = "fr.ibdjournal.app.ACTION_RECORD_LEVEL"
        const val EXTRA_SCALE = "extra_scale"
        const val EXTRA_LEVEL = "extra_level"
        private const val DEFAULT_HOUR = 19
        private const val DEFAULT_MINUTE = 0
    }
}
