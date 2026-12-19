package app.simpleexpense.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

enum class PeriodType { DAY, WEEK, MONTH }

/** A Day, a 7-day Week (Monday-first by default), or a calendar Month. Construct with [Period.of]. */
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
    fun withType(newType: PeriodType, weekStart: DayOfWeek = DayOfWeek.MONDAY): Period =
        of(newType, start, weekStart)

    companion object {
        /** The summary widget's three periods: today, the week from Sunday, the month from the 1st. */
        fun widgetPeriods(today: LocalDate): List<Period> = listOf(
            of(PeriodType.DAY, today),
            of(PeriodType.WEEK, today, DayOfWeek.SUNDAY),
            of(PeriodType.MONTH, today),
        )

        /** @param weekStart first day of a WEEK: Monday for History, Sunday for the home-screen widget. */
        fun of(type: PeriodType, date: LocalDate, weekStart: DayOfWeek = DayOfWeek.MONDAY): Period = when (type) {
            PeriodType.DAY -> Period(type, date)
            PeriodType.WEEK -> Period(type, date.with(TemporalAdjusters.previousOrSame(weekStart)))
            PeriodType.MONTH -> Period(type, date.withDayOfMonth(1))
        }
    }
}
