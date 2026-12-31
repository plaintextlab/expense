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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Rows showing in a wheel: the chosen one with two either side. */
private const val VISIBLE = 5

/**
 * Day, month and year as three wheels, like the iOS date picker: flick or drag one and it settles on
 * a value; tapping a value rolls to it. With a D-pad, up and down turn a wheel, left and right change
 * wheel, and the centre key picks the date.
 */
@Composable
fun DateWheelDialog(initial: LocalDate, today: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val years = remember { DateWheels.years(initial, today) }
    val days = rememberLazyListState(initial.dayOfMonth - 1)
    val months = rememberLazyListState(initial.monthValue - 1)
    val yearList = rememberLazyListState(initial.year - years.first)
    val month by remember { derivedStateOf { YearMonth.of(years.first + yearList.centred(), months.centred() + 1) } }
    val date by remember { derivedStateOf { DateWheels.date(month.year, month.monthValue, days.centred() + 1) } }
    val scope = rememberCoroutineScope()
    val monthStyle = if (LocalDensity.current.fontScale > 1.3f) TextStyle.SHORT else TextStyle.FULL
    val monthNames = remember(monthStyle) { Month.entries.map { it.getDisplayName(monthStyle, Locale.getDefault()) } }
    val pick = { onPick(date); onDismiss() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Input.dateLabel(date, today), style = MaterialTheme.typography.titleMedium) },
        text = {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Wheel("Day", days, month.lengthOfMonth(), { "${it + 1}" }, pick, Modifier.weight(0.9f))
                Wheel("Month", months, 12, { monthNames[it] }, pick, Modifier.weight(1.7f))
                Wheel("Year", yearList, years.count(), { "${years.first + it}" }, pick, Modifier.weight(1.1f))
            }
        },
        confirmButton = { TextButton(onClick = pick, modifier = Modifier.focusOutline()) { Text("OK") } },
        dismissButton = {
            Row {
                TextButton(
                    onClick = {
                        // Year and month first: the day wheel may be too short for today's day until they arrive.
                        scope.launch {
                            yearList.scrollToItem(today.year - years.first)
                            months.scrollToItem(today.monthValue - 1)
                            snapshotFlow { days.layoutInfo.totalItemsCount }.first { it == today.lengthOfMonth() }
                            days.scrollToItem(today.dayOfMonth - 1)
                        }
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

@Composable
private fun Wheel(name: String, state: LazyListState, count: Int, label: (Int) -> String, onDone: () -> Unit, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val row = with(LocalDensity.current) { 32.sp.toDp() }.coerceAtLeast(36.dp)
    val chosen by remember { derivedStateOf { state.centred() } }
    LaunchedEffect(state) {
        snapshotFlow { state.centred() }.drop(1).collect { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    }
    fun rollTo(i: Int) { scope.launch { state.animateScrollToItem(i.coerceIn(0, count - 1)) } }

    Box(
        modifier
            .height(row * VISIBLE)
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
                stateDescription = label(chosen.coerceAtMost(count - 1))
                progressBarRangeInfo = ProgressBarRangeInfo(chosen.toFloat(), 0f..(count - 1).toFloat(), count - 2)
                setProgress { rollTo(it.roundToInt()); true }
            },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.fillMaxWidth().height(row).background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp)))
        LazyColumn(
            state = state,
            flingBehavior = rememberSnapFlingBehavior(state),
            contentPadding = PaddingValues(vertical = row * (VISIBLE / 2)),
            modifier = Modifier.height(row * VISIBLE),
        ) {
            items(count) { i ->
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(row)
                        .pointerInput(count) { detectTapGestures { rollTo(i) } }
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
                        label(i),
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
