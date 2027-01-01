package com.example.domain

import com.example.data.model.AccountBalanceDelta
import com.example.data.model.AttendanceRecord
import com.example.data.model.BankAccount
import com.example.data.model.BankBalanceSnapshot
import com.example.data.model.BankBalanceStateDoc
import com.example.data.model.BankDebitPreview
import com.example.data.model.BankLedgerActionType
import com.example.data.model.DailyExpense
import com.example.data.model.GrossSalaryState
import com.example.data.model.MonthlyIncome
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryMode
import com.example.data.model.TransactionType

/**
 * Pure domain ledger engine enforcing strict separation between:
 * 1) BANK_BALANCE domain — where all Daily Expenses, SIP installments, and Investment buys
 *    MUST deduct directly from a Bank/Cash account and update `bank_balance_state/current`.
 * 2) GROSS_SALARY domain — read-only payable salary computed from Attendance & Salary settings,
 *    never decremented by expenses or SIPs; salary enters Bank Balance only upon explicit approval.
 */
object BankBalanceLedgerEngine {

    private const val MAX_SINGLE_TX_AMOUNT = 100_000_000_000.0
    private const val MIN_ACCOUNT_BALANCE = -1_000_000_000_000.0
    private const val MAX_ACCOUNT_BALANCE = 100_000_000_000_000.0

    /**
     * Validates that every Bank outflow (expense, SIP installment, investment buy) targets
     * a non-blank Bank/Cash account ID with a strictly positive INR amount.
     */
    fun requireValidBankDebitAccount(
        accountId: String,
        amount: Double,
        actionLabel: String
    ): String {
        val trimmedId = accountId.trim().take(128)
        require(trimmedId.isNotEmpty()) {
            "$actionLabel must be deducted from a linked Bank/Cash account (never from Gross Salary)."
        }
        require(amount > 0.0 && amount <= MAX_SINGLE_TX_AMOUNT) {
            "$actionLabel amount must be greater than ₹0."
        }
        return trimmedId
    }

    /**
     * Returns true for investment cash-flow types that represent cash leaving a Bank account
     * and therefore MUST specify a linked Bank/Cash account.
     */
    fun requiresMandatoryBankAccount(
        txType: TransactionType,
        amount: Double,
        fees: Double = 0.0
    ): Boolean {
        val totalOutflow = amount.coerceAtLeast(0.0) + fees.coerceAtLeast(0.0)
        if (totalOutflow <= 0.0) return false
        return txType == TransactionType.SIP_INSTALLMENT ||
            txType == TransactionType.BUY ||
            txType == TransactionType.FEE_TAX
    }

    /**
     * Computes the exact signed delta applied to the linked Bank/Cash account for an
     * investment transaction (`SIP_INSTALLMENT`, `BUY`, `FEE_TAX`, `SELL`, `DIVIDEND`, etc.).
     */
    fun computeSipTransactionAccountDelta(
        txType: TransactionType,
        amount: Double,
        fees: Double
    ): Double {
        val cleanAmt = amount.coerceAtLeast(0.0)
        val cleanFees = fees.coerceAtLeast(0.0)
        return when (txType) {
            TransactionType.SIP_INSTALLMENT,
            TransactionType.BUY -> -(cleanAmt + cleanFees)

            TransactionType.FEE_TAX -> -cleanAmt

            TransactionType.SELL,
            TransactionType.DIVIDEND,
            TransactionType.INTEREST,
            TransactionType.COUPON,
            TransactionType.RENTAL -> (cleanAmt - cleanFees).coerceAtLeast(0.0)

            TransactionType.VALUATION_UPDATE,
            TransactionType.STATUS_CHANGE,
            TransactionType.CORRECTION -> 0.0
        }
    }

