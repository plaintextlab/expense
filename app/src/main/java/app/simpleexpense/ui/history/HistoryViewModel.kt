package app.simpleexpense.ui.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.simpleexpense.data.Card
import app.simpleexpense.data.Category
import app.simpleexpense.data.CategoryTotal
import app.simpleexpense.data.DayTotal
import app.simpleexpense.data.Expense
import app.simpleexpense.data.ExpenseRepository
import app.simpleexpense.domain.Billing
import app.simpleexpense.domain.Bucket
import app.simpleexpense.domain.CardStatus
import app.simpleexpense.domain.Cycle
import app.simpleexpense.domain.DescriptionUse
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Overview
import app.simpleexpense.domain.Period
import app.simpleexpense.domain.PeriodSummary
import app.simpleexpense.domain.PeriodType
import app.simpleexpense.domain.Totals
import app.simpleexpense.ui.common.ExpenseFormState
import app.simpleexpense.ui.common.IncomeFormState
import app.simpleexpense.data.Income
import app.simpleexpense.domain.BudgetSummary
import app.simpleexpense.domain.Budgets
import app.simpleexpense.domain.PayPeriod
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.YearMonth

/**
 * History is totals first: Daily / Weekly / Monthly rows built from per-day sums that SQLite
 * computes. Opening a week or month lists its days; only opening a single day loads entries.
 *
 * Flows are shared [SharingStarted.Lazily]: once loaded they stay live for the app's lifetime,
 * so coming back to the tab shows the numbers instantly instead of querying again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val repository: ExpenseRepository,
    private val clock: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _today = MutableStateFlow(clock())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    /** Called on resume, so the rows move on after midnight. */
    fun refreshToday() {
        _today.value = clock()
    }

    val categories: StateFlow<List<Category>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val categoriesById: StateFlow<Map<Long, Category>> = categories.map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    // ---- dashboard: this pay period at a glance ----

    /** Today with the pay period it falls in: from the salary day, or the last salary received. */
    private data class Span(val today: LocalDate, val period: PayPeriod)

    private val span: StateFlow<Span?> = _today
        .flatMapLatest { today -> repository.observePayPeriod(today).map { Span(today, it) } }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val payPeriod: StateFlow<PayPeriod?> = span.map { it?.period }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    private fun <T> overPeriod(query: (start: LocalDate, today: LocalDate) -> kotlinx.coroutines.flow.Flow<T>) =
        span.flatMapLatest { s -> if (s == null) flowOf(null) else query(s.period.start, s.today) }

    data class Dashboard(val today: Bucket, val period: Bucket)

    /** Per-day totals for the period so far: feeds today's and the period's figures. */
    val dashboard: StateFlow<Dashboard?> = overPeriod { start, today ->
        repository.observeDailyTotals(start, today).map { t ->
            fun bucket(days: List<DayTotal>, p: Period) = Bucket(p, days.sumOf { it.countedPaise }, days.sumOf { it.excludedPaise }, days.sumOf { it.cardPaise })
            Dashboard(
                today = bucket(t.filter { it.date == today }, Period.of(PeriodType.DAY, today)),
                period = bucket(t, Period.of(PeriodType.MONTH, today)),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** The period's five biggest counted expenses. */
    val topExpenses: StateFlow<List<Expense>?> = overPeriod { start, today -> repository.observeTopExpenses(start, today, 5) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** Counted spending per category this period, largest first: the ring, its list and every budget. */
    val categoryTotals: StateFlow<List<CategoryTotal>?> = overPeriod { start, today -> repository.observeCategoryTotals(start, today) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** Each budgeted category: spent, left or over, for this period. */
    val budgets: StateFlow<BudgetSummary?> = combine(categories, categoryTotals) { c, t -> t?.let { Budgets.summarize(c, it) } }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** Income received this period so far, newest first. */
    val periodIncome: StateFlow<List<Income>?> = overPeriod { start, today -> repository.observeIncome(start, today) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    // ---- one category's entries this period, opened from the ring or its list ----

    private val _openCategory = MutableStateFlow<Long?>(null)
    val openCategory: StateFlow<Long?> = _openCategory.asStateFlow()
    fun openCategory(id: Long) { _openCategory.value = id }
    fun closeCategory() { _openCategory.value = null }

    val categoryEntries: StateFlow<List<Expense>?> = _openCategory.flatMapLatest { id ->
        if (id == null) flowOf(null) else overPeriod { start, today -> repository.observeCategoryExpenses(id, start, today) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- investments: what was put in this period and in all, and the list ----

    val periodInvested: StateFlow<Long?> = overPeriod { start, today -> repository.observeInvested(start, today) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val totalInvested: StateFlow<Long?> = overPeriod { _, today -> repository.observeInvested(LocalDate.of(1900, 1, 1), today) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val _investmentsOpen = MutableStateFlow(false)
    val investmentsOpen: StateFlow<Boolean> = _investmentsOpen.asStateFlow()
    fun openInvestments() { _investmentsOpen.value = true }
    fun closeInvestments() { _investmentsOpen.value = false }

    val investments: StateFlow<List<Expense>?> = _investmentsOpen.flatMapLatest { open ->
        if (open) repository.observeInvestments() else flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- income: the list, and edit / delete ----

    private val _incomeOpen = MutableStateFlow(false)
    val incomeOpen: StateFlow<Boolean> = _incomeOpen.asStateFlow()
    fun openIncome() { _incomeOpen.value = true }
    fun closeIncome() { _incomeOpen.value = false }

    /** The latest income entries, for the income list. */
    val recentIncome: StateFlow<List<Income>?> = _incomeOpen.flatMapLatest { open ->
        if (open) repository.observeRecentIncome(200) else flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    var selectedIncome by mutableStateOf<Income?>(null)
        private set
    var pendingIncomeDelete by mutableStateOf<Income?>(null)
        private set
    /** Non-null while the income editor is open. */
    var editingIncome by mutableStateOf<Income?>(null)
        private set
    val incomeForm = IncomeFormState(clock())

    fun selectIncome(i: Income) { selectedIncome = i }
    fun clearIncomeSelection() { selectedIncome = null }

    fun startIncomeEdit(i: Income) {
        selectedIncome = null
        incomeForm.load(i)
        editingIncome = i
    }

    fun cancelIncomeEdit() { editingIncome = null }

    fun saveIncomeEdit() {
        val original = editingIncome ?: return
        val v = incomeForm.validate() ?: return
        editingIncome = null
        viewModelScope.launch {
            repository.updateIncome(original.copy(date = v.date, amountPaise = v.amountPaise, description = v.description, isSalary = v.isSalary))
        }
    }

    fun requestIncomeDelete(i: Income) {
        selectedIncome = null
        pendingIncomeDelete = i
    }

    fun cancelIncomeDelete() { pendingIncomeDelete = null }

    fun confirmIncomeDelete() {
        val i = pendingIncomeDelete ?: return
        pendingIncomeDelete = null
        if (editingIncome?.id == i.id) editingIncome = null
        viewModelScope.launch {
            repository.deleteIncome(i)
            events.send(Event.IncomeDeleted(i, "Deleted income ${Money.format(i.amountPaise)}"))
        }
    }

    fun undoIncomeDelete(i: Income) {
        viewModelScope.launch { repository.restoreIncome(i) }
    }

    // ---- calendar: a month of day totals, or a year of month totals ----

    sealed interface CalendarMode {
        data class Month(val month: YearMonth) : CalendarMode
        data class Year(val year: Int) : CalendarMode
    }

    private val _calendar = MutableStateFlow<CalendarMode?>(null)
    val calendar: StateFlow<CalendarMode?> = _calendar.asStateFlow()

    fun openCalendar() { _calendar.value = CalendarMode.Month(YearMonth.from(_today.value)) }
    fun closeCalendar() { _calendar.value = null }
    fun showYear(year: Int) { _calendar.value = CalendarMode.Year(year) }
    fun showMonth(month: YearMonth) { _calendar.value = CalendarMode.Month(month) }

    /** ‹ › in the calendar: a month back or forward, or a year in the year view. */
    fun stepCalendar(forward: Boolean) = _calendar.update { mode ->
        val d = if (forward) 1L else -1L
        when (mode) {
            is CalendarMode.Month -> CalendarMode.Month(mode.month.plusMonths(d))
            is CalendarMode.Year -> CalendarMode.Year(mode.year + d.toInt())
            null -> null
        }
    }

    /** Per-day totals for what the calendar shows, by date. */
    val calendarTotals: StateFlow<Map<LocalDate, DayTotal>?> = _calendar.flatMapLatest { mode ->
        val range = when (mode) {
            null -> null
            is CalendarMode.Month -> mode.month.atDay(1) to mode.month.atEndOfMonth()
            is CalendarMode.Year -> LocalDate.of(mode.year, 1, 1) to LocalDate.of(mode.year, 12, 31)
        }
        if (range == null) {
            flowOf(null)
        } else {
            repository.observeDailyTotals(range.first, range.second).map { list -> list.associateBy { it.date } }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- credit cards: each card's statement and unbilled amount, then one cycle's purchases ----

    val cards: StateFlow<List<Card>> = repository.observeCards()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Every card as of today; null until loaded. */
    val cardStatuses: StateFlow<List<CardStatus>?> = _today
        .flatMapLatest { repository.observeCardStatuses(it) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val _cardsOpen = MutableStateFlow(false)
    val cardsOpen: StateFlow<Boolean> = _cardsOpen.asStateFlow()
    fun openCards() { _cardsOpen.value = true }
    fun closeCards() { _cardsOpen.value = false }

    data class CardCycle(val card: Card, val cycle: Cycle)

    private val _cardCycle = MutableStateFlow<CardCycle?>(null)
    val cardCycle: StateFlow<CardCycle?> = _cardCycle.asStateFlow()
    fun openCycle(card: Card, cycle: Cycle) { _cardCycle.value = CardCycle(card, cycle) }
    fun closeCycle() { _cardCycle.value = null }
    fun stepCycle(forward: Boolean) = _cardCycle.update { c ->
        c?.copy(cycle = if (forward) Billing.next(c.cycle, c.card) else Billing.previous(c.cycle, c.card))
    }

    val cycleEntries: StateFlow<List<Expense>?> = _cardCycle.flatMapLatest { c ->
        if (c == null) flowOf(null) else repository.observeCardExpenses(c.card.id, c.cycle)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    // ---- drill-down: a stack of opened periods (week/month -> its days; day -> its entries) ----

    private val _stack = MutableStateFlow<List<Period>>(emptyList())
    val stack: StateFlow<List<Period>> = _stack.asStateFlow()

    fun open(period: Period) = _stack.update { it + period }

    /** Go to date / step with ‹ ›: replaces an open day rather than piling them up. */
    fun openDay(date: LocalDate) = _stack.update { s ->
        val day = Period.of(PeriodType.DAY, date)
        if (s.lastOrNull()?.type == PeriodType.DAY) s.dropLast(1) + day else s + day
    }

    fun back() = _stack.update { it.dropLast(1) }

    private val top = _stack.map { it.lastOrNull() }

    /** The open day's entries: the only place History loads individual expenses. */
    val daySummary: StateFlow<PeriodSummary?> = top.flatMapLatest { p ->
        if (p?.type != PeriodType.DAY) {
            flowOf(null)
        } else {
            combine(repository.observeExpenses(p.start, p.start), categories) { e, c -> Totals.summarize(e, c) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The open day's income, listed under its expenses. */
    val dayIncome: StateFlow<List<Income>> = top.flatMapLatest { p ->
        if (p?.type != PeriodType.DAY) flowOf(emptyList()) else repository.observeIncome(p.start, p.start)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- entry actions: tap shows Edit / Delete; every delete is confirmed first ----

    /** The entry whose Edit / Delete choice is showing. */
    var selected by mutableStateOf<Expense?>(null)
        private set

    /** The entry waiting for delete confirmation. */
    var pendingDelete by mutableStateOf<Expense?>(null)
        private set

    fun select(expense: Expense) { selected = expense }
    fun clearSelection() { selected = null }

    fun requestDelete(expense: Expense) {
        selected = null
        pendingDelete = expense
    }

    fun cancelDelete() { pendingDelete = null }

    fun confirmDelete() {
        val e = pendingDelete ?: return
        pendingDelete = null
        if (editing?.id == e.id) editing = null
        viewModelScope.launch {
            repository.deleteExpense(e)
            val code = categoriesById.value[e.categoryId]?.code
            events.send(Event.Deleted(e, "Deleted ${Money.format(e.amountPaise)}" + (code?.let { " · $it" } ?: "")))
        }
    }

    sealed interface Event {
        data class Deleted(val expense: Expense, val text: String) : Event
        data class Paid(val expense: Expense, val text: String) : Event
        data class IncomeDeleted(val income: Income, val text: String) : Event
    }

    private val events = Channel<Event>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    fun undoDelete(expense: Expense) {
        viewModelScope.launch { repository.restoreExpense(expense) }
    }

    // ---- recording a card bill payment ----

    /** The card whose "Record payment" dialog is open. */
    var paying by mutableStateOf<CardStatus?>(null)
        private set
    var payError by mutableStateOf<String?>(null)
        private set

    fun startPayment(status: CardStatus) { payError = null; paying = status }
    fun cancelPayment() { paying = null }

    fun recordPayment(amountText: String, date: LocalDate) {
        val s = paying ?: return
        val paise = Money.parseRupees(amountText)
        if (paise == null || paise <= 0) { payError = "Enter an amount"; return }
        viewModelScope.launch {
            val e = repository.recordCardPayment(s.card, date, paise)
            if (e == null) {
                payError = "Add a category excluded from totals (like CC Card bill) to log bill payments under."
            } else {
                paying = null
                events.send(Event.Paid(e, "Paid ${Money.format(paise)} to ${s.card.name}"))
            }
        }
    }

    fun undoPayment(expense: Expense) {
        viewModelScope.launch { repository.deleteExpense(expense) }
    }

    // ---- editing ----

    var editing by mutableStateOf<Expense?>(null)
        private set
    val categoryUsage: StateFlow<Map<Long, Int>> = repository.observeCategoryUsage()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())
    val descriptions: StateFlow<List<DescriptionUse>> = repository.observeDescriptionUses()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())
    val form = ExpenseFormState(clock())

    fun startEdit(expense: Expense) {
        selected = null
        form.load(expense, categoriesById.value[expense.categoryId])
        editing = expense
    }

    fun cancelEdit() { editing = null }

    /** Categories offered while editing: the active ones, plus the entry's own if it is archived. */
    fun editCategories(all: List<Category>): List<Category> {
        val currentId = editing?.categoryId
        return all.filter { !it.archived || it.id == currentId }
    }

    fun saveEdit(): Boolean {
        val original = editing ?: return false
        val v = form.validate() ?: return false
        editing = null
        viewModelScope.launch {
            val cardId = if (v.onCard) v.cardId ?: repository.defaultCard(v.date) else null
            repository.updateExpense(
                original.copy(date = v.date, amountPaise = v.amountPaise, description = v.description, categoryId = v.categoryId, cardId = cardId, paysCardId = v.paysCardId),
            )
        }
        return true
    }

    /** Delete from the editor: still asks first. */
    fun deleteEditing() {
        editing?.let { pendingDelete = it }
    }
}
