package com.example.domain

import com.example.data.model.DailyExpense
import com.example.data.model.DailySpendPoint
import com.example.data.model.ExpenseBudget
import com.example.data.model.ExpenseCategory
import com.example.data.model.ExpenseCategoryBreakdown
import com.example.data.model.ExpenseMonthlySummary
import com.example.data.model.ExpenseReportType
import com.example.data.model.PaymentMethod
import com.example.data.model.PaymentMethodBreakdown
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

object ExpenseAnalytics {

    fun computeMonthlySummary(
        yearMonth: String,
        allExpenses: List<DailyExpense>,
        allBudgets: List<ExpenseBudget>
    ): ExpenseMonthlySummary {
        val todayIso = InrFormatter.todayIso()
        val monthExpenses = allExpenses.filter { it.expenseDate.startsWith(yearMonth) }
        val monthBudgets = allBudgets.filter { it.yearMonth == yearMonth }
        val budgetByCategory = monthBudgets.associateBy { it.category }

        val todayTotal = allExpenses
            .filter { it.expenseDate == todayIso }
            .sumOf { it.amount }
        val monthTotal = monthExpenses.sumOf { it.amount }

        val totalDaysInMonth = AttendanceCalculator.daysInYearMonth(yearMonth)
        val currentYm = InrFormatter.currentYearMonth()
        val elapsedDays = if (yearMonth == currentYm) {
            (todayIso.takeLast(2).toIntOrNull() ?: 1).coerceIn(1, totalDaysInMonth)
        } else {
            totalDaysInMonth
        }
        val dailyAvg = if (monthTotal > 0.0) monthTotal / elapsedDays.toDouble() else 0.0

        val overallBudget = budgetByCategory[ExpenseBudget.BUDGET_OVERALL_KEY]?.limitAmount
        val overallUsedPct = overallBudget?.takeIf { it > 0.0 }?.let { (monthTotal / it) * 100.0 }
        val remainingBudget = overallBudget?.let { it - monthTotal }

        val groupedByCat = monthExpenses.groupBy { it.categoryEnum }
        val activeCategories = (groupedByCat.keys + monthBudgets
            .filter { !it.isOverallBudget }
            .map { ExpenseCategory.fromName(it.category) })
            .toSet()

        val categoryBreakdown = activeCategories.map { cat ->
            val list = groupedByCat[cat].orEmpty()
            val spent = list.sumOf { it.amount }
            val todaySpent = list.filter { it.expenseDate == todayIso }.sumOf { it.amount }
            val share = if (monthTotal > 0.0) (spent / monthTotal) * 100.0 else 0.0
            val limit = budgetByCategory[cat.name]?.limitAmount
            val usedPct = limit?.takeIf { it > 0.0 }?.let { (spent / it) * 100.0 }
            ExpenseCategoryBreakdown(
                category = cat,
                spentAmount = spent,
                count = list.size,
                sharePercent = share,
                budgetLimit = limit,
                budgetUsedPercent = usedPct,
                overBudget = limit != null && spent > limit,
                todaySpentAmount = todaySpent
            )
        }.sortedByDescending { it.spentAmount }

        val paymentBreakdown = monthExpenses
            .groupBy { it.paymentMethodEnum }
            .map { (method, list) ->
                val sum = list.sumOf { it.amount }
                PaymentMethodBreakdown(
                    method = method,
                    amount = sum,
                    count = list.size,
                    sharePercent = if (monthTotal > 0.0) (sum / monthTotal) * 100.0 else 0.0
                )
            }
            .sortedByDescending { it.amount }

        // Build 7-day trend ending today (for current month) or last 7 days of selected month
        val recentSeries = buildSevenDaySeries(yearMonth, monthExpenses)

        return ExpenseMonthlySummary(
            yearMonth = yearMonth,
            todayTotal = todayTotal,
            monthTotal = monthTotal,
            dailyAverage = dailyAvg,
            transactionCount = monthExpenses.size,
            overallBudgetLimit = overallBudget,
            overallBudgetUsedPercent = overallUsedPct,
            remainingBudget = remainingBudget,
            overBudgetCategoryCount = categoryBreakdown.count { it.overBudget },
            categoryBreakdown = categoryBreakdown,
            paymentBreakdown = paymentBreakdown,
            recentDailySeries = recentSeries
        )
    }

