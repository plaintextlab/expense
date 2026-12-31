package app.simpleexpense.ui.add

import app.simpleexpense.data.Expense
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.simpleexpense.data.Card
import app.simpleexpense.data.Category
import app.simpleexpense.data.ExpenseRepository
import app.simpleexpense.domain.DescriptionUse
import app.simpleexpense.domain.Money
import app.simpleexpense.ui.common.ExpenseFormState
import app.simpleexpense.ui.common.IncomeFormState
import app.simpleexpense.data.Income
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate

class AddViewModel(
    private val repository: ExpenseRepository,
    private val today: () -> LocalDate = LocalDate::now,
) : ViewModel() {

    /** Every category, archived included: for labelling entries already made. */
    val allCategories: StateFlow<List<Category>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Pickable categories: not archived, in the user's order. */
    val categories: StateFlow<List<Category>> = repository.observeCategories()
        .map { list -> list.filterNot { it.archived } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** For the category search: most used categories first. */
    val categoryUsage: StateFlow<Map<Long, Int>> = repository.observeCategoryUsage()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    /** All cards; the picker shows the active ones. */
    val cards: StateFlow<List<Card>> = repository.observeCards()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    /** Past descriptions for suggestions, most used first. */
    val descriptions: StateFlow<List<DescriptionUse>> = repository.observeDescriptionUses()
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyList())

    val form = ExpenseFormState(today())

    /** Entries already on the form's date, newest first: shown under the form, and follow date changes. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val dayEntries: StateFlow<List<Expense>?> = snapshotFlow { form.date }
        .flatMapLatest { d -> repository.observeExpenses(d, d) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** Today, moved on in [refreshToday] so the pay period follows the date. */
    private val todayFlow = MutableStateFlow(today())

    /** Expense or income: which form the Add screen shows. */
    enum class Mode { EXPENSE, INCOME }

    var mode by mutableStateOf(Mode.EXPENSE)

    val incomeForm = IncomeFormState(today())

    /** Income already on the income form's date. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val dayIncome: StateFlow<List<Income>?> = snapshotFlow { incomeForm.date }
        .flatMapLatest { d -> repository.observeIncome(d, d) }
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    /** Spending per category in today's pay period, for the "left in budget" hint under the category. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val periodSpent: StateFlow<Map<Long, Long>> = todayFlow.flatMapLatest { repository.observePayPeriod(it) }
        .flatMapLatest { p -> repository.observeCategoryTotals(p.start, p.endInclusive) }
        .map { list -> list.associate { it.categoryId to it.paise } }
        .stateIn(viewModelScope, SharingStarted.Lazily, emptyMap())

    /** True until the user picks a date, so the form rolls over to the new day after midnight. */
    private var dateFollowsToday = true
    private var incomeDateFollowsToday = true

    sealed interface Event {
        data class Saved(val id: Long, val text: String) : Event
        data class IncomeSaved(val id: Long, val text: String) : Event
    }

    private val events = Channel<Event>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    val todayDate: LocalDate get() = today()

    fun onDateChange(newDate: LocalDate) {
        form.date = newDate
        dateFollowsToday = newDate == today()
    }

    /** Called on resume: if the date was never chosen by hand, keep it on today. */
    fun refreshToday() {
        if (dateFollowsToday) form.date = today()
        if (incomeDateFollowsToday) incomeForm.date = today()
        todayFlow.value = today()
    }

    fun onIncomeDateChange(newDate: LocalDate) {
        incomeForm.date = newDate
        incomeDateFollowsToday = newDate == today()
    }

    /** @return true if saved. Clears amount and description; keeps the date. */
    fun saveIncome(): Boolean {
        val v = incomeForm.validate() ?: return false
        incomeForm.clear()
        viewModelScope.launch {
            val id = repository.addIncome(v.date, v.amountPaise, v.description, v.isSalary)
            val text = "Saved income ${Money.format(v.amountPaise)}" + if (v.isSalary) " · new pay period" else ""
            events.send(Event.IncomeSaved(id, text))
        }
        return true
    }

    fun undoIncome(id: Long) {
        viewModelScope.launch {
            repository.deleteIncomeById(id)
        }
    }

    /** @return true if saved. Clears amount, description and category; keeps the date. */
    fun save(): Boolean {
        val v = form.validate() ?: return false
        val category = categories.value.firstOrNull { it.id == v.categoryId }
        form.clear()
        viewModelScope.launch {
            val cardId = if (v.onCard) v.cardId ?: repository.defaultCard(v.date) else null
            val id = repository.addExpense(v.date, v.amountPaise, v.description, v.categoryId, cardId, v.paysCardId)
            val label = buildString {
                append("Saved ").append(Money.format(v.amountPaise))
                if (category != null) append(" · ").append(category.code)
                if (v.onCard) append(" · on card")
            }
            events.send(Event.Saved(id, label))
        }
        return true
    }

    fun undo(id: Long) {
        viewModelScope.launch {
            repository.getExpense(id)?.let { repository.deleteExpense(it) }
        }
    }
}
