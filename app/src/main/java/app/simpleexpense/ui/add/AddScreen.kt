package app.simpleexpense.ui.add

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simpleexpense.domain.Money
import app.simpleexpense.ui.common.DateRow
import app.simpleexpense.ui.common.appViewModel
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.isCompactScreen
import app.simpleexpense.ui.common.screenPadding
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddScreen(vm: AddViewModel = appViewModel(::AddViewModel)) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val amountFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val snackbar = remember { SnackbarHostState() }
    val pad = screenPadding()
    val compact = isCompactScreen()

    // Amount gets focus with the numeric keypad open, every time the tab is shown.
    LaunchedEffect(Unit) {
        amountFocus.requestFocus()
        keyboard?.show()
    }
    LifecycleResumeEffect(Unit) {
        vm.refreshToday()
        onPauseOrDispose { }
    }
    LaunchedEffect(Unit) {
        vm.eventFlow.collect { event ->
            when (event) {
                is AddViewModel.Event.Saved -> launch {
                    snackbar.currentSnackbarData?.dismiss()
                    val result = snackbar.showSnackbar(event.text, actionLabel = "Undo", duration = SnackbarDuration.Short)
                    if (result == SnackbarResult.ActionPerformed) vm.undo(event.id)
                }
            }
        }
    }

    fun save() {
        if (vm.save()) amountFocus.requestFocus()
    }

    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = pad, vertical = pad / 2),
            verticalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
        ) {
            DateRow(date = vm.date, today = vm.todayDate, onChange = vm::onDateChange)

            val parsed = Money.parseRupees(vm.amount)
            OutlinedTextField(
                value = vm.amount,
                onValueChange = vm::onAmountChange,
                modifier = Modifier.fillMaxWidth().focusRequester(amountFocus),
                label = { Text("Amount") },
                prefix = { Text("₹") },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineSmall,
                isError = vm.amountError != null,
                supportingText = when {
                    vm.amountError != null -> { { Text(vm.amountError!!) } }
                    // Echo large amounts with Indian grouping so a missed or extra zero is obvious.
                    parsed != null && parsed >= 100_000 -> { { Text(Money.format(parsed)) } }
                    else -> null
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Next),
            )

            OutlinedTextField(
                value = vm.description,
                onValueChange = vm::onDescriptionChange,
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Description (optional)") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(onDone = { save() }),
            )

            Text(
                vm.categoryError ?: "Category",
                style = MaterialTheme.typography.labelLarge,
                color = if (vm.categoryError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(if (compact) 4.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 2.dp),
            ) {
                categories.forEach { c ->
                    FilterChip(
                        selected = vm.categoryId == c.id,
                        onClick = { vm.onCategorySelect(c.id) },
                        label = {
                            Text(
                                if (compact) c.code else "${c.code}  ${c.name}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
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
                val selected = categories.firstOrNull { it.id == vm.categoryId }
                if (selected != null) Text(selected.name, style = MaterialTheme.typography.bodySmall)
            }
        }

        SnackbarHost(snackbar)
        Button(
            onClick = ::save,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = pad, vertical = pad / 2)
                .heightIn(min = 48.dp)
                .focusOutline(RoundedCornerShape(24.dp)),
        ) { Text("Save") }
    }
}
