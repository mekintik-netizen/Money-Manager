package com.example.domain

import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseBudget
import com.example.data.model.ExpenseCategory
import java.util.Locale

enum class AnnualBudgetPeriodMode(val shortLabel: String, val gujaratiLabel: String) {
    CALENDAR_YEAR("Calendar Year", "કેલેન્ડર વર્ષ (Jan–Dec)"),
    FINANCIAL_YEAR("Financial Year", "નાણાકીય વર્ષ (Apr–Mar)")
}

enum class MonthlyBudgetStatus(val label: String, val gujaratiLabel: String) {
    NO_LIMIT("No Limit", "મર્યાદા નથી"),
    ON_TRACK("On Track", "બજેટમાં"),
    NEAR_LIMIT("Near Limit", "મર્યાદા નજીક"),
    OVER_BUDGET("Over Budget", "વધુ ખર્ચ")
}

data class AnnualMonthBudgetRow(
    val yearMonth: String,
    val shortMonthLabel: String,
    val fullMonthLabel: String,
    val spentAmount: Double,
    val budgetLimit: Double?,
    val variance: Double?,
    val usedPercent: Double?,
    val transactionCount: Int,
    val status: MonthlyBudgetStatus
)

data class AnnualCategoryBudgetRow(
    val category: ExpenseCategory,
    val spentAmount: Double,
    val transactionCount: Int,
    val sharePercent: Double,
    val autoSumLimit: Double?,
    val customOverrideLimit: Double?,
    val customOverrideBudgetId: String?,
    val effectiveLimit: Double?,
    val variance: Double?,
    val usedPercent: Double?,
    val overBudget: Boolean
) {
    val isCustomTarget: Boolean get() = customOverrideLimit != null
}

data class AnnualBudgetReport(
    val periodMode: AnnualBudgetPeriodMode,
    val startYear: Int,
    val periodKey: String,           // YYYY-CY or YYYY-FY
    val periodLabel: String,         // "2026 (Jan – Dec)" or "FY 2026-27 (Apr – Mar)"
    val shortPeriodTitle: String,    // "2026" or "FY 2026-27"
    val totalSpent: Double,
    val totalTransactions: Int,
    val overallAutoSumLimit: Double?,
    val overallCustomOverride: Double?,
    val overallCustomOverrideId: String?,
    val effectiveOverallLimit: Double?,
    val remainingOrExceeded: Double?,
    val usedPercent: Double?,
    val monthlyAverageSpent: Double,
    val projectedYearEndSpent: Double,
    val monthsWithExpenses: Int,
    val monthsWithBudget: Int,
    val overBudgetMonthCount: Int,
    val overBudgetCategoryCount: Int,
    val highestSpendMonth: AnnualMonthBudgetRow?,
    val months: List<AnnualMonthBudgetRow>,
    val categories: List<AnnualCategoryBudgetRow>
) {
    val isCustomOverallTarget: Boolean get() = overallCustomOverride != null
}

object AnnualBudgetCalculator {

    private val shortMonths = listOf(
        "Jan", "Feb", "Mar", "Apr", "May", "Jun",
        "Jul", "Aug", "Sep", "Oct", "Nov", "Dec"
    )

    fun periodKey(mode: AnnualBudgetPeriodMode, startYear: Int): String = when (mode) {
        AnnualBudgetPeriodMode.CALENDAR_YEAR -> String.format(Locale.US, "%04d-CY", startYear)
        AnnualBudgetPeriodMode.FINANCIAL_YEAR -> String.format(Locale.US, "%04d-FY", startYear)
    }

    fun shortPeriodTitle(mode: AnnualBudgetPeriodMode, startYear: Int): String = when (mode) {
        AnnualBudgetPeriodMode.CALENDAR_YEAR -> startYear.toString()
        AnnualBudgetPeriodMode.FINANCIAL_YEAR -> "FY $startYear-${((startYear + 1) % 100).toString().padStart(2, '0')}"
    }

