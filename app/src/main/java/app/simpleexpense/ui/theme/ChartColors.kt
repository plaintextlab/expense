package app.simpleexpense.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import app.simpleexpense.data.Category

/** A stored 0xRRGGBB as a Compose colour. */
fun rgbColor(rgb: Int): Color = Color(0xFF000000 or rgb.toLong())

/** The category's own colour, the same in every theme; grey if it has none. */
@Composable
fun categoryColor(category: Category?): Color = category?.color?.let(::rgbColor) ?: MaterialTheme.colorScheme.outline
