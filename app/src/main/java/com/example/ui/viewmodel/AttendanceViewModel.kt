package com.example.ui.viewmodel

import android.content.Context
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.attendance.GeofenceManager
import com.example.data.model.AttendanceAuditAction
import com.example.data.model.AttendanceAuditLog
import com.example.data.model.AttendanceMonthlySummary
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceReminderAlert
import com.example.data.model.AttendanceStatus
import com.example.data.model.GpsTrackingStatus
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryBreakdown
import com.example.data.model.WorkplaceLocation
import com.example.data.repository.AttendanceRepository
import com.example.domain.AttendanceCalculator
import com.example.domain.InrFormatter
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

sealed interface AttendanceUiState {
    data object Loading : AttendanceUiState
    data class Success(
        val selectedYearMonth: String,
        val records: List<AttendanceRecord>,
        val workplaces: List<WorkplaceLocation>,
        val salaryConfig: SalaryAttendanceConfig,
        val auditLogs: List<AttendanceAuditLog>,
        val salaryAdvances: List<SalaryAdvance>,
        val monthlySummary: AttendanceMonthlySummary,
        val salaryBreakdown: SalaryBreakdown,
        val reminders: List<AttendanceReminderAlert>
    ) : AttendanceUiState
    data class Error(val message: String) : AttendanceUiState
}

