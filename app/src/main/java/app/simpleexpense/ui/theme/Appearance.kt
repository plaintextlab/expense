package app.simpleexpense.ui.theme

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/** One accent colour, in a light-mode and a dark-mode version. Used sparingly: buttons, selection, headline totals. */
enum class Accent(
    val label: String,
    val light: Color,
    val lightContainer: Color,
    val onLightContainer: Color,
    val dark: Color,
    val onDark: Color,
    val darkContainer: Color,
    val onDarkContainer: Color,
) {
    PLAIN("Plain (black & white)", Color.Black, Color(0xFFE6E6E6), Color.Black, Color.White, Color.Black, Color(0xFF2A2A2A), Color.White),
    TEAL("Teal", Color(0xFF00796B), Color(0xFFCCE8E4), Color(0xFF00201C), Color(0xFF4DB6AC), Color(0xFF00201C), Color(0xFF003731), Color(0xFFA7F3EA)),
    INDIGO("Indigo", Color(0xFF3949AB), Color(0xFFDDE1FF), Color(0xFF001159), Color(0xFF9FA8FF), Color(0xFF0A1A6B), Color(0xFF22307A), Color(0xFFDDE1FF)),
    GREEN("Green", Color(0xFF2E7D32), Color(0xFFC8E6C9), Color(0xFF002204), Color(0xFF81C784), Color(0xFF00390A), Color(0xFF1B4D1F), Color(0xFFC8E6C9)),
    PLUM("Plum", Color(0xFF8E3A7E), Color(0xFFFFD7F1), Color(0xFF3A0033), Color(0xFFE7A6D6), Color(0xFF4E1F45), Color(0xFF6B2A5E), Color(0xFFFFD7F1)),
}

/** Text size, applied on top of the phone's own font size setting. */
enum class FontSize(val label: String, val scale: Float) {
    SMALL("Small", 0.9f),
    NORMAL("Normal", 1.0f),
    LARGE("Large", 1.15f),
    EXTRA_LARGE("Extra large", 1.3f),
}

/** [materialTheme] replaces the accent and the black & white base with Material colours; the accent is kept for when it's off. */
data class Appearance(
    val accent: Accent = Accent.TEAL,
    val fontSize: FontSize = FontSize.NORMAL,
    val materialTheme: Boolean = false,
    /** Pick dates with scrolling wheels instead of the calendar. */
    val dateWheels: Boolean = false,
)

object AppearancePrefs {
    private const val PREFS = "appearance"
    private const val KEY_ACCENT = "accent"
    private const val KEY_FONT = "font_size"
    private const val KEY_MATERIAL = "material_theme"
    private const val KEY_DATE_WHEELS = "date_wheels"

    fun prefs(context: Context): SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): Appearance {
        val p = prefs(context)
        return Appearance(
            accent = p.getString(KEY_ACCENT, null)?.let { runCatching { Accent.valueOf(it) }.getOrNull() } ?: Accent.TEAL,
            fontSize = p.getString(KEY_FONT, null)?.let { runCatching { FontSize.valueOf(it) }.getOrNull() } ?: FontSize.NORMAL,
            materialTheme = p.getBoolean(KEY_MATERIAL, false),
            dateWheels = p.getBoolean(KEY_DATE_WHEELS, false),
        )
    }

    fun setAccent(context: Context, accent: Accent) = prefs(context).edit().putString(KEY_ACCENT, accent.name).apply()
    fun setFontSize(context: Context, size: FontSize) = prefs(context).edit().putString(KEY_FONT, size.name).apply()
    fun setMaterialTheme(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_MATERIAL, on).apply()
    fun setDateWheels(context: Context, on: Boolean) = prefs(context).edit().putBoolean(KEY_DATE_WHEELS, on).apply()
}

/** The saved appearance, updated as soon as it changes in Settings. */
@Composable
fun rememberAppearance(): Appearance {
    val context = LocalContext.current
    var appearance by remember { mutableStateOf(AppearancePrefs.load(context)) }
    DisposableEffect(context) {
        val prefs = AppearancePrefs.prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> appearance = AppearancePrefs.load(context) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return appearance
}
