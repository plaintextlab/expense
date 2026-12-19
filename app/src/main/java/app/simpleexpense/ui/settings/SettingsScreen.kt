package app.simpleexpense.ui.settings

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
import app.simpleexpense.domain.CategoryRules
import app.simpleexpense.domain.ImportResult
import app.simpleexpense.ui.common.appViewModel
import app.simpleexpense.ui.common.focusOutline
import app.simpleexpense.ui.common.isCompactScreen
import app.simpleexpense.ui.common.screenPadding
import java.time.LocalDate

private val ROW_HEIGHT = 56.dp

@Composable
fun SettingsScreen(vm: SettingsViewModel = appViewModel(::SettingsViewModel)) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val pad = screenPadding()

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) vm.export(context.contentResolver, uri)
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) vm.import(context.contentResolver, uri)
    }

    if (vm.editing != null) {
        BackHandler { vm.close() }
        CategoryEditor(vm)
        return
    }

    vm.importResult?.let { ImportResultDialog(it, onDismiss = vm::dismissImportResult) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(start = pad, end = pad / 2, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Categories", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            TextButton(onClick = vm::startNew, modifier = Modifier.focusOutline()) { Text("+ Add") }
        }
        CategoryList(categories, vm, pad)

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        Text("Data", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = pad))
        Column(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            OutlinedButton(
                onClick = { exportLauncher.launch("expenses-${LocalDate.now()}.csv") },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().focusOutline(),
            ) { Text("Export CSV") }
            OutlinedButton(
                // Many file managers label CSV oddly, so accept text and anything else too.
                onClick = { importLauncher.launch(arrayOf("text/csv", "text/comma-separated-values", "text/plain", "*/*")) },
                enabled = !vm.busy,
                modifier = Modifier.fillMaxWidth().focusOutline(),
            ) { Text("Import CSV") }
            val status = if (vm.busy) "Working…" else vm.message
            if (status != null) Text(status, style = MaterialTheme.typography.bodySmall)
            Text(
                "Columns: Date,Amount,Description,Category (yyyy-MM-dd, rupees, text, code). " +
                    "Import skips exact duplicates and creates unknown category codes.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        HorizontalDivider(Modifier.padding(vertical = 8.dp))
        val version = remember {
            runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: ""
        }
        Text(
            "Expense $version · works offline, no network access",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = pad, vertical = 8.dp),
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
                        Text(c.code, style = MaterialTheme.typography.labelLarge, color = color, modifier = Modifier.width(if (compact) 32.dp else 40.dp), maxLines = 1)
                        Column(Modifier.weight(1f)) {
                            Text(c.name, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            val tags = listOfNotNull(
                                "excluded".takeIf { c.excludeFromTotals },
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
        title = { Text("Import finished") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Imported: ${r.imported}")
                Text("Skipped (duplicates): ${r.skipped}")
                if (r.invalid > 0) Text("Invalid rows: ${r.invalid}")
                if (r.newCategories.isNotEmpty()) Text("New categories: ${r.newCategories.joinToString(", ")}")
                r.errors.forEach { Text(it, style = MaterialTheme.typography.bodySmall) }
                if (r.invalid > r.errors.size) Text("…", style = MaterialTheme.typography.bodySmall)
            }
        },
    )
}