class AttendanceViewModel(
    private val repository: AttendanceRepository,
    private val currentUserId: String
) : ViewModel() {

    private val _selectedYearMonth = MutableStateFlow(InrFormatter.currentYearMonth())
    val selectedYearMonth: StateFlow<String> = _selectedYearMonth.asStateFlow()

    private val _gpsStatus = MutableStateFlow(GpsTrackingStatus())
    val gpsStatus: StateFlow<GpsTrackingStatus> = _gpsStatus.asStateFlow()

    private val _isCheckingGps = MutableStateFlow(false)
    val isCheckingGps: StateFlow<Boolean> = _isCheckingGps.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    val uiState: StateFlow<AttendanceUiState> = combine(
        combine(
            _selectedYearMonth,
            repository.observeAttendance(currentUserId),
            repository.observeWorkplaces(currentUserId),
            repository.observeSalaryConfig(currentUserId),
            repository.observeAuditLogs(currentUserId)
        ) { yearMonth, records, workplaces, config, audits ->
            AttendanceStreamBundle(yearMonth, records, workplaces, config, audits)
        },
        repository.observeSalaryAdvances(currentUserId)
    ) { bundle, advances ->
        val summary = AttendanceCalculator.computeMonthlySummary(bundle.yearMonth, bundle.records, bundle.config)
        val salary = AttendanceCalculator.computeSalaryBreakdown(summary, bundle.config, advances)
        val reminders = AttendanceCalculator.computeAttendanceReminders(bundle.records, bundle.config, bundle.workplaces)
        AttendanceUiState.Success(
            selectedYearMonth = bundle.yearMonth,
            records = bundle.records,
            workplaces = bundle.workplaces,
            salaryConfig = bundle.config,
            auditLogs = bundle.audits,
            salaryAdvances = advances,
            monthlySummary = summary,
            salaryBreakdown = salary,
            reminders = reminders
        ) as AttendanceUiState
    }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Error observing attendance streams", rootError)
            emit(AttendanceUiState.Error(rootError.localizedMessage ?: "Failed to load attendance data."))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000L),
            initialValue = AttendanceUiState.Loading
        )

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun showMessage(msg: String) {
        _statusMessage.value = msg
    }

    fun shiftMonth(delta: Int) {
        _selectedYearMonth.value = AttendanceCalculator.shiftYearMonth(_selectedYearMonth.value, delta)
    }

    fun refreshGpsStatus(context: Context, workplaces: List<WorkplaceLocation>) {
        val base = GeofenceManager.readBaseTrackingStatus(context, workplaces)
        _gpsStatus.value = _gpsStatus.value.copy(
            hasForegroundPermission = base.hasForegroundPermission,
            hasBackgroundPermission = base.hasBackgroundPermission,
            gpsEnabled = base.gpsEnabled,
            activeGeofenceCount = base.activeGeofenceCount,
            lastCheckTimeLabel = base.lastCheckTimeLabel,
            statusDetail = base.statusDetail
        )
    }

    fun syncGeofences(context: Context, workplaces: List<WorkplaceLocation>) {
        viewModelScope.launch {
            GeofenceManager.registerWorkplaces(context, workplaces)
                .onSuccess { count ->
                    refreshGpsStatus(context, workplaces)
                    if (count > 0) {
                        _statusMessage.value = "Synced $count personal workplace geofence(s)."
                    }
                }
                .onFailure { err ->
                    refreshGpsStatus(context, workplaces)
                    _statusMessage.value = err.localizedMessage ?: "Unable to sync geofences."
                }
        }
    }

    // Real GPS verification + Automatic Check-In if inside configured workplace radius
    fun verifyGpsAndCheckIn(
        context: Context,
        workplaces: List<WorkplaceLocation>,
        records: List<AttendanceRecord>,
        config: SalaryAttendanceConfig
    ) {
        if (workplaces.isEmpty()) {
            _statusMessage.value = "Add a workplace GPS location in GPS Setup first."
            return
        }
        viewModelScope.launch {
            _isCheckingGps.value = true
            GeofenceManager.verifyAgainstWorkplaces(context, workplaces)
                .onSuccess { res ->
                    val base = GeofenceManager.readBaseTrackingStatus(context, workplaces)
                    _gpsStatus.value = base.copy(
                        lastKnownLat = res.latitude,
                        lastKnownLng = res.longitude,
                        lastKnownAccuracyMeters = res.accuracyMeters,
                        nearestWorkplaceName = res.nearestWorkplace?.name,
                        nearestDistanceMeters = res.nearestDistanceMeters,
                        withinWorkplaceRadius = res.matchedWorkplace != null
                    )

                    val matched = res.matchedWorkplace
                    if (matched == null) {
                        val distLabel = res.nearestDistanceMeters?.toInt()?.let { "${it}m" } ?: "—"
                        val allowed = res.nearestWorkplace?.radiusMeters?.toInt()?.let { "${it}m" } ?: "100m"
                        _statusMessage.value = "Outside workplace radius ($distLabel away; allowed $allowed). Attendance NOT marked as GPS verified."
                    } else {
                        val today = InrFormatter.todayIso()
                        val existing = records.firstOrNull { it.date == today }
                        if (existing != null && existing.statusEnum == AttendanceStatus.PRESENT && existing.checkInTime.isNotBlank()) {
                            _statusMessage.value = "Already checked in today at ${existing.checkInTime} (${matched.name})."
                        } else {
                            val nowTime = AttendanceCalculator.currentTimeHHmm()
                            val late = AttendanceCalculator.isLateArrival(nowTime, matched)
                            val newRecord = AttendanceRecord(
                                date = today,
                                status = AttendanceStatus.PRESENT.name,
                                checkInTime = nowTime,
                                checkOutTime = existing?.checkOutTime.orEmpty(),
                                workingHours = if (!existing?.checkOutTime.isNullOrBlank()) {
                                    AttendanceCalculator.calculateWorkingHours(nowTime, existing!!.checkOutTime)
                                } else 0.0,
                                overtimeHours = 0.0,
                                jobName = config.jobCompanyName.ifBlank { matched.name },
                                notes = "GPS verified within ${res.nearestDistanceMeters?.toInt() ?: 0}m of ${matched.name}",
                                locationLabel = matched.name,
                                workplaceId = matched.id,
                                gpsVerified = true,
                                gpsLat = res.latitude,
                                gpsLng = res.longitude,
                                gpsAccuracyMeters = res.accuracyMeters,
                                lateArrival = late,
                                earlyDeparture = existing?.earlyDeparture ?: false,
                                autoMarked = true,
                                manualCorrectionNote = ""
                            )
                            repository.saveAttendanceRecord(
                                userId = currentUserId,
                                record = newRecord,
                                existingRecord = existing,
                                auditAction = AttendanceAuditAction.GPS_CHECK_IN,
                                auditDetails = "GPS verified at ${matched.name} (${res.nearestDistanceMeters?.toInt() ?: 0}m, ±${res.accuracyMeters.toInt()}m)"
                            ).onSuccess {
                                _statusMessage.value = "GPS Check-In verified at ${matched.name} ($nowTime)!"
                            }.onFailure { err ->
                                _statusMessage.value = err.localizedMessage ?: "Failed to save GPS check-in."
                            }
                        }
                    }
                }
                .onFailure { err ->
                    refreshGpsStatus(context, workplaces)
                    _statusMessage.value = err.localizedMessage ?: "GPS verification failed."
                }
            _isCheckingGps.value = false
        }
    }

    // Record GPS or manual Check-Out and compute exact working + overtime hours
    fun recordCheckOutToday(
        context: Context,
        records: List<AttendanceRecord>,
        workplaces: List<WorkplaceLocation>,
        config: SalaryAttendanceConfig
    ) {
        val today = InrFormatter.todayIso()
        val existing = records.firstOrNull { it.date == today }
        if (existing == null || existing.checkInTime.isBlank()) {
            _statusMessage.value = "Check in first before recording check-out."
            return
        }
        viewModelScope.launch {
            _isCheckingGps.value = true
            val nowTime = AttendanceCalculator.currentTimeHHmm()
            val hrs = AttendanceCalculator.calculateWorkingHours(existing.checkInTime, nowTime)
            val ot = AttendanceCalculator.calculateOvertimeHours(hrs, config.standardDailyHours)
            val wp = workplaces.firstOrNull { it.id == existing.workplaceId } ?: workplaces.firstOrNull()
            val early = AttendanceCalculator.isEarlyDeparture(nowTime, wp)
            val updated = existing.copy(
                checkOutTime = nowTime,
                workingHours = hrs,
                overtimeHours = ot,
                earlyDeparture = early
            )
            repository.saveAttendanceRecord(
                userId = currentUserId,
                record = updated,
                existingRecord = existing,
                auditAction = if (existing.gpsVerified) AttendanceAuditAction.GPS_CHECK_OUT else AttendanceAuditAction.MANUAL_MARK,
                auditDetails = "Check-out recorded at $nowTime (${String.format(Locale.US, "%.2f", hrs)} hrs, OT ${String.format(Locale.US, "%.2f", ot)} hrs)"
            ).onSuccess {
                GeofenceManager.recordLastCheck(context, "Checked out at $nowTime (${String.format(Locale.US, "%.1f", hrs)} hrs)")
                refreshGpsStatus(context, workplaces)
                _statusMessage.value = "Checked out at $nowTime • Total ${String.format(Locale.US, "%.2f", hrs)} hrs."
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to record check-out."
            }
            _isCheckingGps.value = false
        }
    }

    // Evaluate Auto-Absent ONLY AFTER configured cutoff time (never before!) and skip weekly offs
    fun evaluateAutoAbsentIfPastDeadline(
        records: List<AttendanceRecord>,
        workplaces: List<WorkplaceLocation>,
        config: SalaryAttendanceConfig
    ) {
        if (!config.autoAbsentEnabled) return
        val today = InrFormatter.todayIso()
        if (records.any { it.date == today }) return

        // Do not auto-mark absent on configured weekly off day
        val cal = Calendar.getInstance()
        val offDow = if (config.weeklyOffDay.toInt() == 7) Calendar.SUNDAY else config.weeklyOffDay.toInt() + 1
        if (cal.get(Calendar.DAY_OF_WEEK) == offDow) return

        val cutoff = workplaces.firstOrNull { it.geofenceEnabled }?.absentCutoffTime ?: return
        val nowTime = AttendanceCalculator.currentTimeHHmm()
        if (!AttendanceCalculator.isPastAbsentCutoff(nowTime, cutoff)) return

        viewModelScope.launch {
            val autoAbsentRecord = AttendanceRecord(
                date = today,
                status = AttendanceStatus.ABSENT.name,
                jobName = config.jobCompanyName,
                notes = "Auto-marked ABSENT after cutoff ($cutoff) with no check-in.",
                autoMarked = true,
                gpsVerified = false
            )
            repository.saveAttendanceRecord(
                userId = currentUserId,
                record = autoAbsentRecord,
                existingRecord = null,
                auditAction = AttendanceAuditAction.AUTO_ABSENT,
                auditDetails = "No check-in detected by cutoff $cutoff (checked at $nowTime)."
            ).onSuccess {
                _statusMessage.value = "Auto-marked ABSENT for $today (past $cutoff cutoff). Tap today to correct if needed."
            }
        }
    }

    fun saveManualAttendance(
        record: AttendanceRecord,
        existingRecord: AttendanceRecord?,
        config: SalaryAttendanceConfig,
        workplaces: List<WorkplaceLocation>
    ) {
        viewModelScope.launch {
            val hrs = if (record.checkInTime.isNotBlank() && record.checkOutTime.isNotBlank()) {
                AttendanceCalculator.calculateWorkingHours(record.checkInTime, record.checkOutTime)
            } else {
                record.workingHours
            }
            val ot = AttendanceCalculator.calculateOvertimeHours(hrs, config.standardDailyHours)
            val wp = workplaces.firstOrNull { it.id == record.workplaceId } ?: workplaces.firstOrNull()
            val late = if (record.checkInTime.isNotBlank() && record.statusEnum == AttendanceStatus.PRESENT) {
                AttendanceCalculator.isLateArrival(record.checkInTime, wp)
            } else false
            val early = if (record.checkOutTime.isNotBlank() && record.statusEnum == AttendanceStatus.PRESENT) {
                AttendanceCalculator.isEarlyDeparture(record.checkOutTime, wp)
            } else false

            val finalRecord = record.copy(
                workingHours = hrs,
                overtimeHours = ot,
                lateArrival = late,
                earlyDeparture = early,
                autoMarked = false
            )
            val action = if (existingRecord == null) AttendanceAuditAction.MANUAL_MARK else AttendanceAuditAction.MANUAL_CORRECTION
            val detail = if (existingRecord == null) {
                "Marked ${finalRecord.statusEnum.displayName} manually"
            } else {
                "Corrected ${existingRecord.statusEnum.displayName} -> ${finalRecord.statusEnum.displayName}. ${finalRecord.manualCorrectionNote}".trim()
            }
            repository.saveAttendanceRecord(
                userId = currentUserId,
                record = finalRecord,
                existingRecord = existingRecord,
                auditAction = action,
                auditDetails = detail
            ).onSuccess {
                _statusMessage.value = "Attendance saved for ${finalRecord.date} (${finalRecord.statusEnum.displayName})."
            }.onFailure { err ->
                _statusMessage.value = err.localizedMessage ?: "Failed to save attendance."
            }
        }
    }

    fun deleteAttendance(dateId: String) {
        viewModelScope.launch {
            repository.deleteAttendanceRecord(currentUserId, dateId)
                .onSuccess { _statusMessage.value = "Attendance entry removed for $dateId." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete record." }
        }
    }

    fun saveWorkplace(context: Context, workplace: WorkplaceLocation, allWorkplaces: List<WorkplaceLocation>) {
        viewModelScope.launch {
            repository.saveWorkplace(currentUserId, workplace)
                .onSuccess {
                    _statusMessage.value = "Workplace \"${workplace.name}\" saved."
                    if (GeofenceManager.hasFineLocationPermission(context)) {
                        syncGeofences(context, allWorkplaces)
                    }
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save workplace." }
        }
    }

    fun toggleWorkplaceGeofence(context: Context, workplace: WorkplaceLocation, enabled: Boolean, allWorkplaces: List<WorkplaceLocation>) {
        viewModelScope.launch {
            repository.toggleWorkplaceGeofence(currentUserId, workplace.id, enabled)
                .onSuccess {
                    val updated = allWorkplaces.map { if (it.id == workplace.id) it.copy(geofenceEnabled = enabled) else it }
                    if (GeofenceManager.hasFineLocationPermission(context)) {
                        GeofenceManager.registerWorkplaces(context, updated)
                    }
                    refreshGpsStatus(context, updated)
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to toggle geofence." }
        }
    }

    fun deleteWorkplace(workplaceId: String) {
        viewModelScope.launch {
            repository.deleteWorkplace(currentUserId, workplaceId)
                .onSuccess { _statusMessage.value = "Workplace removed." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to remove workplace." }
        }
    }

    fun saveSalaryConfig(config: SalaryAttendanceConfig) {
        viewModelScope.launch {
            repository.saveSalaryConfig(currentUserId, config)
                .onSuccess { _statusMessage.value = "Salary & attendance rules saved." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save settings." }
        }
    }

    fun saveSalaryAdvance(advance: SalaryAdvance) {
        viewModelScope.launch {
            repository.saveSalaryAdvance(currentUserId, advance)
                .onSuccess {
                    val label = if (advance.id.isBlank()) "Recorded" else "Updated"
                    _statusMessage.value = "$label salary advance ${InrFormatter.format(advance.amount)} (will auto-deduct on salary approval)."
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to save salary advance." }
        }
    }

    fun saveSalaryAdvancePlan(installments: List<SalaryAdvance>) {
        viewModelScope.launch {
            repository.saveSalaryAdvanceInstallments(currentUserId, installments)
                .onSuccess {
                    val total = installments.sumOf { it.amount }
                    val months = installments.size
                    _statusMessage.value = "Created $months-month EMI plan totaling ${InrFormatter.format(total)} (auto-deducts monthly)."
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to create EMI plan." }
        }
    }

    fun deferSalaryAdvanceToNextMonth(advance: SalaryAdvance) {
        viewModelScope.launch {
            repository.deferSalaryAdvanceToNextMonth(currentUserId, advance)
                .onSuccess { nextYm ->
                    _statusMessage.value = "Shifted ${InrFormatter.format(advance.amount)} EMI to ${AttendanceCalculator.formatMonthLabel(nextYm)}."
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to defer EMI." }
        }
    }

    fun deleteUnpaidEmiPlan(groupId: String) {
        viewModelScope.launch {
            repository.deleteUnpaidEmiPlan(currentUserId, groupId)
                .onSuccess { removedCount ->
                    _statusMessage.value = if (removedCount > 0) {
                        "Removed $removedCount pending EMI installment(s). Settled history kept."
                    } else {
                        "No pending EMI installments left to delete."
                    }
                }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to delete EMI plan." }
        }
    }

    fun deleteSalaryAdvance(advanceId: String) {
        viewModelScope.launch {
            repository.deleteSalaryAdvance(currentUserId, advanceId)
                .onSuccess { _statusMessage.value = "Salary advance entry removed." }
                .onFailure { _statusMessage.value = it.localizedMessage ?: "Failed to remove advance." }
        }
    }

    private data class AttendanceStreamBundle(
        val yearMonth: String,
        val records: List<AttendanceRecord>,
        val workplaces: List<WorkplaceLocation>,
        val config: SalaryAttendanceConfig,
        val audits: List<AttendanceAuditLog>
    )

    private companion object {
        const val TAG = "AttendanceVM"
    }
}
