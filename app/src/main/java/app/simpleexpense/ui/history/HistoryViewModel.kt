package app.simpleexpense.ui.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.simpleexpense.data.Card
import app.simpleexpense.data.Category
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

    /** Per-day totals for the last 12 months: one small aggregated query feeds every tab. */
    private val totals: StateFlow<List<DayTotal>?> = _today
        .flatMapLatest { repository.observeDailyTotals(Overview.totalsStart(it), it) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val _tab = MutableStateFlow(PeriodType.DAY)
    val tab: StateFlow<PeriodType> = _tab.asStateFlow()
    fun selectTab(type: PeriodType) { _tab.value = type }

    /** Rows of the current tab; null until the first query returns. */
    val rows: StateFlow<List<Bucket>?> = combine(totals, _tab, _today) { t, type, today ->
        t?.let { Overview.buckets(type, it, today) }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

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

    data class RangeState(val total: Bucket, val days: List<Bucket>)

    /** The open week or month: its total and its days. Queried separately, as it may be older than 12 months. */
    val range: StateFlow<RangeState?> = combine(top, _today) { p, today -> p to today }
        .flatMapLatest { (p, today) ->
            if (p == null || p.type == PeriodType.DAY) {
                flowOf(null)
            } else {
                repository.observeDailyTotals(p.start, p.endInclusive).map { t ->
                    RangeState(Overview.total(p, t, today), Overview.daysIn(p, t, today))
                }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The open day's entries: the only place History loads individual expenses. */
    val daySummary: StateFlow<PeriodSummary?> = top.flatMapLatest { p ->
        if (p?.type != PeriodType.DAY) {
            flowOf(null)
        } else {
            combine(repository.observeExpenses(p.start, p.start), categories) { e, c -> Totals.summarize(e, c) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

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
            repository.updateExpense(
                original.copy(date = v.date, amountPaise = v.amountPaise, description = v.description, categoryId = v.categoryId, cardId = v.cardId, paysCardId = v.paysCardId),
            )
        }
        return true
    }

    /** Delete from the editor: still asks first. */
    fun deleteEditing() {
        editing?.let { pendingDelete = it }
    }
}
