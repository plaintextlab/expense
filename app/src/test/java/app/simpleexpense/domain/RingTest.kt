package app.simpleexpense.domain

import app.simpleexpense.data.CategoryTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RingTest {
    private fun totals(vararg paise: Long) = paise.mapIndexed { i, p -> CategoryTotal(i + 1L, p, 1) }

    @Test
    fun slicesFillTheRingInOrder() {
        val s = Ring.slices(totals(500, 250, 250))
        assertEquals(listOf(1L, 2L, 3L), s.map { it.categoryId })
        assertEquals(listOf(0f, 180f, 270f), s.map { it.startDegrees })
        assertEquals(listOf(180f, 90f, 90f), s.map { it.sweepDegrees })
    }

    @Test
    fun nothingSpentIsAnEmptyRing() {
        assertTrue(Ring.slices(emptyList()).isEmpty())
        assertTrue(Ring.slices(totals(0)).isEmpty())
    }

    @Test
    fun eightCategoriesEachGetASliceAndANinthStartsOther() {
        assertEquals(8, Ring.slices(totals(8, 7, 6, 5, 4, 3, 2, 1)).size)
        assertTrue(Ring.slices(totals(8, 7, 6, 5, 4, 3, 2, 1)).none { it.categoryId == null })
        val nine = Ring.slices(totals(9, 8, 7, 6, 5, 4, 3, 2, 1))
        assertEquals(8, nine.size)
        assertNull(nine.last().categoryId)
        assertEquals(3L, nine.last().paise) // the two smallest
        assertEquals(360f, nine.last().startDegrees + nine.last().sweepDegrees, 0.01f)
    }

    @Test
    fun percentNeverSaysZeroOrAllWhenItIsNot() {
        assertEquals("38%", Ring.percent(375, 1000))
        assertEquals("<1%", Ring.percent(1, 100_000))
        assertEquals(">99%", Ring.percent(99_999, 100_000))
        assertEquals("100%", Ring.percent(500, 500))
        assertEquals("0%", Ring.percent(0, 0))
    }

    @Test
    fun tapFindsTheSliceClockwiseFromTheTop() {
        val s = Ring.slices(totals(500, 250, 250)) // right half, bottom left, top left
        fun at(dx: Float, dy: Float) = Ring.sliceAt(s, dx, dy, 50f, 100f)?.categoryId
        assertEquals(1L, at(75f, 0f))
        assertEquals(1L, at(1f, -75f))
        assertEquals(2L, at(-53f, 53f))
        assertEquals(3L, at(-53f, -53f))
        assertNull(at(0f, 10f)) // the hole
        assertNull(at(0f, 120f)) // outside
    }
}
