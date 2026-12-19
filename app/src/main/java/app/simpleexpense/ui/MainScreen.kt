package app.simpleexpense.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.simpleexpense.ui.add.AddScreen
import app.simpleexpense.ui.history.HistoryScreen
import app.simpleexpense.ui.settings.SettingsScreen
import app.simpleexpense.ui.common.focusOutline

enum class Tab(val label: String) { ADD("Add"), HISTORY("History"), SETTINGS("Settings") }

/** A request from outside (a widget tap) to show [tab]. [id] makes repeated requests distinct. */
data class OpenRequest(val tab: Tab, val id: Int)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MainScreen(openRequest: OpenRequest? = null) {
    var tab by rememberSaveable { mutableStateOf(Tab.ADD) }
    BackHandler(enabled = tab != Tab.ADD) { tab = Tab.ADD }
    LaunchedEffect(openRequest) { openRequest?.let { tab = it.tab } }

    // On short screens the keyboard leaves no room, so the tab bar steps aside while it is open.
    // Keypad phones have no on-screen keyboard, so their tab bar always stays.
    val short = LocalConfiguration.current.screenHeightDp < 560
    val hideTabs = short && WindowInsets.isImeVisible

    Column(
        Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .windowInsetsPadding(WindowInsets.safeDrawing),
    ) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when (tab) {
                // A new request id re-runs the Add screen's focus-and-keyboard effect.
                Tab.ADD -> AddScreen(focusKey = openRequest?.id ?: 0)
                Tab.HISTORY -> HistoryScreen()
                Tab.SETTINGS -> SettingsScreen()
            }
        }
        if (!hideTabs) TabBar(tab, onSelect = { tab = it })
    }
}

/** Text-only tabs, 48dp tall: plain, compact, and each one reachable with the D-pad. */
@Composable
private fun TabBar(current: Tab, onSelect: (Tab) -> Unit) {
    HorizontalDivider()
    Row(Modifier.fillMaxWidth().height(48.dp).selectableGroup()) {
        Tab.entries.forEach { t ->
            val selected = t == current
            Box(
                Modifier
                    .weight(1f)
                    .fillMaxSize()
                    .padding(2.dp)
                    .focusOutline()
                    .selectable(selected = selected, role = Role.Tab, onClick = { onSelect(t) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    t.label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
                    color = if (selected) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (selected) {
                    Box(
                        Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth(0.5f)
                            .height(2.dp)
                            .background(MaterialTheme.colorScheme.onSurface),
                    )
                }
            }
        }
    }
}
