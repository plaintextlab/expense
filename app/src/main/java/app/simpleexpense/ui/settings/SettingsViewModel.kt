package app.simpleexpense.ui.settings

import android.content.ContentResolver
import android.content.Context
import android.database.sqlite.SQLiteConstraintException
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.documentfile.provider.DocumentFile
import app.simpleexpense.backup.Backup
import app.simpleexpense.data.Card
import app.simpleexpense.data.Category
import app.simpleexpense.data.ExpenseRepository
import app.simpleexpense.domain.Billing
import app.simpleexpense.domain.CategoryColors
import app.simpleexpense.domain.CategoryRules
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.ImportResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

class SettingsViewModel(private val repository: ExpenseRepository) : ViewModel() {

    val categories: StateFlow<List<Category>> = repository.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    // ---- ordering ----

    /** Move up (-1) or down (+1); for keypads and anyone who prefers buttons to dragging. */
    fun move(category: Category, delta: Int) {
        val list = categories.value
        val from = list.indexOfFirst { it.id == category.id }
        val newOrder = CategoryRules.moved(list, from, from + delta)
        if (newOrder !== list) commitOrder(newOrder.map { it.id })
    }

    fun commitOrder(idsInOrder: List<Long>) {
        if (idsInOrder == categories.value.map { it.id }) return
        viewModelScope.launch { repository.reorderCategories(idsInOrder) }
    }

    // ---- pages ----

    enum class Page { CATEGORIES, BUDGET, CARDS, DATA, APPEARANCE }

    // ---- salary day ----

    val salaryDay: StateFlow<Int> = repository.salaryDay

    var salaryError by mutableStateOf<String?>(null)
        private set

    /** Empty means the 1st: the pay period is then the calendar month. */
    fun saveSalaryDay(text: String): Boolean {
        val day = if (text.isBlank()) 1 else text.trim().toIntOrNull()
        if (day == null || day !in 1..31) {
            salaryError = "Enter a day from 1 to 31"
            return false
        }
        salaryError = null
        repository.setSalaryDay(day)
        return true
    }

    /** Which Settings page is open; null is the main list. */
    var page by mutableStateOf<Page?>(null)
        private set

    fun openPage(p: Page?) { page = p }

    // ---- credit cards ----

    val cards: StateFlow<List<Card>> = repository.observeCards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /** Non-null while the card editor dialog is open; id == 0 means a new card. */
    var editingCard by mutableStateOf<Card?>(null)
        private set
    var cardError by mutableStateOf<String?>(null)
        private set
    var cardMessage by mutableStateOf<String?>(null)
        private set

    fun startNewCard() { cardError = null; editingCard = Card(name = "", statementDay = 1) }
    fun startEditCard(card: Card) { cardError = null; editingCard = card }
    fun closeCardEditor() { editingCard = null }

    /** Saves the editor's values; texts are what was typed (days 1–31, due may be empty). */
    fun saveCard(name: String, statementText: String, dueText: String, balanceText: String, balanceDate: LocalDate) {
        val base = editingCard ?: return
        val n = name.trim()
        val day = statementText.trim().toIntOrNull()
        val due = dueText.trim().takeIf { it.isNotEmpty() }?.toIntOrNull()
        // Empty: no opening balance. 0 is allowed: "nothing owed as of that date".
        val balance = balanceText.trim().takeIf { it.isNotEmpty() }?.let(Money::parseRupees)
        cardError = when {
            n.isEmpty() -> "Enter a name"
            day == null || day !in 1..31 -> "Statement day must be 1 to 31"
            dueText.isNotBlank() && (due == null || due !in 1..31) -> "Due day must be 1 to 31, or empty"
            balanceText.isNotBlank() && balance == null -> "Enter the unpaid amount, or leave it empty"
            balance != null && balanceDate.isAfter(LocalDate.now()) -> "The unpaid amount's date can't be in the future"
            cards.value.any { it.id != base.id && it.name.equals(n, ignoreCase = true) } -> "Another card has that name"
            else -> null
        }
        if (cardError != null) return
        viewModelScope.launch {
            val updated = base.copy(
                name = n,
                statementDay = day!!,
                dueDay = due,
                openingBalancePaise = balance ?: 0,
                // A new card with nothing owed still keeps a running total from the start.
                openingDate = if (balance != null) balanceDate else if (base.id == 0L) Billing.runningFrom(LocalDate.now()) else null,
            )
            if (base.id == 0L) repository.addCard(updated) else repository.updateCard(updated)
            editingCard = null
        }
    }

    fun toggleCardArchived() {
        val c = editingCard?.takeIf { it.id != 0L } ?: return
        viewModelScope.launch {
            repository.updateCard(c.copy(archived = !c.archived))
            editingCard = null
        }
    }

