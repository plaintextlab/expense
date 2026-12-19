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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simpleexpense.data.Category
import app.simpleexpense.data.Expense
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import app.simpleexpense.ui.common.DatePickDialog
import app.simpleexpense.ui.common.DateRow
import app.simpleexpense.ui.common.appViewModel
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.isCompactScreen
import app.simpleexpense.ui.common.screenPadding
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun HistoryScreen(vm: HistoryViewModel = appViewModel(::HistoryViewModel)) {
    val today by vm.today.collectAsStateWithLifecycle()
    val categories by vm.categories.collectAsStateWithLifecycle()
    val byId by vm.categoriesById.collectAsStateWithLifecycle()
    val day by vm.day.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LifecycleResumeEffect(Unit) {
        vm.refreshToday()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        vm.eventFlow.collect { event ->
            when (event) {
                is HistoryViewModel.Event.Deleted -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.undoDelete(event.expense)
                }
            }
        }
    }

    vm.selected?.let { e ->
        EntryActionsDialog(e, byId[e.categoryId], today, onEdit = { vm.startEdit(e) }, onDelete = { vm.requestDelete(e) }, onDismiss = vm::clearSelection)
    }
    vm.pendingDelete?.let { e ->
        ConfirmDeleteDialog(e, byId[e.categoryId], today, onConfirm = vm::confirmDelete, onDismiss = vm::cancelDelete)
    }

    val actions = EntryActions(onSelect = vm::select, onDelete = vm::requestDelete)
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            val editing = vm.editing
            val openDay = day
            when {
                editing != null -> {
                    BackHandler { vm.cancelEdit() }
                    EditExpenseScreen(vm, vm.editCategories(categories))
                }
                openDay != null -> {
                    BackHandler { vm.closeDay() }
                    DayView(vm, openDay, today, byId, actions)
                }
                else -> OverviewList(vm, today, byId, actions)
            }
        }
        SnackbarHost(snackbar)
    }
}

private class EntryActions(val onSelect: (Expense) -> Unit, val onDelete: (Expense) -> Unit)

/** The last 3 days in full, then 7 daily totals, then 12 monthly totals. Nothing older is loaded. */
@Composable
private fun OverviewList(vm: HistoryViewModel, today: LocalDate, byId: Map<Long, Category>, actions: EntryActions) {
    val state by vm.overview.collectAsStateWithLifecycle()
    val pad = screenPadding()
    var picking by rememberSaveable { mutableStateOf(false) }
    if (picking) DatePickDialog(initial = today, typed = true, onPick = vm::openDay, onDismiss = { picking = false })

    LazyColumn(Modifier.fillMaxSize()) {
        item(key = "goto") {
            OutlinedButton(
                onClick = { picking = true },
                modifier = Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp).focusOutline(),
            ) { Text("Go to date…") }
        }
        if (!state.loaded) return@LazyColumn

        item(key = "t-recent") { SectionTitle("Last 3 days", pad) }
        state.recent.forEach { group ->
            item(key = "h-${group.date}") {
                DayHeader(Input.dateLabel(group.date, today), group.subtotalPaise, pad)
            }
            if (group.entries.isEmpty()) {
                item(key = "none-${group.date}") { Muted("No entries", pad) }
            } else {
                entries(group.entries, byId, pad, actions, keyPrefix = "r")
            }
        }

        item(key = "t-daily") { SectionTitle("Last 7 days", pad) }
        items(state.daily, key = { "d-${it.date}" }) { t ->
            TotalRow(Input.dateLabel(t.date, today), t.countedPaise, t.excludedPaise, pad, onClick = { vm.openDay(t.date) })
        }

        item(key = "t-monthly") { SectionTitle("Last 12 months", pad) }
        items(state.monthly, key = { "m-${it.month}" }) { t ->
            TotalRow(Input.monthLabel(t.month, today), t.countedPaise, t.excludedPaise, pad, onClick = null)
        }
        item(key = "bottom") { Box(Modifier.padding(bottom = 8.dp)) }
    }
}

