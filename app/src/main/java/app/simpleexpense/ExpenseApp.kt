package app.simpleexpense

import android.app.Application
import androidx.room.InvalidationTracker
import app.simpleexpense.data.AppDatabase
import app.simpleexpense.data.ExpenseRepository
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

/** Manual dependency wiring; the app is small enough not to need a DI library. */
class ExpenseApp : Application() {
    private val database by lazy { AppDatabase.build(this) }
    val repository: ExpenseRepository by lazy { ExpenseRepository(database) }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val dataChanged = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    @OptIn(FlowPreview::class)
    override fun onCreate() {
        super.onCreate()
        // Every write (add, edit, delete, undo, import, category change) refreshes the summary
        // widget. Debounced so an import of thousands of rows updates it once.
        database.invalidationTracker.addObserver(object : InvalidationTracker.Observer(arrayOf("expense", "category", "card")) {
            override fun onInvalidated(tables: Set<String>) {
                dataChanged.tryEmit(Unit)
            }
        })
        dataChanged.debounce(500).onEach { runCatching { Widgets.refreshSummary(this) } }.launchIn(scope)
        Backup.onAppStart(this)
    }
}
