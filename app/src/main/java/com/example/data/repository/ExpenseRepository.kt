package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseBudget
import com.example.data.model.PaymentMethod
import com.example.data.model.PrePlanExpense
import com.example.data.model.PrePlanPayment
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

class ExpenseRepository(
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

    fun observeExpenses(userId: String): Flow<List<DailyExpense>> {
        val path = "users/$userId/expenses"
        return userDoc(userId).collection("expenses")
            .orderBy("expenseDate", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(DailyExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<DailyExpense> { it.expenseDate }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeBudgets(userId: String): Flow<List<ExpenseBudget>> {
        val path = "users/$userId/expense_budgets"
        return userDoc(userId).collection("expense_budgets")
            .snapshots()
            .map { snap ->
                snap.toObjects(ExpenseBudget::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observePrePlanItems(userId: String): Flow<List<PrePlanExpense>> {
        val path = "users/$userId/preplan_expenses"
        return userDoc(userId).collection("preplan_expenses")
            .snapshots()
            .map { snap ->
                snap.toObjects(PrePlanExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareBy<PrePlanExpense> { it.dueDayOfMonth }
                            .thenBy { it.title.lowercase() }
                    )
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observePrePlanPayments(userId: String): Flow<List<PrePlanPayment>> {
        val path = "users/$userId/preplan_payments"
        return userDoc(userId).collection("preplan_payments")
            .snapshots()
            .map { snap ->
                snap.toObjects(PrePlanPayment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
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

    // Atomically save new daily expense + deduct directly from linked Bank/Cash account & Bank Balance state
    suspend fun addExpense(
        userId: String,
        expense: DailyExpense
    ): Result<Unit> = ledgerRepository.deductExpenseFromBankBalance(userId, expense).map { Unit }

    // Atomically update existing expense + reconcile Bank/Cash account & Bank Balance state deltas
    suspend fun updateExpense(
        userId: String,
        original: DailyExpense,
        updated: DailyExpense
    ): Result<Unit> = ledgerRepository.reconcileExpenseUpdateOnBankBalance(userId, original, updated)

    // Atomically delete expense + refund linked Bank/Cash account & Bank Balance state
    suspend fun deleteExpense(
        userId: String,
        expense: DailyExpense
    ): Result<Unit> = ledgerRepository.refundDeletedExpenseToBankBalance(userId, expense)

    // Upsert deterministic monthly Overall or Category budget
    suspend fun saveBudget(
        userId: String,
        yearMonth: String,
        categoryKey: String,
        limitAmount: Double
    ): Result<Unit> {
        val docId = ExpenseBudget.docIdFor(yearMonth, categoryKey)
        val path = "users/$userId/expense_budgets/$docId"
        return try {
            val uid = requireUserId(userId)
            require(Regex("^[0-9]{4}-(0[1-9]|1[0-2]|CY|FY)$").matches(yearMonth)) {
                "Budget period must be YYYY-MM, YYYY-CY, or YYYY-FY."
            }
            require(limitAmount > 0.0 && limitAmount <= 1e11) { "Budget limit must be greater than ₹0." }

            val docRef = userDoc(uid).collection("expense_budgets").document(docId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "yearMonth" to yearMonth,
                        "category" to categoryKey,
                        "limitAmount" to limitAmount,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "yearMonth" to yearMonth,
                        "category" to categoryKey,
                        "limitAmount" to limitAmount,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(userId: String, budgetId: String): Result<Unit> {
        val path = "users/$userId/expense_budgets/$budgetId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("expense_budgets").document(budgetId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // Create or update a Pre-Plan monthly fixed expense (recurring or one-time)
    suspend fun savePrePlanItem(userId: String, item: PrePlanExpense): Result<String> {
        val col = userDoc(userId).collection("preplan_expenses")
        val isUpdate = item.id.isNotBlank()
        val docRef = if (isUpdate) col.document(item.id) else col.document()
        val path = "users/$userId/preplan_expenses/${docRef.id}"
        return try {
            val uid = requireUserId(userId)
            val title = item.title.trim().take(100)
            require(title.isNotEmpty()) { "Title is required." }
            require(item.plannedAmount > 0.0 && item.plannedAmount <= 1e11) { "Amount must be greater than ₹0." }
            val dueDay = item.dueDayOfMonth.coerceIn(1L, 31L)
            val startYm = item.startYearMonth.trim().take(7)
            require(Regex("^[0-9]{4}-[0-9]{2}$").matches(startYm)) { "Start month must be YYYY-MM." }
            val targetYm = if (item.recurringMonthly) "" else item.targetYearMonth.trim().take(7).ifBlank { startYm }
            if (!item.recurringMonthly) {
                require(Regex("^[0-9]{4}-[0-9]{2}$").matches(targetYm)) { "Target month must be YYYY-MM." }
            }

            val ref = userDoc(uid).collection("preplan_expenses").document(docRef.id)
            if (isUpdate) {
                ref.update(
                    mapOf(
                        "title" to title,
                        "category" to item.categoryEnum.name,
                        "plannedAmount" to item.plannedAmount,
                        "dueDayOfMonth" to dueDay,
                        "recurringMonthly" to item.recurringMonthly,
                        "startYearMonth" to startYm,
                        "targetYearMonth" to targetYm,
                        "defaultAccountId" to item.defaultAccountId.trim().take(128),
                        "active" to item.active,
                        "notes" to item.notes.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "title" to title,
                        "category" to item.categoryEnum.name,
                        "plannedAmount" to item.plannedAmount,
                        "dueDayOfMonth" to dueDay,
                        "recurringMonthly" to item.recurringMonthly,
                        "startYearMonth" to startYm,
                        "targetYearMonth" to targetYm,
                        "defaultAccountId" to item.defaultAccountId.trim().take(128),
                        "active" to item.active,
                        "notes" to item.notes.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePrePlanItem(userId: String, itemId: String): Result<Unit> {
        val path = "users/$userId/preplan_expenses/$itemId"
        return try {
            val uid = requireUserId(userId)
            require(itemId.isNotBlank()) { "Pre-Plan item ID is required." }
            userDoc(uid).collection("preplan_expenses").document(itemId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    /**
     * Marks a Pre-Plan item as Paid for [yearMonth].
     * When [logExpenseAndDeductBank] is true, atomically logs a Daily Expense & deducts from the linked Bank account.
     * When false, writes only the checklist payment record for [yearMonth].
     */
    suspend fun markPrePlanPaid(
        userId: String,
        item: PrePlanExpense,
        yearMonth: String,
        actualAmount: Double,
        paidDate: String,
        logExpenseAndDeductBank: Boolean,
        accountId: String,
        paymentMethod: PaymentMethod,
        notes: String
    ): Result<Unit> {
        if (logExpenseAndDeductBank) {
            return ledgerRepository.recordPrePlanPaidWithBankDeduction(
                userId = userId,
                item = item,
                yearMonth = yearMonth,
                actualAmount = actualAmount,
                paidDate = paidDate,
                accountId = accountId,
                paymentMethod = paymentMethod,
                notes = notes
            ).map { Unit }
        }

        val paymentDocId = PrePlanPayment.docIdFor(yearMonth, item.id)
        val path = "users/$userId/preplan_payments/$paymentDocId"
        return try {
            val uid = requireUserId(userId)
            require(item.id.isNotBlank()) { "Pre-Plan item ID is required." }
            require(Regex("^[0-9]{4}-[0-9]{2}$").matches(yearMonth)) { "Month must be YYYY-MM." }
            require(actualAmount > 0.0 && actualAmount <= 1e11) { "Paid amount must be greater than ₹0." }
            val cleanDate = paidDate.trim().take(10)
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(cleanDate)) { "Date must be YYYY-MM-DD." }
            val cleanNotes = notes.trim().take(300)

            val docRef = userDoc(uid).collection("preplan_payments").document(paymentDocId)
            val exists = docRef.get().await().exists()
            if (exists) {
                docRef.update(
                    mapOf(
                        "paid" to true,
                        "actualAmount" to actualAmount,
                        "paidDate" to cleanDate,
                        "linkedExpenseId" to "",
                        "linkedAccountId" to accountId.trim().take(128),
                        "notes" to cleanNotes,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "prePlanItemId" to item.id,
                        "yearMonth" to yearMonth,
                        "paid" to true,
                        "actualAmount" to actualAmount,
                        "paidDate" to cleanDate,
                        "linkedExpenseId" to "",
                        "linkedAccountId" to accountId.trim().take(128),
                        "notes" to cleanNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun unmarkPrePlanPaid(userId: String, yearMonth: String, prePlanItemId: String): Result<Unit> {
        val paymentDocId = PrePlanPayment.docIdFor(yearMonth, prePlanItemId)
        val path = "users/$userId/preplan_payments/$paymentDocId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("preplan_payments").document(paymentDocId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