    fun deleteCard() {
        val c = editingCard?.takeIf { it.id != 0L } ?: return
        viewModelScope.launch {
            val deleted = repository.deleteOrArchiveCard(c)
            cardMessage = if (deleted) "Deleted " else " has purchases, so it was archived instead"
            editingCard = null
        }
    }

    // ---- editor ----

    /** Non-null while the category editor is open. id == 0 means a new category. */
    var editing by mutableStateOf<Category?>(null)
        private set
    var code by mutableStateOf("")
        private set
    var name by mutableStateOf("")
        private set
    var exclude by mutableStateOf(false)
        private set
    /** Investments are never spending, so this also excludes the category from totals. */
    var investment by mutableStateOf(false)
        private set
    /** Budget per pay period as typed, in rupees; empty for no budget. */
    var budget by mutableStateOf("")
        private set
    /** The chosen colour; may be another category's, which saving then swaps. */
    var color by mutableStateOf<Int?>(null)
        private set
    var codeError by mutableStateOf<String?>(null)
        private set
    var nameError by mutableStateOf<String?>(null)
        private set
    var budgetError by mutableStateOf<String?>(null)
        private set

    /** Number of entries using the edited category; null while counting or for a new one. */
    var usedBy by mutableStateOf<Int?>(null)
        private set

    /** What a save will change in a category's existing entries, waiting for the user to confirm. */
    data class PendingChange(val updated: Category, val entries: Int, val changes: List<String>)

    /** Moving every entry of [from] into [into] (the code typed belongs to [into]), waiting for confirmation. */
    data class PendingMerge(val from: Category, val into: Category, val entries: Int)

    var pendingChange by mutableStateOf<PendingChange?>(null)
        private set
    var pendingMerge by mutableStateOf<PendingMerge?>(null)
        private set

    /** One-line result on the Categories page, e.g. after a merge. */
    var categoryMessage by mutableStateOf<String?>(null)
        private set

    fun startNew() = open(Category(code = "", name = ""))

    fun startEdit(category: Category) {
        open(category)
        viewModelScope.launch { usedBy = repository.expenseCount(category.id) }
    }

    private fun open(c: Category) {
        editing = c
        code = c.code
        name = c.name
        exclude = c.excludeFromTotals
        investment = c.isInvestment
        budget = c.budgetPaise?.let(Money::toPlainRupees).orEmpty()
        color = c.color ?: CategoryColors.firstFree(categories.value)
        codeError = null
        nameError = null
        budgetError = null
        usedBy = null
        pendingChange = null
        pendingMerge = null
        categoryMessage = null
    }

    fun close() {
        editing = null
        pendingChange = null
        pendingMerge = null
    }

    fun onCodeChange(text: String) {
        code = CategoryRules.sanitizeCode(text)
        codeError = null
    }

    fun onNameChange(text: String) {
        name = text.replace('\n', ' ')
        nameError = null
    }

    fun onExcludeChange(value: Boolean) {
        exclude = value
        if (!value) investment = false
    }

    fun onInvestmentChange(value: Boolean) {
        investment = value
        exclude = value
    }

    fun onColorChange(rgb: Int) {
        color = rgb
    }

    fun onBudgetChange(text: String) {
        budget = Input.sanitizeAmount(budget, text)
        budgetError = null
    }

    /**
     * Saves the editor. For a category that already has entries, a change that shows in those
     * entries (code, name, or whether they count in totals) is confirmed first; typing another
     * category's code offers to merge into it. A budget or colour change alone needs no confirmation.
     */
    fun save() {
        val c = editing ?: return
        val budgetPaise = if (budget.isBlank()) null else Money.parseRupees(budget)
        budgetError = if (budget.isNotBlank() && budgetPaise == null) "Enter an amount, or leave it empty" else null
        val clean = ExpenseRepository.normalizeCode(code)
        val other = categories.value.firstOrNull { it.id != c.id && it.code.equals(clean, ignoreCase = true) }
        if (c.id != 0L && other != null && name.isNotBlank() && budgetError == null) {
            codeError = null
            nameError = null
            val count = usedBy
            viewModelScope.launch { pendingMerge = PendingMerge(c, other, count ?: repository.expenseCount(c.id)) }
            return
        }
        val errors = CategoryRules.validate(code, name, categories.value, selfId = c.id.takeIf { it != 0L })
        codeError = errors.code
        nameError = errors.name
        if (!errors.ok || budgetError != null) return
        // Transfers aren't spending, so they never have a budget.
        val newBudget = budgetPaise?.takeIf { it > 0 && !exclude }
        if (c.id == 0L) {
            viewModelScope.launch {
                try {
                    repository.addCategory(code, name, exclude, newBudget, color, investment)
                    editing = null
                } catch (e: SQLiteConstraintException) {
                    codeError = "Code ${code.trim()} is already used"
                }
            }
            return
        }
        val updated = c.copy(code = clean, name = name.trim(), excludeFromTotals = exclude, budgetPaise = newBudget, color = color, isInvestment = investment)
        val changes = buildList {
            if (updated.code != c.code) add("Code ${c.code} → ${updated.code}")
            if (updated.name != c.name) add("Name “${c.name}” → “${updated.name}”")
            if (updated.isInvestment != c.isInvestment) {
                add(if (updated.isInvestment) "Counted as invested" else "No longer counted as invested")
            }
            if (updated.excludeFromTotals != c.excludeFromTotals) {
                add(
                    if (updated.excludeFromTotals) "Excluded from totals: these entries leave every total and budget, past ones too"
                    else "Counted in totals again: these entries are added back to every total, past ones too",
                )
            }
        }
        viewModelScope.launch {
            val entries = usedBy ?: repository.expenseCount(c.id)
            if (changes.isNotEmpty() && entries > 0) {
                pendingChange = PendingChange(updated, entries, changes)
            } else {
                commit(updated)
            }
        }
    }

