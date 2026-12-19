package app.simpleexpense.domain

/** Rupee amounts are held as integer paise everywhere; these helpers convert at the edges. */
object Money {

    /** "₹1,23,456" or "₹1,23,456.50" (paise shown only when non-zero). Indian digit grouping. */
    fun format(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val abs = Math.abs(paise)
        return "$sign₹${groupIndian(abs / 100)}${fraction(abs % 100)}"
    }

    /**
     * Compact rupees for tight spaces such as calendar cells: "450", "12.5k", "1.2L", "3.4Cr"
     * (thousand, lakh, crore). No symbol; paise dropped.
     */
    fun short(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val rupees = Math.abs(paise) / 100
        fun one(value: Long, unit: Long, suffix: String): String {
            val tenths = value * 10 / unit
            val text = if (tenths >= 1000 || tenths % 10 == 0L) "${tenths / 10}" else "${tenths / 10}.${tenths % 10}"
            return "$sign$text$suffix"
        }
        return when {
            rupees < 1_000 -> "$sign$rupees"
            rupees < 1_00_000 -> one(rupees, 1_000, "k")
            rupees < 1_00_00_000 -> one(rupees, 1_00_000, "L")
            else -> one(rupees, 1_00_00_000, "Cr")
        }
    }

    /** Plain rupees for CSV: "1234", "1234.50". No grouping, no symbol. */
    fun toPlainRupees(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val abs = Math.abs(paise)
        return "$sign${abs / 100}${fraction(abs % 100)}"
    }

    /**
     * Parses user or CSV input in rupees: "120", "120.5", "1,23,456.75", "₹ 99".
     * Returns null for anything that isn't a plain decimal with at most two fraction digits.
     */
    fun parseRupees(input: String): Long? {
        var s = input.trim().replace("₹", "").replace(",", "").replace(" ", "")
        if (s.isEmpty()) return null
        val negative = s.startsWith("-")
        if (negative) s = s.substring(1)
        val parts = s.split('.')
        if (parts.size > 2) return null
        val whole = parts[0]
        val frac = parts.getOrElse(1) { "" }
        if (whole.isEmpty() && frac.isEmpty()) return null
        if (!whole.all(Char::isDigit) || !frac.all(Char::isDigit) || frac.length > 2) return null
        if (whole.length > 15) return null
        val rupees = if (whole.isEmpty()) 0L else whole.toLong()
        val paise = frac.padEnd(2, '0').toLong()
        val total = rupees * 100 + paise
        return if (negative) -total else total
    }

    private fun fraction(paise: Long): String =
        if (paise == 0L) "" else "." + paise.toString().padStart(2, '0')

    /** 1234567 -> "12,34,567": last three digits, then groups of two. */
    fun groupIndian(n: Long): String {
        val digits = n.toString()
        if (digits.length <= 3) return digits
        val last3 = digits.takeLast(3)
        val rest = digits.dropLast(3)
        val sb = StringBuilder()
        val firstGroup = rest.length % 2
        if (firstGroup > 0) sb.append(rest, 0, firstGroup)
        var i = firstGroup
        while (i < rest.length) {
            if (sb.isNotEmpty()) sb.append(',')
            sb.append(rest, i, i + 2)
            i += 2
        }
        return "$sb,$last3"
    }
}
