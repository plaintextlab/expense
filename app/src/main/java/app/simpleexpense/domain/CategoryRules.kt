package app.simpleexpense.domain

import app.simpleexpense.data.Category

object CategoryRules {
    const val MAX_CODE_LENGTH = 8

    /** What the code field keeps while typing: upper-case, no spaces or commas, at most 8 characters. */
    fun sanitizeCode(typed: String): String =
        Chars.takeChars(typed.filterNot { it.isWhitespace() || it == ',' || it == '"' }.uppercase(), MAX_CODE_LENGTH)

    data class Errors(val code: String?, val name: String?) {
        val ok get() = code == null && name == null
    }

    /** Code must be present and unique (ignoring case) among other categories; name must be present. */
    fun validate(code: String, name: String, all: List<Category>, selfId: Long?): Errors {
        val c = code.trim()
        val codeError = when {
            c.isEmpty() -> "Enter a code"
            all.any { it.id != selfId && it.code.equals(c, ignoreCase = true) } -> "Code $c is already used"
            else -> null
        }
        val nameError = if (name.isBlank()) "Enter a name" else null
        return Errors(codeError, nameError)
    }

    /** The list with the item at [from] moved to [to]. */
    fun <T> moved(list: List<T>, from: Int, to: Int): List<T> {
        if (from == to || from !in list.indices || to !in list.indices) return list
        return list.toMutableList().apply { add(to, removeAt(from)) }
    }
}
