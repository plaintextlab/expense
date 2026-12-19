package app.simpleexpense

import android.app.Application
import app.simpleexpense.data.AppDatabase
import app.simpleexpense.data.ExpenseRepository

/** Manual dependency wiring; the app is small enough not to need a DI library. */
class ExpenseApp : Application() {
    val repository: ExpenseRepository by lazy { ExpenseRepository(AppDatabase.build(this)) }
}
