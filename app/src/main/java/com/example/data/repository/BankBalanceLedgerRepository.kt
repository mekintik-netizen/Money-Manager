package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.BankBalanceStateDoc
import com.example.data.model.BankLedgerActionType
import com.example.data.model.DailyExpense
import com.example.data.model.IncomeSource
import com.example.data.model.Investment
import com.example.data.model.InvestmentStatus
import com.example.data.model.MonthlyIncome
import com.example.data.model.PaymentMethod
import com.example.data.model.PrePlanExpense
import com.example.data.model.PrePlanPayment
import com.example.data.model.TransactionType
import com.example.domain.BankBalanceLedgerEngine
import com.example.domain.InrFormatter
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentReference
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Authoritative transactional Firestore ledger for the BANK_BALANCE domain.
 *
 * Guarantees:
 * 1. Every Daily Expense, SIP installment, Investment buy, and Fee/Tax outflow executes inside
 *    an atomic Firestore `runTransaction` that verifies the target `accounts/{accountId}` exists,
 *    reads its live server balance (no stale client-side overwrites), deducts the exact amount,
 *    and simultaneously updates `/users/{userId}/bank_balance_state/current`.
 * 2. Gross Salary data (`/users/{userId}/settings/attendance_salary` and `/users/{userId}/attendance/{date}`)
 *    is NEVER written or decremented by any expense or SIP operation.
 * 3. Salary enters the Bank Balance state ONLY via explicit `creditApprovedSalaryToBankBalance`
 *    (1st-of-month approval), and other income enters ONLY when credited to a Bank/Cash account.
 */
class BankBalanceLedgerRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    private fun userDoc(uid: String): DocumentReference = db.collection("users").document(uid)

    private fun bankStateRef(uid: String): DocumentReference =
        userDoc(uid)
            .collection(BankBalanceStateDoc.COLLECTION_NAME)
            .document(BankBalanceStateDoc.CURRENT_DOC_ID)

    fun observeBankBalanceState(userId: String): Flow<BankBalanceStateDoc?> {
        val path = "users/$userId/${BankBalanceStateDoc.COLLECTION_NAME}/${BankBalanceStateDoc.CURRENT_DOC_ID}"
        return bankStateRef(userId)
            .snapshots()
            .map { snap ->
                if (!snap.exists()) null
                else snap.toObject(BankBalanceStateDoc::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val toLog = fsError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(toLog, OperationType.GET, path)
                }
                throw error
            }
    }

    /**
     * Computes a fallback starting total from existing `accounts/{accountId}` docs ONLY when
     * `bank_balance_state/current` has not been created yet (migration-safe seed).
     */
    private suspend fun resolveInitialSeedBalanceIfNeeded(uid: String): Double {
        val stateSnap = bankStateRef(uid).get().await()
        if (stateSnap.exists()) {
            return stateSnap.getDouble("totalBankBalance") ?: 0.0
        }
        val accountsSnap = userDoc(uid).collection("accounts").get().await()
        return accountsSnap.documents.sumOf { it.getDouble("balance") ?: 0.0 }
    }

    /**
     * Writes `/users/{uid}/bank_balance_state/current` inside an active Firestore Transaction.
     * MUST be called AFTER all `tx.get(...)` reads have completed.
     * Matches `firestore.rules` 1:1 (exact 10 keys on create, exact 8 keys on update).
     */
    private fun writeBankBalanceStateInTx(
        tx: Transaction,
        uid: String,
        stateRef: DocumentReference,
        existingStateSnap: DocumentSnapshot,
        fallbackSeedTotal: Double,
        balanceDelta: Double,
        expenseDebitDelta: Double = 0.0,
        sipDebitDelta: Double = 0.0,
        salaryCreditDelta: Double = 0.0,
        otherDepositDelta: Double = 0.0,
        actionType: BankLedgerActionType,
        note: String
    ): Double {
        val cleanNote = note.trim().take(240)
        return if (existingStateSnap.exists()) {
            val nextTotal = BankBalanceLedgerEngine.clampBalance(
                (existingStateSnap.getDouble("totalBankBalance") ?: fallbackSeedTotal) + balanceDelta
            )
            val nextExpenseDebits = BankBalanceLedgerEngine.clampCounter(
                (existingStateSnap.getDouble("totalExpenseDebits") ?: 0.0) + expenseDebitDelta
            )
            val nextSipDebits = BankBalanceLedgerEngine.clampCounter(
                (existingStateSnap.getDouble("totalSipDebits") ?: 0.0) + sipDebitDelta
            )
            val nextSalaryCredits = BankBalanceLedgerEngine.clampCounter(
                (existingStateSnap.getDouble("totalApprovedSalaryCredits") ?: 0.0) + salaryCreditDelta
            )
            val nextOtherDeposits = BankBalanceLedgerEngine.clampCounter(
                (existingStateSnap.getDouble("totalOtherBankDeposits") ?: 0.0) + otherDepositDelta
            )

            tx.update(
                stateRef,
                mapOf(
                    "totalBankBalance" to nextTotal,
                    "totalExpenseDebits" to nextExpenseDebits,
                    "totalSipDebits" to nextSipDebits,
                    "totalApprovedSalaryCredits" to nextSalaryCredits,
                    "totalOtherBankDeposits" to nextOtherDeposits,
                    "lastActionType" to actionType.name,
                    "lastActionNote" to cleanNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            nextTotal
        } else {
            val nextTotal = BankBalanceLedgerEngine.clampBalance(fallbackSeedTotal + balanceDelta)
            tx.set(
                stateRef,
                mapOf(
                    "userId" to uid,
                    "totalBankBalance" to nextTotal,
                    "totalExpenseDebits" to BankBalanceLedgerEngine.clampCounter(expenseDebitDelta),
                    "totalSipDebits" to BankBalanceLedgerEngine.clampCounter(sipDebitDelta),
                    "totalApprovedSalaryCredits" to BankBalanceLedgerEngine.clampCounter(salaryCreditDelta),
                    "totalOtherBankDeposits" to BankBalanceLedgerEngine.clampCounter(otherDepositDelta),
                    "lastActionType" to actionType.name,
                    "lastActionNote" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            nextTotal
        }
    }

    // -------------------------------------------------------------------------
    // 1. DAILY EXPENSES -> MANDATORY ATOMIC DEDUCTION FROM BANK BALANCE STATE
    // -------------------------------------------------------------------------

    suspend fun deductExpenseFromBankBalance(
        userId: String,
        expense: DailyExpense
    ): Result<Double> {
        val path = "users/$userId/expenses"
        return try {
            val uid = requireUserId(userId)
            val title = expense.title.trim().take(120)
            require(title.isNotEmpty()) { "Expense title is required." }
            val dateStr = expense.expenseDate.trim().take(10)
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) { "Date must be YYYY-MM-DD." }

            val accountId = BankBalanceLedgerEngine.requireValidBankDebitAccount(
                accountId = expense.linkedAccountId,
                amount = expense.amount,
                actionLabel = "Expense"
            )
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val expRef = userDoc(uid).collection("expenses").document()
            val acctRef = userDoc(uid).collection("accounts").document(accountId)
            val stateRef = bankStateRef(uid)

            val updatedBankTotal = db.runTransaction { tx ->
                // All reads first
                val acctSnap = tx.get(acctRef)
                val stateSnap = tx.get(stateRef)
                if (!acctSnap.exists()) {
                    throw IllegalStateException("Selected Bank/Cash account does not exist.")
                }

                val currentAcctBal = acctSnap.getDouble("balance") ?: 0.0
                val nextAcctBal = BankBalanceLedgerEngine.clampBalance(currentAcctBal - expense.amount)

                // All writes after reads
                tx.set(
                    expRef,
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "amount" to expense.amount,
                        "category" to expense.categoryEnum.name,
                        "customCategory" to expense.customCategory.trim().take(60),
                        "paymentMethod" to expense.paymentMethodEnum.name,
                        "expenseDate" to dateStr,
                        "linkedAccountId" to accountId,
                        "deductedFromAccount" to true,
                        "notes" to expense.notes.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    acctRef,
                    mapOf(
                        "balance" to nextAcctBal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                writeBankBalanceStateInTx(
                    tx = tx,
                    uid = uid,
                    stateRef = stateRef,
                    existingStateSnap = stateSnap,
                    fallbackSeedTotal = fallbackSeed,
                    balanceDelta = -expense.amount,
                    expenseDebitDelta = expense.amount,
                    actionType = BankLedgerActionType.EXPENSE_DEBIT,
                    note = "Expense: $title (-${InrFormatter.format(expense.amount)})"
                )
            }.await()

            Result.success(updatedBankTotal)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reconcileExpenseUpdateOnBankBalance(
        userId: String,
        original: DailyExpense,
        updated: DailyExpense
    ): Result<Unit> {
        val path = "users/$userId/expenses/${original.id}"
        return try {
            val uid = requireUserId(userId)
            val title = updated.title.trim().take(120)
            require(title.isNotEmpty()) { "Expense title is required." }
            val dateStr = updated.expenseDate.trim().take(10)
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) { "Date must be YYYY-MM-DD." }

            val enforcedUpdated = updated.copy(deductedFromAccount = true)
            val newAccountId = BankBalanceLedgerEngine.requireValidBankDebitAccount(
                accountId = enforcedUpdated.linkedAccountId,
                amount = enforcedUpdated.amount,
                actionLabel = "Expense"
            )
            val deltas = BankBalanceLedgerEngine.computeExpenseEditDeltas(original, enforcedUpdated)
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)

            val expRef = userDoc(uid).collection("expenses").document(original.id)
            val stateRef = bankStateRef(uid)
            val targetRefs = deltas.map { it to userDoc(uid).collection("accounts").document(it.accountId) }

            db.runTransaction { tx ->
                // All reads first
                val stateSnap = tx.get(stateRef)
                val acctSnaps = targetRefs.map { (deltaSpec, ref) -> Triple(deltaSpec, ref, tx.get(ref)) }

                // Ensure the newly selected target account exists
                val targetAccountSnap = acctSnaps.firstOrNull { it.first.accountId == newAccountId }?.third
                if (targetAccountSnap != null && !targetAccountSnap.exists()) {
                    throw IllegalStateException("Selected Bank/Cash account does not exist.")
                }

                // All writes after reads
                tx.update(
                    expRef,
                    mapOf(
                        "title" to title,
                        "amount" to enforcedUpdated.amount,
                        "category" to enforcedUpdated.categoryEnum.name,
                        "customCategory" to enforcedUpdated.customCategory.trim().take(60),
                        "paymentMethod" to enforcedUpdated.paymentMethodEnum.name,
                        "expenseDate" to dateStr,
                        "linkedAccountId" to newAccountId,
                        "deductedFromAccount" to true,
                        "notes" to enforcedUpdated.notes.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                var netBankBalanceDelta = 0.0
                acctSnaps.forEach { (deltaSpec, ref, snap) ->
                    if (snap.exists()) {
                        val currentBal = snap.getDouble("balance") ?: 0.0
                        val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + deltaSpec.delta)
                        tx.update(
                            ref,
                            mapOf(
                                "balance" to nextBal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        netBankBalanceDelta += deltaSpec.delta
                    }
                }

                if (netBankBalanceDelta != 0.0) {
                    val action = if (netBankBalanceDelta > 0.0) {
                        BankLedgerActionType.EXPENSE_REFUND_CREDIT
                    } else {
                        BankLedgerActionType.EXPENSE_DEBIT
                    }
                    writeBankBalanceStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = netBankBalanceDelta,
                        expenseDebitDelta = -netBankBalanceDelta,
                        actionType = action,
                        note = "Updated expense: $title (${InrFormatter.formatSigned(netBankBalanceDelta)})"
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun refundDeletedExpenseToBankBalance(
        userId: String,
        expense: DailyExpense
    ): Result<Unit> {
        val path = "users/$userId/expenses/${expense.id}"
        return try {
            val uid = requireUserId(userId)
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val expRef = userDoc(uid).collection("expenses").document(expense.id)
            val stateRef = bankStateRef(uid)
            val acctId = expense.linkedAccountId.trim()
            val acctRef = if (expense.deductedFromAccount && acctId.isNotEmpty()) {
                userDoc(uid).collection("accounts").document(acctId)
            } else null

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }

                tx.delete(expRef)

                if (acctRef != null && acctSnap != null && acctSnap.exists()) {
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + expense.amount)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    writeBankBalanceStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = expense.amount,
                        expenseDebitDelta = -expense.amount,
                        actionType = BankLedgerActionType.EXPENSE_REFUND_CREDIT,
                        note = "Deleted expense refunded: ${expense.title} (+${InrFormatter.format(expense.amount)})"
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 2. SIP & INVESTMENT OUTFLOWS -> MANDATORY ATOMIC DEDUCTION FROM BANK STATE
    // -------------------------------------------------------------------------

    suspend fun deductInitialInvestmentFromBankBalance(
        userId: String,
        investment: Investment,
        deductFromAccount: BankAccount?
    ): Result<String> {
        val path = "users/$userId/investments"
        return try {
            val uid = requireUserId(userId)
            val cleanName = investment.name.trim().take(120)
            require(cleanName.isNotEmpty()) { "Investment name is required." }

            val startDate = investment.startDate.ifBlank { InrFormatter.todayIso() }.take(20)
            val priceDate = investment.priceUpdatedDate.ifBlank { InrFormatter.todayIso() }.take(20)
            val principal = investment.investedPrincipal.coerceAtLeast(0.0)
            val fees = (investment.feesAndTaxes + investment.additionalExpenses).coerceAtLeast(0.0)
            val totalDebit = principal + fees

            val txType = if (investment.monthlySipAmount > 0.0 && investment.category == "MUTUAL_FUND") {
                TransactionType.SIP_INSTALLMENT
            } else {
                TransactionType.BUY
            }

            val targetAccountId = if (totalDebit > 0.0) {
                BankBalanceLedgerEngine.requireValidBankDebitAccount(
                    accountId = deductFromAccount?.id ?: investment.linkedAccountId,
                    amount = totalDebit,
                    actionLabel = if (txType == TransactionType.SIP_INSTALLMENT) "SIP investment" else "Investment buy"
                )
            } else {
                (deductFromAccount?.id ?: investment.linkedAccountId).trim().take(128)
            }

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val invRef = userDoc(uid).collection("investments").document()
            val txRef = userDoc(uid).collection("transactions").document()
            val stateRef = bankStateRef(uid)
            val acctRef = if (totalDebit > 0.0) userDoc(uid).collection("accounts").document(targetAccountId) else null

            val invPayload = mapOf(
                "userId" to uid,
                "name" to cleanName,
                "category" to investment.categoryEnum.name,
                "subType" to investment.subType.trim().take(60),
                "customCategory" to investment.customCategory.trim().take(60),
                "symbol" to investment.symbol.trim().uppercase().take(30),
                "exchange" to investment.exchange.trim().take(20),
                "institution" to investment.institution.trim().take(80),
                "accountRef" to investment.accountRef.trim().take(60),
                "status" to investment.statusEnum.name,
                "priceSource" to investment.priceSourceEnum.name,
                "priceUpdatedDate" to priceDate,
                "investedPrincipal" to principal,
                "currentValue" to investment.currentValue.coerceAtLeast(0.0),
                "realizedProfit" to investment.realizedProfit,
                "incomeReceived" to investment.incomeReceived.coerceAtLeast(0.0),
                "feesAndTaxes" to investment.feesAndTaxes.coerceAtLeast(0.0),
                "unitsOrQuantity" to investment.unitsOrQuantity.coerceAtLeast(0.0),
                "avgBuyPrice" to investment.avgBuyPrice.coerceAtLeast(0.0),
                "currentUnitPrice" to investment.currentUnitPrice.coerceAtLeast(0.0),
                "monthlySipAmount" to investment.monthlySipAmount.coerceAtLeast(0.0),
                "expectedReturnRate" to investment.expectedReturnRate.coerceIn(-100.0, 200.0),
                "employerContribution" to investment.employerContribution.coerceAtLeast(0.0),
                "monthlyRentalIncome" to investment.monthlyRentalIncome.coerceAtLeast(0.0),
                "additionalExpenses" to investment.additionalExpenses.coerceAtLeast(0.0),
                "compounding" to investment.compoundingEnum.name,
                "startDate" to startDate,
                "maturityDate" to investment.maturityDate.trim().take(20),
                "linkedAccountId" to targetAccountId,
                "sipDayOfMonth" to investment.sipDayOfMonth.coerceIn(0L, 31L),
                "notes" to investment.notes.trim().take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            val txPayload = mapOf(
                "userId" to uid,
                "investmentId" to invRef.id,
                "investmentName" to cleanName,
                "category" to investment.categoryEnum.name,
                "txType" to txType.name,
                "amount" to principal,
                "units" to investment.unitsOrQuantity.coerceAtLeast(0.0),
                "unitPrice" to investment.avgBuyPrice.coerceAtLeast(0.0),
                "fees" to fees,
                "realizedGain" to 0.0,
                "txDate" to startDate,
                "accountId" to targetAccountId,
                "notes" to "Initial investment deducted from Bank Balance",
                "createdAt" to FieldValue.serverTimestamp()
            )

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }
                if (acctRef != null && (acctSnap == null || !acctSnap.exists())) {
                    throw IllegalStateException("Selected Bank/Cash account does not exist.")
                }

                tx.set(invRef, invPayload)
                if (principal > 0.0) {
                    tx.set(txRef, txPayload)
                }

                if (acctRef != null && acctSnap != null && totalDebit > 0.0) {
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal - totalDebit)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    writeBankBalanceStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = -totalDebit,
                        sipDebitDelta = totalDebit,
                        actionType = BankBalanceLedgerEngine.classifyInvestmentLedgerAction(txType),
                        note = "${txType.displayName}: $cleanName (-${InrFormatter.format(totalDebit)})"
                    )
                }
            }.await()

            Result.success(invRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun recordCashFlowWithBankBalance(
        userId: String,
        investment: Investment,
        txType: TransactionType,
        amount: Double,
        units: Double,
        unitPrice: Double,
        fees: Double,
        txDate: String,
        account: BankAccount?,
        notes: String
    ): Result<Unit> {
        val path = "users/$userId/investments/${investment.id}"
        return try {
            val uid = requireUserId(userId)
            val cleanAmt = amount.coerceAtLeast(0.0)
            val cleanUnits = units.coerceAtLeast(0.0)
            val cleanPrice = unitPrice.coerceAtLeast(0.0)
            val cleanFees = fees.coerceAtLeast(0.0)
            val cleanDate = txDate.ifBlank { InrFormatter.todayIso() }.take(20)

            val mustHaveBankAccount = BankBalanceLedgerEngine.requiresMandatoryBankAccount(
                txType = txType,
                amount = cleanAmt,
                fees = cleanFees
            )
            val resolvedAccountId = if (mustHaveBankAccount) {
                BankBalanceLedgerEngine.requireValidBankDebitAccount(
                    accountId = account?.id ?: investment.linkedAccountId,
                    amount = cleanAmt + cleanFees,
                    actionLabel = txType.displayName
                )
            } else {
                (account?.id ?: "").trim().take(128)
            }

            val accountDelta = BankBalanceLedgerEngine.computeSipTransactionAccountDelta(
                txType = txType,
                amount = cleanAmt,
                fees = cleanFees
            )

            var newPrincipal = investment.investedPrincipal
            var newCurrentValue = investment.currentValue
            var newRealized = investment.realizedProfit
            var newIncome = investment.incomeReceived
            var newFees = investment.feesAndTaxes + cleanFees
            var newUnits = investment.unitsOrQuantity
            var newAvgBuy = investment.avgBuyPrice
            var newUnitPrice = investment.currentUnitPrice
            var newStatus = investment.status
            var txRealizedGain = 0.0

            when (txType) {
                TransactionType.BUY, TransactionType.SIP_INSTALLMENT -> {
                    newPrincipal += cleanAmt
                    val addedUnits = if (cleanUnits > 0.0) cleanUnits else if (cleanPrice > 0.0) cleanAmt / cleanPrice else 0.0
                    newUnits += addedUnits
                    if (newUnits > 0.0) {
                        newAvgBuy = newPrincipal / newUnits
                    }
                    if (cleanPrice > 0.0) {
                        newUnitPrice = cleanPrice
                        newCurrentValue = if (newUnits > 0.0) newUnits * newUnitPrice else newCurrentValue + cleanAmt
                    } else {
                        newCurrentValue += cleanAmt
                    }
                }

                TransactionType.SELL -> {
                    val sellUnits = if (cleanUnits > 0.0) cleanUnits.coerceAtMost(newUnits) else 0.0
                    val costBasisSold = if (newUnits > 0.0 && sellUnits > 0.0) {
                        (sellUnits / newUnits) * newPrincipal
                    } else {
                        cleanAmt.coerceAtMost(newPrincipal)
                    }
                    txRealizedGain = (cleanAmt - cleanFees) - costBasisSold
                    newRealized += txRealizedGain
                    newPrincipal = (newPrincipal - costBasisSold).coerceAtLeast(0.0)
                    newUnits = (newUnits - sellUnits).coerceAtLeast(0.0)
                    if (cleanPrice > 0.0) newUnitPrice = cleanPrice
                    newCurrentValue = if (newUnits > 0.0 && newUnitPrice > 0.0) {
                        newUnits * newUnitPrice
                    } else {
                        (newCurrentValue - cleanAmt).coerceAtLeast(0.0)
                    }
                    if (newPrincipal <= 0.01 && newUnits <= 0.0001) {
                        newStatus = InvestmentStatus.SOLD.name
                        newCurrentValue = 0.0
                    }
                }

                TransactionType.DIVIDEND, TransactionType.INTEREST,
                TransactionType.COUPON, TransactionType.RENTAL -> {
                    newIncome += cleanAmt
                }

                TransactionType.FEE_TAX -> {
                    newFees += cleanAmt
                }

                else -> Unit
            }

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val invRef = userDoc(uid).collection("investments").document(investment.id)
            val txRef = userDoc(uid).collection("transactions").document()
            val stateRef = bankStateRef(uid)
            val acctRef = if (resolvedAccountId.isNotEmpty() && accountDelta != 0.0) {
                userDoc(uid).collection("accounts").document(resolvedAccountId)
            } else null

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }
                if (mustHaveBankAccount && (acctSnap == null || !acctSnap.exists())) {
                    throw IllegalStateException("Selected Bank/Cash account was not found for ${txType.displayName}.")
                }

                tx.update(
                    invRef,
                    mapOf(
                        "investedPrincipal" to newPrincipal.coerceAtLeast(0.0),
                        "currentValue" to newCurrentValue.coerceAtLeast(0.0),
                        "realizedProfit" to newRealized,
                        "incomeReceived" to newIncome.coerceAtLeast(0.0),
                        "feesAndTaxes" to newFees.coerceAtLeast(0.0),
                        "unitsOrQuantity" to newUnits.coerceAtLeast(0.0),
                        "avgBuyPrice" to newAvgBuy.coerceAtLeast(0.0),
                        "currentUnitPrice" to newUnitPrice.coerceAtLeast(0.0),
                        "employerContribution" to investment.employerContribution.coerceAtLeast(0.0),
                        "status" to newStatus,
                        "priceUpdatedDate" to cleanDate,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.set(
                    txRef,
                    mapOf(
                        "userId" to uid,
                        "investmentId" to investment.id,
                        "investmentName" to investment.name.take(120),
                        "category" to investment.categoryEnum.name,
                        "txType" to txType.name,
                        "amount" to cleanAmt,
                        "units" to cleanUnits,
                        "unitPrice" to cleanPrice,
                        "fees" to cleanFees,
                        "realizedGain" to txRealizedGain,
                        "txDate" to cleanDate,
                        "accountId" to resolvedAccountId,
                        "notes" to notes.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp()
                    )
                )

                if (acctRef != null && acctSnap != null && acctSnap.exists() && accountDelta != 0.0) {
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + accountDelta)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val sipDebitInc = if (accountDelta < 0.0) -accountDelta else 0.0
                    val otherCreditInc = if (accountDelta > 0.0) accountDelta else 0.0
                    writeBankBalanceStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = accountDelta,
                        sipDebitDelta = sipDebitInc,
                        otherDepositDelta = otherCreditInc,
                        actionType = BankBalanceLedgerEngine.classifyInvestmentLedgerAction(txType),
                        note = "${txType.displayName}: ${investment.name} (${InrFormatter.formatSigned(accountDelta)})"
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 3. BANK CREDITS (APPROVED SALARY & BANK DEPOSITS) -> ATOMIC BANK STATE
    // -------------------------------------------------------------------------

    suspend fun creditApprovedSalaryToBankBalance(
        userId: String,
        yearMonth: String,
        monthLabel: String,
        amount: Double,
        accountId: String,
        notes: String = ""
    ): Result<Unit> {
        val docId = MonthlyIncome.salaryApprovalDocId(yearMonth)
        val path = "users/$userId/incomes/$docId"
        return try {
            val uid = requireUserId(userId)
            val cleanYm = yearMonth.trim()
            require(Regex("^[0-9]{4}-[0-9]{2}$").matches(cleanYm)) { "Invalid salary month." }
            val cleanAccountId = BankBalanceLedgerEngine.requireValidBankDebitAccount(
                accountId = accountId,
                amount = amount,
                actionLabel = "Salary approval"
            )

            val today = InrFormatter.todayIso()
            val dateStr = if (today.startsWith(cleanYm)) today else "$cleanYm-01"
            val finalNotes = notes.trim().ifBlank { "1st-of-month approved salary credited to Bank" }.take(300)
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)

            val incRef = userDoc(uid).collection("incomes").document(docId)
            val acctRef = userDoc(uid).collection("accounts").document(cleanAccountId)
            val stateRef = bankStateRef(uid)
            val unsettledAdvanceRefs = userDoc(uid).collection("salary_advances")
                .whereEqualTo("salaryYearMonth", cleanYm)
                .get()
                .await()
                .documents
                .filter { (it.getString("settledInSalaryDocId") ?: "").isBlank() }
                .map { it.reference }

            db.runTransaction { tx ->
                val incSnap = tx.get(incRef)
                val acctSnap = tx.get(acctRef)
                val stateSnap = tx.get(stateRef)

                if (incSnap.exists()) {
                    throw IllegalStateException(
                        "Salary for $monthLabel is already approved and added to your Bank balance."
                    )
                }
                if (!acctSnap.exists()) {
                    throw IllegalStateException("Selected bank account was not found.")
                }

                val currentBal = acctSnap.getDouble("balance") ?: 0.0
                val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + amount)

                tx.set(
                    incRef,
                    mapOf(
                        "userId" to uid,
                        "title" to "$monthLabel Salary (Approved)".take(120),
                        "amount" to amount,
                        "source" to IncomeSource.SALARY_MANUAL.name,
                        "customSource" to "",
                        "incomeDate" to dateStr,
                        "linkedAccountId" to cleanAccountId,
                        "creditedToAccount" to true,
                        "notes" to finalNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                tx.update(
                    acctRef,
                    mapOf(
                        "balance" to nextBal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                unsettledAdvanceRefs.forEach { advRef ->
                    tx.update(
                        advRef,
                        mapOf(
                            "settledInSalaryDocId" to docId,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
                writeBankBalanceStateInTx(
                    tx = tx,
                    uid = uid,
                    stateRef = stateRef,
                    existingStateSnap = stateSnap,
                    fallbackSeedTotal = fallbackSeed,
                    balanceDelta = amount,
                    salaryCreditDelta = amount,
                    actionType = BankLedgerActionType.SALARY_APPROVAL_CREDIT,
                    note = "Approved $monthLabel net salary (+${InrFormatter.format(amount)})"
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun creditOtherIncomeToBankBalance(
        userId: String,
        income: MonthlyIncome
    ): Result<Unit> {
        val path = "users/$userId/incomes"
        return try {
            val uid = requireUserId(userId)
            val title = income.title.trim().take(120)
            require(title.isNotEmpty()) { "Income title is required." }
            require(income.amount > 0.0 && income.amount <= 1e11) { "Amount must be greater than ₹0." }
            val dateStr = income.incomeDate.trim().take(10)
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) { "Date must be YYYY-MM-DD." }

            val accountId = income.linkedAccountId.trim().take(128)
            val shouldCredit = income.creditedToAccount && accountId.isNotEmpty()
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)

            val incRef = userDoc(uid).collection("incomes").document()
            val acctRef = if (shouldCredit) userDoc(uid).collection("accounts").document(accountId) else null
            val stateRef = bankStateRef(uid)

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }
                if (acctRef != null && (acctSnap == null || !acctSnap.exists())) {
                    throw IllegalStateException("Selected Bank/Cash account was not found.")
                }

                tx.set(
                    incRef,
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "amount" to income.amount,
                        "source" to income.sourceEnum.name,
                        "customSource" to income.customSource.trim().take(60),
                        "incomeDate" to dateStr,
                        "linkedAccountId" to if (shouldCredit) accountId else "",
                        "creditedToAccount" to shouldCredit,
                        "notes" to income.notes.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (acctRef != null && acctSnap != null) {
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + income.amount)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    writeBankBalanceStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = income.amount,
                        otherDepositDelta = income.amount,
                        actionType = BankLedgerActionType.BANK_DEPOSIT_CREDIT,
                        note = "Bank deposit: $title (+${InrFormatter.format(income.amount)})"
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun reconcileIncomeUpdateOnBankBalance(
        userId: String,
        original: MonthlyIncome,
        updated: MonthlyIncome
    ): Result<Unit> {
        val path = "users/$userId/incomes/${original.id}"
        return try {
            val uid = requireUserId(userId)
            val title = updated.title.trim().take(120)
            require(title.isNotEmpty()) { "Income title is required." }
            require(updated.amount > 0.0 && updated.amount <= 1e11) { "Amount must be greater than ₹0." }
            val dateStr = updated.incomeDate.trim().take(10)
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) { "Date must be YYYY-MM-DD." }

            val newAccountId = updated.linkedAccountId.trim().take(128)
            val newCredited = updated.creditedToAccount && newAccountId.isNotEmpty()
            val deltas = BankBalanceLedgerEngine.computeIncomeEditDeltas(original, updated)
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)

            val incRef = userDoc(uid).collection("incomes").document(original.id)
            val stateRef = bankStateRef(uid)
            val targetRefs = deltas.map { it to userDoc(uid).collection("accounts").document(it.accountId) }

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnaps = targetRefs.map { (deltaSpec, ref) -> Triple(deltaSpec, ref, tx.get(ref)) }

                tx.update(
                    incRef,
                    mapOf(
                        "title" to title,
                        "amount" to updated.amount,
                        "source" to updated.sourceEnum.name,
                        "customSource" to updated.customSource.trim().take(60),
                        "incomeDate" to dateStr,
                        "linkedAccountId" to if (newCredited) newAccountId else "",
                        "creditedToAccount" to newCredited,
                        "notes" to updated.notes.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                var netDelta = 0.0
                acctSnaps.forEach { (deltaSpec, ref, snap) ->
                    if (snap.exists()) {
                        val currentBal = snap.getDouble("balance") ?: 0.0
                        val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + deltaSpec.delta)
                        tx.update(
                            ref,
                            mapOf(
                                "balance" to nextBal,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                        netDelta += deltaSpec.delta
                    }
                }

                if (netDelta != 0.0) {
                    val isSalaryDoc = original.isApprovedSalaryDoc()
                    writeBankBalanceStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = netDelta,
                        salaryCreditDelta = if (isSalaryDoc) netDelta else 0.0,
                        otherDepositDelta = if (!isSalaryDoc) netDelta else 0.0,
                        actionType = if (isSalaryDoc) {
                            BankLedgerActionType.SALARY_APPROVAL_CREDIT
                        } else {
                            BankLedgerActionType.BANK_DEPOSIT_CREDIT
                        },
                        note = "Updated deposit: $title (${InrFormatter.formatSigned(netDelta)})"
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun reverseDeletedIncomeOnBankBalance(
        userId: String,
        income: MonthlyIncome
    ): Result<Unit> {
        val path = "users/$userId/incomes/${income.id}"
        return try {
            val uid = requireUserId(userId)
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val incRef = userDoc(uid).collection("incomes").document(income.id)
            val stateRef = bankStateRef(uid)
            val acctId = income.linkedAccountId.trim()
            val acctRef = if (income.creditedToAccount && acctId.isNotEmpty()) {
                userDoc(uid).collection("accounts").document(acctId)
            } else null

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }

                tx.delete(incRef)

                if (acctRef != null && acctSnap != null && acctSnap.exists()) {
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal - income.amount)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    val isSalaryDoc = income.isApprovedSalaryDoc()
                    writeBankBalanceStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = -income.amount,
                        salaryCreditDelta = if (isSalaryDoc) -income.amount else 0.0,
                        otherDepositDelta = if (!isSalaryDoc) -income.amount else 0.0,
                        actionType = BankLedgerActionType.ACCOUNT_BALANCE_SET,
                        note = "Reversed deleted deposit: ${income.title} (-${InrFormatter.format(income.amount)})"
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 4. BANK ACCOUNT CRUD -> SYNCHRONIZED ATOMICALLY WITH BANK BALANCE STATE
    // -------------------------------------------------------------------------

    suspend fun addBankAccountWithStateSync(
        userId: String,
        name: String,
        accountType: AccountType,
        bankName: String,
        balance: Double
    ): Result<Unit> {
        val path = "users/$userId/accounts"
        return try {
            val uid = requireUserId(userId)
            val trimmedName = name.trim().take(80)
            require(trimmedName.isNotEmpty()) { "Account name cannot be empty." }
            val clampedBalance = BankBalanceLedgerEngine.clampBalance(balance)
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)

            val docRef = userDoc(uid).collection("accounts").document()
            val stateRef = bankStateRef(uid)

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                tx.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "name" to trimmedName,
                        "accountType" to accountType.name,
                        "bankName" to bankName.trim().take(80),
                        "balance" to clampedBalance,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                writeBankBalanceStateInTx(
                    tx = tx,
                    uid = uid,
                    stateRef = stateRef,
                    existingStateSnap = stateSnap,
                    fallbackSeedTotal = fallbackSeed,
                    balanceDelta = clampedBalance,
                    actionType = BankLedgerActionType.ACCOUNT_BALANCE_SET,
                    note = "Added account $trimmedName (${InrFormatter.format(clampedBalance)})"
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateAccountBalanceWithStateSync(
        userId: String,
        accountId: String,
        newBalance: Double
    ): Result<Unit> {
        val path = "users/$userId/accounts/$accountId"
        return try {
            val uid = requireUserId(userId)
            require(accountId.isNotBlank()) { "Account ID is required." }
            val clampedNew = BankBalanceLedgerEngine.clampBalance(newBalance)
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)

            val acctRef = userDoc(uid).collection("accounts").document(accountId)
            val stateRef = bankStateRef(uid)

            db.runTransaction { tx ->
                val acctSnap = tx.get(acctRef)
                val stateSnap = tx.get(stateRef)
                if (!acctSnap.exists()) {
                    throw IllegalStateException("Account was not found.")
                }

                val oldBal = acctSnap.getDouble("balance") ?: 0.0
                val acctName = acctSnap.getString("name") ?: "Account"
                val delta = clampedNew - oldBal

                tx.update(
                    acctRef,
                    mapOf(
                        "balance" to clampedNew,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                writeBankBalanceStateInTx(
                    tx = tx,
                    uid = uid,
                    stateRef = stateRef,
                    existingStateSnap = stateSnap,
                    fallbackSeedTotal = fallbackSeed,
                    balanceDelta = delta,
                    actionType = BankLedgerActionType.ACCOUNT_BALANCE_SET,
                    note = "Updated $acctName balance to ${InrFormatter.format(clampedNew)}"
                )
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAccountWithStateSync(
        userId: String,
        accountId: String
    ): Result<Unit> {
        val path = "users/$userId/accounts/$accountId"
        return try {
            val uid = requireUserId(userId)
            require(accountId.isNotBlank()) { "Account ID is required." }
            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)

            val acctRef = userDoc(uid).collection("accounts").document(accountId)
            val stateRef = bankStateRef(uid)

            db.runTransaction { tx ->
                val acctSnap = tx.get(acctRef)
                val stateSnap = tx.get(stateRef)

                val oldBal = acctSnap.getDouble("balance") ?: 0.0
                val acctName = acctSnap.getString("name") ?: "Account"
                tx.delete(acctRef)

                if (acctSnap.exists()) {
                    writeBankBalanceStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = -oldBal,
                        actionType = BankLedgerActionType.ACCOUNT_BALANCE_SET,
                        note = "Removed account $acctName (${InrFormatter.formatSigned(-oldBal)})"
                    )
                }
            }.await()

            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Atomically marks a Pre-Plan fixed item as Paid for [yearMonth], creates a linked Daily Expense,
     * deducts [actualAmount] from the chosen Bank/Cash account, and updates `bank_balance_state/current`.
     */
    suspend fun recordPrePlanPaidWithBankDeduction(
        userId: String,
        item: PrePlanExpense,
        yearMonth: String,
        actualAmount: Double,
        paidDate: String,
        accountId: String,
        paymentMethod: PaymentMethod,
        notes: String
    ): Result<String> {
        val paymentDocId = PrePlanPayment.docIdFor(yearMonth, item.id)
        val path = "users/$userId/preplan_payments/$paymentDocId"
        return try {
            val uid = requireUserId(userId)
            require(item.id.isNotBlank()) { "Pre-Plan item ID is required." }
            require(Regex("^[0-9]{4}-[0-9]{2}$").matches(yearMonth)) { "Month must be YYYY-MM." }
            val cleanDate = paidDate.trim().take(10)
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(cleanDate)) { "Date must be YYYY-MM-DD." }
            val validAcctId = BankBalanceLedgerEngine.requireValidBankDebitAccount(
                accountId = accountId,
                amount = actualAmount,
                actionLabel = "Pre-Plan Payment"
            )
            require(actualAmount <= 1e11) { "Amount exceeds maximum allowed limit." }

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val expRef = userDoc(uid).collection("expenses").document()
            val paymentRef = userDoc(uid).collection("preplan_payments").document(paymentDocId)
            val acctRef = userDoc(uid).collection("accounts").document(validAcctId)
            val stateRef = bankStateRef(uid)

            val cleanTitle = item.title.trim().take(120)
            val cleanNotes = notes.trim().take(300)

            db.runTransaction { tx ->
                // All reads first
                val acctSnap = tx.get(acctRef)
                val stateSnap = tx.get(stateRef)
                val existingPaymentSnap = tx.get(paymentRef)
                if (!acctSnap.exists()) {
                    throw IllegalStateException("Selected Bank/Cash account does not exist.")
                }

                val currentAcctBal = acctSnap.getDouble("balance") ?: 0.0
                val nextAcctBal = BankBalanceLedgerEngine.clampBalance(currentAcctBal - actualAmount)

                // 1. Log Daily Expense (deducted from linked Bank account)
                tx.set(
                    expRef,
                    mapOf(
                        "userId" to uid,
                        "title" to cleanTitle,
                        "amount" to actualAmount,
                        "category" to item.categoryEnum.name,
                        "customCategory" to "",
                        "paymentMethod" to paymentMethod.name,
                        "expenseDate" to cleanDate,
                        "linkedAccountId" to validAcctId,
                        "deductedFromAccount" to true,
                        "notes" to cleanNotes.ifBlank { "Pre-Plan paid ($yearMonth)" }.take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // 2. Deduct from Bank/Cash account
                tx.update(
                    acctRef,
                    mapOf(
                        "balance" to nextAcctBal,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // 3. Update Bank Balance state
                val acctName = acctSnap.getString("name") ?: "Account"
                writeBankBalanceStateInTx(
                    tx = tx,
                    uid = uid,
                    stateRef = stateRef,
                    existingStateSnap = stateSnap,
                    fallbackSeedTotal = fallbackSeed,
                    balanceDelta = -actualAmount,
                    expenseDebitDelta = actualAmount,
                    actionType = BankLedgerActionType.EXPENSE_DEBIT,
                    note = "Pre-Plan paid: $cleanTitle (${InrFormatter.format(actualAmount)}) from $acctName"
                )

                // 4. Write or update per-month PrePlanPayment record with linkedExpenseId
                if (existingPaymentSnap.exists()) {
                    tx.update(
                        paymentRef,
                        mapOf(
                            "paid" to true,
                            "actualAmount" to actualAmount,
                            "paidDate" to cleanDate,
                            "linkedExpenseId" to expRef.id,
                            "linkedAccountId" to validAcctId,
                            "notes" to cleanNotes,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.set(
                        paymentRef,
                        mapOf(
                            "userId" to uid,
                            "prePlanItemId" to item.id,
                            "yearMonth" to yearMonth,
                            "paid" to true,
                            "actualAmount" to actualAmount,
                            "paidDate" to cleanDate,
                            "linkedExpenseId" to expRef.id,
                            "linkedAccountId" to validAcctId,
                            "notes" to cleanNotes,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }
            }.await()

            Result.success(expRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
