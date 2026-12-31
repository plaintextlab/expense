package app.simpleexpense.ui.settings

import android.content.ActivityNotFoundException
import android.content.SharedPreferences
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.simpleexpense.data.Category
import app.simpleexpense.domain.Money
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import app.simpleexpense.domain.CategoryRules
import app.simpleexpense.domain.ImportKind
import app.simpleexpense.domain.ImportResult
import app.simpleexpense.ui.common.appViewModel
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.isCompactScreen
import app.simpleexpense.ui.common.screenPadding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.ui.semantics.Role
import androidx.documentfile.provider.DocumentFile
import app.simpleexpense.backup.Backup
import app.simpleexpense.domain.BackupFiles
import app.simpleexpense.ui.theme.categoryColor
import app.simpleexpense.ui.theme.rememberAppearance
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val ROW_HEIGHT = 56.dp

@Composable
fun SettingsScreen(vm: SettingsViewModel = appViewModel(::SettingsViewModel)) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val pad = screenPadding()

    vm.importResult?.let { ImportResultDialog(it, onDismiss = vm::dismissImportResult) }

    if (vm.editing != null) {
        BackHandler { vm.close() }
        CategoryEditor(vm)
        return
    }
    when (vm.page) {
        SettingsViewModel.Page.CATEGORIES -> {
            BackHandler { vm.openPage(null) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                PageHeader("Categories", onBack = { vm.openPage(null) }, pad) {
                    TextButton(onClick = vm::startNew, modifier = Modifier.focusOutline()) { Text("+ Add") }
                }
                vm.categoryMessage?.let { Note(it, pad) }
                CategoryList(categories, vm, pad)
                Note("Drag ≡ or use ↑ ↓ to reorder. Tap a category to rename, recode, set a budget, exclude, archive or delete it.", pad)
            }
        }
        SettingsViewModel.Page.BUDGET -> {
            BackHandler { vm.openPage(null) }
            BudgetPage(vm, categories, pad)
        }
        SettingsViewModel.Page.CARDS -> {
            BackHandler { vm.openPage(null) }
            val cards by vm.cards.collectAsStateWithLifecycle()
            vm.editingCard?.let { CardEditorDialog(vm, it) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                PageHeader("Credit cards", onBack = { vm.openPage(null) }, pad) {
                    TextButton(onClick = vm::startNewCard, modifier = Modifier.focusOutline()) { Text("+ Add") }
                }
                CardList(cards, vm, pad)
                Note(
                    "A card's bill covers purchases from the day after one statement to the next statement day. " +
                        "History shows each card's statement and what is unbilled.",
                    pad,
                )
            }
        }
        SettingsViewModel.Page.APPEARANCE -> {
            BackHandler { vm.openPage(null) }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                PageHeader("Appearance", onBack = { vm.openPage(null) }, pad)
                AppearanceOptions(pad)
            }
        }
        SettingsViewModel.Page.DATA -> {
            BackHandler { vm.openPage(null) }
            DataPage(vm, pad)
        }
        null -> SettingsHome(vm, categories.size, pad)
    }
}

/** The main Settings page: just a short list of sections. */
@Composable
private fun SettingsHome(vm: SettingsViewModel, categoryCount: Int, pad: Dp) {
    val cardCount = vm.cards.collectAsStateWithLifecycle().value.size
    val context = LocalContext.current
    val backup = rememberBackupStatus()
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Text("Settings", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = pad, vertical = 8.dp))
        NavRow("Categories", "$categoryCount categories", pad) { vm.openPage(SettingsViewModel.Page.CATEGORIES) }
        val salaryDay by vm.salaryDay.collectAsStateWithLifecycle()
        NavRow(
            "Budget & salary",
            (if (salaryDay == 1) "Periods start on the 1st" else "Periods start on the ${ordinal(salaryDay)}") + " · budgets per category",
            pad,
        ) { vm.openPage(SettingsViewModel.Page.BUDGET) }
        NavRow("Credit cards", cardCount.takeIf { it > 0 }?.let { "$it cards · statement and due days" } ?: "Add your cards and their billing days", pad) {
            vm.openPage(SettingsViewModel.Page.CARDS)
        }
        NavRow(
            "Backup & data",
            if (backup.enabled) "Daily backup on · ${lastBackupText(backup.lastBackupMillis)}" else "Daily backup off · CSV export/import",
            pad,
        ) { vm.openPage(SettingsViewModel.Page.DATA) }
        val look = rememberAppearance()
        NavRow("Appearance", appearanceSummary(look), pad) { vm.openPage(SettingsViewModel.Page.APPEARANCE) }
        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        val version = remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
        }
        Note("Expense $version · works offline, no network access", pad)
    }
}

