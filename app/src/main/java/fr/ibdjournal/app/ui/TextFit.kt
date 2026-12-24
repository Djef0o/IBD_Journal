package fr.ibdjournal.app.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp

/**
 * Width of the longest word of [texts]: a narrower column would cut it in the middle. Lets a
 * layout side by side stack up for a large font or a language with long words.
 */
@Composable
internal fun longestWordWidth(texts: List<String>, style: TextStyle): Dp {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, measurer, density) {
        val pixels = texts.flatMap { it.split(' ') }.maxOf { measurer.measure(it, style).size.width }
        // One pixel more: columns sharing a row are rounded.
        with(density) { (pixels + 1).toDp() }
    }
}
