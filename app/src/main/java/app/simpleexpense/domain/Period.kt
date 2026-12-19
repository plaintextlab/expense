package app.simpleexpense.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class PeriodType { DAY, WEEK, MONTH }

/**
 * A Day, a Sunday-to-Saturday Week, or a calendar Month. Construct with [Period.of].
 * Every week in the app (History and the widget) starts on [WEEK_START].
 */
@ConsistentCopyVisibility
data class Period private constructor(val type: PeriodType, val start: LocalDate) {

    val endInclusive: LocalDate
        get() = when (type) {
            PeriodType.DAY -> start
            PeriodType.WEEK -> start.plusDays(6)
            PeriodType.MONTH -> start.with(TemporalAdjusters.lastDayOfMonth())
        }

    operator fun contains(date: LocalDate): Boolean = date in start..endInclusive

    fun next(): Period = shift(1)
    fun previous(): Period = shift(-1)

    private fun shift(n: Long): Period = when (type) {
        PeriodType.DAY -> Period(type, start.plusDays(n))
        PeriodType.WEEK -> Period(type, start.plusWeeks(n))
        PeriodType.MONTH -> Period(type, start.plusMonths(n))
    }

    /** Same anchor date, different granularity (keeps the start day in view). */
    fun withType(newType: PeriodType): Period = of(newType, start)

    companion object {
        val WEEK_START: DayOfWeek = DayOfWeek.SUNDAY

        fun of(type: PeriodType, date: LocalDate): Period = when (type) {
            PeriodType.DAY -> Period(type, date)
            PeriodType.WEEK -> Period(type, date.with(TemporalAdjusters.previousOrSame(WEEK_START)))
            PeriodType.MONTH -> Period(type, date.withDayOfMonth(1))
        }

        /** The summary widget's three periods: today, this week, this month. */
        fun widgetPeriods(today: LocalDate): List<Period> =
            listOf(PeriodType.DAY, PeriodType.WEEK, PeriodType.MONTH).map { of(it, today) }
    }
}
