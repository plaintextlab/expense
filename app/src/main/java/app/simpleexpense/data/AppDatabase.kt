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
    entities = [Category::class, Expense::class],
    version = AppDatabase.VERSION,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun categoryDao(): CategoryDao
    abstract fun expenseDao(): ExpenseDao

    companion object {
        const val VERSION = 2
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
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE expense ADD COLUMN paidByCard INTEGER NOT NULL DEFAULT 0")
        }
    }

    val ALL: Array<Migration> = arrayOf(MIGRATION_1_2)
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
            }
            db.insert("category", SQLiteDatabase.CONFLICT_IGNORE, values)
        }
    }
}

object SeedCategories {
    data class Seed(val code: String, val name: String, val excludeFromTotals: Boolean = false)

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
    )
}
