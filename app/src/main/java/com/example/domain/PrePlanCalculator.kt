package com.example.domain

import com.example.data.model.DailyExpense
import com.example.data.model.PrePlanExpense
import com.example.data.model.PrePlanItemStatus
import com.example.data.model.PrePlanMonthlySummary
import com.example.data.model.PrePlanPayment

object PrePlanCalculator {

    /**
     * Checks whether a Pre-Plan fixed item applies to the given [yearMonth] (`YYYY-MM`).
     * - Recurring monthly items apply to every month >= `startYearMonth` (or all months if start is blank).
     * - One-time items apply strictly when `targetYearMonth == yearMonth`.
     */
    fun isApplicableForMonth(item: PrePlanExpense, yearMonth: String): Boolean {
        if (!item.active) return false
        return if (item.recurringMonthly) {
            item.startYearMonth.isBlank() || yearMonth >= item.startYearMonth
        } else {
            item.targetYearMonth == yearMonth
        }
    }

    /**
     * Computes the complete Pre-Plan Fixed Expenses & Remaining In-Hand Salary summary for [yearMonth].
     * Prevents double-counting by excluding Daily Expenses whose IDs are linked from a paid Pre-Plan record
     * when computing [PrePlanMonthlySummary.variableDailyExpenses].
     */
    fun computeMonthlySummary(
        yearMonth: String,
        allPrePlanItems: List<PrePlanExpense>,
        allPayments: List<PrePlanPayment>,
        monthExpenses: List<DailyExpense>,
        expectedNetSalary: Double,
        salarySourceLabel: String,
        salaryConfigured: Boolean
    ): PrePlanMonthlySummary {
        val applicableItems = allPrePlanItems.filter { isApplicableForMonth(it, yearMonth) }
        val paymentsByItemId = allPayments
            .filter { it.yearMonth == yearMonth && it.paid }
            .associateBy { it.prePlanItemId }

        val itemStatuses = applicableItems.map { item ->
            val payment = paymentsByItemId[item.id]
            val isPaid = payment != null && payment.paid
            val effectiveAmount = if (isPaid && payment != null && payment.actualAmount > 0.0) {
                payment.actualAmount
            } else {
                item.plannedAmount
            }
            PrePlanItemStatus(
                item = item,
                payment = payment,
                effectiveAmount = effectiveAmount,
                isPaid = isPaid
            )
        }.sortedWith(
            compareBy<PrePlanItemStatus> { it.isPaid }
                .thenBy { it.item.dueDayOfMonth }
                .thenBy { it.item.title.lowercase() }
        )

        val totalPaidFixed = itemStatuses.filter { it.isPaid }.sumOf { it.effectiveAmount }
        val totalPendingFixed = itemStatuses.filter { !it.isPaid }.sumOf { it.effectiveAmount }
        val totalPlannedFixed = totalPaidFixed + totalPendingFixed

        val paidCount = itemStatuses.count { it.isPaid }
        val pendingCount = itemStatuses.count { !it.isPaid }

        val inHandAfterFixed = expectedNetSalary - totalPlannedFixed

        // Deduplicate daily expenses already created by marking a Pre-Plan bill Paid
        val linkedExpenseIds = itemStatuses
            .mapNotNull { it.payment?.linkedExpenseId?.takeIf(String::isNotBlank) }
            .toSet()
        val variableDailyExpenses = monthExpenses
            .filter { it.id !in linkedExpenseIds }
            .sumOf { it.amount }

        val freeInHandRemaining = inHandAfterFixed - variableDailyExpenses

        return PrePlanMonthlySummary(
            yearMonth = yearMonth,
            monthLabel = AttendanceCalculator.formatMonthLabel(yearMonth),
            expectedNetSalary = expectedNetSalary,
            salarySourceLabel = salarySourceLabel,
            salaryConfigured = salaryConfigured,
            totalPlannedFixed = totalPlannedFixed,
            totalPaidFixed = totalPaidFixed,
            totalPendingFixed = totalPendingFixed,
            paidCount = paidCount,
            pendingCount = pendingCount,
            inHandAfterFixed = inHandAfterFixed,
            variableDailyExpenses = variableDailyExpenses,
            freeInHandRemaining = freeInHandRemaining,
            items = itemStatuses
        )
    }

    fun formatOrdinalDay(day: Long): String {
        val d = day.coerceIn(1L, 31L).toInt()
        val suffix = when {
            d in 11..13 -> "th"
            d % 10 == 1 -> "st"
            d % 10 == 2 -> "nd"
            d % 10 == 3 -> "rd"
            else -> "th"
        }
        return "$d$suffix"
    }
}
