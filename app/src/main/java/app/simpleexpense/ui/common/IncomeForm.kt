package app.simpleexpense.ui.common

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.simpleexpense.data.Income
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import java.time.LocalDate

/** Field state for an income entry: on the Add screen and in History's editor. */
class IncomeFormState(initialDate: LocalDate) {
    var date by mutableStateOf(initialDate)
    var amount by mutableStateOf("")
        private set
    var description by mutableStateOf("")
        private set
    /** A salary starts a new pay period on its date, and so resets every budget. */
    var isSalary by mutableStateOf(true)
    var amountError by mutableStateOf<String?>(null)
        private set

    data class Valid(val date: LocalDate, val amountPaise: Long, val description: String, val isSalary: Boolean)

    fun onAmountChange(text: String) {
        amount = Input.sanitizeAmount(amount, text)
        amountError = null
    }

    fun onDescriptionChange(text: String) {
        description = text.replace('\n', ' ')
    }

    fun validate(): Valid? {
        val paise = Money.parseRupees(amount)
        if (paise == null || paise <= 0) {
            amountError = "Enter an amount"
            return null
        }
        return Valid(date, paise, description.trim(), isSalary)
    }

    /** Clears everything except the date; the next entry is a salary again. */
    fun clear() {
        amount = ""
        description = ""
        isSalary = true
        amountError = null
    }

    fun load(i: Income) {
        date = i.date
        amount = Money.toPlainRupees(i.amountPaise)
        description = i.description
        isSalary = i.isSalary
        amountError = null
    }
}

/** Date, amount, description and the "salary" switch. [onDone] runs on the keyboard's Done key. */
@Composable
fun IncomeFormFields(
    form: IncomeFormState,
    today: LocalDate,
    amountFocus: FocusRequester,
    onDone: () -> Unit,
    onDateChange: (LocalDate) -> Unit = { form.date = it },
    typedDate: Boolean = isCompactScreen(),
) {
    val compact = isCompactScreen()
    Column(verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp)) {
        DateRow(date = form.date, today = today, onChange = onDateChange, typedEntry = typedDate)
        val parsed = Money.parseRupees(form.amount)
        OutlinedTextField(
            value = form.amount,
            onValueChange = form::onAmountChange,
            modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
            label = { Text("Income amount") },
            prefix = { Text("₹") },
            singleLine = true,
            textStyle = MaterialTheme.typography.headlineSmall,
            isError = form.amountError != null,
            supportingText = when {
                form.amountError != null -> { { Text(form.amountError!!) } }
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
            placeholder = { Text("e.g. Salary, refund, interest") },
            singleLine = true,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { onDone() }),
        )
        // The whole row toggles, so it works from the D-pad as well as by touch.
        Row(
            Modifier
                .fillMaxWidth()
                .focusOutline()
                .toggleable(value = form.isSalary, role = Role.Switch, onValueChange = { form.isSalary = it })
                .padding(vertical = 4.dp, horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Salary")
                Text(
                    if (form.isSalary) "Starts a new pay period on this date: budgets start again from zero."
                    else "Extra income: added to this period, budgets carry on.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = form.isSalary,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(
                    checkedTrackColor = MaterialTheme.colorScheme.primary,
                    checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                ),
            )
        }
    }
}
