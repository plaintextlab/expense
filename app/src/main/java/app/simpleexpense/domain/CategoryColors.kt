package app.simpleexpense.domain

import app.simpleexpense.data.Category

/**
 * The colours categories can have. Each category has its own, and no two here look alike on a light
 * or a dark screen. The earliest are the furthest apart, so they are given out in order. With more
 * categories than colours, the rest have none and show grey: more shades would only look the same.
 */
object CategoryColors {
    /** [rgb] is 0xRRGGBB. */
    data class Named(val name: String, val rgb: Int) {
        val hex: String get() = "#%06X".format(java.util.Locale.ROOT, rgb)
    }

    val ALL = listOf(
        Named("Red", 0xE02020),
        Named("Blue", 0x2F6BFF),
        Named("Green", 0x178A34),
        Named("Yellow", 0xF2C200),
        Named("Purple", 0x8E24C2),
        Named("Orange", 0xFF7F11),
        Named("Cyan", 0x22C3EE),
        Named("Brown", 0x80502A),
        Named("Pink", 0xFF9DBB),
        Named("Navy", 0x28348C),
        Named("Lime", 0x8CE02C),
        Named("Magenta", 0xF02CD0),
        Named("Teal", 0x0C8F86),
        Named("Maroon", 0x861230),
        Named("Lavender", 0xB79CFA),
        Named("Mint", 0x86E0BC),
        Named("Olive", 0x7E7D0A),
        Named("Slate", 0x6E7A92),
        Named("Forest", 0x0C4F2C),
        Named("Peach", 0xF0BC96),
    )

    private val valid = ALL.map { it.rgb }.toSet()

    fun nameOf(rgb: Int?): String? = ALL.firstOrNull { it.rgb == rgb }?.name

    fun hexOf(rgb: Int?): String = ALL.firstOrNull { it.rgb == rgb }?.hex.orEmpty()

    /** Reads "#E02020"; null for anything that isn't one of [ALL]. */
    fun parse(text: String): Int? = ALL.firstOrNull { it.hex.equals(text.trim(), ignoreCase = true) }?.rgb

    /** The first colour none of [categories] has, or null when all are taken. */
    fun firstFree(categories: List<Category>): Int? {
        val used = categories.mapNotNull { it.color }.toSet()
        return ALL.firstOrNull { it.rgb !in used }?.rgb
    }

    /**
     * New colours for the categories that need one: those with none, and those whose colour an
     * earlier one in [categories] already has. Everyone else keeps theirs.
     */
    fun missing(categories: List<Category>): Map<Long, Int?> {
        val used = mutableSetOf<Int>()
        val without = categories.filterNot { c -> c.color != null && c.color in valid && used.add(c.color) }
        val free = ALL.map { it.rgb }.filter { it !in used }.iterator()
        return without
            .associate { it to (if (free.hasNext()) free.next() else null) }
            .filter { (c, color) -> c.color != color }
            .mapKeys { it.key.id }
    }
}
