package app.simpleexpense.domain

import app.simpleexpense.data.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cbrt
import kotlin.math.pow
import kotlin.math.sqrt

class CategoryColorsTest {
    private val colors = CategoryColors.ALL.map { it.rgb }
    private fun cat(id: Long, color: Int? = null) = Category(id = id, code = "C$id", name = "Cat $id", color = color)

    /** OKLab, where distance is roughly how different two colours look. */
    private fun lab(rgb: Int): List<Double> {
        val (r, g, b) = listOf(16, 8, 0).map { s ->
            val c = (rgb shr s and 0xFF) / 255.0
            if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val l = cbrt(0.4122214708 * r + 0.5363325363 * g + 0.0514459929 * b)
        val m = cbrt(0.2119034982 * r + 0.6806995451 * g + 0.1073969566 * b)
        val s = cbrt(0.0883024619 * r + 0.2817188376 * g + 0.6299787005 * b)
        return listOf(
            0.2104542553 * l + 0.7936177850 * m - 0.0040720468 * s,
            1.9779984951 * l - 2.4285922050 * m + 0.4505937099 * s,
            0.0259040371 * l + 0.0782717662 * m - 0.8086757660 * s,
        )
    }

    private fun closest(list: List<Int>): Double {
        val labs = list.map(::lab)
        return labs.indices.flatMap { i -> (0 until i).map { j -> sqrt(labs[i].zip(labs[j]) { a, b -> (a - b).pow(2) }.sum()) * 100 } }.min()
    }

    @Test
    fun noTwoColoursComeClose() {
        assertEquals(colors.size, colors.toSet().size)
        assertTrue("closest pair ${closest(colors)}", closest(colors) > 9)
        // The ones given out first, enough for the built-in categories, are further apart still.
        assertTrue("closest pair ${closest(colors.take(13))}", closest(colors.take(13)) > 13)
    }

    @Test
    fun everyoneGetsTheirOwnAndNobodyLosesTheirs() {
        val cats = listOf(cat(1), cat(2, colors[0]), cat(3), cat(4, colors[5]))
        assertEquals(mapOf(1L to colors[1], 3L to colors[2]), CategoryColors.missing(cats))
        val done = cats.map { it.copy(color = CategoryColors.missing(cats)[it.id] ?: it.color) }
        assertEquals(4, done.map { it.color }.toSet().size)
        assertTrue(CategoryColors.missing(done).isEmpty())
    }

    @Test
    fun aSharedOrUnknownColourIsReplacedForTheLaterOne() {
        val changes = CategoryColors.missing(listOf(cat(1, colors[3]), cat(2, colors[3]), cat(3, 0x123456)))
        assertFalse(1L in changes)
        assertEquals(mapOf(2L to colors[0], 3L to colors[1]), changes)
    }

    @Test
    fun whenTheyRunOutTheRestHaveNone() {
        val cats = (1L..25L).map { cat(it) }
        val changes = CategoryColors.missing(cats)
        assertEquals(colors.size, changes.size)
        assertNull(CategoryColors.firstFree(colors.mapIndexed { i, c -> cat(i + 1L, c) }))
        // One with a repeated colour and none left to give ends up without.
        val full = colors.mapIndexed { i, c -> cat(i + 1L, c) } + cat(99, colors[0])
        assertEquals(mapOf(99L to null), CategoryColors.missing(full))
    }

    @Test
    fun coloursTravelInTheCategoriesFile() {
        val csv = CategoryCsv.export(listOf(cat(1, colors[4]), cat(2)))
        assertTrue(csv.contains("#8E24C2"))
        val rows = CategoryCsv.parse(Csv.parse(csv))
        assertEquals(0, rows.invalid)
        assertEquals(listOf(colors[4], null), rows.rows.map { it.color })
        assertNull(CategoryColors.parse("#123456"))
    }
}
