package app.simpleexpense.ui.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.simpleexpense.data.Category
import app.simpleexpense.data.DayTotal
import app.simpleexpense.data.Expense
import app.simpleexpense.data.ExpenseRepository
import app.simpleexpense.domain.DayGroup
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.MonthTotal
import app.simpleexpense.domain.Overview
import app.simpleexpense.domain.PeriodSummary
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
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * History shows a bounded overview (3 days of entries, 7 daily totals, 12 monthly totals)
 * so it stays fast however much data there is. Any other day is opened by date.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel(
    private val repository: ExpenseRepository,
    private val clock: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _today = MutableStateFlow(clock())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    /** Called on resume, so the overview moves on after midnight. */
    fun refreshToday() {
        _today.value = clock()
    }

    val categories: StateFlow<List<Category>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val categoriesById: StateFlow<Map<Long, Category>> = categories.map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    data class OverviewState(
        val recent: List<DayGroup>,
        val daily: List<DayTotal>,
        val monthly: List<MonthTotal>,
        val loaded: Boolean,
    )

    val overview: StateFlow<OverviewState> = _today.flatMapLatest { today ->
        val recentEntries = repository.observeExpenses(Overview.recentStart(today), today)
        val totals = repository.observeDailyTotals(Overview.totalsStart(today), today)
        combine(recentEntries, totals, categories) { entries, dayTotals, cats ->
            OverviewState(
                recent = Overview.recentDays(entries, cats, today),
                daily = Overview.dailyTotals(dayTotals, today),
                monthly = Overview.monthlyTotals(dayTotals, today),
                loaded = true,
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), OverviewState(emptyList(), emptyList(), emptyList(), false))

    // ---- one day, opened from a daily total or by entering a date ----

    private val _day = MutableStateFlow<LocalDate?>(null)
    val day: StateFlow<LocalDate?> = _day.asStateFlow()

    val daySummary: StateFlow<PeriodSummary?> = _day.flatMapLatest { date ->
        if (date == null) {
            flowOf(null)
        } else {
            combine(repository.observeExpenses(date, date), categories) { e, c -> Totals.summarize(e, c) }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun openDay(date: LocalDate) { _day.value = date }
    fun closeDay() { _day.value = null }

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
    }

    private val events = Channel<Event>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    fun undoDelete(expense: Expense) {
        viewModelScope.launch { repository.restoreExpense(expense) }
    }

    // ---- editing ----

    var editing by mutableStateOf<Expense?>(null)
        private set
    val form = ExpenseFormState(clock())

    fun startEdit(expense: Expense) {
        selected = null
        form.load(expense)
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
                original.copy(date = v.date, amountPaise = v.amountPaise, description = v.description, categoryId = v.categoryId),
            )
        }
        return true
    }

    /** Delete from the editor: still asks first. */
    fun deleteEditing() {
        editing?.let { pendingDelete = it }
    }
}
