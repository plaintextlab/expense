package app.simpleexpense.domain

import app.simpleexpense.data.Category
import app.simpleexpense.data.DescriptionCount
import org.junit.Assert.assertEquals
import org.junit.Test

class SuggestionsTest {
    private val food = Category(id = 1, code = "F", name = "Food & groceries", sortOrder = 0)
    private val fast = Category(id = 2, code = "FF", name = "Fast food", sortOrder = 1)
    private val house = Category(id = 3, code = "H", name = "Household", sortOrder = 2)
    private val books = Category(id = 4, code = "B", name = "Books", sortOrder = 3)
    private val all = listOf(food, fast, house, books)

    private fun search(q: String, usage: Map<Long, Int> = emptyMap()) =
        Suggestions.searchCategories(q, all, usage, limit = 5).map { it.code }

    @Test
    fun ffFindsFastFoodFirst() {
        assertEquals("FF", search("ff").first())
        assertEquals("FF", search("FF").first())
    }

    @Test
    fun exactCodeBeatsPrefixAndNameMatches() {
        // "f": code F exactly, then code FF (prefix), then names starting with f.
        assertEquals(listOf("F", "FF"), search("f").take(2))
    }

    @Test
    fun nameWordsAndInitialsMatch() {
        assertEquals(listOf("H"), search("house"))
        assertEquals(listOf("F"), search("groc")) // a word of "Food & groceries"
        assertEquals("FF", search("fast").first())
        assertEquals(listOf("B"), search("ook")) // contained
        assertEquals(emptyList<String>(), search("zz"))
    }

    @Test
    fun emptyQueryListsMostUsedFirst() {
        assertEquals(listOf("H", "B", "F", "FF"), search("", mapOf(3L to 9, 4L to 4, 1L to 1)))
        assertEquals(listOf("F", "FF", "H", "B"), search("")) // no usage yet: user's order
    }

    @Test
    fun usageBreaksTiesWithinARank() {
        // Both names start with "m" (same rank), so the more used one comes first.
        val medical = Category(id = 10, code = "X1", name = "Medical", sortOrder = 0)
        val movies = Category(id = 11, code = "X2", name = "Movies", sortOrder = 1)
        val list = listOf(medical, movies)
        assertEquals(listOf("X2", "X1"), Suggestions.searchCategories("m", list, mapOf(11L to 5), 5).map { it.code })
        // But an exact code match still beats a more used name match.
        val m = Category(id = 12, code = "M", name = "Misc", sortOrder = 2)
        assertEquals("M", Suggestions.searchCategories("m", list + m, mapOf(11L to 50), 5).first().code)
    }

    @Test
    fun descriptionsMergeIgnoringCaseAndKeepTheirUsualCategory() {
        val uses = Suggestions.descriptionUses(
            listOf(
                DescriptionCount("Tea", 2, 5, 100),
                DescriptionCount("tea", 2, 1, 300),
                DescriptionCount("Tea", 1, 2, 200),
                DescriptionCount("Milk", 1, 3, 50),
                DescriptionCount(" ", 1, 9, 50),
            ),
        )
        val tea = uses.single { it.text.equals("tea", ignoreCase = true) }
        assertEquals("Tea", tea.text)
        assertEquals(8, tea.uses)
        assertEquals(300L, tea.lastUsed)
        assertEquals(2L, tea.categoryId)
        assertEquals(2, uses.size)
    }

    @Test
    fun suggestionsAreMostUsedFirstAndSkipWhatIsTyped() {
        val uses = listOf(
            DescriptionUse("Tea", 8, 300, 2),
            DescriptionUse("Milk", 3, 50, 1),
            DescriptionUse("Masala tea", 3, 400, 2),
            DescriptionUse("Bread", 1, 10, 1),
        )
        assertEquals(listOf("Tea", "Masala tea", "Milk"), Suggestions.suggestDescriptions("", uses, 3).map { it.text })
        assertEquals(listOf("Tea", "Masala tea"), Suggestions.suggestDescriptions("te", uses, 5).map { it.text })
        assertEquals(listOf("Masala tea"), Suggestions.suggestDescriptions("tea", uses, 5).map { it.text })
    }
}