    fun periodLabel(mode: AnnualBudgetPeriodMode, startYear: Int): String = when (mode) {
        AnnualBudgetPeriodMode.CALENDAR_YEAR -> "$startYear (Jan – Dec)"
        AnnualBudgetPeriodMode.FINANCIAL_YEAR -> "${shortPeriodTitle(mode, startYear)} (Apr – Mar)"
    }

    fun defaultStartYear(mode: AnnualBudgetPeriodMode, referenceYearMonth: String): Int {
        val year = referenceYearMonth.take(4).toIntOrNull() ?: 2026
        val month = referenceYearMonth.drop(5).take(2).toIntOrNull() ?: 1
        return when (mode) {
            AnnualBudgetPeriodMode.CALENDAR_YEAR -> year
            AnnualBudgetPeriodMode.FINANCIAL_YEAR -> if (month >= 4) year else year - 1
        }
    }

    fun monthKeysFor(mode: AnnualBudgetPeriodMode, startYear: Int): List<String> = when (mode) {
        AnnualBudgetPeriodMode.CALENDAR_YEAR -> (1..12).map { m ->
            String.format(Locale.US, "%04d-%02d", startYear, m)
        }
        AnnualBudgetPeriodMode.FINANCIAL_YEAR -> (0 until 12).map { offset ->
            val zeroMonth = 3 + offset // April = 3
            val y = startYear + (zeroMonth / 12)
            val m = (zeroMonth % 12) + 1
            String.format(Locale.US, "%04d-%02d", y, m)
        }
    }

