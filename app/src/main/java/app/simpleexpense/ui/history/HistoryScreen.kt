package app.simpleexpense.ui.history

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simpleexpense.data.Category
import app.simpleexpense.data.Expense
import app.simpleexpense.domain.CategoryShare
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.PeriodType
import app.simpleexpense.ui.common.appViewModel
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.isCompactScreen
import app.simpleexpense.ui.common.screenPadding
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(vm: HistoryViewModel = appViewModel(::HistoryViewModel)) {
    val period by vm.period.collectAsStateWithLifecycle()
    val state by vm.state.collectAsStateWithLifecycle()
    val allCategories by vm.categories.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val pad = screenPadding()
    val compact = isCompactScreen()

    LaunchedEffect(Unit) {
        vm.eventFlow.collect { event ->
            when (event) {
                is HistoryViewModel.Event.Deleted -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Long)
                    if (r == SnackbarResult.ActionPerformed) vm.undoDelete(event.expense)
                }
            }
        }
    }

    val editing = vm.editing
    if (editing != null) {
        BackHandler { vm.cancelEdit() }
        Column(Modifier.fillMaxSize()) {
            EditExpenseScreen(vm, vm.editCategories(allCategories), Modifier.weight(1f))
            SnackbarHost(snackbar)
        }
        return
    }

    Column(Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp)) {
            val types = PeriodType.entries
            types.forEachIndexed { i, t ->
                SegmentedButton(
                    selected = period.type == t,
                    onClick = { vm.setType(t) },
                    shape = SegmentedButtonDefaults.itemShape(i, types.size),
                    icon = {},
                    colors = SegmentedButtonDefaults.colors(
                        activeContainerColor = MaterialTheme.colorScheme.onSurface,
                        activeContentColor = MaterialTheme.colorScheme.surface,
                    ),
                    modifier = Modifier.focusOutline(),
                ) {
                    Text(t.name.lowercase().replaceFirstChar { it.uppercase() }, maxLines = 1)
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(horizontal = pad / 2), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = vm::previous, modifier = Modifier.focusOutline().semantics { contentDescription = "Previous" }) {
                Text("‹", style = MaterialTheme.typography.titleLarge)
            }
            // Tapping the label jumps back to the period containing today.
            TextButton(onClick = vm::goToToday, modifier = Modifier.weight(1f).focusOutline()) {
                Text(
                    Input.periodLabel(period, vm.todayDate),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Center,
                )
            }
            TextButton(onClick = vm::next, modifier = Modifier.focusOutline().semantics { contentDescription = "Next" }) {
                Text("›", style = MaterialTheme.typography.titleLarge)
            }
        }

        val s = state.summary
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item(key = "total") {
                Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp)) {
                    Text(
                        Money.format(s.totalPaise),
                        style = if (compact) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if (s.excludedPaise != 0L) {
                        Text(
                            "Excluded ${Money.format(s.excludedPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (state.loaded && s.days.isEmpty()) {
                        Text(
                            "No entries",
                            modifier = Modifier.padding(top = 16.dp),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (s.breakdown.isNotEmpty()) {
                item(key = "breakdown-title") { SectionTitle("By category", pad) }
                items(s.breakdown, key = { "share-${it.category.id}" }) { share -> ShareRow(share, compact, pad) }
            }

            s.days.forEach { day ->
                if (period.type != PeriodType.DAY) {
                    item(key = "day-${day.date}") {
                        Row(
                            Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 12.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                Input.dateLabel(day.date, vm.todayDate),
                                style = MaterialTheme.typography.labelLarge,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(Money.format(day.subtotalPaise), style = MaterialTheme.typography.labelLarge)
                        }
                        HorizontalDivider(Modifier.padding(horizontal = pad))
                    }
                } else {
                    item(key = "entries-title") { SectionTitle("Entries", pad) }
                }
                items(day.entries, key = { "e-${it.id}" }) { e ->
                    EntryRow(
                        expense = e,
                        category = state.categoriesById[e.categoryId],
                        pad = pad,
                        onClick = { vm.startEdit(e) },
                        onDelete = { vm.delete(e) },
                    )
                }
            }
        }
        SnackbarHost(snackbar)
    }
}

@Composable
private fun SectionTitle(text: String, pad: androidx.compose.ui.unit.Dp) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = pad, end = pad, top = 12.dp, bottom = 2.dp),
    )
}

/** Focusable (no action) so D-pad users can scroll through the breakdown. */
@Composable
private fun ShareRow(share: CategoryShare, compact: Boolean, pad: androidx.compose.ui.unit.Dp) {
    val muted = share.percent == null
    val color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = pad / 2)
            .focusOutline()
            .focusable()
            .padding(horizontal = pad / 2, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(share.category.code, color = color, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(36.dp))
        Text(
            if (compact) "" else share.category.name,
            color = color,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(Money.format(share.amountPaise), color = color)
        Text(
            if (muted) "excl." else Input.percentLabel(share.percent),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            style = MaterialTheme.typography.bodySmall,
            textAlign = TextAlign.End,
            modifier = Modifier.width(44.dp),
        )
    }
}

/**
 * One entry. Tap (or D-pad centre) to edit; swipe either way to delete.
 * Keypad alternative to swiping: the Delete/Clear key on a focused entry, or Delete in the editor.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryRow(
    expense: Expense,
    category: Category?,
    pad: androidx.compose.ui.unit.Dp,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val dismiss = rememberSwipeToDismissBoxState()
    LaunchedEffect(dismiss.currentValue) {
        if (dismiss.currentValue != SwipeToDismissBoxValue.Settled) onDelete()
    }
    val excluded = category?.excludeFromTotals == true
    SwipeToDismissBox(
        state = dismiss,
        backgroundContent = {
            val toEnd = dismiss.dismissDirection == SwipeToDismissBoxValue.StartToEnd
            Box(
                Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(horizontal = pad),
                contentAlignment = if (toEnd) Alignment.CenterStart else Alignment.CenterEnd,
            ) { Text("Delete") }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .onKeyEvent {
                    if (it.type == KeyEventType.KeyDown && (it.key == Key.Delete || it.key == Key.Backspace)) {
                        onDelete(); true
                    } else {
                        false
                    }
                }
                .focusOutline()
                .clickable(onClick = onClick)
                .heightIn(min = 44.dp)
                .padding(horizontal = pad, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(category?.code ?: "?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(28.dp))
            Text(
                expense.description.ifEmpty { category?.name ?: "" },
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (expense.description.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                Money.format(expense.amountPaise),
                color = if (excluded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}
