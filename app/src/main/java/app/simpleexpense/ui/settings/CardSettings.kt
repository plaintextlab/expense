package app.simpleexpense.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.simpleexpense.data.Card
import app.simpleexpense.domain.Input
import app.simpleexpense.domain.Money
import app.simpleexpense.ui.common.DateRow
import app.simpleexpense.ui.common.focusOutline
import java.time.LocalDate

/** Ordinal day for display: 1st, 2nd, 23rd, 31 → "last day". */
internal fun dayText(day: Int): String = when {
    day >= 31 -> "last day"
    day in 11..13 -> "${day}th"
    day % 10 == 1 -> "${day}st"
    day % 10 == 2 -> "${day}nd"
    day % 10 == 3 -> "${day}rd"
    else -> "${day}th"
}

internal fun cardSummary(c: Card): String =
    "Statement on the ${dayText(c.statementDay)}" + (c.dueDay?.let { ", due on the ${dayText(it)}" } ?: "") +
        (c.openingDate?.takeIf { c.openingBalancePaise > 0 }?.let { " · owed ${Money.format(c.openingBalancePaise)} on ${it.dayOfMonth} ${it.month.getDisplayName(java.time.format.TextStyle.SHORT, java.util.Locale.getDefault())}" } ?: "") +
        if (c.archived) " · archived" else ""

/** The list of cards; tapping one opens its editor. */
@Composable
internal fun CardList(cards: List<Card>, vm: SettingsViewModel, pad: Dp) {
    if (cards.isEmpty()) {
        Text(
            "No cards yet. Add each credit card with the day its statement is made, so its bill covers the right purchases.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = pad, vertical = 8.dp),
        )
    }
    for (c in cards) {
        Row(
            Modifier
                .fillMaxWidth()
                .focusOutline()
                .clickable { vm.startEditCard(c) }
                .heightIn(min = 48.dp)
                .padding(horizontal = pad, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    c.name,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    color = if (c.archived) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                )
                Text(cardSummary(c), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    vm.cardMessage?.let {
        Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = pad, vertical = 4.dp))
    }
}

/** Name, statement day, due day. Delete only removes an unused card; otherwise it archives. */
@Composable
internal fun CardEditorDialog(vm: SettingsViewModel, card: Card) {
    val isNew = card.id == 0L
    var name by rememberSaveable(card.id) { mutableStateOf(card.name) }
    var statement by rememberSaveable(card.id) { mutableStateOf(if (isNew) "" else card.statementDay.toString()) }
    var due by rememberSaveable(card.id) { mutableStateOf(card.dueDay?.toString() ?: "") }
    val today = remember { LocalDate.now() }
    var balance by rememberSaveable(card.id) {
        mutableStateOf(if (card.openingDate != null) Money.toPlainRupees(card.openingBalancePaise) else "")
    }
    var balanceDay by rememberSaveable(card.id) { mutableStateOf((card.openingDate ?: today).toEpochDay()) }
    val digits = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next)
    AlertDialog(
        onDismissRequest = vm::closeCardEditor,
        title = { Text(if (isNew) "New card" else "Edit card") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.replace('\n', ' ') },
                    label = { Text("Name, e.g. HDFC") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = statement,
                    onValueChange = { statement = it.filter(Char::isDigit).take(2) },
                    label = { Text("Statement day (1–31)") },
                    supportingText = { Text("Purchases after this day go on the next bill. 31 = month end.") },
                    singleLine = true,
                    keyboardOptions = digits,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = due,
                    onValueChange = { due = it.filter(Char::isDigit).take(2) },
                    label = { Text("Due day (optional)") },
                    singleLine = true,
                    keyboardOptions = digits,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = balance,
                    onValueChange = { balance = Input.sanitizeAmount(balance, it) },
                    label = { Text("Unpaid bill (optional)") },
                    prefix = { Text("₹") },
                    supportingText = {
                        Text("What you still owe from bills before you started tracking this card here. 0 = nothing owed.")
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (balance.isNotBlank()) {
                    Text("Owed as of", style = MaterialTheme.typography.bodySmall)
                    DateRow(
                        date = LocalDate.ofEpochDay(balanceDay),
                        today = today,
                        onChange = { balanceDay = minOf(it, today).toEpochDay() },
                        typedEntry = true,
                    )
                    Text(
                        "Purchases and payments in the app before this date are taken as included in it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                vm.cardError?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                if (!isNew) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = vm::toggleCardArchived, modifier = Modifier.focusOutline()) {
                            Text(if (card.archived) "Unarchive" else "Archive")
                        }
                        TextButton(onClick = vm::deleteCard, modifier = Modifier.focusOutline()) { Text("Delete") }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { vm.saveCard(name, statement, due, balance, LocalDate.ofEpochDay(balanceDay)) }, modifier = Modifier.focusOutline()) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = vm::closeCardEditor, modifier = Modifier.focusOutline()) { Text("Cancel") }
        },
    )
}
