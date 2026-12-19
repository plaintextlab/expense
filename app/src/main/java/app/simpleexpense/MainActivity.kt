package app.simpleexpense

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.mutableStateOf
import app.simpleexpense.ui.MainScreen
import app.simpleexpense.ui.OpenRequest
import app.simpleexpense.ui.Tab
import app.simpleexpense.ui.theme.ExpenseTheme

class MainActivity : ComponentActivity() {
    /** Set when a widget opens the app; each request is new, so the same tab can be asked for twice. */
    private val openRequest = mutableStateOf<OpenRequest?>(null)
    private var nextRequestId = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Only a fresh launch follows the intent; after rotation the saved tab wins.
        if (savedInstanceState == null) handle(intent)
        setContent {
            ExpenseTheme { MainScreen(openRequest.value) }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent?) {
        val tab = when (intent?.getStringExtra(EXTRA_TAB)) {
            TAB_ADD -> Tab.ADD
            TAB_HISTORY -> Tab.HISTORY
            else -> return
        }
        openRequest.value = OpenRequest(tab, ++nextRequestId)
    }

    companion object {
        const val EXTRA_TAB = "tab"
        const val TAB_ADD = "add"
        const val TAB_HISTORY = "history"
    }
}
