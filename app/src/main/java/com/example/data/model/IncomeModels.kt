package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class IncomeSource(val displayName: String, val gujaratiLabel: String) {
    SALARY_MANUAL("Salary / Wages", "પગાર"),
    BUSINESS("Business / Shop", "ધંધો / વેપાર"),
    FREELANCE("Freelance / Side Work", "ફ્રીલાન્સ / વધારાનું કામ"),
    BONUS_INCENTIVE("Bonus / Incentive", "બોનસ / ઇન્સેન્ટિવ"),
    RENTAL("Rental Income", "ભાડાની આવક"),
    INTEREST_DIVIDEND("Interest / Dividend", "વ્યાજ / ડિવિડન્ડ"),
    GIFT_FAMILY("Family / Gift", "પરિવાર / ભેટ"),
    OTHER("Other Income", "અન્ય આવક");

    companion object {
        fun fromName(raw: String): IncomeSource =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class MonthlyIncome(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val source: String = IncomeSource.SALARY_MANUAL.name,
    val customSource: String = "",
    val incomeDate: String = "", // YYYY-MM-DD
    val linkedAccountId: String = "",
    val creditedToAccount: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val sourceEnum: IncomeSource get() = IncomeSource.fromName(source)
    val sourceDisplayLabel: String
        get() = if (sourceEnum == IncomeSource.OTHER && customSource.isNotBlank()) {
            customSource
        } else {
            sourceEnum.displayName
        }

    fun isApprovedSalaryDoc(): Boolean = id.startsWith("salary_")

    companion object {
        fun salaryApprovalDocId(yearMonth: String): String = "salary_$yearMonth"
    }
}

data class PendingSalaryApproval(
    val yearMonth: String,
    val monthLabel: String,
    val payableSalary: Double,
    val isFirstOfMonth: Boolean,
    val grossPayableSalary: Double = payableSalary,
    val totalSalaryAdvance: Double = 0.0,
    val advanceCount: Int = 0
)

data class MonthlyCashflowTrendPoint(
    val yearMonth: String,
    val shortLabel: String, // e.g. "Nov"
    val totalIncome: Double,
    val totalExpenses: Double,
    val investmentsOutflow: Double,
    val netSavings: Double,
    val cashInHand: Double
)

data class MonthlySavingsReport(
    val yearMonth: String,
    val monthLabel: String,
    // Attendance Salary (Reference Only — Expenses & SIP are NEVER deducted from here)
    val attendancePayableSalary: Double,
    val attendanceSalaryConfigured: Boolean,
    val salaryApprovedForMonth: Boolean,
    val salaryApprovalIncomeId: String?,
    // Bank Deposits & Credits Breakdown
    val approvedSalaryCreditedToBank: Double,
    val otherBankDepositsTotal: Double,
    val portfolioCashIncome: Double,
    val customIncomeTotal: Double,
    val customIncomesInMonth: List<MonthlyIncome>,
    val totalIncome: Double, // Total Bank Deposits & Credits in Month (excludes unapproved salary)
    // Expense Breakdown (Deducted from Bank/Cash Balance)
    val totalExpenses: Double,
    val expenseCount: Int,
    val topExpenseCategories: List<ExpenseCategoryBreakdown>,
    // Monthly Bank Cash-Flow Waterfall
    val netSavingsBeforeInvestments: Double, // Bank Deposits - Daily Expenses from Bank
    val savingsRatePercent: Double,
    val monthlyInvestmentsOutflow: Double, // SIP + Buy deducted from Bank in YYYY-MM
    val cashInHandAfterInvestments: Double, // Monthly Net Bank Flow (Deposits - Expenses - SIP)
    val cashInHandRatePercent: Double,
    // Live Bank & Cash Balance (Primary remaining money on hand)
    val totalLiquidAccountBalance: Double,
    val sixMonthTrend: List<MonthlyCashflowTrendPoint>,
    val attendanceGrossSalary: Double = attendancePayableSalary,
    val salaryAdvanceTotal: Double = 0.0,
    val salaryAdvanceCount: Int = 0
)
