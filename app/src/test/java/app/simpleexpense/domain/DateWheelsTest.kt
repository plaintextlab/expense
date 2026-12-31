package app.simpleexpense.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class DateWheelsTest {
    @Test
    fun aDayTheMonthLacksBecomesItsLastDay() {
        assertEquals(LocalDate.of(2027, 2, 28), DateWheels.date(2027, 2, 31))
        assertEquals(LocalDate.of(2028, 2, 29), DateWheels.date(2028, 2, 30))
        assertEquals(LocalDate.of(2026, 12, 31), DateWheels.date(2026, 12, 31))
    }

    @Test
    fun yearsAlwaysIncludeTheDateBeingEdited() {
        val today = LocalDate.of(2026, 12, 31)
        assertEquals(2000..2031, DateWheels.years(today, today))
        assertEquals(1998..2031, DateWheels.years(LocalDate.of(1998, 1, 1), today))
        assertEquals(2000..2040, DateWheels.years(LocalDate.of(2040, 1, 1), today))
    }
}
