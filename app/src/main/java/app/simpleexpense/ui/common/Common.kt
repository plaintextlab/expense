package app.simpleexpense.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import app.simpleexpense.ExpenseApp
import app.simpleexpense.data.ExpenseRepository
import app.simpleexpense.domain.Input
import app.simpleexpense.ui.theme.AppearancePrefs
import app.simpleexpense.ui.theme.rememberAppearance
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

/** A ViewModel scoped to the activity, built from the app's repository. */
@Composable
inline fun <reified VM : ViewModel> appViewModel(crossinline create: (ExpenseRepository) -> VM): VM =
    viewModel(
        factory = viewModelFactory {
            initializer { create((this[APPLICATION_KEY] as ExpenseApp).repository) }
        },
    )

/** True on small screens (e.g. 240x320 keypad phones): tighter spacing, compact pickers. */
@Composable
fun isCompactScreen(): Boolean {
    val c = LocalConfiguration.current
    return c.screenWidthDp < 360 || c.screenHeightDp < 520
}

@Composable
fun screenPadding(): Dp = if (isCompactScreen()) 8.dp else 16.dp

/**
 * A clear outline when the element (or a child) has focus, so D-pad users can always see
 * where they are. Material's own focus indication is too faint in a monochrome theme.
 */
fun Modifier.focusOutline(shape: Shape = RoundedCornerShape(8.dp)): Modifier = composed {
    var focused by remember { mutableStateOf(false) }
    val color = MaterialTheme.colorScheme.onSurface
    this
        .onFocusChanged { focused = it.hasFocus }
        .then(if (focused) Modifier.border(2.dp, color, shape) else Modifier)
}

/**
 * Date selector: "‹" and "›" step one day (handy on keypads), the label opens a date
 * picker: day, month and year wheels if chosen (in the picker or in Settings), otherwise Material's.
 * With [typedEntry] Material's opens as a field to type the date into instead of a calendar, which
 * fits compact screens and works without touch.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateRow(
    date: LocalDate,
    today: LocalDate,
    onChange: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    typedEntry: Boolean = isCompactScreen(),
) {
    var showPicker by rememberSaveable { mutableStateOf(false) }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        TextButton(
            onClick = { onChange(date.minusDays(1)) },
            modifier = Modifier.focusOutline().semantics { contentDescription = "Previous day" },
        ) { Text("‹", style = MaterialTheme.typography.titleLarge) }
        TextButton(onClick = { showPicker = true }, modifier = Modifier.weight(1f).focusOutline()) {
            Text(
                Input.dateLabel(date, today),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        TextButton(
            onClick = { onChange(date.plusDays(1)) },
            modifier = Modifier.focusOutline().semantics { contentDescription = "Next day" },
        ) { Text("›", style = MaterialTheme.typography.titleLarge) }
    }

    if (showPicker) {
        val context = LocalContext.current
        // Where the other picker starts when switching between them.
        var start by rememberSaveable { mutableStateOf(date.toEpochDay()) }
        fun switchTo(wheels: Boolean, from: LocalDate) {
            start = from.toEpochDay()
            AppearancePrefs.setDateWheels(context, wheels)
        }
        val initial = LocalDate.ofEpochDay(start)
        if (rememberAppearance().dateWheels) {
            DateWheelDialog(initial, today, onPick = onChange, onDismiss = { showPicker = false }, onCalendar = { switchTo(wheels = false, it) })
        } else {
            DatePickDialog(initial, typed = typedEntry, onPick = onChange, onDismiss = { showPicker = false }, onWheels = { switchTo(wheels = true, it) })
        }
    }
}

/**
 * Material date dialog. With [typed] it opens as a text field to type the date into
 * (fits small screens, works from a keypad); the toggle switches to the calendar and back.
 * [onWheels] switches to the wheels, from the date chosen so far.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatePickDialog(initial: LocalDate, typed: Boolean, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit, onWheels: (LocalDate) -> Unit) {
    val state = rememberDatePickerState(
        initialSelectedDateMillis = initial.toUtcMillis(),
        initialDisplayMode = if (typed) DisplayMode.Input else DisplayMode.Picker,
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    state.selectedDateMillis?.let { onPick(it.utcMillisToLocalDate()) }
                    onDismiss()
                },
                enabled = state.selectedDateMillis != null,
            ) { Text("OK") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onWheels(state.selectedDateMillis?.utcMillisToLocalDate() ?: initial) }) { Text("Wheels") }
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        },
    ) {
        DatePicker(state = state, showModeToggle = true)
    }
}

// Material's DatePicker speaks UTC midnight millis.
fun LocalDate.toUtcMillis(): Long = toEpochDay() * 86_400_000L
fun Long.utcMillisToLocalDate(): LocalDate = Instant.ofEpochMilli(this).atZone(ZoneOffset.UTC).toLocalDate()
