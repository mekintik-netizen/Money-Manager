package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class SoundOrderStatus(val displayName: String, val gujaratiLabel: String) {
    BOOKED("Upcoming", "બુકિંગ"),
    COMPLETED("Completed", "પૂર્ણ"),
    CANCELLED("Cancelled", "રદ");

    companion object {
        fun fromName(raw: String): SoundOrderStatus =
            entries.firstOrNull { it.name == raw } ?: COMPLETED
    }
}

enum class SoundOrderFilterMode(val displayName: String, val gujaratiLabel: String) {
    ALL("All", "બધા"),
    COMPLETED("Completed", "પૂર્ણ"),
    BOOKED("Upcoming", "બુકિંગ")
}

enum class SoundBillType(val englishTitle: String, val gujaratiTitle: String, val shortLabel: String) {
    BOOKING_CONFIRMATION("BOOKING CONFIRMATION RECEIPT", "બુકિંગ કન્ફર્મેશન રસીદ", "બુકિંગ રસીદ"),
    PAYMENT_BILL("OFFICIAL PAYMENT BILL / RECEIPT", "ઓફિશિયલ પેમેન્ટ બિલ", "પેમેન્ટ બિલ")
}

data class SoundOrderExpensePreset(
    val label: String,
    val category: String
)

object SoundOrderPresets {
    val eventTitlePresets = listOf(
        "નવચંડી",
        "લગ્ન / વરઘોડો",
        "ગરબા / દાંડિયા",
        "ભજન / સંતવાણી",
        "કથા / હવન",
        "DJ / બર્થડે પાર્ટી",
        "મંડપ-સાઉન્ડ"
    )

    val expensePresets = listOf(
        SoundOrderExpensePreset("ટેમ્પો ભાડું", "Transport / Tempo"),
        SoundOrderExpensePreset("હેલ્પર / સ્ટાફ", "Staff / Helper"),
        SoundOrderExpensePreset("જનરેટર / ડીઝલ", "Generator / Diesel"),
        SoundOrderExpensePreset("માઇક / કેબલ", "Gear / Cables"),
        SoundOrderExpensePreset("ચા / નાસ્તો", "Refreshments"),
        SoundOrderExpensePreset("અન્ય ખર્ચ", "Other Expense")
    )
}

@Keep
@IgnoreExtraProperties
data class SoundOrder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val businessId: String = "",
    val businessName: String = "",
    val orderTitle: String = "",
    val clientName: String = "",
    val clientPhone: String = "",
    val serviceDetails: String = "",
    val invoiceNumber: String = "",
    val venue: String = "",
    val eventDate: String = "", // YYYY-MM-DD
    val status: String = SoundOrderStatus.COMPLETED.name,
    val totalAmount: Double = 0.0,
    val receivedAmount: Double = 0.0,
    val totalExpense: Double = 0.0,
    val paymentMethod: String = PaymentMethod.CASH.name,
    val syncedToBank: Boolean = false,
    val linkedAccountId: String = "",
    val syncedNetAmount: Double = 0.0,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val statusEnum: SoundOrderStatus get() = SoundOrderStatus.fromName(status)
    val paymentMethodEnum: PaymentMethod get() = PaymentMethod.fromName(paymentMethod)
    val netSaving: Double get() = totalAmount - totalExpense
    val pendingAmount: Double get() = (totalAmount - receivedAmount).coerceAtLeast(0.0)

    fun resolvedInvoiceNumber(): String {
        if (invoiceNumber.isNotBlank()) return invoiceNumber.trim()
        val dateCompact = eventDate.replace("-", "").takeLast(6).ifBlank { "000000" }
        val suffix = id.filter { it.isLetterOrDigit() }.takeLast(4).uppercase().ifBlank { "0001" }
        return "SB-$dateCompact-$suffix"
    }

    fun computeTargetSyncedNetAmount(effectiveTotalExpense: Double = totalExpense): Double {
        if (!syncedToBank || linkedAccountId.isBlank() || statusEnum == SoundOrderStatus.CANCELLED) {
            return 0.0
        }
        return receivedAmount - effectiveTotalExpense
    }
}

@Keep
@IgnoreExtraProperties
data class SoundOrderExpense(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orderId: String = "",
    val businessId: String = "",
    val title: String = "",
    val category: String = "Transport / Tempo",
    val amount: Double = 0.0,
    val expenseDate: String = "", // YYYY-MM-DD
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class DraftOrderExpense(
    val existingId: String = "",
    val title: String,
    val category: String,
    val amount: Double,
    val notes: String = ""
)

data class SoundOrderWithExpenses(
    val order: SoundOrder,
    val expenses: List<SoundOrderExpense>
) {
    val effectiveTotalExpense: Double
        get() = if (expenses.isNotEmpty()) expenses.sumOf { it.amount } else order.totalExpense
    val netSaving: Double
        get() = order.totalAmount - effectiveTotalExpense
    val pendingAmount: Double
        get() = order.pendingAmount
}

data class SoundOrderMonthlySummary(
    val yearMonth: String,
    val monthLabel: String,
    val totalOrders: Int,
    val completedOrders: Int,
    val upcomingOrders: Int,
    val totalIncome: Double,
    val totalExpense: Double,
    val totalNetSaving: Double
)

data class SoundOrdersSummary(
    val businessLabel: String,
    val periodLabel: String,
    val totalOrderCount: Int,
    val completedOrderCount: Int,
    val upcomingOrderCount: Int,
    val cancelledOrderCount: Int,
    val totalOrderIncome: Double,
    val totalOrderExpense: Double,
    val totalNetSaving: Double,
    val totalReceivedAmount: Double,
    val totalPendingAmount: Double,
    val profitMarginPercent: Double,
    val ordersWithExpenses: List<SoundOrderWithExpenses>,
    val monthlyBreakdown: List<SoundOrderMonthlySummary>,
    val expenseCategoryBreakdown: List<BusinessCategoryTotal>
)
