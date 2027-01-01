package com.example.domain

import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseBudget
import com.example.data.model.ExpenseCategory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AnnualBudgetCalculatorTest {

    @Test
    fun periodMetadata_calendarYearAndFinancialYear_areAccurate() {
        assertEquals("2026-CY", AnnualBudgetCalculator.periodKey(AnnualBudgetPeriodMode.CALENDAR_YEAR, 2026))
        assertEquals("2026", AnnualBudgetCalculator.shortPeriodTitle(AnnualBudgetPeriodMode.CALENDAR_YEAR, 2026))
        assertEquals("2026 (Jan – Dec)", AnnualBudgetCalculator.periodLabel(AnnualBudgetPeriodMode.CALENDAR_YEAR, 2026))

        assertEquals("2026-FY", AnnualBudgetCalculator.periodKey(AnnualBudgetPeriodMode.FINANCIAL_YEAR, 2026))
        assertEquals("FY 2026-27", AnnualBudgetCalculator.shortPeriodTitle(AnnualBudgetPeriodMode.FINANCIAL_YEAR, 2026))
        assertEquals("FY 2026-27 (Apr – Mar)", AnnualBudgetCalculator.periodLabel(AnnualBudgetPeriodMode.FINANCIAL_YEAR, 2026))

        val cyMonths = AnnualBudgetCalculator.monthKeysFor(AnnualBudgetPeriodMode.CALENDAR_YEAR, 2026)
        assertEquals(12, cyMonths.size)
        assertEquals("2026-01", cyMonths.first())
        assertEquals("2026-12", cyMonths.last())

        val fyMonths = AnnualBudgetCalculator.monthKeysFor(AnnualBudgetPeriodMode.FINANCIAL_YEAR, 2026)
        assertEquals(12, fyMonths.size)
        assertEquals("2026-04", fyMonths.first())
        assertEquals("2026-12", fyMonths[8])
        assertEquals("2027-01", fyMonths[9])
        assertEquals("2027-03", fyMonths.last())

        assertEquals(2025, AnnualBudgetCalculator.defaultStartYear(AnnualBudgetPeriodMode.FINANCIAL_YEAR, "2026-03"))
        assertEquals(2026, AnnualBudgetCalculator.defaultStartYear(AnnualBudgetPeriodMode.FINANCIAL_YEAR, "2026-04"))
        assertEquals(2026, AnnualBudgetCalculator.defaultStartYear(AnnualBudgetPeriodMode.CALENDAR_YEAR, "2026-03"))
    }

    @Test
    fun computeReport_autoSumAndMetrics_calculatedCorrectly() {
        val budgets = listOf(
            ExpenseBudget(id = "2026-01_OVERALL", yearMonth = "2026-01", category = ExpenseBudget.BUDGET_OVERALL_KEY, limitAmount = 20000.0),
            ExpenseBudget(id = "2026-01_GROCERIES", yearMonth = "2026-01", category = ExpenseCategory.GROCERIES.name, limitAmount = 5000.0),
            // February has only category budgets -> should sum to 8000 for monthly limit
            ExpenseBudget(id = "2026-02_GROCERIES", yearMonth = "2026-02", category = ExpenseCategory.GROCERIES.name, limitAmount = 5000.0),
            ExpenseBudget(id = "2026-02_FOOD_DINING", yearMonth = "2026-02", category = ExpenseCategory.FOOD_DINING.name, limitAmount = 3000.0),
            // Out-of-year budget should be ignored
            ExpenseBudget(id = "2025-12_OVERALL", yearMonth = "2025-12", category = ExpenseBudget.BUDGET_OVERALL_KEY, limitAmount = 99999.0)
        )
        val expenses = listOf(
            DailyExpense(id = "e1", title = "Jan Grocery", amount = 6000.0, category = ExpenseCategory.GROCERIES.name, expenseDate = "2026-01-05"),
            DailyExpense(id = "e2", title = "Jan Rent", amount = 10000.0, category = ExpenseCategory.RENT_HOME.name, expenseDate = "2026-01-07"),
            DailyExpense(id = "e3", title = "Feb Grocery", amount = 6500.0, category = ExpenseCategory.GROCERIES.name, expenseDate = "2026-02-10"),
            DailyExpense(id = "e4", title = "Feb Food", amount = 2500.0, category = ExpenseCategory.FOOD_DINING.name, expenseDate = "2026-02-14"),
            // Out-of-year expense ignored
            DailyExpense(id = "e5", title = "Old Expense", amount = 50000.0, category = ExpenseCategory.OTHER.name, expenseDate = "2025-12-20")
        )

        val report = AnnualBudgetCalculator.computeReport(
            mode = AnnualBudgetPeriodMode.CALENDAR_YEAR,
            startYear = 2026,
            allExpenses = expenses,
            allBudgets = budgets,
            todayYearMonth = "2026-02"
        )

        assertEquals(25000.0, report.totalSpent, 0.001)
        assertEquals(4, report.totalTransactions)
        assertEquals(28000.0, report.overallAutoSumLimit!!, 0.001)
        assertNull(report.overallCustomOverride)
        assertFalse(report.isCustomOverallTarget)
        assertEquals(28000.0, report.effectiveOverallLimit!!, 0.001)
        assertEquals(3000.0, report.remainingOrExceeded!!, 0.001)
        assertEquals((25000.0 / 28000.0) * 100.0, report.usedPercent!!, 0.01)

        // 2 months elapsed (Jan, Feb) -> avg = 12500, projected year-end = 150000
        assertEquals(2, report.monthsWithExpenses)
        assertEquals(2, report.monthsWithBudget)
        assertEquals(12500.0, report.monthlyAverageSpent, 0.001)
        assertEquals(150000.0, report.projectedYearEndSpent, 0.001)

        // Jan: 16000/20000 = 80% (NEAR_LIMIT); Feb: 9000/8000 = 112.5% (OVER_BUDGET)
        val jan = report.months[0]
        val feb = report.months[1]
        assertEquals(MonthlyBudgetStatus.NEAR_LIMIT, jan.status)
        assertEquals(MonthlyBudgetStatus.OVER_BUDGET, feb.status)
        assertEquals(1, report.overBudgetMonthCount)
        assertEquals("2026-01", report.highestSpendMonth?.yearMonth)

        // Groceries: spent 12500 vs auto-sum limit 10000 -> over budget
        val groceries = report.categories.first { it.category == ExpenseCategory.GROCERIES }
        assertEquals(12500.0, groceries.spentAmount, 0.001)
        assertEquals(10000.0, groceries.autoSumLimit!!, 0.001)
        assertTrue(groceries.overBudget)
        assertFalse(groceries.isCustomTarget)
        assertEquals(1, report.overBudgetCategoryCount)
    }

    @Test
    fun computeReport_customOverrides_takePrecedenceOverAutoSum_inFinancialYear() {
        val budgets = listOf(
            // Monthly budgets inside FY 2026-27 (Apr 2026 – Mar 2027)
            ExpenseBudget(id = "2026-04_OVERALL", yearMonth = "2026-04", category = ExpenseBudget.BUDGET_OVERALL_KEY, limitAmount = 15000.0),
            ExpenseBudget(id = "2027-02_GROCERIES", yearMonth = "2027-02", category = ExpenseCategory.GROCERIES.name, limitAmount = 4000.0),
            // Custom FY overrides
            ExpenseBudget(id = "2026-FY_OVERALL", yearMonth = "2026-FY", category = ExpenseBudget.BUDGET_OVERALL_KEY, limitAmount = 240000.0),
            ExpenseBudget(id = "2026-FY_GROCERIES", yearMonth = "2026-FY", category = ExpenseCategory.GROCERIES.name, limitAmount = 60000.0)
        )
        val expenses = listOf(
            DailyExpense(id = "f1", title = "April Grocery", amount = 8000.0, category = ExpenseCategory.GROCERIES.name, expenseDate = "2026-04-12"),
            DailyExpense(id = "f2", title = "Feb 2027 Grocery", amount = 12000.0, category = ExpenseCategory.GROCERIES.name, expenseDate = "2027-02-08"),
            // Jan–Mar 2026 belongs to FY 2025-26, must be excluded
            DailyExpense(id = "f3", title = "Prev FY Expense", amount = 7000.0, category = ExpenseCategory.GROCERIES.name, expenseDate = "2026-03-31")
        )

        val report = AnnualBudgetCalculator.computeReport(
            mode = AnnualBudgetPeriodMode.FINANCIAL_YEAR,
            startYear = 2026,
            allExpenses = expenses,
            allBudgets = budgets,
            todayYearMonth = "2027-05"
        )

        assertEquals(20000.0, report.totalSpent, 0.001)
        assertEquals(19000.0, report.overallAutoSumLimit!!, 0.001)
        assertEquals(240000.0, report.overallCustomOverride!!, 0.001)
        assertEquals("2026-FY_OVERALL", report.overallCustomOverrideId)
        assertTrue(report.isCustomOverallTarget)
        assertEquals(240000.0, report.effectiveOverallLimit!!, 0.001)
        assertEquals(220000.0, report.remainingOrExceeded!!, 0.001)

        // Completed FY (todayYearMonth > last month) -> projectedYearEnd equals totalSpent
        assertEquals(20000.0, report.projectedYearEndSpent, 0.001)

        val groceries = report.categories.first { it.category == ExpenseCategory.GROCERIES }
        assertEquals(4000.0, groceries.autoSumLimit!!, 0.001)
        assertEquals(60000.0, groceries.customOverrideLimit!!, 0.001)
        assertEquals("2026-FY_GROCERIES", groceries.customOverrideBudgetId)
        assertTrue(groceries.isCustomTarget)
        assertEquals(60000.0, groceries.effectiveLimit!!, 0.001)
        assertFalse(groceries.overBudget)
    }

    @Test
    fun buildReportTable_containsTwelveMonthsTotalAndCategoryBreakdown() {
        val budgets = listOf(
            ExpenseBudget(id = "2026-01_OVERALL", yearMonth = "2026-01", category = ExpenseBudget.BUDGET_OVERALL_KEY, limitAmount = 20000.0),
            ExpenseBudget(id = "2026-CY_OVERALL", yearMonth = "2026-CY", category = ExpenseBudget.BUDGET_OVERALL_KEY, limitAmount = 250000.0)
        )
        val expenses = listOf(
            DailyExpense(id = "e1", title = "Fuel", amount = 3500.0, category = ExpenseCategory.TRANSPORT_FUEL.name, expenseDate = "2026-01-15")
        )

        val report = AnnualBudgetCalculator.computeReport(
            mode = AnnualBudgetPeriodMode.CALENDAR_YEAR,
            startYear = 2026,
            allExpenses = expenses,
            allBudgets = budgets,
            todayYearMonth = "2026-01"
        )
        val table = AnnualBudgetCalculator.buildReportTable(report)

        assertEquals(6, table.headers.size)
        assertTrue(table.title.contains("2026 (Jan – Dec)"))
        assertEquals(4, table.summaryMetrics.size)
        // 12 months + 1 annual total + 1 category divider + 1 active category = 15 rows
        assertEquals(15, table.rows.size)
        assertEquals("ANNUAL TOTAL (2026)", table.rows[12][0])
        assertEquals("Custom Cap", table.rows[12][5])
        assertEquals("--- CATEGORY BREAKDOWN ---", table.rows[13][0])
        assertTrue(table.rows[14][0].startsWith("Travel & Fuel"))
        assertNotNull(table.generatedDate)
    }
}
