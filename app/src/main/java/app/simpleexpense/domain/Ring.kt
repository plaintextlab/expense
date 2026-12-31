package app.simpleexpense.domain

import app.simpleexpense.data.CategoryTotal
import kotlin.math.atan2
import kotlin.math.hypot

/** One category's slice of the ring. */
data class RingSlice(val categoryId: Long, val startDegrees: Float, val sweepDegrees: Float)

/** Works out the "spending by category" ring. Angles run clockwise from the top. */
object Ring {
    /** [totals], largest first, as slices. */
    fun slices(totals: List<CategoryTotal>): List<RingSlice> {
        val spent = totals.filter { it.paise > 0 }
        val all = spent.sumOf { it.paise }
        var before = 0L
        return spent.map { t ->
            val start = (before * 360.0 / all).toFloat()
            before += t.paise
            RingSlice(t.categoryId, start, (t.paise * 360.0 / all).toFloat())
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
