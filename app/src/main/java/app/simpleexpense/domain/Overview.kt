package app.simpleexpense.domain

import app.simpleexpense.data.DayTotal
import java.time.LocalDate
import java.time.YearMonth

/** A day, week or month with its totals in paise. */
/** [cardPaise] is the part bought on the credit card, counted or not (it is what the card bill covers). */
data class Bucket(val period: Period, val countedPaise: Long, val excludedPaise: Long, val cardPaise: Long = 0)

/**
 * History works from per-day totals only (aggregated in SQLite), never from individual
 * entries, so it stays fast however much data there is. Entries are loaded for one day at a
 * time, when that day is opened. All lists are newest first and include empty periods as zero.
 * Entries dated after today are left out; they can still be opened by date.
 */
object Overview {
    /** How many rows each History tab shows. */
    fun rowCount(type: PeriodType): Int = when (type) {
        PeriodType.DAY -> 14
        PeriodType.WEEK -> 12
        PeriodType.MONTH -> 12
    }

    /** First day any History tab needs: the 1st of the month 11 months ago (the earliest of the three). */
    fun totalsStart(today: LocalDate): LocalDate = YearMonth.from(today).minusMonths(11).atDay(1)

    /** The last [rowCount] days, weeks or months up to and including today's. */
    fun buckets(type: PeriodType, totals: List<DayTotal>, today: LocalDate): List<Bucket> {
        val periods = generateSequence(Period.of(type, today)) { it.previous() }.take(rowCount(type)).toList()
        return sum(periods, totals, today)
    }

    /** Each day of [period] up to today, newest first: what opening a week or month shows. */
    fun daysIn(period: Period, totals: List<DayTotal>, today: LocalDate): List<Bucket> {
        val last = minOf(period.endInclusive, today)
        if (last.isBefore(period.start)) return emptyList()
        val days = generateSequence(last) { it.minusDays(1) }
            .takeWhile { !it.isBefore(period.start) }
            .map { Period.of(PeriodType.DAY, it) }
            .toList()
        return sum(days, totals, today)
    }

    /** Total of a whole period (up to today) from per-day totals. */
    fun total(period: Period, totals: List<DayTotal>, today: LocalDate): Bucket = sum(listOf(period), totals, today).single()

    private fun sum(periods: List<Period>, totals: List<DayTotal>, today: LocalDate): List<Bucket> {
        val counted = totals.filter { !it.date.isAfter(today) }
        return periods.map { p ->
            val inside = counted.filter { it.date in p }
            Bucket(p, inside.sumOf { it.countedPaise }, inside.sumOf { it.excludedPaise }, inside.sumOf { it.cardPaise })
        }
    }
}
