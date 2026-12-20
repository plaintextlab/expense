package app.simpleexpense.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

/**
 * The span that "this month" means everywhere except the calendar: from one salary to the next.
 *
 * With no salary day set it is the calendar month (salary day 1). With a salary day of 25 it runs
 * from the 25th to the 24th of the next month (a day past the month's end means its last day).
 *
 * A salary recorded as income starts a new period on the day it came. Pay that comes up to
 * [GRACE_DAYS] before the salary day counts for that salary day, so early pay doesn't start a
 * second period a few days later; late pay starts the period on the day it arrives.
 */
data class PayPeriod(val start: LocalDate, val endInclusive: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = date in start..endInclusive

    /** Days left including [today]; at least 1 while the period is open. */
    fun daysLeft(today: LocalDate): Long = (ChronoUnit.DAYS.between(today, endInclusive) + 1).coerceAtLeast(1)

    /** True for the plain calendar month, so labels can just say "This month". */
    val isCalendarMonth: Boolean
        get() = start.dayOfMonth == 1 && endInclusive == YearMonth.from(start).atEndOfMonth()

    companion object {
        const val GRACE_DAYS = 10L

        /** The salary day in [month], moved to the month's last day when the month is shorter. */
        fun salaryDate(month: YearMonth, salaryDay: Int): LocalDate =
            month.atDay(salaryDay.coerceIn(1, 31).coerceAtMost(month.lengthOfMonth()))

        /** The latest scheduled salary date on or before [date]. */
        fun scheduledOnOrBefore(date: LocalDate, salaryDay: Int): LocalDate {
            val month = YearMonth.from(date)
            val here = salaryDate(month, salaryDay)
            return if (!here.isAfter(date)) here else salaryDate(month.minusMonths(1), salaryDay)
        }

        /** The first scheduled salary date strictly after [date]. */
        fun scheduledAfter(date: LocalDate, salaryDay: Int): LocalDate {
            val month = YearMonth.from(date)
            val here = salaryDate(month, salaryDay)
            return if (here.isAfter(date)) here else salaryDate(month.plusMonths(1), salaryDay)
        }

        /**
         * The period containing [today]. [lastSalary] is the latest salary income on or before
         * today, or null if none was recorded.
         */
        fun current(today: LocalDate, salaryDay: Int, lastSalary: LocalDate?): PayPeriod {
            val scheduled = scheduledOnOrBefore(today, salaryDay)
            val start = if (lastSalary != null && !lastSalary.isAfter(today) && !lastSalary.isBefore(scheduled.minusDays(GRACE_DAYS))) {
                lastSalary
            } else {
                scheduled
            }
            // Pay that came early belongs to the next salary day, so the period runs to the one after.
            val end = scheduledAfter(start.plusDays(GRACE_DAYS), salaryDay).minusDays(1)
            return PayPeriod(start, maxOf(end, today))
        }
    }
}
