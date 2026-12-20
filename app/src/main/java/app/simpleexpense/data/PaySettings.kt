package app.simpleexpense.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The salary day: the day of the month the pay period starts (1–31; past a month's end means its
 * last day). 1, the default, makes the pay period the calendar month. Kept in SharedPreferences
 * and exposed as a flow so totals move as soon as it is changed.
 */
class PaySettings(context: Context) {
    private val prefs: SharedPreferences = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val _salaryDay = MutableStateFlow(read())
    val salaryDay: StateFlow<Int> = _salaryDay.asStateFlow()

    private fun read(): Int = prefs.getInt(KEY_SALARY_DAY, DEFAULT_DAY).coerceIn(1, 31)

    fun setSalaryDay(day: Int) {
        val d = day.coerceIn(1, 31)
        prefs.edit().putInt(KEY_SALARY_DAY, d).apply()
        _salaryDay.value = d
    }

    companion object {
        const val DEFAULT_DAY = 1
        private const val PREFS = "pay"
        private const val KEY_SALARY_DAY = "salary_day"
    }
}
