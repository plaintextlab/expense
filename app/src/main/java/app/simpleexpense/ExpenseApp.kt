package app.simpleexpense

import android.app.Application
import androidx.room.InvalidationTracker
import app.simpleexpense.data.AppDatabase
import app.simpleexpense.data.ExpenseRepository
import app.simpleexpense.data.PaySettings
import kotlinx.coroutines.flow.drop
import app.simpleexpense.backup.Backup
import app.simpleexpense.widget.Widgets
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch

/** Manual dependency wiring; the app is small enough not to need a DI library. */
class ExpenseApp : Application() {
    private val database by lazy { AppDatabase.build(this) }
    val paySettings: PaySettings by lazy { PaySettings(this) }
    val repository: ExpenseRepository by lazy { ExpenseRepository(database, paySettings) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // Every write (add, edit, delete, undo, import, category change) refreshes the summary
        // and card widgets. Debounced so an import of thousands of rows updates them once.
        database.invalidationTracker.addObserver(object : InvalidationTracker.Observer(arrayOf("expense", "category", "card", "income")) {
            override fun onInvalidated(tables: Set<String>) {
                dataChanged.tryEmit(Unit)
            }
        })
        // A new salary day moves "this period" on the widget too.
        paySettings.salaryDay.drop(1).onEach { dataChanged.tryEmit(Unit) }.launchIn(scope)
        dataChanged.debounce(500).onEach { runCatching { Widgets.refreshTotals(this) } }.launchIn(scope)
        scope.launch { runCatching { repository.ensureColors() } }
        Backup.onAppStart(this)
    }
}
