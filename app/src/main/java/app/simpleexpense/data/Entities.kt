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


/**
 * A credit card. Purchases from the day after one statement date up to the next form a
 * billing cycle; that cycle's total is the statement, payable by the due day. Added in v3.
 */
@Entity(
    tableName = "card",
    indices = [Index(value = ["name"], unique = true)],
)
data class Card(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    /** Day of the month the statement is generated (1–31; 31 means the month's last day). */
    val statementDay: Int,
    /** Day of the month the bill must be paid, or null if not set. */
    val dueDay: Int? = null,
    @ColumnInfo(defaultValue = "0") val sortOrder: Int = 0,
    /** Hidden from Add, still shown in History. */
    @ColumnInfo(defaultValue = "0") val archived: Boolean = false,
    /**
     * Bill amount still unpaid on [openingDate], from before the app tracked this card. Purchases
     * from cycles closed by then, and payments up to then, are taken as included. Added in v5.
     */
    @ColumnInfo(defaultValue = "0") val openingBalancePaise: Long = 0,
    /** When [openingBalancePaise] applies; null when no opening balance has been set. */
    val openingDate: LocalDate? = null,
)

/** Query result: one card's purchases on one day. */
data class CardDayTotal(val cardId: Long, val date: LocalDate, val paise: Long)
/** Query result: one day's totals in paise (not a table). */
data class DayTotal(
    val date: LocalDate,
    val countedPaise: Long,
    val excludedPaise: Long,
    /** Part of the day bought on any credit card, whatever the category. */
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
        // A card with purchases can only be archived, never deleted.
        ForeignKey(entity = Card::class, parentColumns = ["id"], childColumns = ["cardId"], onDelete = ForeignKey.RESTRICT),
        ForeignKey(entity = Card::class, parentColumns = ["id"], childColumns = ["paysCardId"], onDelete = ForeignKey.RESTRICT),
    ],
    indices = [Index("date"), Index("categoryId"), Index("cardId"), Index("paysCardId")],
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
    /** The credit card it was bought on, or null for bank / cash. Replaced v2's paidByCard flag in v3. */
    val cardId: Long? = null,
    /** For a card bill payment (a transfer, in an excluded category): the card it pays. Added in v4. */
    val paysCardId: Long? = null,
)

/** Query result: how many entries use a category. */
data class CategoryUse(val categoryId: Long, val uses: Int)

/** Query result: a (description, category) pair with how often and how recently it was used. */
data class DescriptionCount(val description: String, val categoryId: Long, val uses: Int, val lastUsed: Long)

/** Query result: counted spending in one category over a range. */
data class CategoryTotal(val categoryId: Long, val paise: Long, val entries: Int)
