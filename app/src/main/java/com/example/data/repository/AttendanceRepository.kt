package com.example.data.repository

import com.example.data.firebase.OperationType
import com.example.data.firebase.handleFirestoreError
import com.example.data.model.AttendanceAuditAction
import com.example.data.model.AttendanceAuditLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.WorkplaceLocation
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

class AttendanceRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    private fun requireUserId(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
        check(uid == expectedUserId) { "Signed-in user changed; refusing cross-user access." }
        return uid
    }

    private fun userDoc(uid: String) = db.collection("users").document(uid)

    fun observeAttendance(userId: String): Flow<List<AttendanceRecord>> {
        val path = "users/$userId/attendance"
        return userDoc(userId).collection("attendance")
            .orderBy("date", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(AttendanceRecord::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeWorkplaces(userId: String): Flow<List<WorkplaceLocation>> {
        val path = "users/$userId/workplaces"
        return userDoc(userId).collection("workplaces")
            .snapshots()
            .map { snap ->
                snap.toObjects(WorkplaceLocation::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedBy { it.name.lowercase() }
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeSalaryConfig(userId: String): Flow<SalaryAttendanceConfig> {
        val path = "users/$userId/settings/attendance_salary"
        return userDoc(userId).collection("settings").document("attendance_salary")
            .snapshots()
            .map { snap ->
                if (snap.exists()) {
                    snap.toObject(SalaryAttendanceConfig::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                        ?: SalaryAttendanceConfig(userId = userId)
                } else {
                    SalaryAttendanceConfig(userId = userId)
                }
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeAuditLogs(userId: String): Flow<List<AttendanceAuditLog>> {
        val path = "users/$userId/attendance_audit"
        return userDoc(userId).collection("attendance_audit")
            .orderBy("date", Query.Direction.DESCENDING)
            .limit(80)
            .snapshots()
            .map { snap ->
                snap.toObjects(AttendanceAuditLog::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            }
            .catch { error ->
                logStreamErrorIfSignedIn(userId, error, path)
                throw error
            }
    }

    fun observeSalaryAdvances(userId: String): Flow<List<SalaryAdvance>> {
        val path = "users/$userId/salary_advances"
        return userDoc(userId).collection("salary_advances")
            .orderBy("advanceDate", Query.Direction.DESCENDING)
            .snapshots()
            .map { snap ->
                snap.toObjects(SalaryAdvance::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
                    .sortedWith(
                        compareByDescending<SalaryAdvance> { it.advanceDate }
                            .thenByDescending { it.createdAt?.seconds ?: 0L }
                    )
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

    // Create or update date-keyed attendance record (doc ID = YYYY-MM-DD guarantees no duplicates)
    suspend fun saveAttendanceRecord(
        userId: String,
        record: AttendanceRecord,
        existingRecord: AttendanceRecord?,
        auditAction: AttendanceAuditAction,
        auditDetails: String
    ): Result<Unit> {
        val dateId = record.date.trim().take(10)
        val path = "users/$userId/attendance/$dateId"
        return try {
            val uid = requireUserId(userId)
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateId)) {
                "Date must be in YYYY-MM-DD format."
            }
            // Never mark gpsVerified true without valid location evidence
            val safeGpsVerified = record.gpsVerified &&
                record.gpsAccuracyMeters > 0.0 &&
                (record.gpsLat != 0.0 || record.gpsLng != 0.0)

            val docRef = userDoc(uid).collection("attendance").document(dateId)
            val audRef = userDoc(uid).collection("attendance_audit").document()
            val batch = db.batch()

            if (existingRecord == null) {
                batch.set(
                    docRef,
                    mapOf(
                        "userId" to uid,
                        "date" to dateId,
                        "status" to record.statusEnum.name,
                        "checkInTime" to record.checkInTime.trim().take(10),
                        "checkOutTime" to record.checkOutTime.trim().take(10),
                        "workingHours" to record.workingHours.coerceIn(0.0, 24.0),
                        "overtimeHours" to record.overtimeHours.coerceIn(0.0, 16.0),
                        "jobName" to record.jobName.trim().take(100),
                        "notes" to record.notes.trim().take(300),
                        "locationLabel" to record.locationLabel.trim().take(120),
                        "workplaceId" to record.workplaceId.trim().take(128),
                        "gpsVerified" to safeGpsVerified,
                        "gpsLat" to if (safeGpsVerified) record.gpsLat.coerceIn(-90.0, 90.0) else 0.0,
                        "gpsLng" to if (safeGpsVerified) record.gpsLng.coerceIn(-180.0, 180.0) else 0.0,
                        "gpsAccuracyMeters" to if (safeGpsVerified) record.gpsAccuracyMeters.coerceIn(0.0, 10000.0) else 0.0,
                        "lateArrival" to record.lateArrival,
                        "earlyDeparture" to record.earlyDeparture,
                        "autoMarked" to record.autoMarked,
                        "manualCorrectionNote" to record.manualCorrectionNote.trim().take(300),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            } else {
                batch.update(
                    docRef,
                    mapOf(
                        "status" to record.statusEnum.name,
                        "checkInTime" to record.checkInTime.trim().take(10),
                        "checkOutTime" to record.checkOutTime.trim().take(10),
                        "workingHours" to record.workingHours.coerceIn(0.0, 24.0),
                        "overtimeHours" to record.overtimeHours.coerceIn(0.0, 16.0),
                        "jobName" to record.jobName.trim().take(100),
                        "notes" to record.notes.trim().take(300),
                        "locationLabel" to record.locationLabel.trim().take(120),
                        "workplaceId" to record.workplaceId.trim().take(128),
                        "gpsVerified" to safeGpsVerified,
                        "gpsLat" to if (safeGpsVerified) record.gpsLat.coerceIn(-90.0, 90.0) else 0.0,
                        "gpsLng" to if (safeGpsVerified) record.gpsLng.coerceIn(-180.0, 180.0) else 0.0,
                        "gpsAccuracyMeters" to if (safeGpsVerified) record.gpsAccuracyMeters.coerceIn(0.0, 10000.0) else 0.0,
                        "lateArrival" to record.lateArrival,
                        "earlyDeparture" to record.earlyDeparture,
                        "autoMarked" to record.autoMarked,
                        "manualCorrectionNote" to record.manualCorrectionNote.trim().take(300),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }

            batch.set(
                audRef,
                mapOf(
                    "userId" to uid,
                    "date" to dateId,
                    "action" to auditAction.name,
                    "previousStatus" to (existingRecord?.status ?: ""),
                    "newStatus" to record.statusEnum.name,
                    "details" to auditDetails.trim().take(300),
                    "createdAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (existingRecord == null) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteAttendanceRecord(userId: String, dateId: String): Result<Unit> {
        val path = "users/$userId/attendance/$dateId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("attendance").document(dateId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // Workplace Locations CRUD
    suspend fun saveWorkplace(userId: String, workplace: WorkplaceLocation): Result<Unit> {
        val path = "users/$userId/workplaces"
        return try {
            val uid = requireUserId(userId)
            val name = workplace.name.trim().take(100)
            require(name.isNotEmpty()) { "Workplace name is required." }
            val radius = workplace.radiusMeters.coerceIn(30.0, 5000.0)
            val col = userDoc(uid).collection("workplaces")
            if (workplace.id.isBlank()) {
                col.document().set(
                    mapOf(
                        "userId" to uid,
                        "name" to name,
                        "address" to workplace.address.trim().take(200),
                        "latitude" to workplace.latitude.coerceIn(-90.0, 90.0),
                        "longitude" to workplace.longitude.coerceIn(-180.0, 180.0),
                        "radiusMeters" to radius,
                        "checkInStartTime" to workplace.checkInStartTime.ifBlank { "09:00" }.take(10),
                        "checkOutEndTime" to workplace.checkOutEndTime.ifBlank { "18:00" }.take(10),
                        "graceMinutes" to workplace.graceMinutes.coerceIn(0L, 180L),
                        "absentCutoffTime" to workplace.absentCutoffTime.ifBlank { "11:30" }.take(10),
                        "geofenceEnabled" to workplace.geofenceEnabled,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                col.document(workplace.id).update(
                    mapOf(
                        "name" to name,
                        "address" to workplace.address.trim().take(200),
                        "latitude" to workplace.latitude.coerceIn(-90.0, 90.0),
                        "longitude" to workplace.longitude.coerceIn(-180.0, 180.0),
                        "radiusMeters" to radius,
                        "checkInStartTime" to workplace.checkInStartTime.ifBlank { "09:00" }.take(10),
                        "checkOutEndTime" to workplace.checkOutEndTime.ifBlank { "18:00" }.take(10),
                        "graceMinutes" to workplace.graceMinutes.coerceIn(0L, 180L),
                        "absentCutoffTime" to workplace.absentCutoffTime.ifBlank { "11:30" }.take(10),
                        "geofenceEnabled" to workplace.geofenceEnabled,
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

    suspend fun toggleWorkplaceGeofence(userId: String, workplaceId: String, enabled: Boolean): Result<Unit> {
        val path = "users/$userId/workplaces/$workplaceId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("workplaces").document(workplaceId).update(
                mapOf(
                    "geofenceEnabled" to enabled,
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

    suspend fun deleteWorkplace(userId: String, workplaceId: String): Result<Unit> {
        val path = "users/$userId/workplaces/$workplaceId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("workplaces").document(workplaceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    // Personal Salary & Attendance Rules Config
    suspend fun saveSalaryConfig(userId: String, config: SalaryAttendanceConfig): Result<Unit> {
        val path = "users/$userId/settings/attendance_salary"
        return try {
            val uid = requireUserId(userId)
            val docRef = userDoc(uid).collection("settings").document("attendance_salary")
            val exists = docRef.get().await().exists()
            val fields = mapOf(
                "jobCompanyName" to config.jobCompanyName.trim().take(100),
                "salaryMode" to config.salaryModeEnum.name,
                "monthlyBasicSalary" to config.monthlyBasicSalary.coerceIn(0.0, 1e12),
                "dailySalaryRate" to config.dailySalaryRate.coerceIn(0.0, 1e10),
                "workingDaysPerMonth" to config.workingDaysPerMonth.coerceIn(1L, 31L),
                "dailyCalcMethod" to config.dailyCalcMethodEnum.name,
                "halfDayWeight" to config.halfDayWeight.coerceIn(0.0, 1.0),
                "paidLeavePaid" to config.paidLeavePaid,
                "weeklyOffPaid" to config.weeklyOffPaid,
                "publicHolidayPaid" to config.publicHolidayPaid,
                "standardDailyHours" to config.standardDailyHours.coerceIn(1.0, 16.0),
                "overtimeHourlyRate" to config.overtimeHourlyRate.coerceIn(0.0, 1e8),
                "manualOtherDeductions" to config.manualOtherDeductions.coerceIn(0.0, 1e12),
                "manualDeductionsIncludeAttendance" to config.manualDeductionsIncludeAttendance,
                "weeklyOffDay" to config.weeklyOffDay.coerceIn(1L, 7L),
                "autoAbsentEnabled" to config.autoAbsentEnabled,
                "checkInReminderTime" to config.checkInReminderTime.ifBlank { "09:00" }.take(10),
                "checkOutReminderTime" to config.checkOutReminderTime.ifBlank { "18:00" }.take(10),
                "employeeName" to config.employeeName.trim().take(100),
                "employeeId" to config.employeeId.trim().take(40),
                "designation" to config.designation.trim().take(80),
                "department" to config.department.trim().take(80),
                "companyAddress" to config.companyAddress.trim().take(200),
                "companyPhone" to config.companyPhone.trim().take(30),
                "bankAccountNo" to config.bankAccountNo.trim().take(40),
                "panNumber" to config.panNumber.trim().uppercase().take(20),
                "uanNumber" to config.uanNumber.trim().take(24),
                "paymentModeLabel" to config.paymentModeLabel.trim().ifBlank { "Bank Transfer" }.take(40),
                "slipNotes" to config.slipNotes.trim().take(200),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (exists) {
                docRef.update(fields).await()
            } else {
                docRef.set(
                    fields + mapOf(
                        "userId" to uid,
                        "createdAt" to FieldValue.serverTimestamp()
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

    // Salary Advance (Upad) CRUD — deducted automatically when approving monthly salary
    suspend fun saveSalaryAdvance(userId: String, advance: SalaryAdvance): Result<Unit> {
        val path = "users/$userId/salary_advances"
        return try {
            val uid = requireUserId(userId)
            val ym = advance.salaryYearMonth.trim().take(7)
            val dateStr = advance.advanceDate.trim().take(10)
            require(Regex("^[0-9]{4}-[0-9]{2}$").matches(ym)) { "Salary month must be YYYY-MM." }
            require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) { "Advance date must be YYYY-MM-DD." }
            require(advance.amount > 0.0 && advance.amount <= 1e11) { "Advance amount must be greater than ₹0." }
            val emiCount = advance.emiTotalCount.coerceIn(1L, 36L)
            val emiIdx = advance.emiIndex.coerceIn(1L, emiCount)
            val emiStart = advance.emiStartMonth.trim().take(7).let {
                if (Regex("^[0-9]{4}-[0-9]{2}$").matches(it)) it else ""
            }
            val emiTotal = if (advance.emiTotalAmount > 0.0) advance.emiTotalAmount.coerceAtMost(1e11) else advance.amount

            val col = userDoc(uid).collection("salary_advances")
            if (advance.id.isBlank()) {
                col.document().set(
                    mapOf(
                        "userId" to uid,
                        "salaryYearMonth" to ym,
                        "advanceDate" to dateStr,
                        "amount" to advance.amount,
                        "paymentMode" to advance.paymentModeEnum.name,
                        "notes" to advance.notes.trim().take(300),
                        "settledInSalaryDocId" to "",
                        "emiEnabled" to advance.emiEnabled,
                        "emiGroupId" to advance.emiGroupId.trim().take(64),
                        "emiIndex" to emiIdx,
                        "emiTotalCount" to emiCount,
                        "emiTotalAmount" to emiTotal,
                        "emiStartMonth" to emiStart,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                col.document(advance.id).update(
                    mapOf(
                        "salaryYearMonth" to ym,
                        "advanceDate" to dateStr,
                        "amount" to advance.amount,
                        "paymentMode" to advance.paymentModeEnum.name,
                        "notes" to advance.notes.trim().take(300),
                        "emiEnabled" to advance.emiEnabled,
                        "emiGroupId" to advance.emiGroupId.trim().take(64),
                        "emiIndex" to emiIdx,
                        "emiTotalCount" to emiCount,
                        "emiTotalAmount" to emiTotal,
                        "emiStartMonth" to emiStart,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (advance.id.isBlank()) OperationType.CREATE else OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveSalaryAdvanceInstallments(
        userId: String,
        installments: List<SalaryAdvance>
    ): Result<Unit> {
        val path = "users/$userId/salary_advances"
        return try {
            val uid = requireUserId(userId)
            require(installments.isNotEmpty()) { "No EMI installments to save." }
            require(installments.size <= 36) { "Maximum 36 monthly EMIs supported." }
            val col = userDoc(uid).collection("salary_advances")
            val batch = db.batch()
            installments.forEach { adv ->
                val ym = adv.salaryYearMonth.trim().take(7)
                val dateStr = adv.advanceDate.trim().take(10)
                require(Regex("^[0-9]{4}-[0-9]{2}$").matches(ym)) { "Invalid salary month: $ym" }
                require(Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(dateStr)) { "Invalid date: $dateStr" }
                require(adv.amount > 0.0 && adv.amount <= 1e11) { "Installment amount must be greater than ₹0." }
                val emiCount = adv.emiTotalCount.coerceIn(1L, 36L)
                val emiIdx = adv.emiIndex.coerceIn(1L, emiCount)
                val emiStart = adv.emiStartMonth.trim().take(7).let {
                    if (Regex("^[0-9]{4}-[0-9]{2}$").matches(it)) it else ""
                }
                batch.set(
                    col.document(),
                    mapOf(
                        "userId" to uid,
                        "salaryYearMonth" to ym,
                        "advanceDate" to dateStr,
                        "amount" to adv.amount,
                        "paymentMode" to adv.paymentModeEnum.name,
                        "notes" to adv.notes.trim().take(300),
                        "settledInSalaryDocId" to "",
                        "emiEnabled" to adv.emiEnabled,
                        "emiGroupId" to adv.emiGroupId.trim().take(64),
                        "emiIndex" to emiIdx,
                        "emiTotalCount" to emiCount,
                        "emiTotalAmount" to adv.emiTotalAmount.coerceIn(0.0, 1e11),
                        "emiStartMonth" to emiStart,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun deferSalaryAdvanceToNextMonth(
        userId: String,
        advance: SalaryAdvance
    ): Result<String> {
        val path = "users/$userId/salary_advances/${advance.id}"
        return try {
            val uid = requireUserId(userId)
            require(advance.id.isNotBlank()) { "Advance ID is missing." }
            require(!advance.isSettled) { "Settled EMI cannot be deferred." }
            val nextYm = com.example.domain.AttendanceCalculator.shiftYearMonth(advance.salaryYearMonth, 1)
            val baseNote = advance.notes.trim()
            val updatedNote = if (baseNote.contains("Deferred", ignoreCase = true)) {
                baseNote
            } else {
                listOf(baseNote, "(Deferred)").filter { it.isNotBlank() }.joinToString(" ")
            }.take(300)
            userDoc(uid).collection("salary_advances").document(advance.id).update(
                mapOf(
                    "salaryYearMonth" to nextYm,
                    "notes" to updatedNote,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(nextYm)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteUnpaidEmiPlan(userId: String, groupId: String): Result<Int> {
        val path = "users/$userId/salary_advances"
        return try {
            val uid = requireUserId(userId)
            require(groupId.isNotBlank()) { "EMI plan ID is missing." }
            val docs = userDoc(uid).collection("salary_advances")
                .whereEqualTo("emiGroupId", groupId)
                .get()
                .await()
                .documents
                .filter { (it.getString("settledInSalaryDocId") ?: "").isBlank() }
            if (docs.isEmpty()) return Result.success(0)
            val batch = db.batch()
            docs.forEach { batch.delete(it.reference) }
            batch.commit().await()
            Result.success(docs.size)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteSalaryAdvance(userId: String, advanceId: String): Result<Unit> {
        val path = "users/$userId/salary_advances/$advanceId"
        return try {
            val uid = requireUserId(userId)
            userDoc(uid).collection("salary_advances").document(advanceId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }
}
