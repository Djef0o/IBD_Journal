package fr.ibdjournal.app

import android.content.Context
import android.content.Intent
import androidx.annotation.StringRes
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** An entry that can be opened from outside the app: widget, app icon shortcut, Quick Settings tile. */
enum class QuickEntry(
    private val action: String,
    /** One word, for a small button. */
    @param:StringRes val shortLabelRes: Int,
    @param:StringRes val labelRes: Int,
) {
    STOOL("fr.ibdjournal.app.ACTION_QUICK_STOOL", R.string.home_action_stool, R.string.widget_quick_stool_name),
    MEAL("fr.ibdjournal.app.ACTION_ADD_MEAL", R.string.home_action_meal, R.string.add_meal);

    /** Opens the app on this entry, after the PIN if the journal is locked. */
    fun intent(context: Context): Intent = Intent(context, MainActivity::class.java)
        .setAction(action)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)

    companion object {
        fun of(intent: Intent?): QuickEntry? = entries.firstOrNull { it.action == intent?.action }
    }
}

/**
 * What the app was asked to open from outside: kept until the screen that handles it has
 * consumed it, so that it also works after the PIN screen.
 */
@Singleton
class LaunchRequests @Inject constructor() {

    private val _quickEntry = MutableStateFlow<QuickEntry?>(null)

    /** The entry waiting to be opened, if any. */
    val quickEntry: StateFlow<QuickEntry?> = _quickEntry.asStateFlow()

    fun handle(intent: Intent?) {
        _quickEntry.value = QuickEntry.of(intent) ?: return
        // A recreated activity would otherwise replay the request.
        intent?.action = null
    }

    fun consumeQuickEntry() {
        _quickEntry.value = null
    }
}
