package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AccountType
import com.example.data.model.BankAccount
import com.example.data.model.BankBalanceStateDoc
import com.example.data.model.Investment
import com.example.data.model.InvestmentGoal
import com.example.data.model.InvestmentReminder
import com.example.data.model.InvestmentStatus
import com.example.data.model.InvestmentTransaction
import com.example.data.model.PriceSource
import com.example.data.model.TransactionType
import com.example.domain.InrFormatter
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PortfolioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
    private val ledgerRepository: BankBalanceLedgerRepository = BankBalanceLedgerRepository(db, auth)
) {
    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeAccounts(userId: String): Flow<List<BankAccount>> {
        val path = "users/$userId/accounts"
        return userDoc(userId).collection("accounts")
            .snapshots()
            .map { snap ->
                snap.toObjects(BankAccount::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeBankBalanceState(userId: String): Flow<BankBalanceStateDoc?> =
        ledgerRepository.observeBankBalanceState(userId)

    fun observeInvestments(userId: String): Flow<List<Investment>> {
        val path = "users/$userId/investments"
        return userDoc(userId).collection("investments")
            .snapshots()
            .map { snap ->
                snap.toObjects(Investment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedByDescending { it.currentValue }
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeTransactions(userId: String): Flow<List<InvestmentTransaction>> {
        val path = "users/$userId/transactions"
        return userDoc(userId).collection("transactions")
            .orderBy("txDate", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(InvestmentTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeReminders(userId: String): Flow<List<InvestmentReminder>> {
        val path = "users/$userId/reminders"
        return userDoc(userId).collection("reminders")
            .snapshots()
            .map { snap ->
                snap.toObjects(InvestmentReminder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareBy<InvestmentReminder> { it.completed }.thenBy { it.dueDate })
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeGoals(userId: String): Flow<List<InvestmentGoal>> {
        val path = "users/$userId/goals"
        return userDoc(userId).collection("goals")
            .snapshots()
            .map { snap ->
                snap.toObjects(InvestmentGoal::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.targetYear }
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    private fun logStreamErrorIfSignedIn(uid: String, error: Throwable, path: String) {
        val fsError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (fsError == null && error is CancellationException) return
        val toLog = fsError ?: (error as? Exception)
        if (toLog != null && auth.currentUser?.uid == uid) {
            handleFirestoreError(toLog, OperationType.LIST, path)
        }
    }

    // --- ACCOUNTS (Synchronized atomically with Bank Balance state) ---
    suspend fun addAccount(
        userId: String,
        name: String,
        accountType: AccountType,
        bankName: String,
        balance: Double
    ): Result<Unit> = ledgerRepository.addBankAccountWithStateSync(
        userId = userId,
        name = name,
        accountType = accountType,
        bankName = bankName,
        balance = balance
    )

    suspend fun updateAccountBalance(userId: String, accountId: String, newBalance: Double): Result<Unit> =
        ledgerRepository.updateAccountBalanceWithStateSync(
            userId = userId,
            accountId = accountId,
            newBalance = newBalance
        )

    suspend fun deleteAccount(userId: String, accountId: String): Result<Unit> =
        ledgerRepository.deleteAccountWithStateSync(userId = userId, accountId = accountId)

    // --- INVESTMENTS (Atomic Transaction with Mandatory Bank Balance Deduction) ---
    suspend fun addInvestment(
        userId: String,
        investment: Investment,
        deductFromAccount: BankAccount?
    ): Result<String> = ledgerRepository.deductInitialInvestmentFromBankBalance(
        userId = userId,
        investment = investment,
        deductFromAccount = deductFromAccount
    )

    // Action: Update Current Price / NAV / Market Valuation with transparent source & audit log
    suspend fun updateValuation(
        userId: String,
        investment: Investment,
        newUnitPrice: Double,
        newTotalValue: Double,
        priceSource: PriceSource,
        valuationDate: String
    ): Result<Unit> {
        val path = "users/$userId/investments/${investment.id}"
        return try {
            val uid = requireUserId(userId)
            val invRef = userDoc(uid).collection("investments").document(investment.id)
            val txRef = userDoc(uid).collection("transactions").document()
            val cleanDate = valuationDate.ifBlank { InrFormatter.todayIso() }.take(20)

            val batch = db.batch()
            batch.update(
                invRef,
                mapOf(
                    "currentUnitPrice" to newUnitPrice.coerceAtLeast(0.0),
                    "currentValue" to newTotalValue.coerceAtLeast(0.0),
                    "priceSource" to priceSource.name,
                    "priceUpdatedDate" to cleanDate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "investmentId" to investment.id,
                    "investmentName" to investment.name.take(120),
                    "category" to investment.categoryEnum.name,
                    "txType" to TransactionType.VALUATION_UPDATE.name,
                    "amount" to newTotalValue.coerceAtLeast(0.0),
                    "units" to investment.unitsOrQuantity.coerceAtLeast(0.0),
                    "unitPrice" to newUnitPrice.coerceAtLeast(0.0),
                    "fees" to 0.0,
                    "realizedGain" to 0.0,
                    "txDate" to cleanDate,
                    "accountId" to "",
                    "notes" to "Updated valuation (${priceSource.displayName}) from ${InrFormatter.format(investment.currentValue)} to ${InrFormatter.format(newTotalValue)}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Action: Change SIP / Holding Status (Active / Paused / Stopped / Matured)
    suspend fun updateInvestmentStatus(
        userId: String,
        investment: Investment,
        newStatus: InvestmentStatus
    ): Result<Unit> {
        val path = "users/$userId/investments/${investment.id}"
        return try {
            val uid = requireUserId(userId)
            val invRef = userDoc(uid).collection("investments").document(investment.id)
            val txRef = userDoc(uid).collection("transactions").document()
            val today = InrFormatter.todayIso()

            val batch = db.batch()
            batch.update(
                invRef,
                mapOf(
                    "status" to newStatus.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "investmentId" to investment.id,
                    "investmentName" to investment.name.take(120),
                    "category" to investment.categoryEnum.name,
                    "txType" to TransactionType.STATUS_CHANGE.name,
                    "amount" to 0.0,
                    "units" to 0.0,
                    "unitPrice" to 0.0,
                    "fees" to 0.0,
                    "realizedGain" to 0.0,
                    "txDate" to today,
                    "accountId" to "",
                    "notes" to "Status changed from ${investment.statusEnum.displayName} to ${newStatus.displayName}",
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    // Action: Record Buy / SIP Installment / Sell / Dividend / Interest / Coupon / Rental / Fee-Tax
    // Runs atomically via Firestore Transaction against Bank Balance state (no stale overwrites)
    suspend fun recordCashFlowTransaction(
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
    ): Result<Unit> = ledgerRepository.recordCashFlowWithBankBalance(
        userId = userId,
        investment = investment,
        txType = txType,
        amount = amount,
        units = units,
        unitPrice = unitPrice,
        fees = fees,
        txDate = txDate,
        account = account,
        notes = notes
    )

    // Action: Manual Correction / Full Edit with Audit Log
    suspend fun updateInvestmentManualCorrection(
        userId: String,
        updated: Investment,
        correctionReason: String
    ): Result<Unit> {
        val path = "users/$userId/investments/${updated.id}"
        return try {
            val uid = requireUserId(userId)
            require(updated.id.isNotBlank())
            val invRef = userDoc(uid).collection("investments").document(updated.id)
            val txRef = userDoc(uid).collection("transactions").document()
            val today = InrFormatter.todayIso()

            val batch = db.batch()
            batch.update(
                invRef,
                mapOf(
                    "name" to updated.name.trim().take(120),
                    "category" to updated.categoryEnum.name,
                    "subType" to updated.subType.trim().take(60),
                    "customCategory" to updated.customCategory.trim().take(60),
                    "symbol" to updated.symbol.trim().uppercase().take(30),
                    "exchange" to updated.exchange.trim().take(20),
                    "institution" to updated.institution.trim().take(80),
                    "accountRef" to updated.accountRef.trim().take(60),
                    "status" to updated.statusEnum.name,
                    "priceSource" to updated.priceSourceEnum.name,
                    "priceUpdatedDate" to updated.priceUpdatedDate.ifBlank { today }.take(20),
                    "investedPrincipal" to updated.investedPrincipal.coerceAtLeast(0.0),
                    "currentValue" to updated.currentValue.coerceAtLeast(0.0),
                    "realizedProfit" to updated.realizedProfit,
                    "incomeReceived" to updated.incomeReceived.coerceAtLeast(0.0),
                    "feesAndTaxes" to updated.feesAndTaxes.coerceAtLeast(0.0),
                    "unitsOrQuantity" to updated.unitsOrQuantity.coerceAtLeast(0.0),
                    "avgBuyPrice" to updated.avgBuyPrice.coerceAtLeast(0.0),
                    "currentUnitPrice" to updated.currentUnitPrice.coerceAtLeast(0.0),
                    "monthlySipAmount" to updated.monthlySipAmount.coerceAtLeast(0.0),
                    "expectedReturnRate" to updated.expectedReturnRate.coerceIn(-100.0, 200.0),
                    "employerContribution" to updated.employerContribution.coerceAtLeast(0.0),
                    "monthlyRentalIncome" to updated.monthlyRentalIncome.coerceAtLeast(0.0),
                    "additionalExpenses" to updated.additionalExpenses.coerceAtLeast(0.0),
                    "compounding" to updated.compoundingEnum.name,
                    "startDate" to updated.startDate.ifBlank { today }.take(20),
                    "maturityDate" to updated.maturityDate.trim().take(20),
                    "linkedAccountId" to updated.linkedAccountId.take(128),
                    "sipDayOfMonth" to updated.sipDayOfMonth.coerceIn(0L, 31L),
                    "notes" to updated.notes.trim().take(500),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                txRef,
                mapOf(
                    "userId" to uid,
                    "investmentId" to updated.id,
                    "investmentName" to updated.name.trim().take(120),
                    "category" to updated.categoryEnum.name,
                    "txType" to TransactionType.CORRECTION.name,
                    "amount" to updated.currentValue.coerceAtLeast(0.0),
                    "units" to updated.unitsOrQuantity.coerceAtLeast(0.0),
                    "unitPrice" to updated.currentUnitPrice.coerceAtLeast(0.0),
                    "fees" to 0.0,
                    "realizedGain" to 0.0,
                    "txDate" to today,
                    "accountId" to "",
                    "notes" to correctionReason.ifBlank { "Manual record correction" }.take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteInvestment(userId: String, investmentId: String): Result<Unit> {
        val path = "users/$userId/investments/$investmentId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("investments").document(investmentId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- REMINDERS ---
    suspend fun addReminder(userId: String, reminder: InvestmentReminder): Result<Unit> {
        val path = "users/$userId/reminders"
        return try {
            val uid = requireUserId(userId)
            val title = reminder.title.trim().take(120)
            require(title.isNotEmpty()) { "Reminder title is required." }
            val docRef = userDoc(uid).collection("reminders").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "investmentId" to reminder.investmentId.take(128),
                    "title" to title,
                    "reminderType" to reminder.reminderTypeEnum.name,
                    "dueDate" to reminder.dueDate.ifBlank { InrFormatter.todayIso() }.take(20),
                    "amount" to reminder.amount.coerceAtLeast(0.0),
                    "recurringMonthly" to reminder.recurringMonthly,
                    "completed" to false,
                    "notes" to reminder.notes.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun toggleReminderCompleted(userId: String, reminder: InvestmentReminder): Result<Unit> {
        val path = "users/$userId/reminders/${reminder.id}"
        return try {
            val uid = requireUserId(userId)
            val nextCompleted = !reminder.completed
            val nextDueDate = if (nextCompleted && reminder.recurringMonthly) {
                com.example.domain.RecurringAlertScheduler.nextRecurringDueDate(reminder.dueDate)
            } else {
                reminder.dueDate
            }
            userDoc(uid).collection("reminders").document(reminder.id).update(
                mapOf(
                    "completed" to if (reminder.recurringMonthly) false else nextCompleted,
                    "dueDate" to nextDueDate,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteReminder(userId: String, reminderId: String): Result<Unit> {
        val path = "users/$userId/reminders/$reminderId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("reminders").document(reminderId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // --- GOALS ---
    suspend fun addGoal(userId: String, goal: InvestmentGoal): Result<Unit> {
        val path = "users/$userId/goals"
        return try {
            val uid = requireUserId(userId)
            val cleanName = goal.name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Goal name is required." }
            require(goal.targetAmount > 0.0) { "Target amount must be positive." }
            val docRef = userDoc(uid).collection("goals").document()
            docRef.set(
                mapOf(
                    "userId" to uid,
                    "name" to cleanName,
                    "targetAmount" to goal.targetAmount.coerceIn(1.0, 1e14),
                    "currentAllocated" to goal.currentAllocated.coerceAtLeast(0.0),
                    "targetYear" to goal.targetYear.coerceIn(2025L, 2100L),
                    "expectedReturn" to goal.expectedReturn.coerceIn(0.0, 100.0),
                    "inflationRate" to goal.inflationRate.coerceIn(0.0, 50.0),
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteGoal(userId: String, goalId: String): Result<Unit> {
        val path = "users/$userId/goals/$goalId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("goals").document(goalId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
