package app.simpleexpense.domain

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Pure helpers for form input, kept out of the UI so they can be unit-tested. */
object Input {
    private const val MAX_WHOLE_DIGITS = 9 // ₹99,99,99,999 is plenty for one entry

    /**
     * Filters what the user typed into the amount field: digits and one decimal point,
     * at most two decimals. Commas, spaces and other keypad characters are dropped.
     * Returns [previous] when the new text cannot be made valid (e.g. a 3rd decimal).
     */
    fun sanitizeAmount(previous: String, typed: String): String {
        val cleaned = typed.filter { it.isDigit() || it == '.' }
        val dot = cleaned.indexOf('.')
        if (dot >= 0 && cleaned.indexOf('.', dot + 1) >= 0) return previous
        val whole = if (dot >= 0) cleaned.substring(0, dot) else cleaned
        val frac = if (dot >= 0) cleaned.substring(dot + 1) else ""
        if (frac.length > 2 || whole.length > MAX_WHOLE_DIGITS) return previous
        return cleaned
    }

    /** Label for a History row or heading: a day, a week range, or a month. */
    fun periodLabel(period: Period, today: LocalDate, locale: Locale = Locale.getDefault()): String = when (period.type) {
        PeriodType.DAY -> dateLabel(period.start, today, locale)
        PeriodType.WEEK -> weekLabel(period, today, locale)
        PeriodType.MONTH -> monthLabel(YearMonth.from(period.start), today, locale)
    }

    /**
     * "13 – 19 Dec", "29 Nov – 5 Dec", "28 Dec 2025 – 3 Jan 2026" (year shown when not the
     * current one); "This week, 13 – 19 Dec" for the week containing today.
     */
    fun weekLabel(week: Period, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        val range = rangeLabel(week.start, week.endInclusive, today, locale)
        return if (today in week) "This week, $range" else range
    }

    /** "13 – 19 Dec", "29 Nov – 5 Dec", "28 Dec 2025 – 3 Jan 2026": years only when needed. */
    fun rangeLabel(s: LocalDate, e: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        fun f(d: LocalDate, p: String) = d.format(DateTimeFormatter.ofPattern(p, locale))
        val endText = if (e.year == today.year && s.year == today.year) f(e, "d MMM") else f(e, "d MMM yyyy")
        val startText = when {
            s.year != e.year -> f(s, "d MMM yyyy")
            s.month != e.month -> f(s, "d MMM")
            else -> f(s, "d")
        }
        return "$startText – $endText"
    }

    /** "December 2026"; "This month, December 2026" for the current month. */
    fun monthLabel(month: YearMonth, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        val text = month.format(DateTimeFormatter.ofPattern("MMMM yyyy", locale))
        return if (month == YearMonth.from(today)) "This month, $text" else text
    }

    /** "This month, December 2026" for a plain calendar month, otherwise "25 Dec – 24 Jan". */
    fun payPeriodLabel(p: PayPeriod, today: LocalDate, locale: Locale = Locale.getDefault()): String =
        if (p.isCalendarMonth) monthLabel(YearMonth.from(p.start), today, locale) else rangeLabel(p.start, p.endInclusive, today, locale)

    /** For tight spaces such as the widget: "This month", or "Since 25 Dec". */
    fun payPeriodShortLabel(p: PayPeriod, today: LocalDate, locale: Locale = Locale.getDefault()): String =
        if (p.isCalendarMonth) "This month" else "Since ${shortDate(p.start, today, locale)}"

    /** "Today, Sat 19 Dec", "Yesterday, Fri 18 Dec", "Thu 17 Dec", or "Mon 1 Jan 2024" for another year. */
    /** "19 Dec", with the year when it is not this year: for dated lists such as the card view. */
    fun shortDate(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String =
        date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMM" else "d MMM yy", locale))

    fun dateLabel(date: LocalDate, today: LocalDate, locale: Locale = Locale.getDefault()): String {
        val pattern = if (date.year == today.year) "EEE d MMM" else "EEE d MMM yyyy"
        val text = date.format(DateTimeFormatter.ofPattern(pattern, locale))
        return when (date) {
            today -> "Today, $text"
            today.minusDays(1) -> "Yesterday, $text"
            today.plusDays(1) -> "Tomorrow, $text"
            else -> text
        }
    }
}
