package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

/**
 * Explicit ledger domain boundary ensuring Bank Balance state and Gross Salary data
 * remain structurally isolated across models, calculators, and Firestore documents.
 */
enum class LedgerDomain {
    BANK_BALANCE,
    GROSS_SALARY
}

/**
 * Exhaustive list of ledger mutations that update `/users/{userId}/bank_balance_state/current`.
 * Must stay 1:1 with `isValidBankLedgerActionType` in `firestore.rules`.
 */
enum class BankLedgerActionType(val displayName: String) {
    INITIAL_SYNC("Initial Sync"),
    EXPENSE_DEBIT("Expense Deducted"),
    EXPENSE_REFUND_CREDIT("Expense Refunded"),
    SIP_DEBIT("SIP Deducted"),
    INVESTMENT_BUY_DEBIT("Investment Buy Deducted"),
    INVESTMENT_FEE_DEBIT("Investment Fee Deducted"),
    INVESTMENT_PAYOUT_CREDIT("Investment Payout Credited"),
    SALARY_APPROVAL_CREDIT("Approved Salary Credited"),
    BANK_DEPOSIT_CREDIT("Bank Deposit Credited"),
    ACCOUNT_BALANCE_SET("Account Balance Adjusted"),
    BUSINESS_INCOME_CREDIT("Business Income Credited"),
    BUSINESS_EXPENSE_DEBIT("Business Expense Deducted"),
    BUSINESS_ENTRY_REVERSAL("Business Entry Reversed");

    companion object {
        fun fromName(raw: String): BankLedgerActionType =
            entries.firstOrNull { it.name == raw } ?: INITIAL_SYNC
    }
}

/**
 * Authoritative Firestore singleton document at `/users/{userId}/bank_balance_state/current`.
 * Tracks aggregate live Bank & Cash balance plus cumulative debits/credits strictly in the
 * BANK_BALANCE domain — completely separate from `/users/{userId}/settings/attendance_salary`.
 */
@Keep
@IgnoreExtraProperties
data class BankBalanceStateDoc(
    @DocumentId val id: String = CURRENT_DOC_ID,
    val userId: String = "",
    val totalBankBalance: Double = 0.0,
    val totalExpenseDebits: Double = 0.0,
    val totalSipDebits: Double = 0.0,
    val totalApprovedSalaryCredits: Double = 0.0,
    val totalOtherBankDeposits: Double = 0.0,
    val lastActionType: String = BankLedgerActionType.INITIAL_SYNC.name,
    val lastActionNote: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val lastActionEnum: BankLedgerActionType
        get() = BankLedgerActionType.fromName(lastActionType)

    companion object {
        const val COLLECTION_NAME = "bank_balance_state"
        const val CURRENT_DOC_ID = "current"
    }
}

/**
 * Read-only reference state for Gross Salary earned via Attendance & Salary Settings.
 * Expenses and SIPs are structurally prohibited from mutating this domain.
 */
data class GrossSalaryState(
    val domain: LedgerDomain = LedgerDomain.GROSS_SALARY,
    val yearMonth: String,
    val monthLabel: String,
    val salaryConfigured: Boolean,
    val grossPayableSalary: Double,
    val approvedToBank: Boolean,
    val approvedAmountInBank: Double,
    val pendingApprovalAmount: Double
)

/**
 * Live reconciled view of the Bank Balance domain combining individual `accounts/{accountId}`
 * documents with the authoritative `bank_balance_state/current` ledger counters.
 */
data class BankBalanceSnapshot(
    val domain: LedgerDomain = LedgerDomain.BANK_BALANCE,
    val liveTotalBankBalance: Double,
    val persistedStateTotal: Double?,
    val cumulativeExpenseDebits: Double,
    val cumulativeSipDebits: Double,
    val cumulativeApprovedSalaryCredits: Double,
    val cumulativeOtherBankDeposits: Double,
    val accountCount: Int,
    val lastActionType: BankLedgerActionType,
    val lastActionNote: String
)

/**
 * Preview of a debit or credit against a specific Bank/Cash account before committing.
 */
data class BankDebitPreview(
    val accountId: String,
    val accountName: String,
    val balanceBefore: Double,
    val deltaAmount: Double,
    val balanceAfter: Double,
    val wouldOverdraw: Boolean
)

/**
 * Signed balance adjustment to apply atomically to a single Bank/Cash account document.
 */
data class AccountBalanceDelta(
    val accountId: String,
    val delta: Double
)
