package app.simpleexpense.ui.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.dp
import app.simpleexpense.data.Category
import app.simpleexpense.ui.common.ExpenseFormFields
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.screenPadding

/** Full-screen editor; fits small screens better than a dialog. Back or Cancel discards changes. */
@Composable
fun EditExpenseScreen(vm: HistoryViewModel, categories: List<Category>, modifier: Modifier = Modifier) {
    val pad = screenPadding()
    val amountFocus = remember { FocusRequester() }
    val today by vm.today.collectAsStateWithLifecycle()
    val usage by vm.categoryUsage.collectAsStateWithLifecycle()
    val descriptions by vm.descriptions.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad / 2), verticalAlignment = Alignment.CenterVertically) {
            Text("Edit entry", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::cancelEdit, modifier = Modifier.focusOutline()) { Text("Cancel") }
        }
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = pad),
        ) {
            ExpenseFormFields(
                form = vm.form,
                today = today,
                categories = categories,
                categoryUsage = usage,
                descriptions = descriptions,
                cards = cards,
                amountFocus = amountFocus,
                onDone = { vm.saveEdit() },
            )
        }
        Row(
            Modifier.fillMaxWidth().padding(horizontal = pad, vertical = pad / 2),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedButton(
                onClick = vm::deleteEditing,
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).focusOutline(RoundedCornerShape(24.dp)),
            ) { Text("Delete") }
            Button(
                onClick = { vm.saveEdit() },
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).focusOutline(RoundedCornerShape(24.dp)),
            ) { Text("Save") }
        }
    }
}
