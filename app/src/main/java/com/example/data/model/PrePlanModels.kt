package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class PrePlanExpense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val category: String = ExpenseCategory.BILLS_UTILITIES.name,
    val plannedAmount: Double = 0.0,
    val dueDayOfMonth: Long = 5L,
    val recurringMonthly: Boolean = true,
    val startYearMonth: String = "",  // YYYY-MM
    val targetYearMonth: String = "", // "" when recurringMonthly == true; YYYY-MM when one-time
    val defaultAccountId: String = "",
    val active: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: ExpenseCategory get() = ExpenseCategory.fromName(category)
}

@Keep
@IgnoreExtraProperties
data class PrePlanPayment(
    @DocumentId val id: String = "", // YYYY-MM_<prePlanItemId>
    val userId: String = "",
    val prePlanItemId: String = "",
    val yearMonth: String = "",
    val paid: Boolean = true,
    val actualAmount: Double = 0.0,
    val paidDate: String = "", // YYYY-MM-DD
    val linkedExpenseId: String = "",
    val linkedAccountId: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    companion object {
        fun docIdFor(yearMonth: String, prePlanItemId: String): String = "${yearMonth}_${prePlanItemId}"
    }
}

data class PrePlanTemplate(
    val title: String,
    val gujaratiTitle: String,
    val category: ExpenseCategory,
    val defaultDueDay: Int
)

object PrePlanTemplates {
    val presets: List<PrePlanTemplate> = listOf(
        PrePlanTemplate("Home / Bike EMI", "EMI / લોન", ExpenseCategory.EMI_LOAN, 5),
        PrePlanTemplate("Light Bill (Electricity)", "લાઇટ બિલ", ExpenseCategory.BILLS_UTILITIES, 10),
        PrePlanTemplate("Home Rent / Maintenance", "ઘર ભાડું", ExpenseCategory.RENT_HOME, 1),
        PrePlanTemplate("Mobile & Wi-Fi Recharge", "મોબાઇલ / Wi-Fi", ExpenseCategory.BILLS_UTILITIES, 7),
        PrePlanTemplate("Gas / Water Bill", "ગેસ / પાણી બિલ", ExpenseCategory.BILLS_UTILITIES, 12),
        PrePlanTemplate("School / Tuition Fees", "સ્કૂલ / ટ્યુશન ફી", ExpenseCategory.EDUCATION, 10),
        PrePlanTemplate("Milk & Groceries Fixed", "દૂધ / કરિયાણું", ExpenseCategory.GROCERIES, 1),
        PrePlanTemplate("Monthly Petrol Budget", "પેટ્રોલ બજેટ", ExpenseCategory.TRANSPORT_FUEL, 1),
        PrePlanTemplate("Insurance / Policy", "વીમો / પ્રીમિયમ", ExpenseCategory.OTHER, 15)
    )
}

data class PrePlanItemStatus(
    val item: PrePlanExpense,
    val payment: PrePlanPayment?,
    val effectiveAmount: Double,
    val isPaid: Boolean
)

data class PrePlanMonthlySummary(
    val yearMonth: String,
    val monthLabel: String,
    val expectedNetSalary: Double,
    val salarySourceLabel: String,
    val salaryConfigured: Boolean,
    val totalPlannedFixed: Double,
    val totalPaidFixed: Double,
    val totalPendingFixed: Double,
    val paidCount: Int,
    val pendingCount: Int,
    val inHandAfterFixed: Double,
    val variableDailyExpenses: Double,
    val freeInHandRemaining: Double,
    val items: List<PrePlanItemStatus>
)
