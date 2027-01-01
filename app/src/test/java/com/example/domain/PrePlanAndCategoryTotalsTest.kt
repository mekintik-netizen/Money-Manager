package com.example.domain

import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseCategory
import com.example.data.model.PrePlanExpense
import com.example.data.model.PrePlanPayment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrePlanAndCategoryTotalsTest {

    @Test
    fun prePlanCarryForward_recurringAppearsInFutureMonths_oneTimeOnlyInTargetMonth() {
        val emi = PrePlanExpense(
            id = "emi_home",
            title = "Home EMI",
            category = ExpenseCategory.EMI_LOAN.name,
            plannedAmount = 15000.0,
            dueDayOfMonth = 5L,
            recurringMonthly = true,
            startYearMonth = "2026-12",
            targetYearMonth = "",
            active = true
        )
        val lightBill = PrePlanExpense(
            id = "light_bill",
            title = "Light Bill",
            category = ExpenseCategory.BILLS_UTILITIES.name,
            plannedAmount = 2000.0,
            dueDayOfMonth = 10L,
            recurringMonthly = true,
            startYearMonth = "2026-12",
            targetYearMonth = "",
            active = true
        )
        val festivalRepair = PrePlanExpense(
            id = "one_time_repair",
            title = "AC Service",
            category = ExpenseCategory.OTHER.name,
            plannedAmount = 1500.0,
            dueDayOfMonth = 15L,
            recurringMonthly = false,
            startYearMonth = "2026-12",
            targetYearMonth = "2026-12",
            active = true
        )

        assertFalse(PrePlanCalculator.isApplicableForMonth(emi, "2026-11"))
        assertTrue(PrePlanCalculator.isApplicableForMonth(emi, "2026-12"))
        assertTrue(PrePlanCalculator.isApplicableForMonth(emi, "2027-01"))

        assertTrue(PrePlanCalculator.isApplicableForMonth(lightBill, "2026-12"))
        assertTrue(PrePlanCalculator.isApplicableForMonth(lightBill, "2027-01"))

        assertTrue(PrePlanCalculator.isApplicableForMonth(festivalRepair, "2026-12"))
        assertFalse(PrePlanCalculator.isApplicableForMonth(festivalRepair, "2027-01"))
    }

    @Test
    fun prePlanMonthlySummary_calculatesInHandSalaryAndDeduplicatesLinkedExpenses() {
        val yearMonth = "2026-12"
        val emi = PrePlanExpense(
            id = "emi_home",
            title = "Home EMI",
            category = ExpenseCategory.EMI_LOAN.name,
            plannedAmount = 15000.0,
            dueDayOfMonth = 5L,
            recurringMonthly = true,
            startYearMonth = yearMonth,
            active = true
        )
        val lightBill = PrePlanExpense(
            id = "light_bill",
            title = "Light Bill",
            category = ExpenseCategory.BILLS_UTILITIES.name,
            plannedAmount = 2000.0,
            dueDayOfMonth = 10L,
            recurringMonthly = true,
            startYearMonth = yearMonth,
            active = true
        )

        // Light Bill paid with actual amount ₹2,350 and linked daily expense "exp_light"
        val lightPayment = PrePlanPayment(
            id = PrePlanPayment.docIdFor(yearMonth, "light_bill"),
            prePlanItemId = "light_bill",
            yearMonth = yearMonth,
            paid = true,
            actualAmount = 2350.0,
            paidDate = "2026-12-08",
            linkedExpenseId = "exp_light",
            linkedAccountId = "acc_bank"
        )

        val monthExpenses = listOf(
            DailyExpense(
                id = "exp_light",
                title = "Light Bill",
                category = ExpenseCategory.BILLS_UTILITIES.name,
                amount = 2350.0,
                expenseDate = "2026-12-08"
            ),
            DailyExpense(
                id = "exp_petrol",
                title = "Bike Petrol",
                category = ExpenseCategory.TRANSPORT_FUEL.name,
                amount = 1200.0,
                expenseDate = "2026-12-09"
            )
        )

        val summary = PrePlanCalculator.computeMonthlySummary(
            yearMonth = yearMonth,
            allPrePlanItems = listOf(emi, lightBill),
            allPayments = listOf(lightPayment),
            monthExpenses = monthExpenses,
            expectedNetSalary = 50000.0,
            salarySourceLabel = "Attendance Net Salary",
            salaryConfigured = true
        )

        assertEquals(2350.0, summary.totalPaidFixed, 0.01)
        assertEquals(15000.0, summary.totalPendingFixed, 0.01)
        assertEquals(17350.0, summary.totalPlannedFixed, 0.01)
        assertEquals(1, summary.paidCount)
        assertEquals(1, summary.pendingCount)
        assertEquals(32650.0, summary.inHandAfterFixed, 0.01)
        // Must NOT double-count exp_light (₹2,350); only exp_petrol (₹1,200) counts as variable spend
        assertEquals(1200.0, summary.variableDailyExpenses, 0.01)
        assertEquals(31450.0, summary.freeInHandRemaining, 0.01)
        // Pending item should sort before paid item
        assertEquals("emi_home", summary.items.first().item.id)
        assertFalse(summary.items.first().isPaid)
        assertEquals("light_bill", summary.items.last().item.id)
        assertTrue(summary.items.last().isPaid)
    }

    @Test
    fun expenseAnalytics_computesLiveMonthToDateAndTodayTotalsPerCategory() {
        val todayIso = InrFormatter.todayIso()
        val currentYm = InrFormatter.currentYearMonth()
        val earlierDate = if (todayIso.endsWith("-01")) todayIso else "$currentYm-01"

        val expenses = listOf(
            DailyExpense(
                id = "p1",
                title = "Petrol Refill 1",
                category = ExpenseCategory.TRANSPORT_FUEL.name,
                amount = 500.0,
                expenseDate = earlierDate
            ),
            DailyExpense(
                id = "p2",
                title = "Petrol Refill Today",
                category = ExpenseCategory.TRANSPORT_FUEL.name,
                amount = 300.0,
                expenseDate = todayIso
            ),
            DailyExpense(
                id = "g1",
                title = "Vegetables",
                category = ExpenseCategory.GROCERIES.name,
                amount = 200.0,
                expenseDate = todayIso
            )
        )

        val summary = ExpenseAnalytics.computeMonthlySummary(
            yearMonth = currentYm,
            allExpenses = expenses,
            allBudgets = emptyList()
        )

        assertEquals(1000.0, summary.monthTotal, 0.01)
        val petrol = summary.categoryBreakdown.first { it.category == ExpenseCategory.TRANSPORT_FUEL }
        assertEquals(800.0, petrol.spentAmount, 0.01)
        assertEquals(2, petrol.count)
        assertEquals(80.0, petrol.sharePercent, 0.01)
        val expectedPetrolToday = if (earlierDate == todayIso) 800.0 else 300.0
        assertEquals(expectedPetrolToday, petrol.todaySpentAmount, 0.01)

        val groceries = summary.categoryBreakdown.first { it.category == ExpenseCategory.GROCERIES }
        assertEquals(200.0, groceries.spentAmount, 0.01)
        assertEquals(200.0, groceries.todaySpentAmount, 0.01)
        assertEquals(20.0, groceries.sharePercent, 0.01)
    }
}
