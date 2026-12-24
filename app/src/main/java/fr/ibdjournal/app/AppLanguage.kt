package fr.ibdjournal.app

import android.content.Context
import android.content.res.Configuration
import android.os.LocaleList
import androidx.core.app.LocaleManagerCompat
import java.util.Locale

/**
 * This context with the texts in the language chosen for the app, or in the phone's language
 * when none is chosen.
 *
 * For what is shown outside the app's screens (notifications, widgets): before Android 13 only
 * activities follow the chosen language. Layouts drawn by another process (RemoteViews) never
 * follow it, whatever the version: their `@string` texts are read in the phone's language, so
 * they must be set again with texts read from this context.
 */
fun Context.inAppLanguage(): Context {
    val chosen = LocaleManagerCompat.getApplicationLocales(this)
    val locales = if (chosen.isEmpty) LocaleManagerCompat.getSystemLocales(this) else chosen
    val configuration = Configuration(resources.configuration).apply {
        setLocales(LocaleList.forLanguageTags(locales.toLanguageTags()))
    }
    return createConfigurationContext(configuration)
}

/** Language of this context's texts, for the dates and numbers written among them. */
val Context.textLocale: Locale get() = resources.configuration.locales[0]
