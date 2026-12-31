package app.simpleexpense.domain

import java.time.LocalDate
import java.time.YearMonth

/** What the day / month / year wheels offer, kept out of the UI so it can be unit-tested. */
object DateWheels {
    /** From 2000 to five years ahead, stretched if [initial] lies outside that. */
    fun years(initial: LocalDate, today: LocalDate): IntRange = minOf(2000, initial.year)..maxOf(today.year + 5, initial.year)

    /** The date the wheels show; a day the month doesn't have becomes its last day. */
    fun date(year: Int, month: Int, day: Int): LocalDate {
        val m = YearMonth.of(year, month)
        return m.atDay(day.coerceIn(1, m.lengthOfMonth()))
    }
}
