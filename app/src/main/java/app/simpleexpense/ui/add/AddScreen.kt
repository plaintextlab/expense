package app.simpleexpense.ui.add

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
