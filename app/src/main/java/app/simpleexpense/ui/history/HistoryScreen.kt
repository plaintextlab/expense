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
import app.simpleexpense.domain.Billing
import app.simpleexpense.domain.Bucket
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Period
import app.simpleexpense.domain.PeriodType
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

    Column(Modifier.fillMaxSize()) {
        Box(Modifier.weight(1f)) {
            val editing = vm.editing
            val top = stack.lastOrNull()
            when {
                editing != null -> {
                    BackHandler { vm.cancelEdit() }
                    EditExpenseScreen(vm, vm.editCategories(categories))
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
                else -> DashboardView(vm, today, byId)
            }
        }
        SnackbarHost(snackbar)
    }
    }
}

/**
 * The first thing History shows: this month at a glance. Totals include credit card purchases
 * (they are spending on the day you buy); transfers such as cash withdrawals and card bills are
 * left out. Individual entries wait for the calendar.
 */
@Composable
private fun DashboardView(vm: HistoryViewModel, today: LocalDate, byId: Map<Long, Category>) {
    val dash by vm.dashboard.collectAsStateWithLifecycle()
    val topExpenses by vm.topExpenses.collectAsStateWithLifecycle()
    val topCategories by vm.topCategories.collectAsStateWithLifecycle()
    val pad = screenPadding()
    val d = dash ?: return
    LazyColumn(Modifier.fillMaxSize()) {
        item {
            Text(
                Input.monthLabel(YearMonth.from(today), today),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = pad, end = pad, top = 8.dp),
            )
            SummaryLine("Spent today", d.today.countedPaise, pad)
            SummaryLine("Spent this month", d.month.countedPaise, pad, big = true)
            SummaryLine("On credit cards this month", d.month.cardPaise, pad)
            Muted("Totals include card purchases. Transfers (cash withdrawals, card bills) are left out.", pad)
            Button(
                onClick = vm::openCalendar,
                modifier = Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 8.dp).focusOutline(),
            ) { Text("Calendar: day, month, year") }
        }
        item { TableTitle("Top 5 expenses this month", pad) }
        val expenses = topExpenses.orEmpty()
        if (expenses.isEmpty()) item { Muted("Nothing yet this month", pad) }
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
        item { TableTitle("Top 3 categories this month", pad) }
        val cats = topCategories.orEmpty()
        if (cats.isEmpty()) item { Muted("Nothing yet this month", pad) }
        items(cats, key = { "cat-${it.categoryId}" }) { t ->
            val c = byId[t.categoryId]
            val share = if (d.month.countedPaise > 0) (t.paise * 100 / d.month.countedPaise) else 0
            TableRow(pad, onClick = null) {
                Text(c?.code ?: "?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(32.dp))
                Column(Modifier.weight(1f)) {
                    Text(c?.name ?: "", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${t.entries} ${if (t.entries == 1) "entry" else "entries"} · $share%",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(Money.format(t.paise))
            }
        }
        item {
            Spacer(Modifier.height(8.dp))
            CardDueRow(vm, pad, today)
            Spacer(Modifier.height(16.dp))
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
        }
    }
}


/** "Credit cards" at the top of History: what is due now and what is unbilled. Hidden until a card exists. */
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
        Text("Credit cards", modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Column(horizontalAlignment = Alignment.End) {
            Text("${Money.format(Billing.totalDue(list))} due")
            Text(
                "${Money.format(Billing.totalUnbilled(list))} unbilled · ${Money.format(Billing.totalOutstanding(list))} in all",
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
