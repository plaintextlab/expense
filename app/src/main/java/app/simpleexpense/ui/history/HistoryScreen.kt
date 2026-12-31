package app.simpleexpense.ui.history

import java.time.YearMonth
import java.util.Locale
import java.time.format.TextStyle
import java.time.format.DateTimeFormatter
import app.simpleexpense.data.DayTotal
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Button
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import app.simpleexpense.domain.CardStatus
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simpleexpense.data.Category
import app.simpleexpense.data.Expense
import app.simpleexpense.data.Income
import app.simpleexpense.domain.BudgetSummary
import app.simpleexpense.domain.Budgets
import app.simpleexpense.domain.PayPeriod
import app.simpleexpense.ui.common.IncomeFormFields
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.focus.FocusRequester
import app.simpleexpense.domain.Billing
import app.simpleexpense.domain.Bucket
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Period
import app.simpleexpense.domain.PeriodType
import app.simpleexpense.domain.Ring
import app.simpleexpense.ui.theme.categoryColor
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
    val stack by vm.stack.collectAsStateWithLifecycle()
    val cardsOpen by vm.cardsOpen.collectAsStateWithLifecycle()
    val calendar by vm.calendar.collectAsStateWithLifecycle()
    val cardCycle by vm.cardCycle.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val openCategory by vm.openCategory.collectAsStateWithLifecycle()
    // Kept here so Back from a category returns to the same place in the list.
    val dashboardScroll = rememberLazyListState()
    val cardNames = remember(cards) { cards.associate { it.id to it.name } }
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
                is HistoryViewModel.Event.Paid -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.undoPayment(event.expense)
                }
                is HistoryViewModel.Event.IncomeDeleted -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val r = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (r == SnackbarResult.ActionPerformed) vm.undoIncomeDelete(event.income)
                }
            }
        }
    }

    CompositionLocalProvider(LocalCardNames provides cardNames) {
    vm.selected?.let { e ->
        EntryActionsDialog(e, byId[e.categoryId], e.cardId?.let(cardNames::get), today, onEdit = { vm.startEdit(e) }, onDelete = { vm.requestDelete(e) }, onDismiss = vm::clearSelection)
    }
    vm.paying?.let { PaymentDialog(vm, it, today) }
    vm.pendingDelete?.let { e ->
        ConfirmDeleteDialog(e, byId[e.categoryId], e.cardId?.let(cardNames::get), today, onConfirm = vm::confirmDelete, onDismiss = vm::cancelDelete)
    }
    vm.selectedIncome?.let { IncomeActionsDialog(vm, it, today) }
    vm.pendingIncomeDelete?.let { ConfirmIncomeDeleteDialog(vm, it, today) }
    val incomeOpen by vm.incomeOpen.collectAsStateWithLifecycle()
    val investmentsOpen by vm.investmentsOpen.collectAsStateWithLifecycle()

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            val editing = vm.editing
            val top = stack.lastOrNull()
            when {
                editing != null -> {
                    BackHandler { vm.cancelEdit() }
                    EditExpenseScreen(vm, vm.editCategories(categories))
                }
                vm.editingIncome != null -> {
                    BackHandler { vm.cancelIncomeEdit() }
                    IncomeEditView(vm, today)
                }
                incomeOpen -> {
                    BackHandler { vm.closeIncome() }
                    IncomeView(vm, today)
                }
                investmentsOpen -> {
                    BackHandler { vm.closeInvestments() }
                    InvestmentsView(vm, today, byId)
                }
                cardCycle != null -> {
                    BackHandler { vm.closeCycle() }
                    CycleView(vm, cardCycle!!, today, byId)
                }
                cardsOpen -> {
                    BackHandler { vm.closeCards() }
                    CardsView(vm, today)
                }
                top != null -> {
                    BackHandler { vm.back() }
                    DayView(vm, top.start, today, byId)
                }
                calendar != null -> {
                    BackHandler { vm.closeCalendar() }
                    CalendarView(vm, calendar!!, today)
                }
                openCategory != null -> {
                    BackHandler { vm.closeCategory() }
                    CategoryView(vm, openCategory!!, today, byId)
                }
                else -> DashboardView(vm, today, byId, dashboardScroll)
            }
        }
        SnackbarHost(snackbar)
    }
    }
}

/**
 * The first thing History shows: this pay period at a glance (the calendar month unless a salary
 * day is set). Totals include credit card purchases (they are spending on the day you buy);
 * transfers such as cash withdrawals and card bills are left out. Individual entries wait for the
 * calendar.
 */
