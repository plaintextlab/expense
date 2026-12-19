package app.simpleexpense.domain

import app.simpleexpense.data.Card
import app.simpleexpense.data.Category
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Emoji must survive typing rules, CSV export and import, and the backup files unchanged. */
class EmojiTest {
    private val d = LocalDate.of(2026, 12, 19)

    @Test
    fun expensesCsvKeepsEmoji() {
        val rows = listOf(
            CsvRow(d, 25000, "Pizza 🍕 with friends 👨‍👩‍👧", "FF🍔", card = "HDFC 💳"),
            CsvRow(d, 9900, "☕, \"chai\" 🙂", "F", paysCard = "ICICI 🏦"),
        )
        val text = Csv.export(rows)
        val back = CsvImport.plan(text, emptyList(), listOf("FF🍔", "F")).toInsert
        assertEquals(rows, back)
        // What a file holds is UTF-8; decode it the way Import does.
        assertEquals(rows, CsvImport.plan(String(text.toByteArray(Charsets.UTF_8), Charsets.UTF_8), emptyList(), listOf("FF🍔", "F")).toInsert)
    }

    @Test
    fun categoriesAndCardsFilesKeepEmoji() {
        val cats = listOf(Category(id = 1, code = "🍕", name = "Pizza 🍕 & more", sortOrder = 0))
        assertEquals("Pizza 🍕 & more", CategoryCsv.parse(Csv.parse(CategoryCsv.export(cats))).rows.single().name)
        assertEquals("🍕", CategoryCsv.parse(Csv.parse(CategoryCsv.export(cats))).rows.single().code)
        val cards = listOf(Card(id = 1, name = "BOB 💳", statementDay = 1, dueDay = 20))
        assertEquals("BOB 💳", CardCsv.parse(Csv.parse(CardCsv.export(cards))).rows.single().name)
    }

    @Test
    fun codesNeverCutAnEmojiInHalf() {
        // 7 letters + an emoji (two UTF-16 units) + more: the emoji is kept whole or not at all.
        assertEquals("ABCDEFG🍕", CategoryRules.sanitizeCode("abcdefg🍕xyz"))
        assertEquals("🍕🍔", CategoryRules.sanitizeCode("🍕🍔"))
        assertEquals("AB", Chars.takeChars("AB", 5))
        assertEquals("", Chars.takeChars("🍕", 0))
    }

    @Test
    fun searchAndSuggestionsWorkWithEmoji() {
        val pizza = Category(id = 1, code = "PZ", name = "🍕 Pizza", sortOrder = 0)
        assertEquals("PZ", Suggestions.searchCategories("pizza", listOf(pizza), emptyMap(), 5).single().code)
        val uses = listOf(DescriptionUse("Chai ☕", 3, 10, 1))
        assertEquals("Chai ☕", Suggestions.suggestDescriptions("☕", uses, 5).single().text)
    }
}
