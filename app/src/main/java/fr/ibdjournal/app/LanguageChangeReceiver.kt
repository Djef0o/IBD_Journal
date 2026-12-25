package fr.ibdjournal.app

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dagger.hilt.android.AndroidEntryPoint
import fr.ibdjournal.app.notification.TreatmentReminderScheduler
import fr.ibdjournal.app.widget.refreshAllWidgets
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Rewrites what the app has already placed outside its screens, widgets, shortcuts and calendar
 * events, when the language changes: Android says so for the phone's language and, from Android 13, for
 * the one chosen for the app. Earlier versions say nothing of the latter: [MainActivity] does.
 */
@AndroidEntryPoint
class LanguageChangeReceiver : BroadcastReceiver() {

    @Inject
    lateinit var treatmentReminders: TreatmentReminderScheduler

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_LOCALE_CHANGED && intent.action != ACTION_APP_LANGUAGE_CHANGED) return
        refreshAllWidgets(context)
        runCatching { publishShortcuts(context) }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching { treatmentReminders.refreshCalendarEvents() }
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val ACTION_APP_LANGUAGE_CHANGED = "fr.ibdjournal.app.ACTION_APP_LANGUAGE_CHANGED"
    }
}
