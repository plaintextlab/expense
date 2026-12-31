package app.simpleexpense.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverter
import androidx.room.TypeConverters
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import java.time.LocalDate

class Converters {
    @TypeConverter
    fun fromEpochDay(value: Long?): LocalDate? = value?.let(LocalDate::ofEpochDay)

    @TypeConverter
    fun toEpochDay(date: LocalDate?): Long? = date?.toEpochDay()
}

@Database(
    entities = [Category::class, Expense::class, Card::class, Income::class],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun expenseDao(): ExpenseDao
    abstract fun cardDao(): CardDao
    abstract fun incomeDao(): IncomeDao

    companion object {
        const val VERSION = 8
        private const val NAME = "expense.db"

        fun build(context: Context): AppDatabase =
            Room.databaseBuilder(context, AppDatabase::class.java, NAME)
                .addMigrations(*Migrations.ALL)
                // Deliberately no fallbackToDestructiveMigration(): a missing migration
                // must crash in development rather than silently wipe the user's data.
                .addCallback(SeedCallback)
                .build()
    }
}

/**
 * Schema migrations. Each schema version is exported to app/schemas/ (see ksp args).
 * To change the schema: bump [AppDatabase.VERSION], add a Migration(n, n + 1) here,
 * and add a MigrationTestHelper test against the exported JSON.
 */
object Migrations {
    /** v2: expenses can be marked as paid by credit card. Existing entries become "not by card". */
    val SQL_1_2 = listOf("ALTER TABLE expense ADD COLUMN paidByCard INTEGER NOT NULL DEFAULT 0")

    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) = SQL_1_2.forEach(db::execSQL)
    }

    /**
     * v3: named cards with billing cycles. The yes/no paidByCard flag becomes cardId. If any
     * purchase was marked "by card", one card called "Credit card" (statement at month end) is
     * created and those purchases are put on it; its days can be changed in Settings.
     * SQLite on Android 8 can't drop a column, so the expense table is rebuilt; ids are kept.
     */
    val SQL_2_3 = listOf(
        "CREATE TABLE IF NOT EXISTS `card` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
            "`statementDay` INTEGER NOT NULL, `dueDay` INTEGER, `sortOrder` INTEGER NOT NULL DEFAULT 0, " +
            "`archived` INTEGER NOT NULL DEFAULT 0)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_card_name` ON `card` (`name`)",
        "INSERT INTO card (name, statementDay, sortOrder, archived) SELECT 'Credit card', 31, 0, 0 " +
            "WHERE EXISTS (SELECT 1 FROM expense WHERE paidByCard = 1)",
        "CREATE TABLE IF NOT EXISTS `expense_new` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`date` INTEGER NOT NULL, `amountPaise` INTEGER NOT NULL, `description` TEXT NOT NULL DEFAULT '', " +
            "`categoryId` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `cardId` INTEGER, " +
            "FOREIGN KEY(`categoryId`) REFERENCES `category`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT , " +
            "FOREIGN KEY(`cardId`) REFERENCES `card`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT )",
        "INSERT INTO expense_new (id, date, amountPaise, description, categoryId, createdAt, cardId) " +
            "SELECT id, date, amountPaise, description, categoryId, createdAt, " +
            "CASE WHEN paidByCard = 1 THEN (SELECT MIN(id) FROM card) ELSE NULL END FROM expense",
        "DROP TABLE expense",
        "ALTER TABLE expense_new RENAME TO expense",
        "CREATE INDEX IF NOT EXISTS `index_expense_date` ON `expense` (`date`)",
        "CREATE INDEX IF NOT EXISTS `index_expense_categoryId` ON `expense` (`categoryId`)",
        "CREATE INDEX IF NOT EXISTS `index_expense_cardId` ON `expense` (`cardId`)",
    )

    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) = SQL_2_3.forEach(db::execSQL)
    }

    /** v4: a card bill payment records which card it pays. Existing entries pay no card. */
    val SQL_3_4 = listOf(
        "ALTER TABLE expense ADD COLUMN `paysCardId` INTEGER REFERENCES `card`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT",
        "CREATE INDEX IF NOT EXISTS `index_expense_paysCardId` ON `expense` (`paysCardId`)",
    )

    val MIGRATION_3_4 = object : Migration(3, 4) {
        override fun migrate(db: SupportSQLiteDatabase) = SQL_3_4.forEach(db::execSQL)
    }

    /** v5: a card can start from an unpaid balance on a date. Existing cards have none. */
    val SQL_4_5 = listOf(
        "ALTER TABLE card ADD COLUMN `openingBalancePaise` INTEGER NOT NULL DEFAULT 0",
        "ALTER TABLE card ADD COLUMN `openingDate` INTEGER",
    )

    val MIGRATION_4_5 = object : Migration(4, 5) {
        override fun migrate(db: SupportSQLiteDatabase) = SQL_4_5.forEach(db::execSQL)
    }

    /** v6: optional per-category budgets, and income entries. Existing categories get no budget. */
    val SQL_5_6 = listOf(
        "ALTER TABLE category ADD COLUMN `budgetPaise` INTEGER",
        "CREATE TABLE IF NOT EXISTS `income` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `date` INTEGER NOT NULL, " +
            "`amountPaise` INTEGER NOT NULL, `description` TEXT NOT NULL DEFAULT '', `isSalary` INTEGER NOT NULL DEFAULT 1, " +
            "`createdAt` INTEGER NOT NULL)",
        "CREATE INDEX IF NOT EXISTS `index_income_date` ON `income` (`date`)",
    )

    val MIGRATION_5_6 = object : Migration(5, 6) {
        override fun migrate(db: SupportSQLiteDatabase) = SQL_5_6.forEach(db::execSQL)
    }

    /** v7: a colour per category. Existing ones get theirs when the app starts (ExpenseRepository.ensureColors). */
    val SQL_6_7 = listOf("ALTER TABLE category ADD COLUMN `color` INTEGER")

    val MIGRATION_6_7 = object : Migration(6, 7) {
        override fun migrate(db: SupportSQLiteDatabase) = SQL_6_7.forEach(db::execSQL)
    }

    /**
     * v8: investment categories. Adds one called Investment, unless its code is taken or a category
     * is already named like it (that one is left alone; it can be marked in its editor).
     */
    val SQL_7_8 = listOf(
        "ALTER TABLE category ADD COLUMN `isInvestment` INTEGER NOT NULL DEFAULT 0",
        "INSERT INTO category (code, name, excludeFromTotals, sortOrder, archived, isInvestment) " +
            "SELECT 'INV', 'Investment', 1, (SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM category), 0, 1 " +
            "WHERE NOT EXISTS (SELECT 1 FROM category WHERE code = 'INV' OR name LIKE 'invest%')",
    )

    val MIGRATION_7_8 = object : Migration(7, 8) {
        override fun migrate(db: SupportSQLiteDatabase) = SQL_7_8.forEach(db::execSQL)
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
}