/** Any single day: ‹ › step a day, the date label opens a typed date entry. */
@Composable
private fun DayView(vm: HistoryViewModel, date: LocalDate, today: LocalDate, byId: Map<Long, Category>, actions: EntryActions) {
    val summary by vm.daySummary.collectAsStateWithLifecycle()
    val pad = screenPadding()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad / 2), verticalAlignment = Alignment.CenterVertically) {
            Text("Day", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::closeDay, modifier = Modifier.focusOutline()) { Text("Close") }
        }
        DateRow(date = date, today = today, onChange = vm::openDay, modifier = Modifier.padding(horizontal = pad / 2), typedEntry = true)
        val s = summary
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            item(key = "total") {
                Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp)) {
                    Text(
                        Money.format(s?.totalPaise ?: 0),
                        style = if (isCompactScreen()) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    if ((s?.excludedPaise ?: 0) != 0L) {
                        Text(
                            "Excluded ${Money.format(s!!.excludedPaise)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            val list = s?.days?.firstOrNull()?.entries.orEmpty()
            if (s != null && list.isEmpty()) item(key = "none") { Muted("No entries", pad) }
            entries(list, byId, pad, actions, keyPrefix = "day")
        }
    }
}

private fun LazyListScope.entries(list: List<Expense>, byId: Map<Long, Category>, pad: Dp, actions: EntryActions, keyPrefix: String) {
    items(list, key = { "$keyPrefix-${it.id}" }) { e ->
        EntryRow(e, byId[e.categoryId], pad, onClick = { actions.onSelect(e) }, onDelete = { actions.onDelete(e) })
    }
}

@Composable
private fun SectionTitle(text: String, pad: Dp) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(
            text,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = pad, vertical = 2.dp),
        )
        HorizontalDivider(Modifier.padding(horizontal = pad))
    }
}

@Composable
private fun DayHeader(label: String, subtotal: Long, pad: Dp) {
    Row(Modifier.fillMaxWidth().padding(start = pad, end = pad, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(Money.format(subtotal), style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun Muted(text: String, pad: Dp) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = pad, vertical = 4.dp),
    )
}

/** A day or month total. Clickable rows open that day; the rest are focusable so the D-pad can scroll through. */
@Composable
private fun TotalRow(label: String, counted: Long, excluded: Long, pad: Dp, onClick: (() -> Unit)?) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier.focusable())
            .heightIn(min = 40.dp)
            .padding(horizontal = pad, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(horizontalAlignment = Alignment.End) {
            Text(Money.format(counted), color = if (counted == 0L) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            if (excluded != 0L) {
                Text("excl. ${Money.format(excluded)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (onClick != null) Text(" ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * One entry. Tap (or D-pad centre) for Edit / Delete. Swipe either way, or press Delete/Clear
 * on a focused entry, to delete. Every delete asks for confirmation first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EntryRow(expense: Expense, category: Category?, pad: Dp, onClick: () -> Unit, onDelete: () -> Unit) {
    // Never settle in the dismissed state: ask instead, and let the row slide back.
    val dismiss = rememberSwipeToDismissBoxState(confirmValueChange = { value ->
        if (value != SwipeToDismissBoxValue.Settled) onDelete()
        false
    })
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

@Composable
private fun EntryDetails(e: Expense, category: Category?, today: LocalDate) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(Input.dateLabel(e.date, today))
        Text(category?.let { "${it.code}  ${it.name}" } ?: "?")
        if (e.description.isNotEmpty()) Text(e.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EntryActionsDialog(e: Expense, category: Category?, today: LocalDate, onEdit: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Money.format(e.amountPaise)) },
        text = { EntryDetails(e, category, today) },
        confirmButton = { TextButton(onClick = onEdit, modifier = Modifier.focusOutline()) { Text("Edit") } },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete, modifier = Modifier.focusOutline()) { Text("Delete") }
                TextButton(onClick = onDismiss, modifier = Modifier.focusOutline()) { Text("Close") }
            }
        },
    )
}

@Composable
private fun ConfirmDeleteDialog(e: Expense, category: Category?, today: LocalDate, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${Money.format(e.amountPaise)}?") },
        text = { EntryDetails(e, category, today) },
        confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.focusOutline()) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.focusOutline()) { Text("Cancel") } },
    )
}
