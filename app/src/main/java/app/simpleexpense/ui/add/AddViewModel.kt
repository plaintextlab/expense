package app.simpleexpense.ui.add

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.simpleexpense.data.Category
import app.simpleexpense.data.ExpenseRepository
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.SharingStarted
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

    /** Pickable categories: not archived, in the user's order. */
    val categories: StateFlow<List<Category>> = repository.observeCategories()
        .map { list -> list.filterNot { it.archived } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // Form fields are Compose state (not a StateFlow) so text fields never lag a frame behind typing.
    var date by mutableStateOf(today())
        private set
    var amount by mutableStateOf("")
        private set
    var description by mutableStateOf("")
        private set
    var categoryId by mutableStateOf<Long?>(null)
        private set
    var amountError by mutableStateOf<String?>(null)
        private set
    var categoryError by mutableStateOf<String?>(null)
        private set

    /** True until the user picks a date, so the form rolls over to the new day after midnight. */
    private var dateFollowsToday = true

    sealed interface Event {
        data class Saved(val id: Long, val text: String) : Event
    }

    private val events = Channel<Event>(Channel.BUFFERED)
    val eventFlow = events.receiveAsFlow()

    val todayDate: LocalDate get() = today()

    fun onAmountChange(text: String) {
        amount = Input.sanitizeAmount(amount, text)
        amountError = null
    }

    fun onDescriptionChange(text: String) {
        description = text.replace('\n', ' ')
    }

    fun onCategorySelect(id: Long) {
        categoryId = if (categoryId == id) null else id
        categoryError = null
    }

    fun onDateChange(newDate: LocalDate) {
        date = newDate
        dateFollowsToday = newDate == today()
    }

    fun shiftDate(days: Long) = onDateChange(date.plusDays(days))

    /** Called on resume: if the date was never chosen by hand, keep it on today. */
    fun refreshToday() {
        if (dateFollowsToday) date = today()
    }

    /** @return true if saved. Clears amount, description and category; keeps the date. */
    fun save(): Boolean {
        val paise = Money.parseRupees(amount)
        val catId = categoryId
        amountError = if (paise == null || paise <= 0) "Enter an amount" else null
        categoryError = if (catId == null) "Pick a category" else null
        if (amountError != null || categoryError != null) return false

        val savedDate = date
        val category = categories.value.firstOrNull { it.id == catId }
        val desc = description.trim()
        amount = ""
        description = ""
        categoryId = null
        viewModelScope.launch {
            val id = repository.addExpense(savedDate, paise!!, desc, catId!!)
            val label = buildString {
                append("Saved ").append(Money.format(paise))
                if (category != null) append(" · ").append(category.code)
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