    fun computeReport(
        mode: AnnualBudgetPeriodMode,
        startYear: Int,
        allExpenses: List<DailyExpense>,
        allBudgets: List<ExpenseBudget>,
        todayYearMonth: String = InrFormatter.currentYearMonth()
    ): AnnualBudgetReport {
        val periodKey = periodKey(mode, startYear)
        val monthKeys = monthKeysFor(mode, startYear)
        val monthSet = monthKeys.toSet()

        val periodExpenses = allExpenses.filter { it.expenseDate.length >= 7 && it.expenseDate.take(7) in monthSet }
        val expensesByMonth = periodExpenses.groupBy { it.expenseDate.take(7) }
        val budgetsByMonth = allBudgets.filter { it.yearMonth in monthSet }.groupBy { it.yearMonth }
        val overrideBudgetsByCategory = allBudgets
            .filter { it.yearMonth == periodKey }
            .associateBy { it.category }

        val monthRows = monthKeys.map { ym ->
            val mIdx = (ym.drop(5).take(2).toIntOrNull() ?: 1).coerceIn(1, 12) - 1
            val mExpenses = expensesByMonth[ym].orEmpty()
            val spent = mExpenses.sumOf { it.amount.coerceAtLeast(0.0) }
            val mBudgets = budgetsByMonth[ym].orEmpty()
            val overallDoc = mBudgets.firstOrNull { it.category == ExpenseBudget.BUDGET_OVERALL_KEY }
            val catSumLimit = mBudgets
                .filter { it.category != ExpenseBudget.BUDGET_OVERALL_KEY && it.limitAmount > 0.0 }
                .sumOf { it.limitAmount }
                .takeIf { it > 0.0 }
            val limit = overallDoc?.limitAmount?.takeIf { it > 0.0 } ?: catSumLimit
            val variance = limit?.let { it - spent }
            val usedPct = limit?.takeIf { it > 0.0 }?.let { (spent / it) * 100.0 }
            val status = when {
                usedPct == null -> MonthlyBudgetStatus.NO_LIMIT
                usedPct >= 100.0 -> MonthlyBudgetStatus.OVER_BUDGET
                usedPct >= 75.0 -> MonthlyBudgetStatus.NEAR_LIMIT
                else -> MonthlyBudgetStatus.ON_TRACK
            }
            AnnualMonthBudgetRow(
                yearMonth = ym,
                shortMonthLabel = shortMonths[mIdx],
                fullMonthLabel = AttendanceCalculator.formatMonthLabel(ym),
                spentAmount = spent,
                budgetLimit = limit,
                variance = variance,
                usedPercent = usedPct,
                transactionCount = mExpenses.size,
                status = status
            )
        }

        val totalSpent = monthRows.sumOf { it.spentAmount }
        val totalTransactions = monthRows.sumOf { it.transactionCount }
        val monthsWithBudget = monthRows.count { it.budgetLimit != null }
        val overallAutoSumLimit = monthRows.mapNotNull { it.budgetLimit }.takeIf { it.isNotEmpty() }?.sum()
        val overallOverrideDoc = overrideBudgetsByCategory[ExpenseBudget.BUDGET_OVERALL_KEY]
        val effectiveOverallLimit = overallOverrideDoc?.limitAmount?.takeIf { it > 0.0 } ?: overallAutoSumLimit
        val remainingOrExceeded = effectiveOverallLimit?.let { it - totalSpent }
        val usedPercent = effectiveOverallLimit?.takeIf { it > 0.0 }?.let { (totalSpent / it) * 100.0 }

        val monthsWithExpenses = monthRows.count { it.spentAmount > 0.0 }
        val elapsedCount = when {
            todayYearMonth in monthSet -> (monthKeys.indexOf(todayYearMonth) + 1).coerceIn(1, 12)
            todayYearMonth > monthKeys.last() -> 12
            else -> monthsWithExpenses.coerceAtLeast(1)
        }
        val activeDivisor = if (monthsWithExpenses > 0) {
            maxOf(1, minOf(12, elapsedCount))
        } else {
            1
        }
        val monthlyAvg = if (monthsWithExpenses > 0) totalSpent / monthsWithExpenses else 0.0
        val projectedYearEnd = when {
            todayYearMonth in monthSet && totalSpent > 0.0 -> (totalSpent / activeDivisor) * 12.0
            else -> totalSpent
        }

        // Category-wise 12-month roll-up
        val categoryRows = ExpenseCategory.entries.map { cat ->
            val catExpenses = periodExpenses.filter { it.categoryEnum == cat }
            val catSpent = catExpenses.sumOf { it.amount.coerceAtLeast(0.0) }
            val autoLimit = allBudgets
                .filter { it.yearMonth in monthSet && it.category == cat.name && it.limitAmount > 0.0 }
                .sumOf { it.limitAmount }
                .takeIf { it > 0.0 }
            val overrideDoc = overrideBudgetsByCategory[cat.name]
            val overrideLimit = overrideDoc?.limitAmount?.takeIf { it > 0.0 }
            val effectiveLimit = overrideLimit ?: autoLimit
            val variance = effectiveLimit?.let { it - catSpent }
            val catPct = effectiveLimit?.takeIf { it > 0.0 }?.let { (catSpent / it) * 100.0 }
            val sharePct = if (totalSpent > 0.0) (catSpent / totalSpent) * 100.0 else 0.0

            AnnualCategoryBudgetRow(
                category = cat,
                spentAmount = catSpent,
                transactionCount = catExpenses.size,
                sharePercent = sharePct,
                autoSumLimit = autoLimit,
                customOverrideLimit = overrideLimit,
                customOverrideBudgetId = overrideDoc?.id,
                effectiveLimit = effectiveLimit,
                variance = variance,
                usedPercent = catPct,
                overBudget = catPct != null && catPct >= 100.0
            )
        }.sortedWith(
            compareByDescending<AnnualCategoryBudgetRow> { it.spentAmount }
                .thenByDescending { it.effectiveLimit ?: 0.0 }
                .thenBy { it.category.displayName }
        )

        return AnnualBudgetReport(
            periodMode = mode,
            startYear = startYear,
            periodKey = periodKey,
            periodLabel = periodLabel(mode, startYear),
            shortPeriodTitle = shortPeriodTitle(mode, startYear),
            totalSpent = totalSpent,
            totalTransactions = totalTransactions,
            overallAutoSumLimit = overallAutoSumLimit,
            overallCustomOverride = overallOverrideDoc?.limitAmount?.takeIf { it > 0.0 },
            overallCustomOverrideId = overallOverrideDoc?.id,
            effectiveOverallLimit = effectiveOverallLimit,
            remainingOrExceeded = remainingOrExceeded,
            usedPercent = usedPercent,
            monthlyAverageSpent = monthlyAvg,
            projectedYearEndSpent = projectedYearEnd,
            monthsWithExpenses = monthsWithExpenses,
            monthsWithBudget = monthsWithBudget,
            overBudgetMonthCount = monthRows.count { it.status == MonthlyBudgetStatus.OVER_BUDGET },
            overBudgetCategoryCount = categoryRows.count { it.overBudget },
            highestSpendMonth = monthRows.filter { it.spentAmount > 0.0 }.maxByOrNull { it.spentAmount },
            months = monthRows,
            categories = categoryRows
        )
    }