    /**
     * Maps an investment transaction type to the corresponding `BankLedgerActionType`.
     */
    fun classifyInvestmentLedgerAction(txType: TransactionType): BankLedgerActionType = when (txType) {
        TransactionType.SIP_INSTALLMENT -> BankLedgerActionType.SIP_DEBIT
        TransactionType.BUY -> BankLedgerActionType.INVESTMENT_BUY_DEBIT
        TransactionType.FEE_TAX -> BankLedgerActionType.INVESTMENT_FEE_DEBIT
        TransactionType.SELL,
        TransactionType.DIVIDEND,
        TransactionType.INTEREST,
        TransactionType.COUPON,
        TransactionType.RENTAL -> BankLedgerActionType.INVESTMENT_PAYOUT_CREDIT
        TransactionType.VALUATION_UPDATE,
        TransactionType.STATUS_CHANGE,
        TransactionType.CORRECTION -> BankLedgerActionType.INITIAL_SYNC
    }

    /**
     * Previews a debit from a specific Bank/Cash account before committing to Firestore.
     */
    fun computeBankDebitPreview(
        account: BankAccount,
        debitAmount: Double
    ): BankDebitPreview {
        val cleanDebit = debitAmount.coerceAtLeast(0.0)
        val after = (account.balance - cleanDebit).coerceIn(MIN_ACCOUNT_BALANCE, MAX_ACCOUNT_BALANCE)
        return BankDebitPreview(
            accountId = account.id,
            accountName = account.name,
            balanceBefore = account.balance,
            deltaAmount = -cleanDebit,
            balanceAfter = after,
            wouldOverdraw = after < 0.0
        )
    }

    /**
     * Previews a credit (approved salary or bank deposit) to a specific Bank/Cash account.
     */
    fun computeBankCreditPreview(
        account: BankAccount,
        creditAmount: Double
    ): BankDebitPreview {
        val cleanCredit = creditAmount.coerceAtLeast(0.0)
        val after = (account.balance + cleanCredit).coerceIn(MIN_ACCOUNT_BALANCE, MAX_ACCOUNT_BALANCE)
        return BankDebitPreview(
            accountId = account.id,
            accountName = account.name,
            balanceBefore = account.balance,
            deltaAmount = cleanCredit,
            balanceAfter = after,
            wouldOverdraw = after < 0.0
        )
    }

    /**
     * Computes atomic per-account balance deltas when editing an existing DailyExpense.
     * Enforces that the updated expense ALWAYS deducts from a valid Bank/Cash account.
     */
    fun computeExpenseEditDeltas(
        original: DailyExpense,
        updated: DailyExpense
    ): List<AccountBalanceDelta> {
        val newAccountId = requireValidBankDebitAccount(
            accountId = updated.linkedAccountId,
            amount = updated.amount,
            actionLabel = "Expense"
        )
        require(updated.deductedFromAccount) {
            "Expense must remain deducted from a Bank/Cash account."
        }

        val oldAccountId = original.linkedAccountId.trim()
        val oldWasDeducted = original.deductedFromAccount && oldAccountId.isNotEmpty()

        if (oldWasDeducted && oldAccountId == newAccountId) {
            val netDelta = original.amount - updated.amount
            return if (netDelta != 0.0) {
                listOf(AccountBalanceDelta(accountId = oldAccountId, delta = netDelta))
            } else {
                emptyList()
            }
        }

        val deltas = mutableListOf<AccountBalanceDelta>()
        if (oldWasDeducted) {
            deltas.add(AccountBalanceDelta(accountId = oldAccountId, delta = original.amount))
        }
        deltas.add(AccountBalanceDelta(accountId = newAccountId, delta = -updated.amount))
        return deltas
    }

