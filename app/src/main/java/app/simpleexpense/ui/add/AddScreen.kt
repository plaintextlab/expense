package app.simpleexpense.ui.add

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.focusable
import app.simpleexpense.domain.Money
import app.simpleexpense.domain.Input
import app.simpleexpense.data.Category
import app.simpleexpense.data.Card
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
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
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simpleexpense.ui.common.ExpenseFormFields
import app.simpleexpense.ui.common.appViewModel
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.screenPadding
import kotlinx.coroutines.launch

@Composable
fun AddScreen(focusKey: Int = 0, vm: AddViewModel = appViewModel(::AddViewModel)) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val usage by vm.categoryUsage.collectAsStateWithLifecycle()
    val descriptions by vm.descriptions.collectAsStateWithLifecycle()
    val cards by vm.cards.collectAsStateWithLifecycle()
    val amountFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val snackbar = remember { SnackbarHostState() }
    val pad = screenPadding()

    // Amount gets focus with the numeric keypad open, every time the tab is shown or a widget opens it.
    LaunchedEffect(focusKey) {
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
        ) {
            ExpenseFormFields(
                form = vm.form,
                today = vm.todayDate,
                categories = categories,
                categoryUsage = usage,
                descriptions = descriptions,
                cards = cards,
                amountFocus = amountFocus,
                onDone = ::save,
                onDateChange = vm::onDateChange,
            )
            DayEntries(vm, cards)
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

/**
 * What is already entered for the form's date, so you can check before adding. Read-only here;
 * edit or delete from History. Transfers (excluded categories) are shown greyed and not totalled.
 */
@Composable
private fun DayEntries(vm: AddViewModel, cards: List<Card>) {
    val entries by vm.dayEntries.collectAsStateWithLifecycle()
    val categories by vm.allCategories.collectAsStateWithLifecycle()
    val list = entries ?: return
    val byId = remember(categories) { categories.associateBy { it.id } }
    val cardNames = remember(cards) { cards.associate { it.id to it.name } }
    val counted = list.filter { byId[it.categoryId]?.excludeFromTotals != true }.sumOf { it.amountPaise }
    Column(Modifier.fillMaxWidth().padding(top = 16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                Input.dateLabel(vm.form.date, vm.todayDate),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(Money.format(counted), style = MaterialTheme.typography.titleSmall)
        }
        HorizontalDivider(Modifier.padding(top = 4.dp))
        if (list.isEmpty()) {
            Text(
                "Nothing entered for this day yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(vertical = 8.dp),
            )
        }
        list.forEach { e ->
            val c = byId[e.categoryId]
            val excluded = c?.excludeFromTotals == true
            val muted = MaterialTheme.colorScheme.onSurfaceVariant
            Row(
                Modifier.fillMaxWidth().focusable().focusOutline().heightIn(min = 36.dp).padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(c?.code ?: "?", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(28.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        e.description.ifEmpty { c?.name ?: "" },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (excluded || e.description.isEmpty()) muted else MaterialTheme.colorScheme.onSurface,
                    )
                    val via = e.cardId?.let { cardNames[it] }
                    val pays = e.paysCardId?.let { cardNames[it] }
                    if (via != null || pays != null) {
                        Text(via?.let { "on $it" } ?: "pays $pays bill", style = MaterialTheme.typography.labelSmall, color = muted)
                    }
                }
                Text(Money.format(e.amountPaise), color = if (excluded) muted else MaterialTheme.colorScheme.onSurface)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        }
    }
}