    fun confirmChange() {
        val p = pendingChange ?: return
        pendingChange = null
        viewModelScope.launch {
            commit(p.updated)
            categoryMessage = "Updated ${p.updated.code}: ${p.entries} ${if (p.entries == 1) "entry" else "entries"} now show the change"
        }
    }

    fun cancelChange() { pendingChange = null }

    private suspend fun commit(updated: Category) {
        try {
            repository.updateCategory(updated)
            editing = null
        } catch (e: SQLiteConstraintException) {
            codeError = "Code ${updated.code} is already used"
        }
    }

    fun confirmMerge() {
        val m = pendingMerge ?: return
        pendingMerge = null
        editing = null
        viewModelScope.launch {
            // The merged category's budget carries over if the target has none.
            if (m.into.budgetPaise == null && m.from.budgetPaise != null && !m.into.excludeFromTotals) {
                repository.updateCategory(m.into.copy(budgetPaise = m.from.budgetPaise))
            }
            val moved = repository.mergeCategory(m.from, m.into)
            categoryMessage = "Moved $moved ${if (moved == 1) "entry" else "entries"} from ${m.from.code} to ${m.into.code} and removed ${m.from.code}"
        }
    }

    fun cancelMerge() { pendingMerge = null }

    fun toggleArchived() {
        val c = editing ?: return
        if (c.id == 0L) return
        editing = null
        viewModelScope.launch { repository.updateCategory(c.copy(archived = !c.archived)) }
    }

    /** Deletes an unused category; one with entries is archived instead (the database forbids deleting it). */
    fun delete() {
        val c = editing ?: return
        if (c.id == 0L) return
        editing = null
        viewModelScope.launch {
            val deleted = repository.deleteOrArchiveCategory(c)
            if (!deleted) message = "${c.code} has entries, so it was archived instead"
        }
    }

    // ---- CSV ----

    var busy by mutableStateOf(false)
        private set

    /** One-line status under the Data section. */
    var message by mutableStateOf<String?>(null)
        private set

    /** Shown in a dialog after an import. */
    var importResult by mutableStateOf<ImportResult?>(null)
        private set

    fun dismissImportResult() {
        importResult = null
    }

    fun export(resolver: ContentResolver, uri: Uri) {
        busy = true
        message = null
        viewModelScope.launch {
            message = try {
                val (text, count) = repository.exportCsv()
                withContext(Dispatchers.IO) {
                    resolver.openOutputStream(uri, "wt")!!.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                }
                "Exported $count ${if (count == 1) "entry" else "entries"}"
            } catch (e: Exception) {
                "Export failed: ${e.message ?: e.javaClass.simpleName}"
            }
            busy = false
        }
    }

    /** Writes expenses, categories and cards into a folder the user picked: a complete copy. */
    fun exportAll(context: Context, folder: Uri) {
        busy = true
        message = null
        viewModelScope.launch {
            message = try {
                val dir = DocumentFile.fromTreeUri(context, folder) ?: error("Can't open that folder")
                val count = Backup.writeAll(context, dir, LocalDate.now())
                "Exported $count ${if (count == 1) "entry" else "entries"}, categories, cards and income to ${dir.name ?: "the folder"}"
            } catch (e: Exception) {
                "Export failed: ${e.message ?: e.javaClass.simpleName}"
            }
            busy = false
        }
    }

    /** For phones without a folder picker. */
    fun reportNoFolderPicker() {
        message = "This phone has no folder picker. Use Export expenses only instead."
    }

    fun import(resolver: ContentResolver, uri: Uri) {
        busy = true
        message = null
        viewModelScope.launch {
            try {
                val text = withContext(Dispatchers.IO) {
                    resolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }
                }
                importResult = repository.importCsv(text)
            } catch (e: Exception) {
                message = "Import failed: ${e.message ?: e.javaClass.simpleName}"
            }
            busy = false
        }
    }
}
