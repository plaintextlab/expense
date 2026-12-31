package app.simpleexpense.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.sql.Connection
import java.sql.DriverManager

/**
 * Runs the real migration SQL on SQLite, starting from the v1 schema Room exported, and checks
 * the result has exactly the structure Room expects for the current version (the same check
 * Room does when the app opens the database), and that no data is lost.
 */
class MigrationTest {
    private fun createStatements(version: Int): List<String> {
        val json = File("schemas/app.simpleexpense.data.AppDatabase/$version.json").readText()
        val sql = Regex("\"createSql\": \"((?:[^\"\\\\]|\\\\.)*)\"")
        // Each entity block starts at its tableName; its table and index SQL use ${TABLE_NAME}.
        return json.split("\"tableName\": \"").drop(1).flatMap { block ->
            val table = block.substringBefore('"')
            sql.findAll(block).map { it.groupValues[1].replace("\${TABLE_NAME}", table).replace("\\\"", "\"") }.toList()
        }
    }

    private fun open(version: Int): Connection =
        DriverManager.getConnection("jdbc:sqlite::memory:").also { c -> createStatements(version).forEach { c.exec(it) } }

    private fun Connection.exec(sql: String) = createStatement().use { it.execute(sql) }

    private fun Connection.rows(sql: String): List<List<String?>> = createStatement().use { st ->
        st.executeQuery(sql).use { rs ->
            val n = rs.metaData.columnCount
            buildList { while (rs.next()) add((1..n).map { rs.getString(it) }) }
        }
    }

    /** Columns, foreign keys and indices of every table, as Room's TableInfo compares them. */
    private fun Connection.structure(): Map<String, List<String>> =
        rows("SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite_%' ORDER BY name").associate { (t) ->
            val cols = rows("PRAGMA table_info(`$t`)").map { r -> "col ${r[1]} ${r[2]} notnull=${r[3]} default=${r[4]} pk=${r[5]}" }
            val fks = rows("PRAGMA foreign_key_list(`$t`)").map { r -> "fk ${r[3]}->${r[2]}.${r[4]} delete=${r[6]}" }
            val idx = rows("PRAGMA index_list(`$t`)").filter { !it[1]!!.startsWith("sqlite_") }.map { r ->
                "index ${r[1]} unique=${r[2]} " + rows("PRAGMA index_info(`${r[1]}`)").joinToString { it[2]!! }
            }
            t!! to (cols + fks.sorted() + idx.sorted())
        }

    private fun v1WithData(): Connection = open(1).apply {
        exec("INSERT INTO category (id, code, name, excludeFromTotals, sortOrder, archived) VALUES (1, 'F', 'Food', 0, 0, 0), (2, 'CC', 'Card bill', 1, 1, 0)")
        exec("INSERT INTO expense (id, date, amountPaise, description, categoryId, createdAt) VALUES (5, 20000, 1000, 'Tea', 1, 1), (9, 20001, 250000, 'Phone', 1, 2), (12, 20002, 5000, 'Bill', 2, 3)")
    }

    @Test
    fun migratingFromV1GivesTheCurrentSchema() {
        val db = v1WithData()
        Migrations.SQL_1_2.forEach { db.exec(it) }
        Migrations.SQL_2_3.forEach { db.exec(it) }
        Migrations.SQL_3_4.forEach { db.exec(it) }
        Migrations.SQL_4_5.forEach { db.exec(it) }
        Migrations.SQL_5_6.forEach { db.exec(it) }
        Migrations.SQL_6_7.forEach { db.exec(it) }
        Migrations.SQL_7_8.forEach { db.exec(it) }
        assertEquals(open(AppDatabase.VERSION).structure(), db.structure())
        assertTrue(db.rows("PRAGMA foreign_key_check").isEmpty())
    }

    @Test
    fun cardPurchasesMoveToADefaultCardAndNothingIsLost() {
        val db = v1WithData()
        Migrations.SQL_1_2.forEach { db.exec(it) }
        db.exec("UPDATE expense SET paidByCard = 1 WHERE id = 9")
        Migrations.SQL_2_3.forEach { db.exec(it) }
        Migrations.SQL_3_4.forEach { db.exec(it) }
        Migrations.SQL_4_5.forEach { db.exec(it) }
        Migrations.SQL_5_6.forEach { db.exec(it) }
        Migrations.SQL_6_7.forEach { db.exec(it) }
        Migrations.SQL_7_8.forEach { db.exec(it) }

        assertEquals(listOf(listOf("1", "Credit card", "31", null, "0", "0", "0", null)), db.rows("SELECT * FROM card"))
        assertEquals(
            listOf(
                listOf("5", "1000", "Tea", null),
                listOf("9", "250000", "Phone", "1"),
                listOf("12", "5000", "Bill", null),
            ),
            db.rows("SELECT id, amountPaise, description, cardId FROM expense ORDER BY id"),
        )
    }

    @Test
    fun noCardIsCreatedWhenNothingWasBoughtByCard() {
        val db = v1WithData()
        Migrations.SQL_1_2.forEach { db.exec(it) }
        Migrations.SQL_2_3.forEach { db.exec(it) }
        Migrations.SQL_3_4.forEach { db.exec(it) }
        Migrations.SQL_4_5.forEach { db.exec(it) }
        Migrations.SQL_5_6.forEach { db.exec(it) }
        Migrations.SQL_6_7.forEach { db.exec(it) }
        Migrations.SQL_7_8.forEach { db.exec(it) }
        assertEquals(emptyList<List<String?>>(), db.rows("SELECT * FROM card"))
        assertEquals(3, db.rows("SELECT id FROM expense WHERE cardId IS NULL").size)
    }

    @Test
    fun anInvestmentCategoryIsAddedOnlyWhenThereIsNone() {
        fun after(vararg setup: String): List<List<String?>> {
            val db = open(7)
            setup.forEach { db.exec(it) }
            Migrations.SQL_7_8.forEach { db.exec(it) }
            return db.rows("SELECT code, name, excludeFromTotals, sortOrder, isInvestment FROM category ORDER BY id")
        }
        val food = "INSERT INTO category (code, name, sortOrder) VALUES ('F', 'Food', 4)"
        assertEquals(listOf(listOf("F", "Food", "0", "4", "0"), listOf("INV", "Investment", "1", "5", "1")), after(food))
        assertEquals(1, after("INSERT INTO category (code, name) VALUES ('SIP', 'Investments')").size)
        assertEquals(listOf("INV", "Invoices", "0", "0", "0"), after("INSERT INTO category (code, name) VALUES ('INV', 'Invoices')").single())
    }
}
