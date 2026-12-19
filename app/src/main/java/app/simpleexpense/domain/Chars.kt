package app.simpleexpense.domain

import java.text.BreakIterator

/**
 * Text helpers that never cut an emoji in half. Kotlin's take(n) counts UTF-16 units, so it can
 * split an emoji (two units, or several joined together) and leave a broken character behind.
 */
object Chars {
    /** The first [n] user-visible characters (grapheme clusters: one emoji, with skin tone, counts as one). */
    fun takeChars(text: String, n: Int): String {
        if (n <= 0) return ""
        val breaks = BreakIterator.getCharacterInstance()
        breaks.setText(text)
        var end = 0
        repeat(n) {
            val next = breaks.next()
            if (next == BreakIterator.DONE) return text
            end = next
        }
        return text.substring(0, end)
    }

    /** The first user-visible character, or "" for empty text. */
    fun firstChar(text: String): String = takeChars(text, 1)
}