    fun buildReportTable(report: AnnualBudgetReport): ReportTableData {
        val headers = listOf(
            "Section / Month",
            "Budget Limit (INR)",
            "Actual Spent (INR)",
            "Variance (INR)",
            "Used (%)",
            "Status"
        )
        val rows = buildList {
            report.months.forEach { m ->
                add(
                    listOf(
                        m.fullMonthLabel,
                        m.budgetLimit?.let { InrFormatter.format(it, true) } ?: "—",
                        InrFormatter.format(m.spentAmount, true),
                        m.variance?.let { InrFormatter.formatSigned(it, true) } ?: "—",
                        m.usedPercent?.let { InrFormatter.formatPercent(it) } ?: "—",
                        m.status.label
                    )
                )
            }
            add(
                listOf(
                    "ANNUAL TOTAL (${report.shortPeriodTitle})",
                    report.effectiveOverallLimit?.let { InrFormatter.format(it, true) } ?: "—",
                    InrFormatter.format(report.totalSpent, true),
                    report.remainingOrExceeded?.let { InrFormatter.formatSigned(it, true) } ?: "—",
                    report.usedPercent?.let { InrFormatter.formatPercent(it) } ?: "—",
                    if (report.isCustomOverallTarget) "Custom Cap" else "12m Sum"
                )
            )
            add(listOf("--- CATEGORY BREAKDOWN ---", "", "", "", "", ""))
            report.categories.filter { it.spentAmount > 0.0 || it.effectiveLimit != null }.forEach { c ->
                add(
                    listOf(
                        "${c.category.displayName} (${c.category.gujaratiLabel})",
                        c.effectiveLimit?.let { InrFormatter.format(it, true) } ?: "—",
                        InrFormatter.format(c.spentAmount, true),
                        c.variance?.let { InrFormatter.formatSigned(it, true) } ?: "—",
                        c.usedPercent?.let { InrFormatter.formatPercent(it) } ?: InrFormatter.formatPercent(c.sharePercent),
                        if (c.overBudget) "Over Budget" else if (c.isCustomTarget) "Custom Target" else "Auto Sum"
                    )
                )
            }
        }
        return ReportTableData(
            title = "Annual Budget Report - ${report.periodLabel}",
            subtitle = buildString {
                append("Spent: ${InrFormatter.format(report.totalSpent, true)}")
                report.effectiveOverallLimit?.let { append("  •  Budget: ${InrFormatter.format(it, true)}") }
                append("  •  Monthly Avg: ${InrFormatter.format(report.monthlyAverageSpent, true)}")
            },
            generatedDate = SoundOrderBillPdfGenerator.formatDisplayDate(InrFormatter.todayIso()),
            summaryMetrics = listOf(
                "Annual Budget Limit" to (report.effectiveOverallLimit?.let { InrFormatter.format(it, true) } ?: "Not Set"),
                "Total Spent" to InrFormatter.format(report.totalSpent, true),
                "Remaining / Variance" to (report.remainingOrExceeded?.let { InrFormatter.formatSigned(it, true) } ?: "—"),
                "Monthly Average" to InrFormatter.format(report.monthlyAverageSpent, true)
            ),
            headers = headers,
            rows = rows
        )
    }
}
