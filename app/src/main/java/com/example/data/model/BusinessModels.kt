package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class BusinessProfileType(val displayName: String, val gujaratiLabel: String) {
    BUSINESS("Business", "ધંધો"),
    SIDE_JOB("Side Job", "અન્ય જોબ");

    companion object {
        fun fromName(raw: String): BusinessProfileType =
            entries.firstOrNull { it.name == raw } ?: BUSINESS
    }
}

enum class BusinessEntryType(val displayName: String, val gujaratiLabel: String) {
    INCOME("Income", "આવક"),
    EXPENSE("Expense", "ખર્ચ");

    companion object {
        fun fromName(raw: String): BusinessEntryType =
            entries.firstOrNull { it.name == raw } ?: INCOME
    }
}

enum class BusinessPeriodMode(val shortLabel: String, val displayName: String) {
    MONTH("Month", "Monthly"),
    CALENDAR_YEAR("Year", "Calendar Year"),
    FINANCIAL_YEAR("FY", "Financial Year (Apr-Mar)"),
    ALL_TIME("All", "All Time")
}

object BusinessCategoryPresets {
    val incomeCategories = listOf(
        "Event / Sound Booking",
        "Equipment Rent",
        "Advance / Token",
        "Service / Job Fee",
        "Sales / Billing",
        "Other Income"
    )

    val expenseCategories = listOf(
        "Generator / Diesel",
        "Transport / Tempo",
        "Staff / Helper",
        "Speaker / Equipment Repair",
        "New Gear / Cables",
        "Shop / Godown Rent",
        "Marketing / Misc"
    )
}

@Keep
@IgnoreExtraProperties
data class BusinessProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val profileType: String = BusinessProfileType.BUSINESS.name,
    val category: String = "",
    val defaultAccountId: String = "",
    val active: Boolean = true,
    val notes: String = "",
    val ownerName: String = "",
    val phoneNumber: String = "",
    val address: String = "",
    val upiId: String = "",
    val billTerms: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val profileTypeEnum: BusinessProfileType get() = BusinessProfileType.fromName(profileType)
    val hasOfficialContactInfo: Boolean get() = phoneNumber.isNotBlank() && address.isNotBlank()

    companion object {
        const val DEFAULT_BILL_TERMS =
            "આપની સેવા માટે આભાર...\nઆગામી કાર્યક્રમ માટે ફરી મળવાની આશા રાખીએ છીએ.\nસાઉન્ડ બાબતે કોઈ પ્રશ્ન હોય તો સંપર્ક કરશો."
    }
}

@Keep
@IgnoreExtraProperties
data class BusinessEntry(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val entryType: String = BusinessEntryType.INCOME.name,
    val title: String = "",
    val category: String = "",
    val amount: Double = 0.0,
    val entryDate: String = "", // YYYY-MM-DD
    val paymentMethod: String = PaymentMethod.UPI.name,
    val linkedAccountId: String = "",
    val syncedToBank: Boolean = true,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val entryTypeEnum: BusinessEntryType get() = BusinessEntryType.fromName(entryType)
    val paymentMethodEnum: PaymentMethod get() = PaymentMethod.fromName(paymentMethod)
}

data class BusinessMonthlyPnl(
    val yearMonth: String,
    val monthLabel: String,
    val totalIncome: Double,
    val totalExpense: Double,
    val netProfitLoss: Double,
    val entryCount: Int
)

data class BusinessCategoryTotal(
    val category: String,
    val totalAmount: Double,
    val entryCount: Int,
    val sharePercent: Double
)

data class BusinessPnlSummary(
    val businessLabel: String,
    val periodLabel: String,
    val totalIncome: Double,
    val totalExpense: Double,
    val netProfitLoss: Double,
    val profitMarginPercent: Double,
    val incomeCount: Int,
    val expenseCount: Int,
    val bankCreditedIncome: Double,
    val bankDebitedExpense: Double,
    val monthlyBreakdown: List<BusinessMonthlyPnl>,
    val expenseCategoryBreakdown: List<BusinessCategoryTotal>,
    val incomeCategoryBreakdown: List<BusinessCategoryTotal>
)
