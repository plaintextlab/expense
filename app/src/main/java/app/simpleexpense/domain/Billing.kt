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

    /** The day totals [status] needs: from two cycles back to the end of the current one. */
    fun rangeFor(today: LocalDate): Pair<LocalDate, LocalDate> = today.minusDays(70) to today.plusDays(32)

    /**
     * [purchases] and [payments] are per-day totals per card. Payments made after the statement
     * date go against that statement. Older statements are taken as settled, so a late payment
     * of an earlier bill (made after the next statement) counts against the newer one.
     */
    fun status(card: Card, purchases: List<CardDayTotal>, payments: List<CardDayTotal>, today: LocalDate): CardStatus {
        val current = cycleOf(today, card)
        val statement = previous(current, card)
        fun sum(list: List<CardDayTotal>, c: Cycle) =
            list.filter { it.cardId == card.id && it.date in c && !it.date.isAfter(today) }.sumOf { it.paise }
        val statementPaise = sum(purchases, statement)
        val paid = sum(payments, current)
        return CardStatus(
            card = card,
            statement = statement,
            statementPaise = statementPaise,
            paidPaise = paid,
            current = current,
            currentPaise = sum(purchases, current),
            overdue = statement.due != null && today.isAfter(statement.due) && paid < statementPaise,
        )
    }

    /** What is still to be paid on the latest statements, across cards. */
    fun totalDue(statuses: List<CardStatus>): Long = statuses.sumOf { it.remainingPaise }

    /** Bought on cards since their last statements: next bills, not yet due. */
    fun totalUnbilled(statuses: List<CardStatus>): Long = statuses.sumOf { it.currentPaise }

    /** Cards worth showing: active ones, plus archived ones that still have something on them. */
    fun shown(statuses: List<CardStatus>): List<CardStatus> =
        statuses.filter { !it.card.archived || it.currentPaise > 0 || it.remainingPaise > 0 }
}
