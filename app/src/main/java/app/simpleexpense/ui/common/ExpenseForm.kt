package app.simpleexpense.ui.common

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.simpleexpense.data.Card
import app.simpleexpense.data.Category
import app.simpleexpense.data.Expense
import app.simpleexpense.domain.DescriptionUse
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Suggestions
import java.time.LocalDate

/**
 * Field state shared by the Add screen and the edit screen. Compose state rather than a
 * StateFlow, so text fields never lag a frame behind typing.
 */
class ExpenseFormState(initialDate: LocalDate) {
    var date by mutableStateOf(initialDate)
    var amount by mutableStateOf("")
        private set
    var description by mutableStateOf("")
        private set
    var categoryId by mutableStateOf<Long?>(null)
        private set

    /** The card it was bought on, or null for bank / cash. Card purchases count as spent today too. */
    var cardId by mutableStateOf<Long?>(null)

    /** For a card bill payment (in an excluded category): the card it pays. */
    var paysCardId by mutableStateOf<Long?>(null)

    /** What the category field shows: the search typed so far, or the chosen category's label. */
    var categoryText by mutableStateOf("")
        private set
    var amountError by mutableStateOf<String?>(null)
        private set
    var categoryError by mutableStateOf<String?>(null)
        private set

    data class Valid(val date: LocalDate, val amountPaise: Long, val description: String, val categoryId: Long, val cardId: Long?, val paysCardId: Long?)

    fun onAmountChange(text: String) {
        amount = Input.sanitizeAmount(amount, text)
        amountError = null
    }

    fun onDescriptionChange(text: String) {
        description = text.replace('\n', ' ')
    }

    /**
     * Typing in the category field searches. Once a category is chosen, the next key starts a
     * fresh search (and a delete clears it), so nobody has to erase "FF – Fast food" by hand.
     */
    fun onCategoryTextChange(text: String) {
        val clean = text.replace('\n', ' ')
        categoryText = if (categoryId != null) {
            if (clean.length < categoryText.length) "" else clean.removePrefix(categoryText)
        } else {
            clean
        }
        categoryId = null
        categoryError = null
    }

    fun selectCategory(c: Category) {
        categoryId = c.id
        categoryText = Suggestions.categoryLabel(c)
        categoryError = null
    }

    /** Shows errors and returns null when incomplete. */
    fun validate(): Valid? {
        val paise = Money.parseRupees(amount)
        val catId = categoryId
        amountError = if (paise == null || paise <= 0) "Enter an amount" else null
        categoryError = if (catId == null) "Pick a category" else null
        if (paise == null || paise <= 0 || catId == null) return null
        return Valid(date, paise, description.trim(), catId, cardId, paysCardId)
    }

    /** Clears everything except the date. */
    fun clear() {
        amount = ""
        description = ""
        categoryId = null
        categoryText = ""
        cardId = null
        paysCardId = null
        amountError = null
        categoryError = null
    }

    fun load(e: Expense, category: Category?) {
        date = e.date
        amount = Money.toPlainRupees(e.amountPaise)
        description = e.description
        categoryId = e.categoryId
        categoryText = category?.let(Suggestions::categoryLabel) ?: ""
        cardId = e.cardId
        paysCardId = e.paysCardId
        amountError = null
        categoryError = null
    }
}

/**
 * Date, amount, description (with suggestions from past entries, most used first) and a
 * searchable category: type "ff" and FF – Fast food comes first. [onDone] runs on the
 * keyboard's Done key in the category field, after picking the top match if none is chosen.
 */
