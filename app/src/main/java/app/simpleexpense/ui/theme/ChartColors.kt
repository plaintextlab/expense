package app.simpleexpense.ui.theme

import androidx.compose.ui.graphics.Color

/**
 * Category colours for charts. The order matters: neighbours stay easy to tell apart with colour
 * blindness too, so use them in order from the first. They are the same under every accent and the
 * Material theme.
 */
object ChartColors {
    private val light = listOf(0xFF257DE0, 0xFFF47230, 0xFF00B894, 0xFFF2A600, 0xFFEE7FAC, 0xFF008A17, 0xFF6A4CE2, 0xFFEC4647).map { Color(it) }
    private val dark = listOf(0xFF338CED, 0xFFE76624, 0xFF00A888, 0xFFD28E05, 0xFFE24D8B, 0xFF0AAC23, 0xFF9887EF, 0xFFEB6263).map { Color(it) }

    fun series(darkMode: Boolean): List<Color> = if (darkMode) dark else light
}
