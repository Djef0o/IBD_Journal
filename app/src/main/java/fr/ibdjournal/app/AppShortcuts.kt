package fr.ibdjournal.app

import android.content.Context
import androidx.core.content.pm.ShortcutInfoCompat
import androidx.core.content.pm.ShortcutManagerCompat
import androidx.core.graphics.drawable.IconCompat

/**
 * Shortcuts shown by a long press on the app icon. Published by the app rather than declared in
 * the manifest, whose texts would follow the phone's language instead of the app's.
 */
fun publishShortcuts(context: Context) {
    val texts = context.inAppLanguage()
    ShortcutManagerCompat.setDynamicShortcuts(
        context,
        QuickEntry.entries.mapIndexed { index, entry ->
            ShortcutInfoCompat.Builder(context, entry.name)
                .setShortLabel(texts.getString(entry.shortLabelRes))
                .setLongLabel(texts.getString(entry.labelRes))
                .setIcon(IconCompat.createWithResource(context, entry.shortcutIcon))
                .setIntent(entry.intent(context))
                .setRank(index)
                .build()
        },
    )
}

private val QuickEntry.shortcutIcon: Int
    get() = when (this) {
        QuickEntry.STOOL -> R.mipmap.ic_shortcut_stool
        QuickEntry.MEAL -> R.mipmap.ic_shortcut_meal
    }
