package fr.ibdjournal.app.ui

import android.os.Build
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

/** Light vibration when something is recorded. The phone's touch feedback setting can turn it off. */
@Composable
internal fun rememberSaveFeedback(): () -> Unit {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) {
        {
            haptics.performHapticFeedback(
                // The confirmation effect does nothing before Android 11.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) HapticFeedbackType.Confirm
                else HapticFeedbackType.ContextClick
            )
        }
    }
}
