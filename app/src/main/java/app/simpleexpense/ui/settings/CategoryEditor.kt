package app.simpleexpense.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simpleexpense.domain.CategoryColors
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.screenPadding
import app.simpleexpense.ui.theme.rgbColor

/** Full-screen add/edit for one category. Back or Cancel discards changes. */
@Composable
fun CategoryEditor(vm: SettingsViewModel) {
    val c = vm.editing ?: return
    val isNew = c.id == 0L
    val pad = screenPadding()

    vm.pendingChange?.let { p ->
        AlertDialog(
            onDismissRequest = vm::cancelChange,
            title = { Text("Update ${p.entries} ${if (p.entries == 1) "entry" else "entries"}?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("Every entry in ${c.code} will change, past ones included:")
                    p.changes.forEach { Text("• $it") }
                    Text(
                        "History, totals, budgets and the next backup all follow.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = vm::confirmChange, modifier = Modifier.focusOutline()) { Text("Update all") } },
            dismissButton = { TextButton(onClick = vm::cancelChange, modifier = Modifier.focusOutline()) { Text("Cancel") } },
        )
    }
    vm.pendingMerge?.let { m ->
        AlertDialog(
            onDismissRequest = vm::cancelMerge,
            title = { Text("Merge ${m.from.code} into ${m.into.code}?") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text("${m.into.code} is already used by ${m.into.name}.")
                    Text(
                        if (m.entries == 0) "${m.from.code} has no entries; it will be removed."
                        else "All ${m.entries} ${if (m.entries == 1) "entry" else "entries"} in ${m.from.code} – ${m.from.name} " +
                            "will move to ${m.into.code} – ${m.into.name}, and ${m.from.code} will be removed.",
                    )
                    Text(
                        "${m.into.code} keeps its own name and settings. This can't be undone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = { TextButton(onClick = vm::confirmMerge, modifier = Modifier.focusOutline()) { Text("Merge") } },
            dismissButton = { TextButton(onClick = vm::cancelMerge, modifier = Modifier.focusOutline()) { Text("Cancel") } },
        )
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad / 2), verticalAlignment = Alignment.CenterVertically) {
            Text(if (isNew) "New category" else "Edit category", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::close, modifier = Modifier.focusOutline()) { Text("Cancel") }
        }
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = pad),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = vm.code,
                onValueChange = vm::onCodeChange,
                label = { Text("Code") },
                singleLine = true,
                isError = vm.codeError != null,
                supportingText = { Text(vm.codeError ?: "Short, e.g. FF. Used in CSV files.") },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = vm.name,
                onValueChange = vm::onNameChange,
                label = { Text("Name") },
                singleLine = true,
                isError = vm.nameError != null,
                supportingText = vm.nameError?.let { { Text(it) } },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth(),
            )
            ColorChoice(vm)
            SwitchRow("Investment", "Adds up what you put in, separately. Never counted as spending.", vm.investment, vm::onInvestmentChange)
            if (!vm.investment) {
                SwitchRow("Exclude from totals", "For transfers such as cash withdrawals or card bills", vm.exclude, vm::onExcludeChange)
            }

            if (!vm.exclude) {
                OutlinedTextField(
                    value = vm.budget,
                    onValueChange = vm::onBudgetChange,
                    label = { Text("Budget per pay period (optional)") },
                    prefix = { Text("₹") },
                    singleLine = true,
                    isError = vm.budgetError != null,
                    supportingText = { Text(vm.budgetError ?: "Empty for no budget. History shows what's left or how much over.") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (!isNew) {
                val used = vm.usedBy
                if (used != null && used > 0) {
                    Text(
                        "Changing the code, name or exclusion changes all $used of its entries, past ones included. " +
                            "You'll be asked first. Type another category's code to merge into it.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    when {
                        used == null -> " "
                        used == 0 -> "Not used by any entry."
                        else -> "Used by $used ${if (used == 1) "entry" else "entries"}, so it can be archived but not deleted."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = vm::toggleArchived, modifier = Modifier.focusOutline(RoundedCornerShape(20.dp))) {
                        Text(if (c.archived) "Unarchive" else "Archive")
                    }
                    if (used == 0) {
                        OutlinedButton(onClick = vm::delete, modifier = Modifier.focusOutline(RoundedCornerShape(20.dp))) {
                            Text("Delete")
                        }
                    }
                }
                if (c.archived) {
                    Text(
                        "Archived categories are hidden from Add but still shown in History.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Button(
            onClick = vm::save,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pad, vertical = pad / 2)
                .heightIn(min = 48.dp)
                .focusOutline(RoundedCornerShape(24.dp)),
        ) { Text("Save") }
    }
}

/** Every colour, with the code of the category that has it. Picking a taken one swaps the two on Save. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorChoice(vm: SettingsViewModel) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val own = vm.editing?.id
    val holders = categories.filter { it.id != own && it.color != null }.associateBy { it.color }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("Colour", style = MaterialTheme.typography.titleSmall)
        FlowRow(Modifier.selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            CategoryColors.ALL.forEach { c ->
                val selected = vm.color == c.rgb
                val holder = holders[c.rgb]
                val fill = rgbColor(c.rgb)
                Box(
                    Modifier
                        .size(44.dp)
                        .focusOutline(CircleShape)
                        .selectable(selected = selected, role = Role.RadioButton, onClick = { vm.onColorChange(c.rgb) })
                        .semantics { contentDescription = c.name + (holder?.let { ", used by ${it.name}" } ?: "") }
                        .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier)
                        .padding(5.dp)
                        .background(fill, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (selected) "✓" else holder?.code.orEmpty(),
                        color = if (fill.luminance() > 0.3f) Color.Black else Color.White,
                        style = MaterialTheme.typography.labelSmall,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clearAndSetSemantics { },
                    )
                }
            }
        }
        val name = CategoryColors.nameOf(vm.color)
        val holder = holders[vm.color]
        Text(
            when {
                name == null -> "Every colour is taken. Pick one to swap with its category."
                holder != null -> "$name belongs to ${holder.code} – ${holder.name}. Saving swaps their colours."
                else -> "$name. Letters mark colours other categories have."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** The whole row toggles, so it works from the D-pad as well as by touch. */
@Composable
private fun SwitchRow(title: String, note: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 4.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MaterialTheme.colorScheme.primary,
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
            ),
        )
    }
}