    private fun buildSevenDaySeries(
        yearMonth: String,
        monthExpenses: List<DailyExpense>
    ): List<DailySpendPoint> {
        val byDate = monthExpenses.groupBy { it.expenseDate }.mapValues { (_, list) -> list.sumOf { it.amount } }
        val totalDays = AttendanceCalculator.daysInYearMonth(yearMonth)
        val todayIso = InrFormatter.todayIso()
        val endDay = if (yearMonth == InrFormatter.currentYearMonth()) {
            (todayIso.takeLast(2).toIntOrNull() ?: totalDays).coerceIn(1, totalDays)
        } else {
            totalDays
        }
        val startDay = (endDay - 6).coerceAtLeast(1)

        return (startDay..endDay).map { day ->
            val iso = "$yearMonth-${day.toString().padStart(2, '0')}"
            DailySpendPoint(
                dateIso = iso,
                shortLabel = day.toString().padStart(2, '0'),
                amount = byDate[iso] ?: 0.0
            )
        }
    }

    fun formatExpenseGroupDate(dateIso: String): String {
        val today = InrFormatter.todayIso()
        if (dateIso == today) return "Today • $dateIso"
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -1)
        val yesterday = SimpleDateFormat("yyyy-MM-dd", Locale.US).format(cal.time)
        if (dateIso == yesterday) return "Yesterday • $dateIso"
        val ms = InrFormatter.parseIsoDateMillis(dateIso) ?: return dateIso
        return SimpleDateFormat("EEE, dd MMM yyyy", Locale.US).format(ms)
    }

    fun buildExpenseReport(
        reportType: ExpenseReportType,
        yearMonth: String,
        allExpenses: List<DailyExpense>,
        allBudgets: List<ExpenseBudget>
    ): ReportTableData {
        val today = InrFormatter.todayIso()
        val summary = computeMonthlySummary(yearMonth, allExpenses, allBudgets)
        val monthExpenses = allExpenses
            .filter { it.expenseDate.startsWith(yearMonth) }
            .sortedByDescending { it.expenseDate }
        val monthLabel = AttendanceCalculator.formatMonthLabel(yearMonth)

        return when (reportType) {
            ExpenseReportType.MONTHLY_REGISTER -> ReportTableData(
                title = reportType.title,
                subtitle = "MY MONEY MANAGER • Daily Expenses for $monthLabel",
                generatedDate = today,
                summaryMetrics = listOf(
                    "Month" to monthLabel,
                    "Total Spent" to InrFormatter.format(summary.monthTotal, true),
                    "Daily Average" to InrFormatter.format(summary.dailyAverage, true),
                    "Entries" to summary.transactionCount.toString()
                ),
                headers = listOf("Date", "Title", "Category", "Payment", "Account Sync", "Amount (₹)", "Notes"),
                rows = monthExpenses.map { e ->
                    listOf(
                        e.expenseDate,
                        e.title,
                        e.categoryDisplayLabel,
                        e.paymentMethodEnum.displayName,
                        if (e.deductedFromAccount) "Deducted" else "Standalone",
                        InrFormatter.format(e.amount, true),
                        e.notes.ifBlank { "—" }
                    )
                }
            )

            ExpenseReportType.CATEGORY_BUDGET -> ReportTableData(
                title = reportType.title,
                subtitle = "Category Spending vs Monthly Budget Limits ($monthLabel)",
                generatedDate = today,
                summaryMetrics = listOf(
                    "Total Spent" to InrFormatter.format(summary.monthTotal, true),
                    "Overall Budget" to (summary.overallBudgetLimit?.let { InrFormatter.format(it, true) } ?: "Not Set"),
                    "Remaining" to (summary.remainingBudget?.let { InrFormatter.formatSigned(it, true) } ?: "—"),
                    "Over-Budget Cats" to summary.overBudgetCategoryCount.toString()
                ),
                headers = listOf("Category", "Entries", "Spent (₹)", "Share %", "Budget Limit (₹)", "Status"),
                rows = summary.categoryBreakdown.map { c ->
                    val statusLabel = when {
                        c.budgetLimit == null -> "No Limit"
                        c.overBudget -> "Over Budget (${InrFormatter.formatPercent(c.budgetUsedPercent ?: 0.0)})"
                        (c.budgetUsedPercent ?: 0.0) >= 75.0 -> "Near Limit (${InrFormatter.formatPercent(c.budgetUsedPercent ?: 0.0)})"
                        else -> "On Track (${InrFormatter.formatPercent(c.budgetUsedPercent ?: 0.0)})"
                    }
                    listOf(
                        "${c.category.displayName} (${c.category.gujaratiLabel})",
                        c.count.toString(),
                        InrFormatter.format(c.spentAmount, true),
                        InrFormatter.formatPercent(c.sharePercent),
                        c.budgetLimit?.let { InrFormatter.format(it, true) } ?: "—",
                        statusLabel
                    )
                }
            )
        }
    }
}