@Composable
fun ExpenseFormFields(
    form: ExpenseFormState,
    today: LocalDate,
    categories: List<Category>,
    categoryUsage: Map<Long, Int>,
    descriptions: List<DescriptionUse>,
    cards: List<Card>,
    amountFocus: FocusRequester,
    onDone: () -> Unit,
    onDateChange: (LocalDate) -> Unit = { form.date = it },
) {
    val compact = isCompactScreen()
    val limit = if (compact) 3 else 5
    val categoryFocus = remember { FocusRequester() }
    var descriptionFocused by remember { mutableStateOf(false) }
    var categoryFocused by remember { mutableStateOf(false) }
    val byId = remember(categories) { categories.associateBy { it.id } }

    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
        DateRow(date = form.date, today = today, onChange = onDateChange)

        val parsed = Money.parseRupees(form.amount)
        OutlinedTextField(
            value = form.amount,
            onValueChange = form::onAmountChange,
            modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
            label = { Text("Amount") },
            prefix = { Text("₹") },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall,
            isError = form.amountError != null,
            supportingText = when {
                form.amountError != null -> { { Text(form.amountError!!) } }
                // Echo large amounts with Indian grouping so a missed or extra zero is obvious.
                parsed != null && parsed >= 100_000 -> { { Text(Money.format(parsed)) } }
                else -> null
            },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
        )

        // Before category on purpose: Done on the category field saves straight away.
        val active = cards.filter { !it.archived || it.id == form.cardId }
        if (active.isEmpty()) {
            Text(
                "Bought on a credit card? Add it in Settings › Credit cards.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            CardPicker("Paid with", "Bank / cash", form.cardId, active) { form.cardId = it }
        }

        // Description and its suggestions share one focus group, so moving from the field down
        // to a suggestion (D-pad) keeps the list open.
        Column(Modifier.onFocusChanged { descriptionFocused = it.hasFocus }) {
            OutlinedTextField(
                value = form.description,
                onValueChange = form::onDescriptionChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Description (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
                keyboardActions = KeyboardActions(onNext = { categoryFocus.requestFocus() }),
            )
            if (descriptionFocused) {
                val shown = Suggestions.suggestDescriptions(form.description, descriptions, limit)
                DropdownList(shown) { d ->
                    SuggestionRow(d.text, byId[d.categoryId]?.code ?: "") {
                        form.onDescriptionChange(d.text)
                        // A familiar description brings its usual category, unless one is chosen.
                        if (form.categoryId == null) byId[d.categoryId]?.let(form::selectCategory)
                        categoryFocus.requestFocus()
                    }
                }
            }
        }

        Column(Modifier.onFocusChanged { categoryFocused = it.hasFocus }) {
            val matches = if (form.categoryId == null) {
                Suggestions.searchCategories(form.categoryText, categories, categoryUsage, limit)
            } else {
                emptyList()
            }
            OutlinedTextField(
                value = form.categoryText,
                onValueChange = form::onCategoryTextChange,
                modifier = Modifier.fillMaxWidth().focusRequester(categoryFocus),
                label = { Text("Category") },
                placeholder = { Text("Type to search, e.g. ff") },
                singleLine = true,
                isError = form.categoryError != null,
                supportingText = form.categoryError?.let { { Text(it) } },
                trailingIcon = if (form.categoryText.isNotEmpty()) {
                    { TextButton(onClick = { form.onCategoryTextChange(""); categoryFocus.requestFocus() }) { Text("✕") } }
                } else {
                    null
                },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.None,
                    autoCorrectEnabled = false,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = {
                    if (form.categoryId == null) matches.firstOrNull()?.let(form::selectCategory)
                    onDone()
                }),
            )
            if (categoryFocused && form.categoryId == null) {
                if (matches.isEmpty()) {
                    Text(
                        "No category matches",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(4.dp),
                    )
                }
                DropdownList(matches) { c ->
                    SuggestionRow(c.code, c.name, leadingCode = true) { form.selectCategory(c) }
                }
            }
        }

        // A transfer such as the CC card bill can say which card it pays, so that card's due goes down.
        val chosen = form.categoryId?.let(byId::get)
        val isTransfer = chosen?.excludeFromTotals == true
        // Only clear once a non-transfer category is really chosen (categories may still be loading).
        LaunchedEffect(chosen?.id, isTransfer) { if (chosen != null && !isTransfer) form.paysCardId = null }
        val billCards = cards.filter { !it.archived || it.id == form.paysCardId }
        if (isTransfer && billCards.isNotEmpty()) {
            CardPicker("Pays bill of", "No card", form.paysCardId, billCards) { form.paysCardId = it }
        }
    }
}

/** A bordered list under a field: looks like a dropdown, but stays in the layout (no popup). */
@Composable
private fun <T> DropdownList(items: List<T>, row: @Composable (T) -> Unit) {
    if (items.isEmpty()) return
    Surface(
        tonalElevation = 2.dp,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = MaterialTheme.shapes.small,
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
    ) {
        Column {
            items.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                row(item)
            }
        }
    }
}

@Composable
private fun SuggestionRow(main: String, side: String, leadingCode: Boolean = false, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .clickable(onClick = onClick)
            .heightIn(min = 40.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (leadingCode) {
            Text(main, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(end = 4.dp))
            Text(side, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            Text(main, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(side, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** A one-line button with a menu of cards (works with a D-pad): [none] or one of [cards]. */
@Composable
private fun CardPicker(prefix: String, none: String, selectedId: Long?, cards: List<Card>, onSelect: (Long?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val selected = cards.firstOrNull { it.id == selectedId }
    Box {
        OutlinedButton(onClick = { open = true }, modifier = Modifier.fillMaxWidth().focusOutline()) {
            Text(
                "$prefix: ${selected?.name ?: none}",
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("▾")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(none) }, onClick = { onSelect(null); open = false })
            cards.forEach { c ->
                DropdownMenuItem(text = { Text(c.name) }, onClick = { onSelect(c.id); open = false })
            }
        }
    }
}
