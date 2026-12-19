package app.simpleexpense.domain

import app.simpleexpense.data.Card
import app.simpleexpense.data.CardDayTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BillingTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun cycleRunsFromTheDayAfterOneStatementToTheNext() {
        // Statement on the 5th, due on the 25th.
        val c = Billing.cycleOf(d(2026, 12, 19), 5, 25)
        assertEquals(d(2026, 12, 6), c.start)
        assertEquals(d(2027, 1, 5), c.end)
        assertEquals(d(2027, 1, 25), c.due)
        // The statement day itself closes the cycle.
        assertEquals(d(2026, 12, 5), Billing.cycleOf(d(2026, 12, 5), 5, 25).end)
        assertEquals(d(2026, 11, 6), Billing.cycleOf(d(2026, 12, 5), 5, 25).start)
    }

    @Test
    fun dueDayBeforeTheStatementDayFallsNextMonth() {
        // Statement on the 20th, due on the 8th: the Dec 20 statement is due Jan 8.
        assertEquals(d(2027, 1, 8), Billing.cycleOf(d(2026, 12, 19), 20, 8).due)
        assertNull(Billing.cycleOf(d(2026, 12, 19), 20, null).due)
    }

    @Test
    fun lateStatementDaysClampToShortMonths() {
        val feb = Billing.cycleOf(d(2027, 2, 10), 31, null)
        assertEquals(d(2027, 2, 1), feb.start)
        assertEquals(d(2027, 2, 28), feb.end)
        val c30 = Billing.cycleOf(d(2027, 3, 1), 30, null) // after Feb 28 (clamped 30) up to Mar 30
        assertEquals(d(2027, 3, 1), c30.start)
        assertEquals(d(2027, 3, 30), c30.end)
    }

    @Test
    fun previousAndNextCyclesAreContiguous() {
        val card = Card(id = 1, name = "A", statementDay = 15)
        var c = Billing.cycleOf(d(2026, 12, 19), card)
        repeat(14) {
            val p = Billing.previous(c, card)
            assertEquals(c.start.minusDays(1), p.end)
            assertEquals(c, Billing.next(p, card))
            c = p
        }
    }

    @Test
    fun statusSplitsStatementAndUnbilledPerCard() {
        val today = d(2026, 12, 19)
        val hdfc = Card(id = 1, name = "HDFC", statementDay = 5, dueDay = 25)
        val sbi = Card(id = 2, name = "SBI", statementDay = 15, dueDay = 3)
        val totals = listOf(
            CardDayTotal(1, d(2026, 11, 20), 1000), // HDFC Nov 6..Dec 5 statement
            CardDayTotal(1, d(2026, 12, 5), 500),
            CardDayTotal(1, d(2026, 12, 6), 70), // HDFC unbilled
            CardDayTotal(2, d(2026, 12, 1), 300), // SBI Nov 16..Dec 15 statement, due Jan 3
            CardDayTotal(2, d(2026, 12, 18), 40), // SBI unbilled
        )
        val h = Billing.status(hdfc, totals, emptyList(), today)
        assertEquals(1500L, h.statementPaise)
        assertEquals(70L, h.currentPaise)
        assertFalse(h.overdue)
        val s = Billing.status(sbi, totals, emptyList(), today)
        assertEquals(300L, s.statementPaise)
        assertEquals(40L, s.currentPaise)
        assertEquals(1800L, Billing.totalDue(listOf(h, s)))
        assertEquals(110L, Billing.totalUnbilled(listOf(h, s)))

        // Nothing paid by HDFC's due date: still owed, and overdue.
        val later = Billing.status(hdfc, totals, emptyList(), d(2026, 12, 26))
        assertTrue(later.overdue)
        assertEquals(1500L, Billing.totalDue(listOf(later)))
    }

    @Test
    fun cardsFileRoundTrip() {
        val cards = listOf(
            Card(id = 1, name = "HDFC, Regalia", statementDay = 5, dueDay = 25, sortOrder = 0),
            Card(id = 2, name = "Old", statementDay = 31, sortOrder = 1, archived = true),
        )
        val records = Csv.parse(CardCsv.export(cards))
        assertTrue(CardCsv.isCardFile(records))
        assertFalse(CategoryCsv.isCategoryFile(records))
        val parsed = CardCsv.parse(records)
        assertEquals(0, parsed.invalid)
        assertEquals(cards.map { CardRow(it.name, it.statementDay, it.dueDay, it.sortOrder, it.archived) }, parsed.rows)
        assertEquals(1, CardCsv.parse(Csv.parse("Name,StatementDay,DueDay,SortOrder,Archived\nX,40,,0,false\n")).invalid)
    }

    @Test
    fun paymentsAfterTheStatementReduceWhatIsLeft() {
        val today = d(2026, 12, 19)
        val hdfc = Card(id = 1, name = "HDFC", statementDay = 5, dueDay = 25)
        val bought = listOf(CardDayTotal(1, d(2026, 11, 20), 10000), CardDayTotal(1, d(2026, 12, 10), 700))
        val paid = listOf(
            CardDayTotal(1, d(2026, 12, 1), 99999), // before the statement: paid an older bill, not this one
            CardDayTotal(1, d(2026, 12, 8), 4000),
            CardDayTotal(2, d(2026, 12, 9), 5000), // another card
        )
        val part = Billing.status(hdfc, bought, paid, today)
        assertEquals(10000L, part.statementPaise)
        assertEquals(4000L, part.paidPaise)
        assertEquals(6000L, part.remainingPaise)
        assertEquals(700L, part.currentPaise)

        val full = Billing.status(hdfc, bought, paid + CardDayTotal(1, d(2026, 12, 15), 7000), today)
        assertEquals(0L, full.remainingPaise)
        assertEquals(1000L, full.creditPaise)
        assertFalse(Billing.status(hdfc, bought, paid + CardDayTotal(1, d(2026, 12, 15), 7000), d(2026, 12, 30)).overdue)

        // A payment dated in the future doesn't count yet.
        assertEquals(4000L, Billing.status(hdfc, bought, paid + CardDayTotal(1, d(2026, 12, 22), 6000), today).paidPaise)
    }

    @Test
    fun archivedCardsShowOnlyWhileSomethingIsOwed() {
        val today = d(2026, 12, 19)
        val old = Card(id = 3, name = "Old", statementDay = 5, archived = true)
        assertTrue(Billing.shown(listOf(Billing.status(old, emptyList(), emptyList(), today))).isEmpty())
        val owed = Billing.status(old, listOf(CardDayTotal(3, d(2026, 11, 20), 100)), emptyList(), today)
        assertEquals(1, Billing.shown(listOf(owed)).size)
    }
}
