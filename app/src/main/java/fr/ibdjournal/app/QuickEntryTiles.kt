package fr.ibdjournal.app

import android.annotation.SuppressLint
import android.app.PendingIntent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/** Quick Settings button that opens an entry. It shows no data. */
abstract class QuickEntryTile(private val entry: QuickEntry) : TileService() {

    /** Called each time the panel opens: the label follows the app's language. */
    override fun onStartListening() {
        val tile = qsTile ?: return
        val texts = inAppLanguage()
        tile.label = texts.getString(entry.shortLabelRes)
        // Neither on nor off: a button.
        tile.state = Tile.STATE_INACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) tile.subtitle = texts.getString(R.string.app_name)
        tile.updateTile()
    }

    /**
     * On a locked phone, its own lock comes first, then the journal's PIN. Without unlockAndRun,
     * whose action was lost once the phone was unlocked (seen on Android 16).
     */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    override fun onClick() {
        val intent = entry.intent(this)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            // Asks to unlock the phone first.
            startActivityAndCollapse(
                PendingIntent.getActivity(
                    this, 0, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                ),
            )
        } else {
            // Asks to unlock the phone first too (seen on Android 12).
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }
}

class StoolTile : QuickEntryTile(QuickEntry.STOOL)

class MealTile : QuickEntryTile(QuickEntry.MEAL)
