package app.simpleexpense.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.isCompactScreen
import app.simpleexpense.ui.theme.Accent
import app.simpleexpense.ui.theme.Appearance
import app.simpleexpense.ui.theme.AppearancePrefs
import app.simpleexpense.ui.theme.FontSize
import app.simpleexpense.ui.theme.rememberAppearance
import app.simpleexpense.ui.theme.wallpaperColorsSupported
import app.simpleexpense.widget.Widgets

internal fun appearanceSummary(look: Appearance): String {
    val colour = if (look.materialTheme) "Material theme" else look.accent.label.substringBefore(" (")
    return "$colour · ${look.fontSize.label.lowercase()} text"
}

/** Material theme, accent colour, date picker and text size; all apply at once. */
@Composable
internal fun AppearanceOptions(pad: Dp) {
    val context = LocalContext.current
    val current = rememberAppearance()
    val dark = isSystemInDarkTheme()
    Column {
        Heading("Colour", pad)
        SwitchRow(
            "Material theme",
            if (wallpaperColorsSupported) "Colours from your wallpaper" else "Standard Material colours",
            current.materialTheme,
            pad,
        ) {
            AppearancePrefs.setMaterialTheme(context, it)
            Widgets.onThemeChanged(context)
        }
        // The accent has no effect under the Material theme.
        if (!current.materialTheme) {
            Accent.entries.forEach { a ->
                Choice(a.label, selected = current.accent == a, pad, onSelect = { AppearancePrefs.setAccent(context, a) }) {
                    Box(Modifier.size(16.dp).clip(CircleShape).background(if (dark) a.dark else a.light))
                }
            }
        }
        // Small screens always type the date, so there is nothing to choose there.
        if (!isCompactScreen()) {
            Heading("Dates", pad)
            SwitchRow(
                "Scrolling date picker",
                if (current.dateWheels) "Day, month and year wheels" else "Calendar",
                current.dateWheels,
                pad,
            ) { AppearancePrefs.setDateWheels(context, it) }
        }
        Heading("Text size", pad)
        FontSize.entries.forEach { s ->
            Choice(s.label, selected = current.fontSize == s, pad, onSelect = { AppearancePrefs.setFontSize(context, s) })
        }
        Text(
            "Text size adds to the phone's own font size setting.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = pad, vertical = 8.dp),
        )
    }
}

@Composable
private fun SwitchRow(title: String, detail: String, on: Boolean, pad: Dp, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .toggleable(value = on, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = pad, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(
            checked = on,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary, checkedThumbColor = MaterialTheme.colorScheme.onPrimary),
        )
    }
}

@Composable
private fun Heading(text: String, pad: Dp) {
    Text(text, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = pad, end = pad, top = 12.dp, bottom = 4.dp))
}

@Composable
private fun Choice(label: String, selected: Boolean, pad: Dp, onSelect: () -> Unit, swatch: (@Composable () -> Unit)? = null) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .selectable(selected = selected, role = Role.RadioButton, onClick = onSelect)
            .heightIn(min = 44.dp)
            .padding(horizontal = pad / 2),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        if (swatch != null) {
            Box(Modifier.padding(start = 8.dp)) { swatch() }
        }
        Text(label, modifier = Modifier.padding(start = 8.dp))
    }
}