private fun ordinal(n: Int): String {
    val suffix = if (n % 100 in 11..13) "th" else when (n % 10) { 1 -> "st"; 2 -> "nd"; 3 -> "rd"; else -> "th" }
    return "$n$suffix"
}

/**
 * Salary day (when each pay period starts) and the budget of every counted category. Tapping a
 * category opens its editor, where its budget is set.
 */
@Composable
private fun BudgetPage(vm: SettingsViewModel, categories: List<Category>, pad: Dp) {
    val salaryDay by vm.salaryDay.collectAsStateWithLifecycle()
    var dayText by rememberSaveable(salaryDay) { mutableStateOf(if (salaryDay == 1) "" else salaryDay.toString()) }
    var saved by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("Budget & salary", onBack = { vm.openPage(null) }, pad)
        Text("Salary day", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = pad, vertical = 4.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = pad), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = dayText,
                onValueChange = { t -> dayText = t.filter(Char::isDigit).take(2); saved = false },
                label = { Text("Day of month") },
                placeholder = { Text("1") },
                singleLine = true,
                isError = vm.salaryError != null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { saved = vm.saveSalaryDay(dayText) }),
                modifier = Modifier.weight(1f),
            )
            Button(onClick = { saved = vm.saveSalaryDay(dayText) }, modifier = Modifier.focusOutline()) { Text("Save") }
        }
        val status = vm.salaryError ?: if (saved) "Saved" else null
        status?.let {
            Text(
                it,
                style = MaterialTheme.typography.bodySmall,
                color = if (vm.salaryError != null) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(horizontal = pad),
            )
        }
        Note(
            "Spending is counted from this day each month instead of the 1st: History's totals, top lists, budgets and " +
                "the widget all use it. Leave it empty for the 1st. A day past the month's end (like 31) means its last day.\n\n" +
                "When you add income marked Salary, a new period starts on the day it came, so every budget starts again. " +
                "Pay that comes up to 10 days early counts for that salary day.",
            pad,
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Budgets per pay period", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = pad, vertical = 4.dp))
        val counted = categories.filter { !it.excludeFromTotals && !it.archived }
        counted.forEach { c ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .focusOutline()
                    .clickable { vm.startEdit(c) }
                    .heightIn(min = 44.dp)
                    .padding(horizontal = pad, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(c.code, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(40.dp), maxLines = 1)
                Text(c.name, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    c.budgetPaise?.let(Money::format) ?: "no budget",
                    color = if (c.budgetPaise != null) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    style = if (c.budgetPaise != null) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodySmall,
                )
                Text(" ›", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val total = counted.sumOf { it.budgetPaise ?: 0 }
        if (total > 0) Note("All budgets: ${Money.format(total)} per period", pad)
        Note("Tap a category to set or clear its budget. Categories excluded from totals (transfers) have no budget.", pad)
    }
}

@Composable
private fun NavRow(title: String, subtitle: String, pad: Dp, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .focusOutline()
            .clickable(onClick = onClick)
            .heightIn(min = 56.dp)
            .padding(horizontal = pad, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
        Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun PageHeader(title: String, onBack: () -> Unit, pad: Dp, action: @Composable () -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(start = pad / 2, end = pad / 2, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        TextButton(onClick = onBack, modifier = Modifier.focusOutline()) { Text("‹ Back") }
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        action()
    }
}

@Composable
private fun Note(text: String, pad: Dp) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = pad, vertical = 8.dp),
    )
}

/** Backup settings, read straight from their SharedPreferences and refreshed when they change. */
@Composable
private fun rememberBackupStatus(): Backup.Status {
    val context = LocalContext.current
    var status by remember { mutableStateOf(Backup.status(context)) }
    DisposableEffect(context) {
        val prefs = Backup.prefs(context)
        val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, _ -> status = Backup.status(context) }
        prefs.registerOnSharedPreferenceChangeListener(listener)
        onDispose { prefs.unregisterOnSharedPreferenceChangeListener(listener) }
    }
    return status
}

