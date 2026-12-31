package app.simpleexpense.domain

import app.simpleexpense.data.Card
import app.simpleexpense.data.CardDayTotal
import java.time.LocalDate
import java.time.YearMonth

/**
 * One billing cycle of a card: purchases from [start] to [end] (the statement date, inclusive)
 * go on that statement, which is payable by [due] (null when the card has no due day set).
 */
data class Cycle(val start: LocalDate, val end: LocalDate, val due: LocalDate?) {
    operator fun contains(date: LocalDate) = !date.isBefore(start) && !date.isAfter(end)
}

/** Where a card stands today: the last statement and what has been bought since. */
data class CardStatus(
    val card: Card,
    /** The cycle that closed most recently: its statement is the bill to pay now. */
    val statement: Cycle,
    val statementPaise: Long,
    /** Paid to this card since the statement date (up to today). */
    val paidPaise: Long,
    /** The cycle still open today (unbilled), which closes on its end date. */
    val current: Cycle,
    val currentPaise: Long,
    /** True when the due date has passed and part of the statement is still unpaid. */
    val overdue: Boolean,
) {
    /** What is left to pay on the statement; never below zero (an overpayment just clears it). */
    val remainingPaise: Long get() = (statementPaise - paidPaise).coerceAtLeast(0)

    /** Paid beyond the statement, which will go towards the next one. */
    val creditPaise: Long get() = (paidPaise - statementPaise).coerceAtLeast(0)
}

object Billing {
    /** A day of the month, clamped to the month's length: day 31 in February is the 28th/29th. */
    fun dayIn(month: YearMonth, day: Int): LocalDate = month.atDay(day.coerceIn(1, month.lengthOfMonth()))

    /**
     * The opening date for a new card with nothing owed on it. With one, the card keeps a running
     * total, so early payments and unpaid months are never forgotten; a year back leaves room for
     * purchases entered late.
     */
    fun runningFrom(date: LocalDate): LocalDate = date.minusYears(1)

    /** The cycle [date] falls in, for a card whose statement is made on [statementDay]. */
    fun cycleOf(date: LocalDate, statementDay: Int, dueDay: Int?): Cycle {
        val month = YearMonth.from(date)
        val closeThisMonth = dayIn(month, statementDay)
        val end = if (date.isAfter(closeThisMonth)) dayIn(month.plusMonths(1), statementDay) else closeThisMonth
        val start = dayIn(YearMonth.from(end).minusMonths(1), statementDay).plusDays(1)
        return Cycle(start, end, dueDay?.let { dueAfter(end, it) })
    }

    fun cycleOf(date: LocalDate, card: Card): Cycle = cycleOf(date, card.statementDay, card.dueDay)

    fun previous(cycle: Cycle, card: Card): Cycle = cycleOf(cycle.start.minusDays(1), card)
    fun next(cycle: Cycle, card: Card): Cycle = cycleOf(cycle.end.plusDays(1), card)

    /** The first [dueDay] after the statement date: same month if it is still ahead, else next month. */
    fun dueAfter(statement: LocalDate, dueDay: Int): LocalDate {
        val sameMonth = dayIn(YearMonth.from(statement), dueDay)
        return if (sameMonth.isAfter(statement)) sameMonth else dayIn(YearMonth.from(statement).plusMonths(1), dueDay)
    }

    /**
     * The day totals [status] needs: from two cycles back (or from the start of the cycle of the
     * earliest opening balance, if older) to the end of the current cycle.
     */
    fun rangeFor(today: LocalDate, cards: List<Card> = emptyList()): Pair<LocalDate, LocalDate> {
        val earliest = cards.mapNotNull { c -> c.openingDate?.let { cycleOf(minOf(it, today), c).start } }.minOrNull()
        val start = listOfNotNull(today.minusDays(70), earliest).min()
        return start to today.plusDays(32)
    }

