package app.simpleexpense.domain

import app.simpleexpense.data.Category
import app.simpleexpense.data.DescriptionCount

/** A description the user has typed before, how often, and the category it is used with most. */
data class DescriptionUse(val text: String, val uses: Int, val lastUsed: Long, val categoryId: Long)

object Suggestions {

    /** "FF  Fast food": how a chosen category reads in its field. */
    fun categoryLabel(c: Category): String = "${c.code} – ${c.name}"

    /**
     * Categories matching what was typed, best first. "ff" finds code FF first, then names whose
     * word initials start with it ("Fast food"), then names with a word starting with it, then
     * anything containing it. Ties go to the more used category. With nothing typed: most used first.
     */
    fun searchCategories(query: String, categories: List<Category>, usage: Map<Long, Int>, limit: Int): List<Category> {
        val q = query.trim().lowercase()
        val byUse = compareByDescending<Category> { usage[it.id] ?: 0 }.thenBy { it.sortOrder }.thenBy { it.id }
        if (q.isEmpty()) return categories.sortedWith(byUse).take(limit)

        fun rank(c: Category): Int? {
            val code = c.code.lowercase()
            val name = c.name.lowercase()
            val words = name.split(' ', '&', '-', '/').filter { it.isNotEmpty() }
            val initials = words.joinToString("") { Chars.firstChar(it) }
            return when {
                code == q -> 0
                code.startsWith(q) -> 1
                initials.startsWith(q) -> 2
                words.any { it.startsWith(q) } -> 3
                name.contains(q) -> 4
                code.contains(q) -> 5
                else -> null
            }
        }
        return categories
            .mapNotNull { c -> rank(c)?.let { c to it } }
            .sortedWith(compareBy<Pair<Category, Int>> { it.second }.thenComparator { a, b -> byUse.compare(a.first, b.first) })
            .take(limit)
            .map { it.first }
    }

    /**
     * Merges the database's (description, category) counts into one entry per description,
     * ignoring case. The spelling and category used most often win.
     */
    fun descriptionUses(counts: List<DescriptionCount>): List<DescriptionUse> =
        counts.filter { it.description.isNotBlank() }
            .groupBy { it.description.trim().lowercase() }
            .map { (_, rows) ->
                val top = rows.maxWith(compareBy<DescriptionCount> { it.uses }.thenBy { it.lastUsed })
                DescriptionUse(
                    text = top.description.trim(),
                    uses = rows.sumOf { it.uses },
                    lastUsed = rows.maxOf { it.lastUsed },
                    categoryId = rows.groupBy { it.categoryId }.maxBy { (_, r) -> r.sumOf { it.uses } }.key,
                )
            }

    /**
     * Past descriptions containing what was typed (ignoring case), most used on top, then most
     * recent. With nothing typed: the most used overall. The exact text already typed is not offered.
     */
    fun suggestDescriptions(query: String, uses: List<DescriptionUse>, limit: Int): List<DescriptionUse> {
        val q = query.trim().lowercase()
        return uses
            .filter { val t = it.text.lowercase(); t != q && (q.isEmpty() || t.contains(q)) }
            .sortedWith(compareByDescending<DescriptionUse> { it.uses }.thenByDescending { it.lastUsed })
            .take(limit)
    }
}