private fun lastBackupText(millis: Long?): String {
    if (millis == null) return "no backup yet"
    val t = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault())
    val day = t.toLocalDate()
    val today = LocalDate.now()
    val time = t.format(DateTimeFormatter.ofPattern("HH:mm"))
    return when (day) {
        today -> "last backup today $time"
        today.minusDays(1) -> "last backup yesterday $time"
        else -> "last backup ${day.format(DateTimeFormatter.ofPattern("d MMM"))} $time"
    }
}

/** Daily auto-backup, plus manual CSV export and import. */
@Composable
private fun DataPage(vm: SettingsViewModel, pad: Dp) {
    val context = LocalContext.current
    val backup = rememberBackupStatus()
    var pickError by remember { mutableStateOf<String?>(null) }

    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) {
            Backup.setFolder(context, uri)
            Backup.setEnabled(context, true)
        }
    }
    fun pickFolder() {
        pickError = null
        try {
            folderPicker.launch(null)
        } catch (e: ActivityNotFoundException) {
            pickError = "This phone has no folder picker, so auto-backup can't be set up. Use Export expenses only instead."
        }
    }
    // A one-off folder grant is enough here: the files are written straight away.
    val exportAllLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.exportAll(context.applicationContext, uri)
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.export(context.contentResolver, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.import(context.contentResolver, uri)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        PageHeader("Backup & data", onBack = { vm.openPage(null) }, pad)

        Text("Daily auto-backup", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = pad, vertical = 4.dp))
        Row(
            Modifier
                .fillMaxWidth()
                .focusOutline()
                .toggleable(
                    value = backup.enabled,
                    role = Role.Switch,
                    onValueChange = { on -> if (on && backup.folder == null) pickFolder() else Backup.setEnabled(context, on) },
                )
                .padding(horizontal = pad, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("Back up every day")
                Text(
                    if (backup.enabled) lastBackupText(backup.lastBackupMillis).replaceFirstChar { it.uppercase() } else "Off",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(
                checked = backup.enabled,
                onCheckedChange = null,
                colors = SwitchDefaults.colors(checkedTrackColor = MaterialTheme.colorScheme.primary, checkedThumbColor = MaterialTheme.colorScheme.onPrimary),
            )
        }
        val folderName = remember(backup.folder) {
            backup.folder?.let { runCatching { DocumentFile.fromTreeUri(context, it)?.name }.getOrNull() ?: "Chosen folder" }
        }
        if (folderName != null) Note("Folder: $folderName", pad)
        (pickError ?: backup.lastError?.let { "Last backup failed: $it" })?.let {
            Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(horizontal = pad))
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = ::pickFolder, modifier = Modifier.weight(1f).focusOutline()) {
                Text(if (backup.folder == null) "Choose folder" else "Change folder", maxLines = 1)
            }
            OutlinedButton(
                onClick = { Backup.runNow(context) },
                enabled = backup.enabled,
                modifier = Modifier.weight(1f).focusOutline(),
            ) { Text("Back up now", maxLines = 1) }
        }
        Note(
            "Each day writes your expenses, categories, cards and income (expense-backup-, expense-categories-, expense-cards- and " +
                "expense-income-DATE.csv) to the folder and keeps the last ${BackupFiles.KEEP_DAYS} days. The files stay " +
                "even if the app is uninstalled. To restore, Import CSV all four files, in any order.",
            pad,
        )

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("CSV", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(horizontal = pad, vertical = 4.dp))
        Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(
                onClick = {
                    try {
                        exportAllLauncher.launch(null)
                    } catch (e: ActivityNotFoundException) {
                        vm.reportNoFolderPicker()
                    }
                },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().focusOutline(),
            ) { Text("Export all to a folder") }
            OutlinedButton(
                onClick = { exportLauncher.launch("expenses-${LocalDate.now()}.csv") },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().focusOutline(),
            ) { Text("Export expenses only") }
            OutlinedButton(
                // Many file managers label CSV oddly, so accept text and anything else too.
                onClick = { importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().focusOutline(),
            ) { Text("Import CSV") }
            val status = if (vm.busy) "Working…" else vm.message
            if (status != null) Text(status, style = MaterialTheme.typography.bodySmall)
        }
        Note(
            "Export all writes the same four files as the daily backup, a full copy. Export expenses only " +
                "writes one file: Date,Amount,Description,Category,Card,PaysCard. Import takes any of these files; " +
                "it skips exact duplicates and adds unknown category codes and card names.",
            pad,
        )
    }
}