    /**
     * [purchases] and [payments] are per-day totals per card.
     *
     * With an opening balance (owed on its date), the card keeps a running total from then: the
     * balance, plus every cycle that has closed since (from the cycle the opening date falls in),
     * minus every payment after that date. So an unpaid bill carries into the next statement.
     * Purchases from cycles that closed before the opening date, and payments up to it, are
     * taken as already in the balance.
     *
     * Without one, only the latest statement counts, and payments made after its statement date
     * go against it; older statements are taken as settled.
     */
    fun status(card: Card, purchases: List<CardDayTotal>, payments: List<CardDayTotal>, today: LocalDate): CardStatus {
        val current = cycleOf(today, card)
        val statement = previous(current, card)
        fun bought(from: LocalDate, to: LocalDate) =
            purchases.filter { it.cardId == card.id && !it.date.isBefore(from) && !it.date.isAfter(minOf(to, today)) }.sumOf { it.paise }
        fun paid(afterExclusive: LocalDate, to: LocalDate) =
            payments.filter { it.cardId == card.id && it.date.isAfter(afterExclusive) && !it.date.isAfter(minOf(to, today)) }.sumOf { it.paise }

        val opening = card.openingDate?.let { minOf(it, today) }
        // Billed: what statements up to the latest one asked for, since the starting point.
        val billed: Long
        // Payments after this day count; those up to the latest statement date reduce what it shows.
        val paymentsAfter: LocalDate
        if (opening != null) {
            val first = cycleOf(opening, card)
            billed = card.openingBalancePaise + if (first.start.isAfter(statement.end)) 0 else bought(first.start, statement.end)
            paymentsAfter = opening
        } else {
            billed = bought(statement.start, statement.end)
            paymentsAfter = statement.end
        }
        var statementPaise = billed - if (paymentsAfter.isBefore(statement.end)) paid(paymentsAfter, statement.end) else 0
        var paidSince = paid(maxOf(paymentsAfter, statement.end), today)
        if (statementPaise < 0) {
            // Paid ahead before the statement: show it as paid towards this one.
            paidSince -= statementPaise
            statementPaise = 0
        }
        return CardStatus(
            card = card,
            statement = statement,
            statementPaise = statementPaise,
            paidPaise = paidSince,
            current = current,
            currentPaise = bought(current.start, current.end),
            overdue = statement.due != null && today.isAfter(statement.due) && paidSince < statementPaise,
        )
    }

    /** What is still to be paid on the latest statements, across cards. */
    fun totalDue(statuses: List<CardStatus>): Long = statuses.sumOf { it.remainingPaise }

    /**
     * Everything owed on the cards: what is left on the statements plus unbilled purchases, less
     * anything paid beyond a statement (which goes towards the next one). Never below zero.
     */
    fun totalOutstanding(statuses: List<CardStatus>): Long =
        statuses.sumOf { (it.remainingPaise + it.currentPaise - it.creditPaise).coerceAtLeast(0) }

    /** The bill part of what is owed, in one line for the card widget. */
    fun dueLine(statuses: List<CardStatus>, today: LocalDate): String {
        val unpaid = statuses.filter { it.remainingPaise > 0 }
        val amount = Money.format(totalDue(unpaid))
        val next = unpaid.mapNotNull { it.statement.due }.minOrNull()
        return when {
            statuses.isEmpty() -> "No card purchases yet"
            unpaid.isEmpty() -> "Nothing due now"
            unpaid.any { it.overdue } -> "$amount due, overdue"
            next != null -> "$amount due ${Input.shortDate(next, today)}"
            else -> "$amount due"
        }
    }

    /** Bought on cards since their last statements: next bills, not yet due. */
    fun totalUnbilled(statuses: List<CardStatus>): Long = statuses.sumOf { it.currentPaise }

    /** Cards worth showing: active ones, plus archived ones that still have something on them. */
    fun shown(statuses: List<CardStatus>): List<CardStatus> =
        statuses.filter { !it.card.archived || it.currentPaise > 0 || it.remainingPaise > 0 }
}