    /**
     * Computes atomic per-account balance deltas when editing an existing MonthlyIncome entry.
     */
    fun computeIncomeEditDeltas(
        original: MonthlyIncome,
        updated: MonthlyIncome
    ): List<AccountBalanceDelta> {
        val oldAccountId = original.linkedAccountId.trim()
        val oldCredited = original.creditedToAccount && oldAccountId.isNotEmpty()
        val newAccountId = updated.linkedAccountId.trim()
        val newCredited = updated.creditedToAccount && newAccountId.isNotEmpty()

        if (oldCredited && newCredited && oldAccountId == newAccountId) {
            val delta = updated.amount - original.amount
            return if (delta != 0.0) {
                listOf(AccountBalanceDelta(accountId = oldAccountId, delta = delta))
            } else {
                emptyList()
            }
        }

        val deltas = mutableListOf<AccountBalanceDelta>()
        if (oldCredited) {
            deltas.add(AccountBalanceDelta(accountId = oldAccountId, delta = -original.amount))
        }
        if (newCredited) {
            deltas.add(AccountBalanceDelta(accountId = newAccountId, delta = updated.amount))
        }
        return deltas
    }

    /**
     * Builds the unified BANK_BALANCE domain snapshot from live accounts and the persisted
     * `bank_balance_state/current` document.
     */
    fun buildBankBalanceSnapshot(
        accounts: List<BankAccount>,
        stateDoc: BankBalanceStateDoc?
    ): BankBalanceSnapshot {
        val liveSum = accounts.sumOf { it.balance }
        return BankBalanceSnapshot(
            liveTotalBankBalance = liveSum,
            persistedStateTotal = stateDoc?.totalBankBalance,
            cumulativeExpenseDebits = stateDoc?.totalExpenseDebits ?: 0.0,
            cumulativeSipDebits = stateDoc?.totalSipDebits ?: 0.0,
            cumulativeApprovedSalaryCredits = stateDoc?.totalApprovedSalaryCredits ?: 0.0,
            cumulativeOtherBankDeposits = stateDoc?.totalOtherBankDeposits ?: 0.0,
            accountCount = accounts.size,
            lastActionType = stateDoc?.lastActionEnum ?: BankLedgerActionType.INITIAL_SYNC,
            lastActionNote = stateDoc?.lastActionNote.orEmpty()
        )
    }

    /**
     * Builds the isolated GROSS_SALARY domain state for a given month (`YYYY-MM`).
     * Notice that expenses and SIP transactions are intentionally NOT accepted as parameters,
     * making it structurally impossible for expenses or SIPs to alter Gross Salary data.
     */
    fun buildGrossSalaryState(
        yearMonth: String,
        allIncomes: List<MonthlyIncome>,
        allAttendanceRecords: List<AttendanceRecord>,
        salaryConfig: SalaryAttendanceConfig?
    ): GrossSalaryState {
        val configured = salaryConfig != null && (
            (salaryConfig.salaryModeEnum == SalaryMode.MONTHLY && salaryConfig.monthlyBasicSalary > 0.0) ||
                (salaryConfig.salaryModeEnum == SalaryMode.DAILY && salaryConfig.dailySalaryRate > 0.0)
            )
        val grossPayable = if (configured && salaryConfig != null) {
            val summary = AttendanceCalculator.computeMonthlySummary(yearMonth, allAttendanceRecords, salaryConfig)
            AttendanceCalculator.computeSalaryBreakdown(summary, salaryConfig).finalPayableSalary
        } else {
            0.0
        }

        val approvalDocId = MonthlyIncome.salaryApprovalDocId(yearMonth)
        val approvedDoc = allIncomes.firstOrNull { it.id == approvalDocId }
        val approvedAmount = approvedDoc?.amount ?: 0.0
        val pendingAmount = if (approvedDoc == null && grossPayable > 0.0) grossPayable else 0.0

        return GrossSalaryState(
            yearMonth = yearMonth,
            monthLabel = AttendanceCalculator.formatMonthLabel(yearMonth),
            salaryConfigured = configured,
            grossPayableSalary = grossPayable,
            approvedToBank = approvedDoc != null,
            approvedAmountInBank = approvedAmount,
            pendingApprovalAmount = pendingAmount
        )
    }

    fun clampBalance(value: Double): Double = value.coerceIn(MIN_ACCOUNT_BALANCE, MAX_ACCOUNT_BALANCE)

    fun clampCounter(value: Double): Double = value.coerceIn(0.0, MAX_ACCOUNT_BALANCE)
}