/**
 * Categories in sort order. Drag the ≡ handle to reorder (touch), or use ↑ ↓ (touch or D-pad).
 * Rows have a fixed height so a drag can work out the target slot from its offset alone.
 */
@Composable
private fun CategoryList(categories: List<Category>, vm: SettingsViewModel, pad: Dp) {
    val rowPx = with(LocalDensity.current) { ROW_HEIGHT.toPx() }
    var order by remember(categories) { mutableStateOf(categories) }
    var dragId by remember { mutableStateOf<Long?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val compact = isCompactScreen()

    fun endDrag() {
        dragId = null
        dragOffset = 0f
        vm.commitOrder(order.map { it.id })
    }

    Column {
        order.forEachIndexed { index, c ->
            key(c.id) {
                val dragging = c.id == dragId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .height(ROW_HEIGHT)
                        .zIndex(if (dragging) 1f else 0f)
                        .graphicsLayer { translationY = if (dragging) dragOffset else 0f }
                        .background(if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surface),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        Modifier
                            .width(36.dp)
                            .fillMaxHeight()
                            .pointerInput(c.id) {
                                detectDragGestures(
                                    onDragStart = { dragId = c.id; dragOffset = 0f },
                                    onDragEnd = ::endDrag,
                                    onDragCancel = ::endDrag,
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        val i = order.indexOfFirst { it.id == dragId }
                                        if (dragOffset > rowPx / 2 && i < order.lastIndex) {
                                            order = CategoryRules.moved(order, i, i + 1)
                                            dragOffset -= rowPx
                                        } else if (dragOffset < -rowPx / 2 && i > 0) {
                                            order = CategoryRules.moved(order, i, i - 1)
                                            dragOffset += rowPx
                                        }
                                    },
                                )
                            }
                            .semantics { contentDescription = "Drag to reorder" },
                        contentAlignment = Alignment.Center,
                    ) { Text("≡", color = MaterialTheme.colorScheme.onSurfaceVariant) }

                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .focusOutline()
                            .clickable { vm.startEdit(c) }
                            .padding(end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val muted = c.archived
                        val color = if (muted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
                        Box(Modifier.padding(end = 8.dp).size(12.dp).background(categoryColor(c), CircleShape))
                        Text(c.code, style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.width(if (compact) 32.dp else 40.dp), maxLines = 1)
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val tags = listOfNotNull(
                                (if (c.isInvestment) "investment" else "excluded").takeIf { c.excludeFromTotals },
                                "archived".takeIf { c.archived },
                            )
                            if (tags.isNotEmpty()) {
                                Text(tags.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                    MoveButton("↑", "Move up", enabled = index > 0) { vm.move(c, -1) }
                    MoveButton("↓", "Move down", enabled = index < order.lastIndex) { vm.move(c, +1) }
                    Box(Modifier.width(pad / 2))
                }
            }
        }
    }
}

@Composable
private fun MoveButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(0.dp),
        modifier = Modifier.width(40.dp).focusOutline().semantics { contentDescription = description },
    ) { Text(symbol, style = MaterialTheme.typography.titleMedium) }
}

@Composable
private fun ImportResultDialog(r: ImportResult, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("OK") } },
        title = {
            Text(
                when (r.kind) {
                    ImportKind.CATEGORIES -> "Categories restored"
                    ImportKind.CARDS -> "Cards restored"
                    ImportKind.INCOME -> "Income imported"
                    ImportKind.EXPENSES -> "Import finished"
                },
            )
        },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                if (r.kind == ImportKind.INCOME) {
                    Text("Imported: ${r.imported}")
                    Text("Skipped (duplicates): ${r.skipped}")
                } else if (r.kind != ImportKind.EXPENSES) {
                    Text("New: ${r.imported}")
                    Text("Updated: ${r.updated}")
                    Text("Already the same: ${r.skipped}")
                } else {
                    Text("Imported: ${r.imported}")
                    Text("Skipped (duplicates): ${r.skipped}")
                    if (r.newCategories.isNotEmpty()) Text("New categories: ${r.newCategories.joinToString(", ")}")
                    if (r.newCards.isNotEmpty()) Text("New cards: ${r.newCards.joinToString(", ")} (set their statement day in Settings › Credit cards)")
                }
                if (r.invalid > 0) Text("Invalid rows: ${r.invalid}")
                r.errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (r.invalid > r.errors.size) Text("…", style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}
