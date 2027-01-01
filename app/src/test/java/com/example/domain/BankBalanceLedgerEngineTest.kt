package com.example.domain

import com.example.data.model.AccountType
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.BankAccount
import com.example.data.model.BankBalanceStateDoc
import com.example.data.model.BankLedgerActionType
import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseCategory
import com.example.data.model.IncomeSource
import com.example.data.model.LedgerDomain
import com.example.data.model.MonthlyIncome
import com.example.data.model.PaymentMethod
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryMode
import com.example.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class BankBalanceLedgerEngineTest {

    @Test
    fun requireValidBankDebitAccount_rejectsBlankAccountIdAndNonPositiveAmount() {
        assertThrows(IllegalArgumentException::class.java) {
            BankBalanceLedgerEngine.requireValidBankDebitAccount("", 500.0, "Expense")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BankBalanceLedgerEngine.requireValidBankDebitAccount("   ", 2500.0, "SIP")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BankBalanceLedgerEngine.requireValidBankDebitAccount("acc_hdfc", 0.0, "Expense")
        }
        assertThrows(IllegalArgumentException::class.java) {
            BankBalanceLedgerEngine.requireValidBankDebitAccount("acc_hdfc", -100.0, "SIP")
        }
        assertEquals(
            "acc_hdfc",
            BankBalanceLedgerEngine.requireValidBankDebitAccount("  acc_hdfc  ", 1200.0, "Expense")
        )
    }

    @Test
    fun sipAndBuyOutflows_requireMandatoryBankAccountAndDeductPrincipalPlusFees() {
        assertTrue(BankBalanceLedgerEngine.requiresMandatoryBankAccount(TransactionType.SIP_INSTALLMENT, 5000.0, 0.0))
        assertTrue(BankBalanceLedgerEngine.requiresMandatoryBankAccount(TransactionType.BUY, 10000.0, 25.0))
        assertTrue(BankBalanceLedgerEngine.requiresMandatoryBankAccount(TransactionType.FEE_TAX, 150.0, 0.0))
        assertFalse(BankBalanceLedgerEngine.requiresMandatoryBankAccount(TransactionType.DIVIDEND, 500.0, 0.0))
        assertFalse(BankBalanceLedgerEngine.requiresMandatoryBankAccount(TransactionType.VALUATION_UPDATE, 50000.0, 0.0))

        assertEquals(
            -5025.0,
            BankBalanceLedgerEngine.computeSipTransactionAccountDelta(TransactionType.SIP_INSTALLMENT, 5000.0, 25.0),
            0.001
        )
        assertEquals(
            -10100.0,
            BankBalanceLedgerEngine.computeSipTransactionAccountDelta(TransactionType.BUY, 10000.0, 100.0),
            0.001
        )
        assertEquals(
            14950.0,
            BankBalanceLedgerEngine.computeSipTransactionAccountDelta(TransactionType.SELL, 15000.0, 50.0),
            0.001
        )
        assertEquals(
            800.0,
            BankBalanceLedgerEngine.computeSipTransactionAccountDelta(TransactionType.DIVIDEND, 800.0, 0.0),
            0.001
        )
    }

    @Test
    fun computeExpenseEditDeltas_handlesSameAccountAndAccountSwitch() {
        val original = DailyExpense(
            id = "exp_1",
            userId = "u1",
            title = "Groceries",
            amount = 1000.0,
            category = ExpenseCategory.GROCERIES.name,
            paymentMethod = PaymentMethod.UPI.name,
            expenseDate = "2026-11-10",
            linkedAccountId = "acc_sbi",
            deductedFromAccount = true
        )

        // Increase on same account: additional -400 debit
        val updatedHigher = original.copy(amount = 1400.0)
        val sameAcctDeltas = BankBalanceLedgerEngine.computeExpenseEditDeltas(original, updatedHigher)
        assertEquals(1, sameAcctDeltas.size)
        assertEquals("acc_sbi", sameAcctDeltas[0].accountId)
        assertEquals(-400.0, sameAcctDeltas[0].delta, 0.001)

        // Switch from SBI to HDFC with new amount 1200: refund +1000 to SBI, debit -1200 from HDFC
        val switched = original.copy(amount = 1200.0, linkedAccountId = "acc_hdfc")
        val switchDeltas = BankBalanceLedgerEngine.computeExpenseEditDeltas(original, switched)
        assertEquals(2, switchDeltas.size)
        assertEquals("acc_sbi", switchDeltas[0].accountId)
        assertEquals(1000.0, switchDeltas[0].delta, 0.001)
        assertEquals("acc_hdfc", switchDeltas[1].accountId)
        assertEquals(-1200.0, switchDeltas[1].delta, 0.001)

        // Disabling deduction or clearing account must be rejected
        assertThrows(IllegalArgumentException::class.java) {
            BankBalanceLedgerEngine.computeExpenseEditDeltas(original, original.copy(deductedFromAccount = false))
        }
        assertThrows(IllegalArgumentException::class.java) {
            BankBalanceLedgerEngine.computeExpenseEditDeltas(original, original.copy(linkedAccountId = ""))
        }
    }

    @Test
    fun expenseAndSipDebits_reduceBankBalanceSnapshot_whileGrossSalaryRemainsCompletelyIsolated() {
        val hdfc = BankAccount(
            id = "acc_hdfc",
            userId = "u1",
            name = "HDFC Salary Bank",
            accountType = AccountType.BANK.name,
            bankName = "HDFC",
            balance = 45000.0
        )

        // Simulate debit preview of ₹3,000 expense + ₹5,000 SIP from Bank Balance
        val afterExpense = BankBalanceLedgerEngine.computeBankDebitPreview(hdfc, 3000.0)
        assertEquals(42000.0, afterExpense.balanceAfter, 0.001)
        assertFalse(afterExpense.wouldOverdraw)

        val updatedHdfc = hdfc.copy(balance = afterExpense.balanceAfter)
        val afterSip = BankBalanceLedgerEngine.computeBankDebitPreview(updatedHdfc, 5000.0)
        assertEquals(37000.0, afterSip.balanceAfter, 0.001)

        val stateDoc = BankBalanceStateDoc(
            userId = "u1",
            totalBankBalance = 37000.0,
            totalExpenseDebits = 3000.0,
            totalSipDebits = 5000.0,
            totalApprovedSalaryCredits = 45000.0,
            totalOtherBankDeposits = 0.0,
            lastActionType = BankLedgerActionType.SIP_DEBIT.name,
            lastActionNote = "SIP: Nifty 50 Index (-₹5,000)"
        )
        val bankSnapshot = BankBalanceLedgerEngine.buildBankBalanceSnapshot(
            accounts = listOf(hdfc.copy(balance = 37000.0)),
            stateDoc = stateDoc
        )
        assertEquals(LedgerDomain.BANK_BALANCE, bankSnapshot.domain)
        assertEquals(37000.0, bankSnapshot.liveTotalBankBalance, 0.001)
        assertEquals(3000.0, bankSnapshot.cumulativeExpenseDebits, 0.001)
        assertEquals(5000.0, bankSnapshot.cumulativeSipDebits, 0.001)

        // Gross Salary domain state is completely unaffected by expense/SIP debits
        val salaryConfig = SalaryAttendanceConfig(
            userId = "u1",
            salaryMode = SalaryMode.MONTHLY.name,
            monthlyBasicSalary = 50000.0,
            workingDaysPerMonth = 26L,
            overtimeHourlyRate = 0.0
        )
        val attendance = listOf(
            AttendanceRecord(
                id = "2026-11-02",
                userId = "u1",
                date = "2026-11-02",
                status = AttendanceStatus.PRESENT.name
            )
        )
        val grossBeforeApproval = BankBalanceLedgerEngine.buildGrossSalaryState(
            yearMonth = "2026-11",
            allIncomes = emptyList(),
            allAttendanceRecords = attendance,
            salaryConfig = salaryConfig
        )
        assertEquals(LedgerDomain.GROSS_SALARY, grossBeforeApproval.domain)
        assertTrue(grossBeforeApproval.salaryConfigured)
        assertEquals(50000.0, grossBeforeApproval.grossPayableSalary, 0.001)
        assertFalse(grossBeforeApproval.approvedToBank)
        assertEquals(50000.0, grossBeforeApproval.pendingApprovalAmount, 0.001)

        // Approving salary marks it credited to bank while keeping Gross Salary intact
        val approvedIncome = MonthlyIncome(
            id = MonthlyIncome.salaryApprovalDocId("2026-11"),
            userId = "u1",
            title = "November 2026 Salary (Approved)",
            amount = 50000.0,
            source = IncomeSource.SALARY_MANUAL.name,
            incomeDate = "2026-11-01",
            linkedAccountId = "acc_hdfc",
            creditedToAccount = true
        )
        val grossAfterApproval = BankBalanceLedgerEngine.buildGrossSalaryState(
            yearMonth = "2026-11",
            allIncomes = listOf(approvedIncome),
            allAttendanceRecords = attendance,
            salaryConfig = salaryConfig
        )
        assertTrue(grossAfterApproval.approvedToBank)
        assertEquals(50000.0, grossAfterApproval.grossPayableSalary, 0.001)
        assertEquals(50000.0, grossAfterApproval.approvedAmountInBank, 0.001)
        assertEquals(0.0, grossAfterApproval.pendingApprovalAmount, 0.001)
    }
}
