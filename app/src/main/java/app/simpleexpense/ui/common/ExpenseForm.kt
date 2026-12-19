package app.simpleexpense.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.simpleexpense.data.Category
import app.simpleexpense.data.Expense
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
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
    var amountError by mutableStateOf<String?>(null)
        private set
    var categoryError by mutableStateOf<String?>(null)
        private set

    data class Valid(val date: LocalDate, val amountPaise: Long, val description: String, val categoryId: Long)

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

    /** Shows errors and returns null when incomplete. */
    fun validate(): Valid? {
        val paise = Money.parseRupees(amount)
        val catId = categoryId
        amountError = if (paise == null || paise <= 0) "Enter an amount" else null
        categoryError = if (catId == null) "Pick a category" else null
        if (paise == null || paise <= 0 || catId == null) return null
        return Valid(date, paise, description.trim(), catId)
    }

    /** Clears everything except the date. */
    fun clear() {
        amount = ""
        description = ""
        categoryId = null
        amountError = null
        categoryError = null
    }

    fun load(e: Expense) {
        date = e.date
        amount = Money.toPlainRupees(e.amountPaise)
        description = e.description
        categoryId = e.categoryId
        amountError = null
        categoryError = null
    }
}

/** Date, amount, description and category chips. [onDone] runs on the keyboard's Done key. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ExpenseFormFields(
    form: ExpenseFormState,
    today: LocalDate,
    categories: List<Category>,
    amountFocus: FocusRequester,
    onDone: () -> Unit,
    onDateChange: (LocalDate) -> Unit = { form.date = it },
) {
    val compact = isCompactScreen()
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

        OutlinedTextField(
            value = form.description,
            onValueChange = form::onDescriptionChange,
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Description (optional)") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )

        Text(
            form.categoryError ?: "Category",
            style = MaterialTheme.typography.labelLarge,
            color = if (form.categoryError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 2.dp),
        ) {
            categories.forEach { c ->
                FilterChip(
                    selected = form.categoryId == c.id,
                    onClick = { form.onCategorySelect(c.id) },
                    label = {
                        Text(if (compact) c.code else "${c.code}  ${c.name}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    },
                    modifier = Modifier.focusOutline(RoundedCornerShape(8.dp)),
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.onSurface,
                        selectedLabelColor = MaterialTheme.colorScheme.surface,
                    ),
                )
            }
        }
        if (compact) {
            // Codes alone on small screens; show the selected category's full name.
            categories.firstOrNull { it.id == form.categoryId }?.let {
                Text(it.name, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
