package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class ExpenseCategory(val displayName: String, val gujaratiLabel: String) {
    GROCERIES("Groceries", "કરિયાણું"),
    FOOD_DINING("Food & Tea", "ખોરાક / ચા"),
    TRANSPORT_FUEL("Travel & Fuel", "મુસાફરી / પેટ્રોલ"),
    BILLS_UTILITIES("Bills & Recharge", "બિલ / રીચાર્જ"),
    RENT_HOME("Rent & Home", "ભાડું / ઘર"),
    HEALTH_MEDICAL("Health & Medicine", "દવા / આરોગ્ય"),
    SHOPPING("Shopping", "ખરીદી"),
    EDUCATION("Education", "શિક્ષણ"),
    ENTERTAINMENT("Entertainment", "મનોરંજન"),
    FAMILY_SOCIAL("Family & Social", "પરિવાર / પ્રસંગ"),
    EMI_LOAN("EMI & Loan", "EMI / લોન"),
    OTHER("Other", "અન્ય");

    companion object {
        fun fromName(raw: String): ExpenseCategory =
            entries.firstOrNull { it.name == raw } ?: OTHER
    }
}

enum class PaymentMethod(val displayName: String) {
    UPI("UPI"),
    CASH("Cash"),
    DEBIT_CARD("Debit Card"),
    CREDIT_CARD("Credit Card"),
    BANK_TRANSFER("Bank Transfer"),
    WALLET("Wallet");

    companion object {
        fun fromName(raw: String): PaymentMethod =
            entries.firstOrNull { it.name == raw } ?: UPI
    }
}

enum class ExpenseReportType(val title: String, val subtitle: String) {
    MONTHLY_REGISTER("Monthly Expense Register", "Complete day-by-day INR expense log with payment modes & notes"),
    CATEGORY_BUDGET("Category & Budget Summary", "Category-wise spending vs monthly budget limits & variance")
}

@Keep
@IgnoreExtraProperties
data class DailyExpense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val amount: Double = 0.0,
    val category: String = ExpenseCategory.GROCERIES.name,
    val customCategory: String = "",
    val paymentMethod: String = PaymentMethod.UPI.name,
    val expenseDate: String = "", // YYYY-MM-DD
    val linkedAccountId: String = "",
    val deductedFromAccount: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ExpenseCategory get() = ExpenseCategory.fromName(category)
    val paymentMethodEnum: PaymentMethod get() = PaymentMethod.fromName(paymentMethod)
    val categoryDisplayLabel: String
        get() = if (categoryEnum == ExpenseCategory.OTHER && customCategory.isNotBlank()) {
            customCategory
        } else {
            categoryEnum.displayName
        }
}

@Keep
@IgnoreExtraProperties
data class ExpenseBudget(
    @DocumentId val id: String = "", // YYYY-MM_OVERALL or YYYY-MM_<CATEGORY>
    val userId: String = "",
    val yearMonth: String = "",
    val category: String = BUDGET_OVERALL_KEY,
    val limitAmount: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val isOverallBudget: Boolean get() = category == BUDGET_OVERALL_KEY

    companion object {
        const val BUDGET_OVERALL_KEY = "OVERALL"
        fun docIdFor(yearMonth: String, categoryKey: String): String = "${yearMonth}_${categoryKey}"
    }
}

data class ExpenseCategoryBreakdown(
    val category: ExpenseCategory,
    val spentAmount: Double,
    val count: Int,
    val sharePercent: Double,
    val budgetLimit: Double?,
    val budgetUsedPercent: Double?,
    val overBudget: Boolean,
    val todaySpentAmount: Double = 0.0
)

data class PaymentMethodBreakdown(
    val method: PaymentMethod,
    val amount: Double,
    val count: Int,
    val sharePercent: Double
)

data class DailySpendPoint(
    val dateIso: String,
    val shortLabel: String,
    val amount: Double
)

data class ExpenseMonthlySummary(
    val yearMonth: String,
    val todayTotal: Double,
    val monthTotal: Double,
    val dailyAverage: Double,
    val transactionCount: Int,
    val overallBudgetLimit: Double?,
    val overallBudgetUsedPercent: Double?,
    val remainingBudget: Double?,
    val overBudgetCategoryCount: Int,
    val categoryBreakdown: List<ExpenseCategoryBreakdown>,
    val paymentBreakdown: List<PaymentMethodBreakdown>,
    val recentDailySeries: List<DailySpendPoint>
)
