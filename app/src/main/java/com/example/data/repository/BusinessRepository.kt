package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.BankBalanceStateDoc
import com.example.data.model.BankLedgerActionType
import com.example.data.model.BusinessEntry
import com.example.data.model.BusinessEntryType
import com.example.data.model.BusinessProfile
import com.example.data.model.DraftOrderExpense
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderExpense
import com.example.data.model.SoundOrderStatus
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
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.Transaction
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

/**
 * Firestore repository for Business / Side-Job profiles and their Income & Expense ledger.
 *
 * All Bank-synced business incomes and expenses execute atomically inside a Firestore transaction,
 * keeping `accounts/{accountId}`, `bank_balance_state/current`, and `business_entries/{entryId}`
 * synchronized on create, edit, and delete without ever touching Gross Salary data.
 */
class BusinessRepository(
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

    fun observeBusinesses(userId: String): Flow<List<BusinessProfile>> {
        val path = "users/$userId/businesses"
        return userDoc(userId).collection("businesses")
            .snapshots()
            .map { snap ->
                snap.toObjects(BusinessProfile::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(compareByDescending<BusinessProfile> { it.active }.thenBy { it.name.lowercase() })
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeBusinessEntries(userId: String): Flow<List<BusinessEntry>> {
        val path = "users/$userId/business_entries"
        return userDoc(userId).collection("business_entries")
            .orderBy("entryDate", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(BusinessEntry::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<BusinessEntry> { it.entryDate }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeSoundOrders(userId: String): Flow<List<SoundOrder>> {
        val path = "users/$userId/sound_orders"
        return userDoc(userId).collection("sound_orders")
            .orderBy("eventDate", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(SoundOrder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<SoundOrder> { it.eventDate }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeSoundOrderExpenses(userId: String): Flow<List<SoundOrderExpense>> {
        val path = "users/$userId/sound_order_expenses"
        return userDoc(userId).collection("sound_order_expenses")
            .snapshots()
            .map { snap ->
                snap.toObjects(SoundOrderExpense::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.createdAt?.seconds ?: 0L }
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

    private suspend fun resolveInitialSeedBalanceIfNeeded(uid: String): Double {
        val stateSnap = bankStateRef(uid).get().await()
        if (stateSnap.exists()) {
            return stateSnap.getDouble("totalBankBalance") ?: 0.0
        }
        val accountsSnap = userDoc(uid).collection("accounts").get().await()
        return accountsSnap.documents.sumOf { it.getDouble("balance") ?: 0.0 }
    }

    private fun writeBankStateInTx(
        tx: Transaction,
        uid: String,
        stateRef: DocumentReference,
        existingStateSnap: DocumentSnapshot,
        fallbackSeedTotal: Double,
        balanceDelta: Double,
        expenseDebitDelta: Double = 0.0,
        otherDepositDelta: Double = 0.0,
        actionType: BankLedgerActionType,
        note: String
    ) {
        val cleanNote = note.trim().take(240)
        if (existingStateSnap.exists()) {
            val nextTotal = BankBalanceLedgerEngine.clampBalance(
                (existingStateSnap.getDouble("totalBankBalance") ?: fallbackSeedTotal) + balanceDelta
            )
            val nextExpenseDebits = BankBalanceLedgerEngine.clampCounter(
                (existingStateSnap.getDouble("totalExpenseDebits") ?: 0.0) + expenseDebitDelta
            )
            val nextSipDebits = BankBalanceLedgerEngine.clampCounter(
                existingStateSnap.getDouble("totalSipDebits") ?: 0.0
            )
            val nextSalaryCredits = BankBalanceLedgerEngine.clampCounter(
                existingStateSnap.getDouble("totalApprovedSalaryCredits") ?: 0.0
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
        } else {
            val nextTotal = BankBalanceLedgerEngine.clampBalance(fallbackSeedTotal + balanceDelta)
            tx.set(
                stateRef,
                mapOf(
                    "userId" to uid,
                    "totalBankBalance" to nextTotal,
                    "totalExpenseDebits" to BankBalanceLedgerEngine.clampCounter(expenseDebitDelta),
                    "totalSipDebits" to 0.0,
                    "totalApprovedSalaryCredits" to 0.0,
                    "totalOtherBankDeposits" to BankBalanceLedgerEngine.clampCounter(otherDepositDelta),
                    "lastActionType" to actionType.name,
                    "lastActionNote" to cleanNote,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
        }
    }

    // -------------------------------------------------------------------------
    // 1. BUSINESS / SIDE-JOB PROFILE CRUD
    // -------------------------------------------------------------------------

    suspend fun saveBusinessProfile(userId: String, profile: BusinessProfile): Result<String> {
        val path = "users/$userId/businesses"
        return try {
            val uid = requireUserId(userId)
            val cleanName = profile.name.trim().take(100)
            require(cleanName.isNotEmpty()) { "Business / Job name is required." }

            val col = userDoc(uid).collection("businesses")
            val docId = if (profile.id.isBlank()) {
                val ref = col.document()
                ref.set(
                    mapOf(
                        "userId" to uid,
                        "name" to cleanName,
                        "profileType" to profile.profileTypeEnum.name,
                        "category" to profile.category.trim().take(60),
                        "defaultAccountId" to profile.defaultAccountId.trim().take(128),
                        "active" to profile.active,
                        "notes" to profile.notes.trim().take(300),
                        "ownerName" to profile.ownerName.trim().take(100),
                        "phoneNumber" to profile.phoneNumber.trim().take(30),
                        "address" to profile.address.trim().take(240),
                        "upiId" to profile.upiId.trim().take(80),
                        "billTerms" to profile.billTerms.trim().take(400),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                ref.id
            } else {
                col.document(profile.id).update(
                    mapOf(
                        "name" to cleanName,
                        "profileType" to profile.profileTypeEnum.name,
                        "category" to profile.category.trim().take(60),
                        "defaultAccountId" to profile.defaultAccountId.trim().take(128),
                        "active" to profile.active,
                        "notes" to profile.notes.trim().take(300),
                        "ownerName" to profile.ownerName.trim().take(100),
                        "phoneNumber" to profile.phoneNumber.trim().take(30),
                        "address" to profile.address.trim().take(240),
                        "upiId" to profile.upiId.trim().take(80),
                        "billTerms" to profile.billTerms.trim().take(400),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                profile.id
            }
            Result.success(docId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (profile.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteBusinessProfile(userId: String, businessId: String): Result<Unit> {
        val path = "users/$userId/businesses/$businessId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("businesses").document(businessId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // -------------------------------------------------------------------------
    // 2. BUSINESS INCOME & EXPENSE LEDGER WITH ATOMIC MAIN BANK BALANCE SYNC
    // -------------------------------------------------------------------------

    suspend fun addBusinessEntry(userId: String, entry: BusinessEntry): Result<Unit> {
        val path = "users/$userId/business_entries"
        return try {
            val uid = requireUserId(userId)
            val businessId = entry.businessId.trim().take(128)
            val businessName = entry.businessName.trim().take(100)
            val title = entry.title.trim().take(120)
            val category = entry.category.trim().ifBlank {
                if (entry.entryTypeEnum == BusinessEntryType.INCOME) "Business Income" else "Business Expense"
            }.take(60)
            val dateStr = entry.entryDate.trim().take(10)

            require(businessId.isNotEmpty() && businessName.isNotEmpty()) { "Please select a Business / Job first." }
            require(title.isNotEmpty()) { "Entry title is required." }
            require(entry.amount > 0.0 && entry.amount <= 1e12) { "Amount must be greater than ₹0." }
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) { "Date must be YYYY-MM-DD." }

            val cleanAcctId = if (entry.syncedToBank) entry.linkedAccountId.trim().take(128) else ""
            if (entry.syncedToBank) {
                require(cleanAcctId.isNotEmpty()) { "Select a Bank/Cash account to sync with Main Bank Balance." }
            }

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val entryRef = userDoc(uid).collection("business_entries").document()
            val acctRef = if (entry.syncedToBank) userDoc(uid).collection("accounts").document(cleanAcctId) else null
            val stateRef = bankStateRef(uid)

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }
                if (acctRef != null && (acctSnap == null || !acctSnap.exists())) {
                    throw IllegalStateException("Selected Bank/Cash account was not found.")
                }

                tx.set(
                    entryRef,
                    mapOf(
                        "userId" to uid,
                        "businessId" to businessId,
                        "businessName" to businessName,
                        "entryType" to entry.entryTypeEnum.name,
                        "title" to title,
                        "category" to category,
                        "amount" to entry.amount,
                        "entryDate" to dateStr,
                        "paymentMethod" to entry.paymentMethodEnum.name,
                        "linkedAccountId" to cleanAcctId,
                        "syncedToBank" to entry.syncedToBank,
                        "notes" to entry.notes.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (acctRef != null && acctSnap != null) {
                    val isIncome = entry.entryTypeEnum == BusinessEntryType.INCOME
                    val signedDelta = if (isIncome) entry.amount else -entry.amount
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + signedDelta)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    writeBankStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = signedDelta,
                        expenseDebitDelta = if (!isIncome) entry.amount else 0.0,
                        otherDepositDelta = if (isIncome) entry.amount else 0.0,
                        actionType = if (isIncome) {
                            BankLedgerActionType.BUSINESS_INCOME_CREDIT
                        } else {
                            BankLedgerActionType.BUSINESS_EXPENSE_DEBIT
                        },
                        note = "$businessName ${if (isIncome) "income" else "expense"}: $title (${InrFormatter.formatSigned(signedDelta)})"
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

    suspend fun updateBusinessEntry(
        userId: String,
        original: BusinessEntry,
        updated: BusinessEntry
    ): Result<Unit> {
        val path = "users/$userId/business_entries/${original.id}"
        return try {
            val uid = requireUserId(userId)
            require(original.id.isNotBlank()) { "Entry ID is required." }
            val businessId = updated.businessId.trim().take(128)
            val businessName = updated.businessName.trim().take(100)
            val title = updated.title.trim().take(120)
            val category = updated.category.trim().ifBlank {
                if (updated.entryTypeEnum == BusinessEntryType.INCOME) "Business Income" else "Business Expense"
            }.take(60)
            val dateStr = updated.entryDate.trim().take(10)

            require(businessId.isNotEmpty() && businessName.isNotEmpty()) { "Please select a Business / Job." }
            require(title.isNotEmpty()) { "Entry title is required." }
            require(updated.amount > 0.0 && updated.amount <= 1e12) { "Amount must be greater than ₹0." }
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) { "Date must be YYYY-MM-DD." }

            val newAcctId = if (updated.syncedToBank) updated.linkedAccountId.trim().take(128) else ""
            if (updated.syncedToBank) {
                require(newAcctId.isNotEmpty()) { "Select a Bank/Cash account to sync with Main Bank Balance." }
            }
            val oldAcctId = if (original.syncedToBank) original.linkedAccountId.trim() else ""

            val oldSigned = if (original.syncedToBank && oldAcctId.isNotEmpty()) {
                if (original.entryTypeEnum == BusinessEntryType.INCOME) original.amount else -original.amount
            } else 0.0
            val newSigned = if (updated.syncedToBank && newAcctId.isNotEmpty()) {
                if (updated.entryTypeEnum == BusinessEntryType.INCOME) updated.amount else -updated.amount
            } else 0.0

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val entryRef = userDoc(uid).collection("business_entries").document(original.id)
            val stateRef = bankStateRef(uid)
            val accountIdsToRead = listOfNotNull(
                oldAcctId.takeIf { it.isNotEmpty() },
                newAcctId.takeIf { it.isNotEmpty() }
            ).distinct()

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctRefs = accountIdsToRead.associateWith { userDoc(uid).collection("accounts").document(it) }
                val acctSnaps = acctRefs.mapValues { (_, ref) -> tx.get(ref) }

                if (newAcctId.isNotEmpty() && acctSnaps[newAcctId]?.exists() != true) {
                    throw IllegalStateException("Selected Bank/Cash account was not found.")
                }

                tx.update(
                    entryRef,
                    mapOf(
                        "businessId" to businessId,
                        "businessName" to businessName,
                        "entryType" to updated.entryTypeEnum.name,
                        "title" to title,
                        "category" to category,
                        "amount" to updated.amount,
                        "entryDate" to dateStr,
                        "paymentMethod" to updated.paymentMethodEnum.name,
                        "linkedAccountId" to newAcctId,
                        "syncedToBank" to updated.syncedToBank,
                        "notes" to updated.notes.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                // Compute per-account balance deltas (reversing old, applying new)
                val perAccountDelta = mutableMapOf<String, Double>()
                if (oldAcctId.isNotEmpty() && oldSigned != 0.0 && acctSnaps[oldAcctId]?.exists() == true) {
                    perAccountDelta[oldAcctId] = (perAccountDelta[oldAcctId] ?: 0.0) - oldSigned
                }
                if (newAcctId.isNotEmpty() && newSigned != 0.0) {
                    perAccountDelta[newAcctId] = (perAccountDelta[newAcctId] ?: 0.0) + newSigned
                }

                perAccountDelta.forEach { (acctId, delta) ->
                    if (delta != 0.0) {
                        val snap = acctSnaps[acctId] ?: return@forEach
                        val ref = acctRefs[acctId] ?: return@forEach
                        if (snap.exists()) {
                            val currentBal = snap.getDouble("balance") ?: 0.0
                            val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + delta)
                            tx.update(
                                ref,
                                mapOf(
                                    "balance" to nextBal,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                val netBalanceDelta = perAccountDelta.values.sum()
                val oldIncomeAmt = if (oldSigned > 0.0) original.amount else 0.0
                val newIncomeAmt = if (newSigned > 0.0) updated.amount else 0.0
                val oldExpenseAmt = if (oldSigned < 0.0) original.amount else 0.0
                val newExpenseAmt = if (newSigned < 0.0) updated.amount else 0.0

                if (netBalanceDelta != 0.0 || oldIncomeAmt != newIncomeAmt || oldExpenseAmt != newExpenseAmt) {
                    val isNewIncome = updated.entryTypeEnum == BusinessEntryType.INCOME
                    writeBankStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = netBalanceDelta,
                        expenseDebitDelta = newExpenseAmt - oldExpenseAmt,
                        otherDepositDelta = newIncomeAmt - oldIncomeAmt,
                        actionType = if (isNewIncome) {
                            BankLedgerActionType.BUSINESS_INCOME_CREDIT
                        } else {
                            BankLedgerActionType.BUSINESS_EXPENSE_DEBIT
                        },
                        note = "Updated $businessName: $title (${InrFormatter.formatSigned(netBalanceDelta)})"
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

    suspend fun deleteBusinessEntry(userId: String, entry: BusinessEntry): Result<Unit> {
        val path = "users/$userId/business_entries/${entry.id}"
        return try {
            val uid = requireUserId(userId)
            require(entry.id.isNotBlank()) { "Entry ID is required." }

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val entryRef = userDoc(uid).collection("business_entries").document(entry.id)
            val stateRef = bankStateRef(uid)
            val acctId = entry.linkedAccountId.trim()
            val acctRef = if (entry.syncedToBank && acctId.isNotEmpty()) {
                userDoc(uid).collection("accounts").document(acctId)
            } else null

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }

                tx.delete(entryRef)

                if (acctRef != null && acctSnap != null && acctSnap.exists()) {
                    val isIncome = entry.entryTypeEnum == BusinessEntryType.INCOME
                    val reversalDelta = if (isIncome) -entry.amount else entry.amount
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + reversalDelta)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    writeBankStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = reversalDelta,
                        expenseDebitDelta = if (!isIncome) -entry.amount else 0.0,
                        otherDepositDelta = if (isIncome) -entry.amount else 0.0,
                        actionType = BankLedgerActionType.BUSINESS_ENTRY_REVERSAL,
                        note = "Reversed deleted ${entry.businessName}: ${entry.title} (${InrFormatter.formatSigned(reversalDelta)})"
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
    // 3. SOUND BUSINESS ORDER BOOK & LINKED ORDER EXPENSES (ATOMIC BANK SYNC)
    // -------------------------------------------------------------------------

    suspend fun saveSoundOrderWithExpenses(
        userId: String,
        originalOrder: SoundOrder?,
        updatedOrder: SoundOrder,
        existingExpenses: List<SoundOrderExpense>,
        draftExpenses: List<DraftOrderExpense>
    ): Result<String> {
        val isCreate = originalOrder == null || originalOrder.id.isBlank()
        val path = if (isCreate) "users/$userId/sound_orders" else "users/$userId/sound_orders/${originalOrder!!.id}"
        return try {
            val uid = requireUserId(userId)
            val businessId = updatedOrder.businessId.trim().take(128)
            val businessName = updatedOrder.businessName.trim().take(100)
            val orderTitle = updatedOrder.orderTitle.trim().take(120)
            val clientName = updatedOrder.clientName.trim().take(100)
            val clientPhone = updatedOrder.clientPhone.trim().take(30)
            val serviceDetails = updatedOrder.serviceDetails.trim().take(300)
            val venue = updatedOrder.venue.trim().take(120)
            val eventDate = updatedOrder.eventDate.trim().take(10)
            val notes = updatedOrder.notes.trim().take(300)

            require(businessId.isNotEmpty() && businessName.isNotEmpty()) { "Please select a Sound Business first." }
            require(orderTitle.isNotEmpty()) { "Order / Event name is required." }
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(eventDate)) { "Event date must be YYYY-MM-DD." }
            require(updatedOrder.totalAmount >= 0.0 && updatedOrder.totalAmount <= 1e12) { "Order income must be ₹0 or higher." }
            require(updatedOrder.receivedAmount >= 0.0 && updatedOrder.receivedAmount <= 1e12) { "Received amount must be valid." }

            val cleanDrafts = draftExpenses.map { d ->
                val cleanTitle = d.title.trim().take(120)
                val cleanCat = d.category.trim().ifBlank { "Other Expense" }.take(60)
                require(cleanTitle.isNotEmpty()) { "Each order expense must have a title." }
                require(d.amount > 0.0 && d.amount <= 1e11) { "Each order expense amount must be greater than ₹0." }
                d.copy(title = cleanTitle, category = cleanCat, notes = d.notes.trim().take(300))
            }

            val newTotalExpense = cleanDrafts.sumOf { it.amount }
            val newAcctId = if (updatedOrder.syncedToBank) updatedOrder.linkedAccountId.trim().take(128) else ""
            if (updatedOrder.syncedToBank) {
                require(newAcctId.isNotEmpty()) { "Select a Bank / Cash account to sync this order." }
            }
            val newSyncedNet = updatedOrder.copy(
                linkedAccountId = newAcctId,
                totalExpense = newTotalExpense
            ).computeTargetSyncedNetAmount(newTotalExpense)

            val oldAcctId = if (originalOrder != null && originalOrder.syncedToBank) originalOrder.linkedAccountId.trim() else ""
            val oldSyncedNet = if (originalOrder != null && originalOrder.syncedToBank && oldAcctId.isNotEmpty()) {
                originalOrder.syncedNetAmount
            } else 0.0

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val ordersCol = userDoc(uid).collection("sound_orders")
            val expensesCol = userDoc(uid).collection("sound_order_expenses")
            val orderRef = if (isCreate) ordersCol.document() else ordersCol.document(originalOrder!!.id)
            val resolvedInvoice = updatedOrder.invoiceNumber.trim()
                .ifBlank { originalOrder?.invoiceNumber.orEmpty().trim() }
                .ifBlank {
                    val dateCompact = eventDate.replace("-", "").takeLast(6)
                    val idSuffix = orderRef.id.filter { it.isLetterOrDigit() }.takeLast(4).uppercase()
                    "SB-$dateCompact-$idSuffix"
                }
                .take(40)
            val stateRef = bankStateRef(uid)

            val accountIdsToRead = listOfNotNull(
                oldAcctId.takeIf { it.isNotEmpty() },
                newAcctId.takeIf { it.isNotEmpty() }
            ).distinct()

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctRefs = accountIdsToRead.associateWith { userDoc(uid).collection("accounts").document(it) }
                val acctSnaps = acctRefs.mapValues { (_, ref) -> tx.get(ref) }

                if (newAcctId.isNotEmpty() && acctSnaps[newAcctId]?.exists() != true) {
                    throw IllegalStateException("Selected Bank / Cash account was not found.")
                }

                if (isCreate) {
                    tx.set(
                        orderRef,
                        mapOf(
                            "userId" to uid,
                            "businessId" to businessId,
                            "businessName" to businessName,
                            "orderTitle" to orderTitle,
                            "clientName" to clientName,
                            "clientPhone" to clientPhone,
                            "serviceDetails" to serviceDetails,
                            "invoiceNumber" to resolvedInvoice,
                            "venue" to venue,
                            "eventDate" to eventDate,
                            "status" to updatedOrder.statusEnum.name,
                            "totalAmount" to updatedOrder.totalAmount,
                            "receivedAmount" to updatedOrder.receivedAmount,
                            "totalExpense" to newTotalExpense,
                            "paymentMethod" to updatedOrder.paymentMethodEnum.name,
                            "syncedToBank" to updatedOrder.syncedToBank,
                            "linkedAccountId" to newAcctId,
                            "syncedNetAmount" to newSyncedNet,
                            "notes" to notes,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                } else {
                    tx.update(
                        orderRef,
                        mapOf(
                            "businessId" to businessId,
                            "businessName" to businessName,
                            "orderTitle" to orderTitle,
                            "clientName" to clientName,
                            "clientPhone" to clientPhone,
                            "serviceDetails" to serviceDetails,
                            "invoiceNumber" to resolvedInvoice,
                            "venue" to venue,
                            "eventDate" to eventDate,
                            "status" to updatedOrder.statusEnum.name,
                            "totalAmount" to updatedOrder.totalAmount,
                            "receivedAmount" to updatedOrder.receivedAmount,
                            "totalExpense" to newTotalExpense,
                            "paymentMethod" to updatedOrder.paymentMethodEnum.name,
                            "syncedToBank" to updatedOrder.syncedToBank,
                            "linkedAccountId" to newAcctId,
                            "syncedNetAmount" to newSyncedNet,
                            "notes" to notes,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                }

                // Sync linked sound_order_expenses (delete removed, update kept, create new)
                val keptIds = cleanDrafts.mapNotNull { it.existingId.takeIf(String::isNotBlank) }.toSet()
                existingExpenses.filter { it.id !in keptIds }.forEach { removed ->
                    tx.delete(expensesCol.document(removed.id))
                }
                cleanDrafts.forEach { draft ->
                    if (draft.existingId.isNotBlank()) {
                        tx.update(
                            expensesCol.document(draft.existingId),
                            mapOf(
                                "title" to draft.title,
                                "category" to draft.category,
                                "amount" to draft.amount,
                                "expenseDate" to eventDate,
                                "notes" to draft.notes,
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    } else {
                        val expRef = expensesCol.document()
                        tx.set(
                            expRef,
                            mapOf(
                                "userId" to uid,
                                "orderId" to orderRef.id,
                                "businessId" to businessId,
                                "title" to draft.title,
                                "category" to draft.category,
                                "amount" to draft.amount,
                                "expenseDate" to eventDate,
                                "notes" to draft.notes,
                                "createdAt" to FieldValue.serverTimestamp(),
                                "updatedAt" to FieldValue.serverTimestamp()
                            )
                        )
                    }
                }

                // Reconcile Bank Balance deltas cleanly (reverse oldSyncedNet, apply newSyncedNet)
                val perAccountDelta = mutableMapOf<String, Double>()
                if (oldAcctId.isNotEmpty() && oldSyncedNet != 0.0 && acctSnaps[oldAcctId]?.exists() == true) {
                    perAccountDelta[oldAcctId] = (perAccountDelta[oldAcctId] ?: 0.0) - oldSyncedNet
                }
                if (newAcctId.isNotEmpty() && newSyncedNet != 0.0) {
                    perAccountDelta[newAcctId] = (perAccountDelta[newAcctId] ?: 0.0) + newSyncedNet
                }

                perAccountDelta.forEach { (acctId, delta) ->
                    if (delta != 0.0) {
                        val snap = acctSnaps[acctId] ?: return@forEach
                        val ref = acctRefs[acctId] ?: return@forEach
                        if (snap.exists()) {
                            val currentBal = snap.getDouble("balance") ?: 0.0
                            val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + delta)
                            tx.update(
                                ref,
                                mapOf(
                                    "balance" to nextBal,
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                        }
                    }
                }

                val netBalanceDelta = perAccountDelta.values.sum()
                if (netBalanceDelta != 0.0) {
                    writeBankStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = netBalanceDelta,
                        expenseDebitDelta = if (netBalanceDelta < 0.0) -netBalanceDelta else 0.0,
                        otherDepositDelta = if (netBalanceDelta > 0.0) netBalanceDelta else 0.0,
                        actionType = if (netBalanceDelta >= 0.0) {
                            BankLedgerActionType.BUSINESS_INCOME_CREDIT
                        } else {
                            BankLedgerActionType.BUSINESS_EXPENSE_DEBIT
                        },
                        note = "Sound Order: $orderTitle (${InrFormatter.formatSigned(netBalanceDelta)})"
                    )
                }
            }.await()

            Result.success(orderRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (isCreate) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun addQuickOrderExpense(
        userId: String,
        order: SoundOrder,
        currentExpenses: List<SoundOrderExpense>,
        expense: DraftOrderExpense
    ): Result<Unit> {
        val path = "users/$userId/sound_order_expenses"
        return try {
            val uid = requireUserId(userId)
            require(order.id.isNotBlank()) { "Order ID is required." }
            val cleanTitle = expense.title.trim().take(120)
            val cleanCategory = expense.category.trim().ifBlank { "Other Expense" }.take(60)
            val cleanNotes = expense.notes.trim().take(300)
            require(cleanTitle.isNotEmpty()) { "Expense name is required." }
            require(expense.amount > 0.0 && expense.amount <= 1e11) { "Expense amount must be greater than ₹0." }

            val baseExpenseSum = if (currentExpenses.isNotEmpty()) currentExpenses.sumOf { it.amount } else order.totalExpense
            val nextTotalExpense = baseExpenseSum + expense.amount
            val nextSyncedNet = order.computeTargetSyncedNetAmount(nextTotalExpense)
            val bankDelta = if (order.syncedToBank && order.linkedAccountId.isNotBlank() && order.statusEnum != SoundOrderStatus.CANCELLED) {
                nextSyncedNet - order.syncedNetAmount
            } else 0.0

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val orderRef = userDoc(uid).collection("sound_orders").document(order.id)
            val expRef = userDoc(uid).collection("sound_order_expenses").document()
            val stateRef = bankStateRef(uid)
            val acctRef = if (bankDelta != 0.0 && order.linkedAccountId.isNotBlank()) {
                userDoc(uid).collection("accounts").document(order.linkedAccountId)
            } else null

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }

                tx.set(
                    expRef,
                    mapOf(
                        "userId" to uid,
                        "orderId" to order.id,
                        "businessId" to order.businessId,
                        "title" to cleanTitle,
                        "category" to cleanCategory,
                        "amount" to expense.amount,
                        "expenseDate" to order.eventDate,
                        "notes" to cleanNotes,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                tx.update(
                    orderRef,
                    mapOf(
                        "totalExpense" to nextTotalExpense,
                        "syncedNetAmount" to nextSyncedNet,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (acctRef != null && acctSnap != null && acctSnap.exists() && bankDelta != 0.0) {
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + bankDelta)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    writeBankStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = bankDelta,
                        expenseDebitDelta = if (bankDelta < 0.0) -bankDelta else 0.0,
                        otherDepositDelta = if (bankDelta > 0.0) bankDelta else 0.0,
                        actionType = BankLedgerActionType.BUSINESS_EXPENSE_DEBIT,
                        note = "Order expense (${order.orderTitle}): $cleanTitle (${InrFormatter.formatSigned(bankDelta)})"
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

    suspend fun deleteQuickOrderExpense(
        userId: String,
        order: SoundOrder,
        expense: SoundOrderExpense,
        remainingExpenses: List<SoundOrderExpense>
    ): Result<Unit> {
        val path = "users/$userId/sound_order_expenses/${expense.id}"
        return try {
            val uid = requireUserId(userId)
            require(order.id.isNotBlank() && expense.id.isNotBlank()) { "Order & Expense IDs are required." }

            val nextTotalExpense = remainingExpenses.sumOf { it.amount }.coerceAtLeast(0.0)
            val nextSyncedNet = order.computeTargetSyncedNetAmount(nextTotalExpense)
            val bankDelta = if (order.syncedToBank && order.linkedAccountId.isNotBlank() && order.statusEnum != SoundOrderStatus.CANCELLED) {
                nextSyncedNet - order.syncedNetAmount
            } else 0.0

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val orderRef = userDoc(uid).collection("sound_orders").document(order.id)
            val expRef = userDoc(uid).collection("sound_order_expenses").document(expense.id)
            val stateRef = bankStateRef(uid)
            val acctRef = if (bankDelta != 0.0 && order.linkedAccountId.isNotBlank()) {
                userDoc(uid).collection("accounts").document(order.linkedAccountId)
            } else null

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }

                tx.delete(expRef)
                tx.update(
                    orderRef,
                    mapOf(
                        "totalExpense" to nextTotalExpense,
                        "syncedNetAmount" to nextSyncedNet,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )

                if (acctRef != null && acctSnap != null && acctSnap.exists() && bankDelta != 0.0) {
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + bankDelta)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    writeBankStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = bankDelta,
                        expenseDebitDelta = if (bankDelta < 0.0) -bankDelta else 0.0,
                        otherDepositDelta = if (bankDelta > 0.0) bankDelta else 0.0,
                        actionType = BankLedgerActionType.BUSINESS_ENTRY_REVERSAL,
                        note = "Removed order expense (${order.orderTitle}): ${expense.title} (${InrFormatter.formatSigned(bankDelta)})"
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

    suspend fun deleteSoundOrder(
        userId: String,
        order: SoundOrder,
        linkedExpenses: List<SoundOrderExpense>
    ): Result<Unit> {
        val path = "users/$userId/sound_orders/${order.id}"
        return try {
            val uid = requireUserId(userId)
            require(order.id.isNotBlank()) { "Order ID is required." }

            val reversalDelta = if (order.syncedToBank && order.linkedAccountId.isNotBlank()) {
                -order.syncedNetAmount
            } else 0.0

            val fallbackSeed = resolveInitialSeedBalanceIfNeeded(uid)
            val orderRef = userDoc(uid).collection("sound_orders").document(order.id)
            val expensesCol = userDoc(uid).collection("sound_order_expenses")
            val stateRef = bankStateRef(uid)
            val acctRef = if (reversalDelta != 0.0 && order.linkedAccountId.isNotBlank()) {
                userDoc(uid).collection("accounts").document(order.linkedAccountId)
            } else null

            db.runTransaction { tx ->
                val stateSnap = tx.get(stateRef)
                val acctSnap = acctRef?.let { tx.get(it) }

                linkedExpenses.forEach { exp ->
                    tx.delete(expensesCol.document(exp.id))
                }
                tx.delete(orderRef)

                if (acctRef != null && acctSnap != null && acctSnap.exists() && reversalDelta != 0.0) {
                    val currentBal = acctSnap.getDouble("balance") ?: 0.0
                    val nextBal = BankBalanceLedgerEngine.clampBalance(currentBal + reversalDelta)
                    tx.update(
                        acctRef,
                        mapOf(
                            "balance" to nextBal,
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    )
                    writeBankStateInTx(
                        tx = tx,
                        uid = uid,
                        stateRef = stateRef,
                        existingStateSnap = stateSnap,
                        fallbackSeedTotal = fallbackSeed,
                        balanceDelta = reversalDelta,
                        expenseDebitDelta = if (reversalDelta < 0.0) -reversalDelta else 0.0,
                        otherDepositDelta = if (reversalDelta > 0.0) reversalDelta else 0.0,
                        actionType = BankLedgerActionType.BUSINESS_ENTRY_REVERSAL,
                        note = "Reversed deleted Sound Order: ${order.orderTitle} (${InrFormatter.formatSigned(reversalDelta)})"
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
}