/** Inserts the default categories when the database file is first created. */
private object SeedCallback : RoomDatabase.Callback() {
    override fun onCreate(db: SupportSQLiteDatabase) {
        SeedCategories.ALL.forEachIndexed { index, seed ->
            val values = ContentValues().apply {
                put("code", seed.code)
                put("name", seed.name)
                put("excludeFromTotals", if (seed.excludeFromTotals) 1 else 0)
                put("sortOrder", index)
                put("archived", 0)
                put("isInvestment", if (seed.isInvestment) 1 else 0)
            }
            db.insert("category", SQLiteDatabase.CONFLICT_IGNORE, values)
        }
    }
}

object SeedCategories {
    data class Seed(val code: String, val name: String, val excludeFromTotals: Boolean = false, val isInvestment: Boolean = false)

    val ALL = listOf(
        Seed("F", "Food & groceries"),
        Seed("FF", "Fast food"),
        Seed("H", "Household"),
        Seed("C", "Child"),
        Seed("P", "Puturi"),
        Seed("O", "Outing"),
        Seed("M", "Medical"),
        Seed("R", "Repair"),
        Seed("S", "Subscription"),
        Seed("B", "Books"),
        Seed("X", "Misc"),
        Seed("W", "Cash withdrawal", excludeFromTotals = true),
        Seed("CC", "Card bill", excludeFromTotals = true),
        Seed("INV", "Investment", excludeFromTotals = true, isInvestment = true),
    )
}
