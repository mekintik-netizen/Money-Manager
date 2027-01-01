package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.MonthlyIncome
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

class IncomeRepository(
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

    fun observeIncomes(userId: String): Flow<List<MonthlyIncome>> {
        val path = "users/$userId/incomes"
        return userDoc(userId).collection("incomes")
            .orderBy("incomeDate", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(MonthlyIncome::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<MonthlyIncome> { it.incomeDate }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
            }
            .catch { error ->
                val fsError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (fsError == null && error is CancellationException) throw error
                val toLog = fsError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == userId) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
    }

    // Atomically create extra monthly income + credit linked Bank/Cash account & Bank Balance state
    suspend fun addIncome(
        userId: String,
        income: MonthlyIncome
    ): Result<Unit> = ledgerRepository.creditOtherIncomeToBankBalance(userId, income)

    // Atomically update existing income + reconcile Bank/Cash account & Bank Balance state deltas
    suspend fun updateIncome(
        userId: String,
        original: MonthlyIncome,
        updated: MonthlyIncome
    ): Result<Unit> = ledgerRepository.reconcileIncomeUpdateOnBankBalance(userId, original, updated)

    // Atomically delete income + reverse credit on linked Bank/Cash account & Bank Balance state
    suspend fun deleteIncome(
        userId: String,
        income: MonthlyIncome
    ): Result<Unit> = ledgerRepository.reverseDeletedIncomeOnBankBalance(userId, income)

    // Atomically approve monthly salary (e.g. on 1st of month) and credit chosen Bank Account + Bank Balance state
    // Uses deterministic doc ID `salary_YYYY-MM` to prevent duplicate approvals for the same month
    suspend fun approveMonthlySalaryToBank(
        userId: String,
        yearMonth: String,
        monthLabel: String,
        amount: Double,
        accountId: String,
        notes: String = ""
    ): Result<Unit> = ledgerRepository.creditApprovedSalaryToBankBalance(
        userId = userId,
        yearMonth = yearMonth,
        monthLabel = monthLabel,
        amount = amount,
        accountId = accountId,
        notes = notes
    )
}
