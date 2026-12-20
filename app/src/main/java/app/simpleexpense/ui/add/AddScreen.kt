package app.simpleexpense.ui.add

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.focusable
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Input
import app.simpleexpense.data.Category
import app.simpleexpense.data.Card
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simpleexpense.ui.common.ExpenseFormFields
import app.simpleexpense.ui.common.appViewModel
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.screenPadding
import kotlinx.coroutines.launch
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import app.simpleexpense.domain.Budgets
import app.simpleexpense.ui.common.IncomeFormFields

@Composable
fun AddScreen(focusKey: Int = 0, vm: AddViewModel = appViewModel(::AddViewModel)) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val usage by vm.categoryUsage.collectAsStateWithLifecycle()
    val descriptions by vm.descriptions.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val spent by vm.periodSpent.collectAsStateWithLifecycle()
    val amountFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val snackbar = remember { SnackbarHostState() }
    val pad = screenPadding()
    val income = vm.mode == AddViewModel.Mode.INCOME

    // Amount gets focus with the numeric keypad open, every time the tab is shown or a widget opens it.
    LaunchedEffect(focusKey) {
        amountFocus.requestFocus()
        keyboard?.show()
    }
    LifecycleResumeEffect(Unit) {
        vm.refreshToday()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        vm.eventFlow.collect { event ->
            when (event) {
                is AddViewModel.Event.Saved -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) vm.undo(event.id)
                }
                is AddViewModel.Event.IncomeSaved -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) vm.undoIncome(event.id)
                }
            }
        }
    }

    fun save() {
        val saved = if (income) vm.saveIncome() else vm.save()
        if (saved) amountFocus.requestFocus()
    }

    Column(Modifier.fillMaxSize()) {
        ModeSwitch(vm.mode, pad) { vm.mode = it }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = pad, vertical = pad / 2),
        ) {
            if (income) {
                IncomeFormFields(
                    form = vm.incomeForm,
                    today = vm.todayDate,
                    amountFocus = amountFocus,
                    onDone = ::save,
                    onDateChange = vm::onIncomeDateChange,
                )
                DayIncome(vm)
            } else {
                ExpenseFormFields(
                    form = vm.form,
                    today = vm.todayDate,
                    categories = categories,
                    categoryUsage = usage,
                    descriptions = descriptions,
                    cards = cards,
                    amountFocus = amountFocus,
                    onDone = ::save,
                    onDateChange = vm::onDateChange,
                )
                vm.form.categoryId?.let { id -> categories.firstOrNull { it.id == id } }?.let { c ->
                    BudgetHint(c, spent[c.id] ?: 0, Money.parseRupees(vm.form.amount) ?: 0)
                }
                DayEntries(vm, cards)
            }
        }
        SnackbarHost(snackbar)
        Button(
            onClick = ::save,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pad, vertical = pad / 2)
                .heightIn(min = 48.dp)
                .focusOutline(RoundedCornerShape(24.dp)),
        ) { Text(if (income) "Save income" else "Save") }
    }
}

/** Expense | Income, two plain tabs: reachable with the D-pad and easy to hit on small screens. */
@Composable
private fun ModeSwitch(mode: AddViewModel.Mode, pad: Dp, onSelect: (AddViewModel.Mode) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 2.dp).selectableGroup()) {
        listOf(AddViewModel.Mode.EXPENSE to "Expense", AddViewModel.Mode.INCOME to "Income").forEach { (m, label) ->
            val selected = m == mode
            Box(
                Modifier
                    .weight(1f)
                    .heightIn(min = 40.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface)
                    .focusOutline()
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(m) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Under the category: how much of its budget is left this pay period, and after this entry. */
@Composable
private fun BudgetHint(c: Category, spentPaise: Long, amountPaise: Long) {
    val budget = c.budgetPaise ?: return
    if (c.excludeFromTotals) return
    val left = budget - spentPaise
    val after = left - amountPaise
    val text = buildString {
        append("${c.name} budget: ${Budgets.status(left)} of ${Money.format(budget)}")
        if (amountPaise > 0) append(" · after this, ${Budgets.status(after).replaceFirstChar { it.lowercase() }}")
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = if (after < 0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        fontWeight = if (after < 0) FontWeight.SemiBold else null,
        modifier = Modifier.padding(top = 4.dp),
    )
}

/** Income already entered on the income form's date. */
@Composable
private fun DayIncome(vm: AddViewModel) {
    val list = vm.dayIncome.collectAsStateWithLifecycle().value ?: return
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Income, " + Input.dateLabel(vm.incomeForm.date, vm.todayDate),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(Money.format(list.sumOf { it.amountPaise }), style = MaterialTheme.typography.titleSmall)
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
        if (list.isEmpty()) {
            Text(
                "No income entered for this day",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        list.forEach { i ->
            Row(
                Modifier.fillMaxWidth().focusable().focusOutline().heightIn(min = 36.dp).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(i.description.ifEmpty { if (i.isSalary) "Salary" else "Income" }, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (i.isSalary) Text("salary", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.format(i.amountPaise))
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
        Text(
            "Edit or delete income from History › Income.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(vertical = 8.dp),
        )
    }
}


/**
 * What is already entered for the form's date, so you can check before adding. Read-only here;
 * edit or delete from History. Transfers (excluded categories) are shown greyed and not totalled.
 */
@Composable
private fun DayEntries(vm: AddViewModel, cards: List<Card>) {
    val entries by vm.dayEntries.collectAsStateWithLifecycle()
    val categories by vm.allCategories.collectAsStateWithLifecycle()
    val list = entries ?: return
    val byId = remember(categories) { categories.associateBy { it.id } }
    val cardNames = remember(cards) { cards.associate { it.id to it.name } }
    val counted = list.filter { byId[it.categoryId]?.excludeFromTotals != true }.sumOf { it.amountPaise }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                Input.dateLabel(vm.form.date, vm.todayDate),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(Money.format(counted), style = MaterialTheme.typography.titleSmall)
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
        if (list.isEmpty()) {
            Text(
                "Nothing entered for this day yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        list.forEach { e ->
            val c = byId[e.categoryId]
            val excluded = c?.excludeFromTotals == true
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier.fillMaxWidth().focusable().focusOutline().heightIn(min = 36.dp).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(c?.code ?: "?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        e.description.ifEmpty { c?.name ?: "" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (excluded || e.description.isEmpty()) muted else MaterialTheme.colorScheme.onSurface,
                    )
                    val via = e.cardId?.let { cardNames[it] }
                    val pays = e.paysCardId?.let { cardNames[it] }
                    if (via != null || pays != null) {
                        Text(via?.let { "on $it" } ?: "pays $pays bill", style = MaterialTheme.typography.labelSmall, color = muted)
                    }
                }
                Text(Money.format(e.amountPaise), color = if (excluded) muted else MaterialTheme.colorScheme.onSurface)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}