@Composable
private fun DashboardView(vm: HistoryViewModel, today: LocalDate, byId: Map<Long, Category>, listState: LazyListState) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val period by vm.payPeriod.collectAsStateWithLifecycle()
    val topExpenses by vm.topExpenses.collectAsStateWithLifecycle()
    val categoryTotals by vm.categoryTotals.collectAsStateWithLifecycle()
    val slices = remember(categoryTotals) { Ring.slices(categoryTotals.orEmpty()) }
    val sliceColors = slices.map { categoryColor(byId[it.categoryId]) }
    val budgets by vm.budgets.collectAsStateWithLifecycle()
    val income by vm.periodIncome.collectAsStateWithLifecycle()
    val invested by vm.periodInvested.collectAsStateWithLifecycle()
    val investedInAll by vm.totalInvested.collectAsStateWithLifecycle()
    val pad = screenPadding()
    val d = dash ?: return
    val p = period ?: return
    val spentLabel = if (p.isCalendarMonth) "Spent this month" else "Spent since ${Input.shortDate(p.start, today)}"
    val inPeriod = if (p.isCalendarMonth) "this month" else "this period"
    LazyColumn(Modifier.fillMaxSize(), state = listState) {
        item {
            Text(
                Input.payPeriodLabel(p, today),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = pad, end = pad, top = 8.dp),
            )
            if (!p.isCalendarMonth) Muted("Pay period · ${p.daysLeft(today)} days left", pad)
            SummaryLine("Spent today", d.today.countedPaise, pad)
            SummaryLine(spentLabel, d.period.countedPaise, pad, big = true)
            SummaryLine("Bought on credit card", d.period.cardPaise, pad)
            CardDueRow(vm, pad, today)
            if ((investedInAll ?: 0) > 0 || byId.values.any { it.isInvestment && !it.archived }) {
                InvestedRow(invested ?: 0, investedInAll ?: 0, pad, onClick = vm::openInvestments)
            }
            IncomeRow(income.orEmpty().sumOf { it.amountPaise }, d.period.countedPaise, invested ?: 0, pad, onClick = vm::openIncome)
            Muted("Spending includes card purchases. Investments and transfers (cash withdrawals, card bills) are left out.", pad)
            Button(
                onClick = vm::openCalendar,
                modifier = Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 8.dp).focusOutline(),
            ) { Text("Calendar: day, month, year") }
        }
        budgets?.let { b -> budgetItems(b, p, today, pad) }
        item { TableTitle("Top 5 expenses $inPeriod", pad) }
        val expenses = topExpenses.orEmpty()
        if (expenses.isEmpty()) item { Muted("Nothing yet $inPeriod", pad) }
        items(expenses, key = { "top-${it.id}" }) { e ->
            val c = byId[e.categoryId]
            TableRow(pad, onClick = { vm.select(e) }) {
                Text(Input.shortDate(e.date, today), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(48.dp))
                Text(
                    e.description.ifEmpty { c?.name ?: "" },
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(c?.code ?: "", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(Money.format(e.amountPaise), modifier = Modifier.padding(start = 8.dp))
            }
        }
        item { TableTitle("Spending by category $inPeriod", pad) }
        val cats = categoryTotals.orEmpty()
        if (cats.isEmpty()) {
            item { Muted("Nothing yet $inPeriod", pad) }
        } else {
            val spent = cats.sumOf { it.paise }
            item { CategoryRing(slices, sliceColors, spent, onOpen = vm::openCategory) }
            items(cats, key = { "cat-${it.categoryId}" }) { t ->
                val c = byId[t.categoryId]
                TableRow(pad, onClick = { vm.openCategory(t.categoryId) }) {
                    Box(Modifier.size(12.dp).clip(CircleShape).background(categoryColor(c)))
                    Text(c?.code ?: "?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(32.dp))
                    Column(Modifier.weight(1f)) {
                        Text(c?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            entryCount(t.entries),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(Money.format(t.paise))
                        Text(
                            Ring.percent(t.paise, spent),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text("›", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        item {
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** One category's entries this pay period, newest first, with its total and share of spending. */
@Composable
private fun CategoryView(vm: HistoryViewModel, categoryId: Long, today: LocalDate, byId: Map<Long, Category>) {
    val entries by vm.categoryEntries.collectAsStateWithLifecycle()
    val totals by vm.categoryTotals.collectAsStateWithLifecycle()
    val period by vm.payPeriod.collectAsStateWithLifecycle()
    val pad = screenPadding()
    val category = byId[categoryId]
    Column(Modifier.fillMaxSize()) {
        ViewHeader(category?.let { "${it.code}  ${it.name}" } ?: "", vm::closeCategory, pad)
        val list = entries ?: return@Column
        val p = period ?: return@Column
        val spent = list.sumOf { it.amountPaise }
        BigTotal(spent, 0L, pad)
        val share = Ring.percent(spent, totals.orEmpty().sumOf { it.paise })
        Muted("$share of spending · ${entryCount(list.size)} · ${Input.payPeriodLabel(p, today)}", pad)
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(list, key = { it.id }) { e ->
                EntryRow(e, category, pad, onClick = { vm.select(e) }, onDelete = { vm.requestDelete(e) }, showDate = today)
            }
            if (list.isEmpty()) item { Muted("No entries", pad) }
        }
    }
}

private fun entryCount(n: Int) = "$n ${if (n == 1) "entry" else "entries"}"

/** Put into investments this period and in all; opens the list. */
@Composable
private fun InvestedRow(periodPaise: Long, totalPaise: Long, pad: Dp, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = pad, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Invested", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(horizontalAlignment = Alignment.End) {
            Text(Money.format(periodPaise), style = MaterialTheme.typography.titleMedium)
            Text(
                "${Money.format(totalPaise)} in all",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(" ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Every investment entry, newest first, with the total put in. No values, profit or loss. */
@Composable
private fun InvestmentsView(vm: HistoryViewModel, today: LocalDate, byId: Map<Long, Category>) {
    val entries by vm.investments.collectAsStateWithLifecycle()
    val inPeriod by vm.periodInvested.collectAsStateWithLifecycle()
    val total by vm.totalInvested.collectAsStateWithLifecycle()
    val period by vm.payPeriod.collectAsStateWithLifecycle()
    val pad = screenPadding()
    Column(Modifier.fillMaxSize()) {
        ViewHeader("Investments", vm::closeInvestments, pad)
        val list = entries ?: return@Column
        BigTotal(total ?: 0, 0L, pad)
        val span = if (period?.isCalendarMonth != false) "this month" else "this period"
        Muted("Put in so far · ${Money.format(inPeriod ?: 0)} $span · ${entryCount(list.size)}", pad)
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(list, key = { it.id }) { e ->
                EntryRow(e, byId[e.categoryId], pad, onClick = { vm.select(e) }, onDelete = { vm.requestDelete(e) }, showDate = today)
            }
            if (list.isEmpty()) item { Muted("Nothing yet. On the Add tab, enter the amount and choose the Investment category.", pad) }
        }
    }
}

/** Income this period and what is left of it after spending and investing; opens the income list. */
@Composable
private fun IncomeRow(incomePaise: Long, spentPaise: Long, investedPaise: Long, pad: Dp, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = pad, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (incomePaise == 0L) {
            Text("Income", modifier = Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("none yet", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val left = incomePaise - spentPaise - investedPaise
            val investing = investedPaise > 0
            // The amounts take the room and wrap, so the label never does on a narrow screen.
            Text("Income", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Column(Modifier.weight(1f).padding(start = 12.dp), horizontalAlignment = Alignment.End) {
                Text(Money.format(incomePaise), style = MaterialTheme.typography.titleMedium)
                Text(
                    if (left >= 0) "${Money.format(left)} left after spending${if (investing) " and investing" else ""}"
                    else "Spent ${if (investing) "and invested " else ""}${Money.format(-left)} more than came in",
                    textAlign = TextAlign.End,
                    style = MaterialTheme.typography.labelSmall,
                    color = if (left >= 0) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.error,
                )
            }
        }
        Text(" ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * Budgets for the pay period: each budgeted category with a bar, what's left or how much over, and
 * all of them together with a daily allowance for the days left. Over-budget categories come first.
 */
private fun LazyListScope.budgetItems(b: BudgetSummary, period: PayPeriod, today: LocalDate, pad: Dp) {
    item { TableTitle("Budgets", pad) }
    if (b.lines.isEmpty()) {
        item { Muted("No budgets yet. Set one for any category in Settings › Budget & salary.", pad) }
        return
    }
    items(b.lines, key = { "budget-${it.category.id}" }) { line ->
        BudgetRow(
            code = line.category.code,
            name = line.category.name,
            spent = line.spentPaise,
            budget = line.budgetPaise,
            pad = pad,
        )
    }
    item {
        val days = period.daysLeft(today)
        val perDay = Budgets.perDay(b.totalLeftPaise, days)
        BudgetRow(code = "", name = "All budgets", spent = b.budgetedSpentPaise, budget = b.totalBudgetPaise, pad = pad)
        val notes = buildList {
            if (b.overPaise > 0 && b.totalLeftPaise > 0) add("${Money.format(b.overPaise)} over in some categories")
            if (perDay > 0) add("${Money.format(perDay)} a day for $days ${if (days == 1L) "day" else "days"}")
            if (b.unbudgetedSpentPaise > 0) add("${Money.format(b.unbudgetedSpentPaise)} spent without a budget")
        }
        if (notes.isNotEmpty()) Muted(notes.joinToString(" · "), pad)
    }
}

@Composable
private fun BudgetRow(code: String, name: String, spent: Long, budget: Long, pad: Dp) {
    val left = budget - spent
    val over = left < 0
    val used = if (budget > 0) spent.toFloat() / budget else 0f
    Column(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .focusable()
            .padding(horizontal = pad, vertical = 4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (code.isNotEmpty()) Text(code, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(32.dp))
            Text(name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = if (code.isEmpty()) FontWeight.SemiBold else null)
            Text(
                Budgets.status(left),
                style = MaterialTheme.typography.labelLarge,
                color = when {
                    over -> MaterialTheme.colorScheme.error
                    used >= 0.9f -> MaterialTheme.colorScheme.onSurface
                    else -> MaterialTheme.colorScheme.primary
                },
                fontWeight = if (over) FontWeight.Bold else null,
            )
        }
        LinearProgressIndicator(
            progress = { used.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp).height(6.dp),
            color = if (over) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
            drawStopIndicator = {},
        )
        Text(
            "${Money.format(spent)} of ${Money.format(budget)} · ${(used * 100).toInt()}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Every income entry, newest first, with this period's total. Tap one to edit or delete it. */
@Composable
private fun IncomeView(vm: HistoryViewModel, today: LocalDate) {
    val list by vm.recentIncome.collectAsStateWithLifecycle()
    val period by vm.payPeriod.collectAsStateWithLifecycle()
    val pad = screenPadding()
    Column(Modifier.fillMaxSize()) {
        ViewHeader("Income", vm::closeIncome, pad)
        val all = list ?: return@Column
        val p = period
        if (p != null) {
            val inPeriod = all.filter { it.date in p && !it.date.isAfter(today) }.sumOf { it.amountPaise }
            BigTotal(inPeriod, 0L, pad)
            Muted("This pay period, ${Input.payPeriodLabel(p, today)}", pad)
        }
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(all, key = { "income-${it.id}" }) { i ->
                IncomeEntryRow(i, today, pad, onClick = { vm.selectIncome(i) }, onDelete = { vm.requestIncomeDelete(i) })
            }
            if (all.isEmpty()) item { Muted("No income yet. Add it on the Add tab: choose Income.", pad) }
            item {
                Muted(
                    "A salary starts a new pay period on its date, so every budget starts again. " +
                        "Other income just adds to the period.",
                    pad,
                )
            }
        }
    }
}

@Composable
private fun IncomeEntryRow(i: Income, today: LocalDate, pad: Dp, onClick: () -> Unit, onDelete: () -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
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
            Text(Input.shortDate(i.date, today), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(52.dp))
            Text(
                i.description.ifEmpty { if (i.isSalary) "Salary" else "Income" },
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (i.isSalary) Text("salary", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("+${Money.format(i.amountPaise)}", color = MaterialTheme.colorScheme.primary)
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

@Composable
private fun IncomeDetails(i: Income, today: LocalDate) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(Input.dateLabel(i.date, today))
        Text(if (i.isSalary) "Salary: starts a pay period" else "Income")
        if (i.description.isNotEmpty()) Text(i.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun IncomeActionsDialog(vm: HistoryViewModel, i: Income, today: LocalDate) {
    AlertDialog(
        onDismissRequest = vm::clearIncomeSelection,
        title = { Text("+${Money.format(i.amountPaise)}") },
        text = { IncomeDetails(i, today) },
        confirmButton = { TextButton(onClick = { vm.startIncomeEdit(i) }, modifier = Modifier.focusOutline()) { Text("Edit") } },
        dismissButton = {
            Row {
                TextButton(onClick = { vm.requestIncomeDelete(i) }, modifier = Modifier.focusOutline()) { Text("Delete") }
                TextButton(onClick = vm::clearIncomeSelection, modifier = Modifier.focusOutline()) { Text("Close") }
            }
        },
    )
}

@Composable
private fun ConfirmIncomeDeleteDialog(vm: HistoryViewModel, i: Income, today: LocalDate) {
    AlertDialog(
        onDismissRequest = vm::cancelIncomeDelete,
        title = { Text("Delete income ${Money.format(i.amountPaise)}?") },
        text = { IncomeDetails(i, today) },
        confirmButton = { TextButton(onClick = vm::confirmIncomeDelete, modifier = Modifier.focusOutline()) { Text("Delete") } },
        dismissButton = { TextButton(onClick = vm::cancelIncomeDelete, modifier = Modifier.focusOutline()) { Text("Cancel") } },
    )
}

/** Full-screen income editor, like the expense one: fits small screens. Back or Cancel discards. */
@Composable
private fun IncomeEditView(vm: HistoryViewModel, today: LocalDate) {
    val pad = screenPadding()
    val amountFocus = remember { FocusRequester() }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad / 2), verticalAlignment = Alignment.CenterVertically) {
            Text("Edit income", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::cancelIncomeEdit, modifier = Modifier.focusOutline()) { Text("Cancel") }
        }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = pad)) {
            IncomeFormFields(form = vm.incomeForm, today = today, amountFocus = amountFocus, onDone = vm::saveIncomeEdit)
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = pad / 2), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(
                onClick = { vm.editingIncome?.let(vm::requestIncomeDelete) },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).focusOutline(RoundedCornerShape(24.dp)),
            ) { Text("Delete") }
            Button(
                onClick = vm::saveIncomeEdit,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).focusOutline(RoundedCornerShape(24.dp)),
            ) { Text("Save") }
        }
    }
}

@Composable
private fun SummaryLine(label: String, paise: Long, pad: Dp, big: Boolean = false) {
    Row(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), maxLines = 2, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            Money.format(paise),
            style = if (big) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleMedium,
            fontWeight = if (big) FontWeight.SemiBold else null,
            color = if (big) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
private fun TableTitle(text: String, pad: Dp) {
    Column(Modifier.fillMaxWidth().padding(top = 12.dp)) {
        Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = pad, vertical = 4.dp))
        HorizontalDivider()
    }
}

@Composable
private fun TableRow(pad: Dp, onClick: (() -> Unit)?, content: @Composable RowScope.() -> Unit) {
    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .focusOutline()
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier.focusable())
                .heightIn(min = 40.dp)
                .padding(horizontal = pad, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            content = content,
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
    }
}

/**
 * A month of day totals (tap a day for its entries) or a year of month totals (tap a month).
 * Tap the month name to zoom out to its year. Weeks start on Sunday.
 */
@Composable
private fun CalendarView(vm: HistoryViewModel, mode: HistoryViewModel.CalendarMode, today: LocalDate) {
    val totals by vm.calendarTotals.collectAsStateWithLifecycle()
    val pad = screenPadding()
    val t = totals.orEmpty()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        ViewHeader("Calendar", vm::closeCalendar, pad)
        Row(Modifier.fillMaxWidth().padding(horizontal = pad / 2), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.stepCalendar(false) }, modifier = Modifier.focusOutline()) { Text("‹") }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                when (mode) {
                    is HistoryViewModel.CalendarMode.Month -> TextButton(
                        onClick = { vm.showYear(mode.month.year) },
                        modifier = Modifier.focusOutline(),
                    ) { Text(mode.month.format(DateTimeFormatter.ofPattern("MMMM yyyy")) + " ▴", maxLines = 1) }
                    is HistoryViewModel.CalendarMode.Year -> Text("${mode.year}", style = MaterialTheme.typography.titleMedium)
                }
            }
            TextButton(onClick = { vm.stepCalendar(true) }, modifier = Modifier.focusOutline()) { Text("›") }
        }
        val values = t.values.filter { !it.date.isAfter(today) }
        BigTotal(values.sumOf { it.countedPaise }, values.sumOf { it.excludedPaise }, pad, card = values.sumOf { it.cardPaise })
        when (mode) {
            is HistoryViewModel.CalendarMode.Month -> MonthGrid(mode.month, t, today, pad, onDay = vm::openDay)
            is HistoryViewModel.CalendarMode.Year -> YearGrid(mode.year, t, today, pad, onMonth = vm::showMonth)
        }
        Muted(
            when (mode) {
                is HistoryViewModel.CalendarMode.Month -> "Tap a day to see its entries. Tap the month name to see the whole year."
                is HistoryViewModel.CalendarMode.Year -> "Tap a month to see its days."
            },
            pad,
        )
    }
}

@Composable
private fun MonthGrid(month: YearMonth, totals: Map<LocalDate, DayTotal>, today: LocalDate, pad: Dp, onDay: (LocalDate) -> Unit) {
    val first = month.atDay(1)
    // Sunday-first: how many blank cells before the 1st.
    val lead = first.dayOfWeek.value % 7
    val cells = List(lead) { null } + (1..month.lengthOfMonth()).map { month.atDay(it) }
    Column(Modifier.fillMaxWidth().padding(horizontal = pad / 2)) {
        Row(Modifier.fillMaxWidth()) {
            listOf("S", "M", "T", "W", "T", "F", "S").forEach {
                Text(it, modifier = Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f).padding(1.dp)) {
                        if (date != null) {
                            CalendarCell(
                                top = date.dayOfMonth.toString(),
                                amount = totals[date]?.countedPaise ?: 0,
                                isToday = date == today,
                                future = date.isAfter(today),
                                onClick = { onDay(date) },
                            )
                        }
                    }
                }
                repeat(7 - week.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun YearGrid(year: Int, totals: Map<LocalDate, DayTotal>, today: LocalDate, pad: Dp, onMonth: (YearMonth) -> Unit) {
    val byMonth = totals.values.filter { !it.date.isAfter(today) }.groupBy { YearMonth.from(it.date) }.mapValues { (_, v) -> v.sumOf { it.countedPaise } }
    Column(Modifier.fillMaxWidth().padding(horizontal = pad / 2)) {
        (1..12).map { YearMonth.of(year, it) }.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { m ->
                    Box(Modifier.weight(1f).padding(2.dp)) {
                        CalendarCell(
                            top = m.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                            amount = byMonth[m] ?: 0,
                            isToday = m == YearMonth.from(today),
                            future = m.atDay(1).isAfter(today),
                            onClick = { onMonth(m) },
                            tall = true,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarCell(top: String, amount: Long, isToday: Boolean, future: Boolean, onClick: () -> Unit, tall: Boolean = false) {
    val shape = RoundedCornerShape(6.dp)
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(min = if (tall) 56.dp else 44.dp)
            .clip(shape)
            .background(if (amount > 0) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer)
            .then(if (isToday) Modifier.border(2.dp, MaterialTheme.colorScheme.primary, shape) else Modifier)
            .focusOutline()
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        val dim = if (future) 0.45f else 1f
        Text(
            top,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (isToday) FontWeight.Bold else null,
            color = (if (amount > 0) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface).copy(alpha = dim),
            maxLines = 1,
        )
        Text(
            if (amount > 0) Money.short(amount) else "",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            overflow = TextOverflow.Clip,
        )
    }
}

@Composable
private fun ViewHeader(title: String, onBack: () -> Unit, pad: Dp) {
    Row(Modifier.fillMaxWidth().padding(start = pad, end = pad / 2), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        TextButton(onClick = onBack, modifier = Modifier.focusOutline()) { Text("Back") }
    }
}

@Composable
private fun BigTotal(counted: Long, excluded: Long, pad: Dp, card: Long = 0) {
    Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp)) {
        Text(
            Money.format(counted),
            style = if (isCompactScreen()) MaterialTheme.typography.headlineMedium else MaterialTheme.typography.displaySmall,
            fontWeight = FontWeight.SemiBold,
        )
        if (excluded != 0L) {
            Text("Excluded ${Money.format(excluded)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (card != 0L) {
            Text("On credit card ${Money.format(card)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One day's entries: ‹ › step a day, the date label opens a typed date entry. */
@Composable
private fun DayView(vm: HistoryViewModel, date: LocalDate, today: LocalDate, byId: Map<Long, Category>) {
    val summary by vm.daySummary.collectAsStateWithLifecycle()
    val income by vm.dayIncome.collectAsStateWithLifecycle()
    val pad = screenPadding()
    Column(Modifier.fillMaxSize()) {
        ViewHeader("Day", vm::back, pad)
        DateRow(date = date, today = today, onChange = vm::openDay, modifier = Modifier.padding(horizontal = pad / 2), typedEntry = true)
        val s = summary ?: return@Column
        val list = s.days.firstOrNull()?.entries.orEmpty()
        BigTotal(s.totalPaise, s.excludedPaise, pad, card = list.filter { it.cardId != null }.sumOf { it.amountPaise })
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(list, key = { it.id }) { e ->
                EntryRow(e, byId[e.categoryId], pad, onClick = { vm.select(e) }, onDelete = { vm.requestDelete(e) })
            }
            if (list.isEmpty()) item { Muted("No entries", pad) }
            if (income.isNotEmpty()) {
                item { TableTitle("Income", pad) }
                items(income, key = { "income-${it.id}" }) { i ->
                    IncomeEntryRow(i, today, pad, onClick = { vm.selectIncome(i) }, onDelete = { vm.requestIncomeDelete(i) })
                }
            }
        }
    }
}


/** At the top of History: everything owed on credit cards, and how much of it is due. Hidden until a card exists. */
@Composable
private fun CardDueRow(vm: HistoryViewModel, pad: Dp, today: LocalDate) {
    val statuses by vm.cardStatuses.collectAsStateWithLifecycle()
    val list = statuses?.let(Billing::shown).orEmpty()
    if (list.isEmpty()) return
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .clickable(onClick = vm::openCards)
            .heightIn(min = 40.dp)
            .padding(horizontal = pad, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text("Card to pay", color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(horizontalAlignment = Alignment.End) {
            Text(Money.format(Billing.totalOutstanding(list)), style = MaterialTheme.typography.titleMedium)
            Text(
                Billing.dueLine(list, today),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(" ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Each card: its last statement (the bill to pay) and what is on it since (the next bill). */
@Composable
private fun CardsView(vm: HistoryViewModel, today: LocalDate) {
    val statuses by vm.cardStatuses.collectAsStateWithLifecycle()
    val pad = screenPadding()
    Column(Modifier.fillMaxSize()) {
        ViewHeader("Credit cards", vm::closeCards, pad)
        val list = statuses?.let(Billing::shown) ?: return@Column
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(list, key = { it.card.id }) { s ->
                Text(
                    s.card.name,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.padding(start = pad, end = pad, top = 8.dp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val due = s.statement.due
                val left = s.remainingPaise
                val state = when {
                    s.statementPaise == 0L -> "nothing to pay"
                    left == 0L -> "paid"
                    s.overdue -> "overdue, was due ${Input.shortDate(due!!, today)}"
                    due != null -> "due ${Input.shortDate(due, today)}"
                    else -> "to pay"
                }
                CardLine("Statement ${Input.shortDate(s.statement.end, today)} · $state", left, muted = left == 0L, pad) {
                    vm.openCycle(s.card, s.statement)
                }
                if (s.paidPaise > 0) {
                    val extra = if (s.creditPaise > 0) " (${Money.format(s.creditPaise)} extra)" else ""
                    Muted("Paid ${Money.format(s.paidPaise)} of ${Money.format(s.statementPaise)}$extra", pad)
                }
                CardLine("Unbilled · closes ${Input.shortDate(s.current.end, today)}", s.currentPaise, muted = true, pad) {
                    vm.openCycle(s.card, s.current)
                }
                TextButton(
                    onClick = { vm.startPayment(s) },
                    modifier = Modifier.padding(horizontal = pad / 2).focusOutline(),
                ) { Text("Record payment") }
            }
            item {
                Muted(
                    "Card purchases already count in your spending on the day you buy. A bill payment is a " +
                        "transfer: record it here, or add it under CC Card bill and choose which card it pays. " +
                        "Payments made after a statement date go towards that statement.",
                    pad,
                )
            }
        }
    }
}

@Composable
private fun CardLine(label: String, paise: Long, muted: Boolean, pad: Dp, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = pad, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
        Text(Money.format(paise), color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
        Text(" ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One billing cycle of one card and its purchases. ‹ › step to the previous or next cycle. */
@Composable
private fun CycleView(vm: HistoryViewModel, open: HistoryViewModel.CardCycle, today: LocalDate, byId: Map<Long, Category>) {
    val entries by vm.cycleEntries.collectAsStateWithLifecycle()
    val pad = screenPadding()
    val cycle = open.cycle
    Column(Modifier.fillMaxSize()) {
        ViewHeader(open.card.name, vm::closeCycle, pad)
        Row(Modifier.fillMaxWidth().padding(horizontal = pad / 2), verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { vm.stepCycle(false) }, modifier = Modifier.focusOutline()) { Text("‹") }
            Text(
                Input.rangeLabel(cycle.start, cycle.end, today),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            TextButton(
                onClick = { vm.stepCycle(true) },
                enabled = cycle.end.isBefore(today), // up to the cycle open today
                modifier = Modifier.focusOutline(),
            ) { Text("›") }
        }
        val list = entries ?: return@Column
        BigTotal(list.sumOf { it.amountPaise }, 0L, pad)
        val status = when {
            today in cycle -> "Unbilled: statement on ${Input.shortDate(cycle.end, today)}"
            cycle.start.isAfter(today) -> "Future cycle"
            cycle.due != null -> "Statement ${Input.shortDate(cycle.end, today)}, due ${Input.shortDate(cycle.due, today)}"
            else -> "Statement ${Input.shortDate(cycle.end, today)}"
        }
        Muted(status, pad)
        LazyColumn(Modifier.weight(1f).fillMaxWidth()) {
            items(list, key = { it.id }) { e ->
                EntryRow(e, byId[e.categoryId], pad, onClick = { vm.select(e) }, onDelete = { vm.requestDelete(e) }, showDate = today)
            }
            if (list.isEmpty()) item { Muted("No purchases on this card in this cycle", pad) }
        }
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

/** A day, week or month total. Tapping it opens that period; focusable for the D-pad either way. */
@Composable
private fun TotalRow(label: String, counted: Long, excluded: Long, pad: Dp, card: Long = 0, onClick: (() -> Unit)?) {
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
            if (card != 0L) {
                Text("card ${Money.format(card)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
private fun EntryRow(expense: Expense, category: Category?, pad: Dp, onClick: () -> Unit, onDelete: () -> Unit, showDate: LocalDate? = null) {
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
            if (showDate != null) Text(Input.shortDate(expense.date, showDate), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                expense.description.ifEmpty { category?.name ?: "" },
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = if (expense.description.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            if (expense.paysCardId != null) Text("bill", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (expense.cardId != null) Text("card", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                Money.format(expense.amountPaise),
                color = if (excluded) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun EntryDetails(e: Expense, category: Category?, today: LocalDate, cardName: String?, paysName: String? = null) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(Input.dateLabel(e.date, today))
        Text(category?.let { "${it.code}  ${it.name}" } ?: "?")
        if (e.description.isNotEmpty()) Text(e.description, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (e.cardId != null) Text("Paid with ${cardName ?: "card"}", color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (e.paysCardId != null) Text("Pays the ${paysName ?: "card"} bill", color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EntryActionsDialog(e: Expense, category: Category?, cardName: String?, today: LocalDate, onEdit: () -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(Money.format(e.amountPaise)) },
        text = { EntryDetails(e, category, today, cardName, e.paysCardId?.let(LocalCardNames.current::get)) },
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
private fun ConfirmDeleteDialog(e: Expense, category: Category?, cardName: String?, today: LocalDate, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete ${Money.format(e.amountPaise)}?") },
        text = { EntryDetails(e, category, today, cardName, e.paysCardId?.let(LocalCardNames.current::get)) },
        confirmButton = { TextButton(onClick = onConfirm, modifier = Modifier.focusOutline()) { Text("Delete") } },
        dismissButton = { TextButton(onClick = onDismiss, modifier = Modifier.focusOutline()) { Text("Cancel") } },
    )
}

/** Card names for entry details, provided once by HistoryScreen rather than threaded through every dialog. */
private val LocalCardNames = staticCompositionLocalOf<Map<Long, String>> { emptyMap() }

/** Amount (the statement's remainder to start with) and date of a bill payment from the bank. */
@Composable
private fun PaymentDialog(vm: HistoryViewModel, status: CardStatus, today: LocalDate) {
    var amount by rememberSaveable(status.card.id) {
        mutableStateOf(status.remainingPaise.takeIf { it > 0 }?.let(Money::toPlainRupees) ?: "")
    }
    var date by rememberSaveable(status.card.id) { mutableStateOf(today.toEpochDay()) }
    AlertDialog(
        onDismissRequest = vm::cancelPayment,
        title = { Text("Pay ${status.card.name}") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = amount,
                    onValueChange = { amount = Input.sanitizeAmount(amount, it) },
                    label = { Text("Amount paid") },
                    prefix = { Text("₹") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                DateRow(date = LocalDate.ofEpochDay(date), today = today, onChange = { date = it.toEpochDay() }, typedEntry = true)
                Text(
                    "Logged under your card bill category, which is left out of totals.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                vm.payError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.recordPayment(amount, LocalDate.ofEpochDay(date)) }, modifier = Modifier.focusOutline()) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = vm::cancelPayment, modifier = Modifier.focusOutline()) { Text("Cancel") } },
    )
}
