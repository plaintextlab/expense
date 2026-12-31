package app.simpleexpense.domain

import app.simpleexpense.data.CategoryTotal
import kotlin.math.atan2
import kotlin.math.hypot

/** One slice of the category ring. [categoryId] is null for "Other", the smallest categories together. */
data class RingSlice(val categoryId: Long?, val paise: Long, val startDegrees: Float, val sweepDegrees: Float)

/** Works out the "spending by category" ring. Angles run clockwise from the top. */
object Ring {
    /** As many colours as stay easy to tell apart side by side. */
    const val MAX_COLORS = 8

    /** [totals], largest first, as slices. More than [MAX_COLORS] become the largest seven plus "Other". */
    fun slices(totals: List<CategoryTotal>): List<RingSlice> {
        val spent = totals.filter { it.paise > 0 }
        val all = spent.sumOf { it.paise }
        val own = if (spent.size <= MAX_COLORS) spent else spent.take(MAX_COLORS - 1)
        val other = spent.drop(own.size).sumOf { it.paise }
        val parts = own.map { it.categoryId to it.paise } + if (other > 0) listOf(null to other) else emptyList()
        var before = 0L
        return parts.map { (id, paise) ->
            val start = (before * 360.0 / all).toFloat()
            before += paise
            RingSlice(id, paise, start, (paise * 360.0 / all).toFloat())
        }
    }

    /** "38%", rounded; "<1%" rather than 0% for something small, and never 100% for only part of it. */
    fun percent(part: Long, all: Long): String {
        if (all <= 0 || part <= 0) return "0%"
        val p = Math.round(part * 100.0 / all)
        return when {
            p < 1 -> "<1%"
            p >= 100 && part < all -> ">99%"
            else -> "$p%"
        }
    }

    /**
     * The slice at a point [dx], [dy] from the ring's centre (y grows downwards), or null in the
     * hole or outside.
     */
    fun sliceAt(slices: List<RingSlice>, dx: Float, dy: Float, innerRadius: Float, outerRadius: Float): RingSlice? {
        if (hypot(dx, dy) !in innerRadius..outerRadius) return null
        val angle = (Math.toDegrees(atan2(dy, dx).toDouble()) + 450) % 360
        return slices.lastOrNull { angle >= it.startDegrees }
    }
}
