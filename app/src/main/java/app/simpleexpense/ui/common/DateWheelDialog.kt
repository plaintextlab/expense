package app.simpleexpense.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.simpleexpense.domain.DateWheels
import app.simpleexpense.domain.Input
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** How many times a looping wheel repeats its values: more than anyone will scroll through. */
private const val LOOPS = 1000

/**
 * Day, month and year as three wheels, like the iOS date picker: flick or drag one and it settles on
 * a value; tapping a value rolls to it. Days and months loop round, years don't. With a D-pad, up and
 * down turn a wheel, left and right change wheel, and the centre key picks the date.
 * [onCalendar] switches to the calendar, from the date chosen so far.
 */
@Composable
fun DateWheelDialog(
    initial: LocalDate,
    today: LocalDate,
    onPick: (LocalDate) -> Unit,
    onDismiss: () -> Unit,
    onCalendar: (LocalDate) -> Unit,
) {
    val years = remember { DateWheels.years(initial, today) }
    // The day asked for: rolling past February shows its last day, then the 31st again in March.
    var day by rememberSaveable { mutableIntStateOf(initial.dayOfMonth) }
    var month by rememberSaveable { mutableIntStateOf(initial.monthValue) }
    var year by rememberSaveable { mutableIntStateOf(initial.year) }
    // Goes up when Today is pressed, to set every wheel at once.
    var jumps by remember { mutableIntStateOf(0) }
    val date = DateWheels.date(year, month, day)
    val screen = LocalConfiguration.current
    // Short screens get fewer rows, a one-line title and no Today button, or it would not all fit.
    val short = screen.screenHeightDp < 520
    val rows = if (short) 3 else 5
    val monthStyle = if (LocalDensity.current.fontScale > 1.3f || screen.screenWidthDp < 340) TextStyle.SHORT else TextStyle.FULL
    val monthNames = remember(monthStyle) { Month.entries.map { it.getDisplayName(monthStyle, Locale.getDefault()) } }
    val pick = { onPick(date); onDismiss() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (short) Input.shortDate(date, today) else Input.dateLabel(date, today),
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { onCalendar(date) }, modifier = Modifier.focusOutline()) { Text("Calendar") }
            }
        },
        text = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                key(jumps) {
                    Wheel("Day", date.dayOfMonth - 1, date.lengthOfMonth(), rows, true, { "${it + 1}" }, { day = it + 1 }, pick, Modifier.weight(0.9f))
                    Wheel("Month", month - 1, 12, rows, true, { monthNames[it] }, { month = it + 1 }, pick, Modifier.weight(1.7f))
                    Wheel("Year", year - years.first, years.count(), rows, false, { "${years.first + it}" }, { year = years.first + it }, pick, Modifier.weight(1.1f))
                }
            }
        },
        confirmButton = { TextButton(onClick = pick, modifier = Modifier.focusOutline()) { Text("OK") } },
        dismissButton = {
            Row {
                if (!short) TextButton(
                    onClick = {
                        day = today.dayOfMonth
                        month = today.monthValue
                        year = today.year
                        jumps++
                    },
                    modifier = Modifier.focusOutline(),
                ) { Text("Today") }
                TextButton(onClick = onDismiss, modifier = Modifier.focusOutline()) { Text("Cancel") }
            }
        },
    )
}

/** The item in the middle: the first one that is at least half showing. */
private fun LazyListState.centred(): Int {
    val height = layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: return firstVisibleItemIndex
    return firstVisibleItemIndex + if (firstVisibleItemScrollOffset > height / 2) 1 else 0
}

/** One wheel of [count] values, starting at [value]. [onValue] hears only what the user turns it to. */
@Composable
private fun Wheel(
    name: String,
    value: Int,
    count: Int,
    rows: Int,
    loop: Boolean,
    label: (Int) -> String,
    onValue: (Int) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier,
) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val row = with(LocalDensity.current) { 32.sp.toDp() }.coerceAtLeast(36.dp)
    val items = if (loop) count * LOOPS else count
    // A month of another length needs a new wheel, as every repeat after the first would shift.
    val state = remember(count) { LazyListState(if (loop) count * (LOOPS / 2) + value else value) }
    val chosen by remember(state) { derivedStateOf { state.centred() } }
    val hear by rememberUpdatedState(onValue)
    LaunchedEffect(state) {
        snapshotFlow { state.centred() }.drop(1).collect {
            hear(it % count)
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    fun rollTo(i: Int) { scope.launch { state.animateScrollToItem(i.coerceIn(0, items - 1)) } }

    Box(
        modifier
            .height(row * rows)
            .focusOutline()
            .onKeyEvent {
                if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
                when (it.key) {
                    Key.DirectionUp -> rollTo(chosen - 1)
                    Key.DirectionDown -> rollTo(chosen + 1)
                    Key.DirectionCenter, Key.Enter -> onDone()
                    else -> return@onKeyEvent false
                }
                true
            }
            .focusable()
            .clearAndSetSemantics {
                contentDescription = name
                stateDescription = label(chosen % count)
                progressBarRangeInfo = ProgressBarRangeInfo((chosen % count).toFloat(), 0f..(count - 1).toFloat(), count - 2)
                setProgress { rollTo(chosen - chosen % count + it.roundToInt().coerceIn(0, count - 1)); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(row).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp)))
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(vertical = row * (rows / 2)),
            modifier = Modifier.height(row * rows),
        ) {
            items(items) { i ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(row)
                        .pointerInput(state) { detectTapGestures { rollTo(i) } }
                        .graphicsLayer {
                            // Fade and shrink away from the middle, as if round a drum.
                            val away = abs(i - state.firstVisibleItemIndex - state.firstVisibleItemScrollOffset / size.height)
                            alpha = (1f - away * 0.32f).coerceIn(0.2f, 1f)
                            scaleX = 1f - (away * 0.07f).coerceAtMost(0.2f)
                            scaleY = scaleX
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(i % count),
                        style = MaterialTheme.typography.titleMedium,
                        color = if (i == chosen) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}
