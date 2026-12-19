package app.simpleexpense.data

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import java.time.LocalDate

@Entity(
    tableName = "category",
    indices = [Index(value = ["code"], unique = true)],
)
data class Category(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Short unique code, stored upper-case, e.g. "FF". */
    val code: String,
    val name: String,
    /** Transfers such as cash withdrawals or card bills: shown, but not counted in totals. */
    @ColumnInfo(defaultValue = "0") val excludeFromTotals: Boolean = false,
    @ColumnInfo(defaultValue = "0") val sortOrder: Int = 0,
    /** Hidden from the picker, still shown in history. */
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
)

/** Query result: one day's totals in paise (not a table). */
data class DayTotal(
    val date: LocalDate,
    val countedPaise: Long,
    val excludedPaise: Long,
    /** Part of the day bought on the credit card, whatever the category. */
    val cardPaise: Long = 0,
)

@Entity(
    tableName = "expense",
    foreignKeys = [
        ForeignKey(
            entity = Category::class,
            parentColumns = ["id"],
            childColumns = ["categoryId"],
            // A category that still has expenses can never be hard-deleted; it must be archived.
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("date"), Index("categoryId")],
)
data class Expense(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Stored as epoch day. */
    val date: LocalDate,
    /** Integer paise; ₹1 = 100. */
    val amountPaise: Long,
    @ColumnInfo(defaultValue = "") val description: String = "",
    val categoryId: Long,
    /** Epoch millis. */
    val createdAt: Long,
    /** Bought on the credit card: spent today, paid from the bank with the card bill later. Added in v2. */
    @ColumnInfo(defaultValue = "0") val paidByCard: Boolean = false,
)

/** Query result: how many entries use a category. */
data class CategoryUse(val categoryId: Long, val uses: Int)

/** Query result: a (description, category) pair with how often and how recently it was used. */
data class DescriptionCount(val description: String, val categoryId: Long, val uses: Int, val lastUsed: Long)
