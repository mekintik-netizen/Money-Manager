package com.example.domain

import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object InrFormatter {
    private val indianSymbols = DecimalFormatSymbols(Locale("en", "IN"))

    fun format(amount: Double, showDecimals: Boolean = false): String {
        if (amount.isNaN() || amount.isInfinite()) return "₹0"
        val negative = amount < 0
        val absVal = abs(amount)
        val formatted = formatIndianNumber(absVal, showDecimals)
        return if (negative) "-₹$formatted" else "₹$formatted"
    }

    fun formatSigned(amount: Double, showDecimals: Boolean = false): String {
        if (amount.isNaN() || amount.isInfinite()) return "₹0"
        val prefix = when {
            amount > 0.004 -> "+"
            amount < -0.004 -> "-"
            else -> ""
        }
        return "${prefix}₹${formatIndianNumber(abs(amount), showDecimals)}"
    }

    fun formatCompact(amount: Double): String {
        if (amount.isNaN() || amount.isInfinite()) return "₹0"
        val sign = if (amount < 0) "-" else ""
        val absVal = abs(amount)
        return when {
            absVal >= 1_00_00_000.0 -> "${sign}₹${String.format(Locale.US, "%.2f", absVal / 1_00_00_000.0)} Cr"
            absVal >= 1_00_000.0 -> "${sign}₹${String.format(Locale.US, "%.2f", absVal / 1_00_000.0)} L"
            absVal >= 1_000.0 -> "${sign}₹${String.format(Locale.US, "%.1f", absVal / 1_000.0)} K"
            else -> "${sign}₹${formatIndianNumber(absVal, false)}"
        }
    }

    fun formatPercent(value: Double, signed: Boolean = false): String {
        if (value.isNaN() || value.isInfinite()) return "0.00%"
        val prefix = if (signed && value > 0.004) "+" else ""
        return "$prefix${String.format(Locale.US, "%.2f", value)}%"
    }

    fun formatUnits(units: Double): String {
        if (units.isNaN() || units.isInfinite()) return "0"
        return if (abs(units - units.toLong()) < 0.0001) {
            units.toLong().toString()
        } else {
            String.format(Locale.US, "%.4f", units).trimEnd('0').trimEnd('.')
        }
    }

    private fun formatIndianNumber(value: Double, showDecimals: Boolean): String {
        val rounded = if (showDecimals) {
            String.format(Locale.US, "%.2f", value)
        } else {
            String.format(Locale.US, "%.0f", value)
        }
        val parts = rounded.split(".")
        val intPart = parts[0]
        val decPart = if (parts.size > 1) ".${parts[1]}" else ""

        if (intPart.length <= 3) return "$intPart$decPart"

        val lastThree = intPart.takeLast(3)
        val rest = intPart.dropLast(3)
        val groupedRest = StringBuilder()
        var idx = rest.length
        while (idx > 0) {
            val start = (idx - 2).coerceAtLeast(0)
            if (groupedRest.isNotEmpty()) groupedRest.insert(0, ",")
            groupedRest.insert(0, rest.substring(start, idx))
            idx = start
        }
        return "$groupedRest,$lastThree$decPart"
    }

    fun todayIso(): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date())
    }

    fun currentYearMonth(): String = todayIso().take(7)

    fun currentYear(): String = todayIso().take(4)

    fun parseIsoDateMillis(dateIso: String): Long? {
        if (dateIso.length < 10) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
            sdf.isLenient = false
            sdf.parse(dateIso.take(10))?.time
        } catch (_: Exception) {
            null
        }
    }

    fun daysBetween(startIso: String, endIso: String): Long {
        val sParts = startIso.take(10).split("-")
        val eParts = endIso.take(10).split("-")
        if (sParts.size != 3 || eParts.size != 3) return 0L
        val sy = sParts[0].toIntOrNull() ?: return 0L
        val sm = sParts[1].toIntOrNull() ?: return 0L
        val sd = sParts[2].toIntOrNull() ?: return 0L
        val ey = eParts[0].toIntOrNull() ?: return 0L
        val em = eParts[1].toIntOrNull() ?: return 0L
        val ed = eParts[2].toIntOrNull() ?: return 0L
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val sCal = Calendar.getInstance(utc).apply {
            clear()
            set(sy, sm - 1, sd, 0, 0, 0)
        }
        val eCal = Calendar.getInstance(utc).apply {
            clear()
            set(ey, em - 1, ed, 0, 0, 0)
        }
        return (eCal.timeInMillis - sCal.timeInMillis) / (1000L * 60L * 60L * 24L)
    }

    fun addDaysIso(dateIso: String, days: Int): String {
        val parts = dateIso.take(10).split("-")
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(utc).apply {
            clear()
            if (parts.size == 3) {
                val y = parts[0].toIntOrNull() ?: 2026
                val m = parts[1].toIntOrNull() ?: 1
                val d = parts[2].toIntOrNull() ?: 1
                set(y, m - 1, d, 0, 0, 0)
            } else {
                timeInMillis = System.currentTimeMillis()
            }
            add(Calendar.DAY_OF_YEAR, days)
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun addMonthsIso(dateIso: String, months: Int): String {
        val parts = dateIso.take(10).split("-")
        if (parts.size != 3) return addDaysIso(dateIso, months * 30)
        val y = parts[0].toIntOrNull() ?: return addDaysIso(dateIso, months * 30)
        val m = parts[1].toIntOrNull() ?: return addDaysIso(dateIso, months * 30)
        val d = parts[2].toIntOrNull() ?: return addDaysIso(dateIso, months * 30)
        val utc = java.util.TimeZone.getTimeZone("UTC")
        val cal = Calendar.getInstance(utc).apply {
            clear()
            set(y, m - 1, 1, 0, 0, 0)
            add(Calendar.MONTH, months)
            val maxDay = getActualMaximum(Calendar.DAY_OF_MONTH)
            set(Calendar.DAY_OF_MONTH, d.coerceIn(1, maxDay))
        }
        return String.format(
            Locale.US,
            "%04d-%02d-%02d",
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH) + 1,
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun nextMonthSameDay(dayOfMonth: Int): String {
        val cal = Calendar.getInstance()
        val todayDay = cal.get(Calendar.DAY_OF_MONTH)
        if (todayDay > dayOfMonth) {
            cal.add(Calendar.MONTH, 1)
        }
        val maxDay = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        cal.set(Calendar.DAY_OF_MONTH, dayOfMonth.coerceIn(1, maxDay))
        return SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
    }
}
