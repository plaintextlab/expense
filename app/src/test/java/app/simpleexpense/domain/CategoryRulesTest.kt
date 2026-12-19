package app.simpleexpense.domain

import app.simpleexpense.data.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryRulesTest {
    private val all = listOf(
        Category(id = 1, code = "F", name = "Food"),
        Category(id = 2, code = "FF", name = "Fast food"),
    )

    @Test
    fun sanitizeCode() {
        assertEquals("FF", CategoryRules.sanitizeCode("f f"))
        assertEquals("AB", CategoryRules.sanitizeCode("a,\"b"))
        assertEquals("ABCDEFGH", CategoryRules.sanitizeCode("abcdefghij"))
    }

    @Test
    fun codeMustBeUniqueIgnoringCaseButMayKeepItsOwn() {
        assertEquals("Code ff is already used", CategoryRules.validate("ff", "x", all, selfId = null).code)
        assertEquals("Code FF is already used", CategoryRules.validate("FF", "x", all, selfId = 1).code)
        assertTrue(CategoryRules.validate("FF", "Fast food", all, selfId = 2).ok)
        assertTrue(CategoryRules.validate("T", "Travel", all, selfId = null).ok)
    }

    @Test
    fun codeAndNameRequired() {
        val e = CategoryRules.validate(" ", " ", all, selfId = null)
        assertEquals("Enter a code", e.code)
        assertEquals("Enter a name", e.name)
        assertNull(CategoryRules.validate("T", "x", all, null).name)
    }

    @Test
    fun moved() {
        val l = listOf("a", "b", "c", "d")
        assertEquals(listOf("b", "c", "a", "d"), CategoryRules.moved(l, 0, 2))
        assertEquals(listOf("a", "d", "b", "c"), CategoryRules.moved(l, 3, 1))
        assertSame(l, CategoryRules.moved(l, 0, -1))
        assertSame(l, CategoryRules.moved(l, 3, 4))
    }
}
