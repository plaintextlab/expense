package app.simpleexpense.ui.history

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.simpleexpense.data.Category
import app.simpleexpense.data.Expense
import app.simpleexpense.data.ExpenseRepository
import app.simpleexpense.domain.Money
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
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class HistoryViewModel(
    private val repository: ExpenseRepository,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    private val _period = MutableStateFlow(Period.of(PeriodType.MONTH, today()))
    val period: StateFlow<Period> = _period.asStateFlow()

    val categories: StateFlow<List<Category>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    data class UiState(
        val summary: PeriodSummary,
        val categoriesById: Map<Long, Category>,
        val loaded: Boolean,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    val state: StateFlow<UiState> =
        combine(_period.flatMapLatest { repository.observeExpenses(it) }, categories) { expenses, cats ->
            UiState(Totals.summarize(expenses, cats), cats.associateBy { it.id }, loaded = true)
        }.stateIn(
            viewModelScope,
            SharingStarted.WhileSubscribed(5_000),
            UiState(Totals.summarize(emptyList(), emptyList()), emptyMap(), loaded = false),
        )

    val todayDate: LocalDate get() = today()

    fun setType(type: PeriodType) {
        val p = _period.value
        if (p.type == type) return
        // Keep today in view if it is; otherwise stay where the user was.
        val anchor = if (today() in p) today() else p.start
        _period.value = Period.of(type, anchor)
    }

    fun previous() { _period.value = _period.value.previous() }
    fun next() { _period.value = _period.value.next() }
    fun goToToday() { _period.value = Period.of(_period.value.type, today()) }

    // ---- delete with undo ----

    sealed interface Event {
        data class Deleted(val expense: Expense, val text: String) : Event
    }

    private val events = Channel<Event>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    fun delete(expense: Expense) {
        viewModelScope.launch {
            repository.deleteExpense(expense)
            val code = state.value.categoriesById[expense.categoryId]?.code
            events.send(Event.Deleted(expense, "Deleted ${Money.format(expense.amountPaise)}" + (code?.let { " · $it" } ?: "")))
        }
    }

    fun undoDelete(expense: Expense) {
        viewModelScope.launch { repository.restoreExpense(expense) }
    }

    // ---- editing ----

    var editing by mutableStateOf<Expense?>(null)
        private set
    val form = ExpenseFormState(today())

    fun startEdit(expense: Expense) {
        form.load(expense)
        editing = expense
    }

    fun cancelEdit() {
        editing = null
    }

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

    fun deleteEditing() {
        val original = editing ?: return
        editing = null
        delete(original)
    }
}
