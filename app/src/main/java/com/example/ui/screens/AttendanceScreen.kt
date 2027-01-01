package com.example.ui.screens

import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddLocationAlt
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.GpsOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Logout
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.attendance.GeofenceManager
import com.example.data.model.AttendanceAuditLog
import com.example.data.model.AttendanceMonthlySummary
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceReminderAlert
import com.example.data.model.AttendanceReportType
import com.example.data.model.AttendanceStatus
import com.example.data.model.DailyCalcMethod
import com.example.data.model.GpsTrackingStatus
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryBreakdown
import com.example.data.model.SalaryMode
import com.example.data.model.WorkplaceLocation
import com.example.domain.AttendanceCalculator
import com.example.domain.InrFormatter
import com.example.domain.ReportExporter
import com.example.domain.SalarySlipPdfGenerator
import com.example.ui.components.BackgroundLocationPermissionCard
import com.example.ui.components.BackgroundLocationPermissionSheet
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.theme.MoneySmallStyle
import com.example.ui.viewmodel.AttendanceUiState
import java.util.Locale

@Composable
fun AttendanceScreen(
    state: AttendanceUiState.Success,
    gpsStatus: GpsTrackingStatus,
    isCheckingGps: Boolean,
    onShiftMonth: (Int) -> Unit,
    onRefreshGpsStatus: () -> Unit,
    onSyncGeofences: () -> Unit,
    onVerifyGpsCheckIn: () -> Unit,
    onRecordCheckOut: () -> Unit,
    onEvaluateAutoAbsent: () -> Unit,
    onSaveAttendance: (AttendanceRecord, AttendanceRecord?) -> Unit,
    onDeleteAttendance: (String) -> Unit,
    onSaveWorkplace: (WorkplaceLocation) -> Unit,
    onToggleWorkplaceGeofence: (WorkplaceLocation, Boolean) -> Unit,
    onDeleteWorkplace: (String) -> Unit,
    onSaveSalaryConfig: (SalaryAttendanceConfig) -> Unit,
    onSaveSalaryAdvance: (SalaryAdvance) -> Unit = {},
    onSaveSalaryAdvancePlan: (List<SalaryAdvance>) -> Unit = {},
    onDeferSalaryAdvance: (SalaryAdvance) -> Unit = {},
    onDeleteSalaryAdvance: (String) -> Unit = {},
    onDeleteUnpaidEmiPlan: (String) -> Unit = {},
    onApproveSalaryForMonth: ((String, SalaryBreakdown) -> Unit)? = null,
    onShowMessage: (String) -> Unit,
    salaryApprovedForMonth: Boolean = false,
    fallbackEmployeeName: String = ""
) {
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) } // 0=Calendar, 1=GPS Setup, 2=Salary, 3=Reports
    var editingDateIso by remember { mutableStateOf<String?>(null) }
    var showAddWorkplaceDialog by remember { mutableStateOf(false) }
    var editingWorkplace by remember { mutableStateOf<WorkplaceLocation?>(null) }
    var showLocationGuideSheet by remember { mutableStateOf(false) }

    LaunchedEffect(state.workplaces, state.records.size, state.salaryConfig) {
        onRefreshGpsStatus()
        if (GeofenceManager.hasFineLocationPermission(context) && state.workplaces.any { it.geofenceEnabled }) {
            onSyncGeofences()
        }
        onEvaluateAutoAbsent()
    }

    val todayIso = InrFormatter.todayIso()
    val todayRecord = remember(state.records, todayIso) { state.records.firstOrNull { it.date == todayIso } }
    val recordsByDate = remember(state.records) { state.records.associateBy { it.date } }

    Column(modifier = Modifier.fillMaxSize()) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text("Personal Job Attendance", style = MaterialTheme.typography.headlineSmall)
            Text(
                text = "Daily tracker, personal GPS geofencing & salary link",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Calendar", "GPS Setup", "Salary", "Reports").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 4),
                        modifier = Modifier.testTag("attendance_tab_$idx")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        when (activeTab) {
            0 -> AttendanceCalendarTab(
                state = state,
                todayIso = todayIso,
                todayRecord = todayRecord,
                recordsByDate = recordsByDate,
                gpsStatus = gpsStatus,
                isCheckingGps = isCheckingGps,
                onShiftMonth = onShiftMonth,
                onTapDate = { editingDateIso = it },
                onVerifyGpsCheckIn = {
                    if (!GeofenceManager.hasFineLocationPermission(context)) {
                        showLocationGuideSheet = true
                    } else {
                        onVerifyGpsCheckIn()
                    }
                },
                onRecordCheckOut = onRecordCheckOut,
                onOpenLocationGuide = { showLocationGuideSheet = true },
                onOpenGpsSetup = { activeTab = 1 }
            )

            1 -> GpsWorkplaceSetupTab(
                workplaces = state.workplaces,
                gpsStatus = gpsStatus,
                onRefreshGpsStatus = onRefreshGpsStatus,
                onSyncGeofences = onSyncGeofences,
                onShowMessage = onShowMessage,
                onAddWorkplace = { showAddWorkplaceDialog = true },
                onEditWorkplace = { editingWorkplace = it },
                onToggleGeofence = onToggleWorkplaceGeofence,
                onDeleteWorkplace = onDeleteWorkplace
            )

            2 -> SalaryAttendanceTab(
                selectedYearMonth = state.selectedYearMonth,
                summary = state.monthlySummary,
                salary = state.salaryBreakdown,
                config = state.salaryConfig,
                advances = state.salaryAdvances,
                onShiftMonth = onShiftMonth,
                onSaveConfig = onSaveSalaryConfig,
                onSaveAdvance = onSaveSalaryAdvance,
                onSaveAdvancePlan = onSaveSalaryAdvancePlan,
                onDeferAdvance = onDeferSalaryAdvance,
                onDeleteAdvance = onDeleteSalaryAdvance,
                onDeleteUnpaidEmiPlan = onDeleteUnpaidEmiPlan,
                onApproveNetSalary = onApproveSalaryForMonth?.let { cb ->
                    { cb(state.selectedYearMonth, state.salaryBreakdown) }
                },
                salaryApprovedForMonth = salaryApprovedForMonth,
                fallbackEmployeeName = fallbackEmployeeName,
                onShowMessage = onShowMessage
            )

            3 -> AttendanceReportsTab(
                state = state,
                onShowMessage = onShowMessage
            )
        }
    }

    editingDateIso?.let { iso ->
        val existing = recordsByDate[iso]
        val dayAudits = state.auditLogs.filter { it.date == iso }
        AttendanceDayEditorDialog(
            dateIso = iso,
            existing = existing,
            config = state.salaryConfig,
            workplaces = state.workplaces,
            dayAuditLogs = dayAudits,
            onDismiss = { editingDateIso = null },
            onSave = { updated ->
                onSaveAttendance(updated, existing)
                editingDateIso = null
            },
            onDelete = if (existing != null) {
                {
                    onDeleteAttendance(iso)
                    editingDateIso = null
                }
            } else null
        )
    }

    if (showAddWorkplaceDialog || editingWorkplace != null) {
        AddEditWorkplaceDialog(
            existing = editingWorkplace,
            onDismiss = {
                showAddWorkplaceDialog = false
                editingWorkplace = null
            },
            onSave = { wp ->
                onSaveWorkplace(wp)
                showAddWorkplaceDialog = false
                editingWorkplace = null
            },
            onNeedLocationPermission = {
                showLocationGuideSheet = true
            }
        )
    }

    if (showLocationGuideSheet) {
        BackgroundLocationPermissionSheet(
            activeGeofenceCount = gpsStatus.activeGeofenceCount,
            lastCheckTimeLabel = gpsStatus.lastCheckTimeLabel,
            onDismiss = { showLocationGuideSheet = false },
            onPermissionsChanged = { onRefreshGpsStatus() },
            onStatusMessage = onShowMessage,
            onSyncGeofences = onSyncGeofences
        )
    }
}

@Composable
private fun AttendanceCalendarTab(
    state: AttendanceUiState.Success,
    todayIso: String,
    todayRecord: AttendanceRecord?,
    recordsByDate: Map<String, AttendanceRecord>,
    gpsStatus: GpsTrackingStatus,
    isCheckingGps: Boolean,
    onShiftMonth: (Int) -> Unit,
    onTapDate: (String) -> Unit,
    onVerifyGpsCheckIn: () -> Unit,
    onRecordCheckOut: () -> Unit,
    onOpenLocationGuide: () -> Unit,
    onOpenGpsSetup: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    val summary = state.monthlySummary
    val salary = state.salaryBreakdown

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Live GPS Attendance & Today Action Card
        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (gpsStatus.hasForegroundPermission && gpsStatus.gpsEnabled) {
                                    Icons.Outlined.GpsFixed
                                } else {
                                    Icons.Outlined.GpsOff
                                },
                                contentDescription = "GPS Status",
                                tint = if (gpsStatus.hasForegroundPermission && gpsStatus.gpsEnabled) {
                                    wealthColors.profit
                                } else {
                                    wealthColors.warning
                                },
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text("Today • $todayIso", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = "Last GPS check: ${gpsStatus.lastCheckTimeLabel}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        val statusColor = todayRecord?.let { attendanceStatusColor(it.statusEnum) }
                            ?: MaterialTheme.colorScheme.onSurfaceVariant
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = statusColor.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = todayRecord?.statusEnum?.displayName ?: "Not Marked",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = statusColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Text(
                        text = gpsStatus.statusDetail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    if (todayRecord != null && (todayRecord.checkInTime.isNotBlank() || todayRecord.checkOutTime.isNotBlank())) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "In: ${todayRecord.checkInTime.ifBlank { "--" }}  •  Out: ${todayRecord.checkOutTime.ifBlank { "--" }}",
                                style = MoneySmallStyle
                            )
                            Text(
                                text = if (todayRecord.gpsVerified) {
                                    "GPS Verified (±${todayRecord.gpsAccuracyMeters.toInt()}m)"
                                } else {
                                    "Manual Entry"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (todayRecord.gpsVerified) wealthColors.profit else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                if (state.workplaces.isEmpty()) onOpenGpsSetup() else onVerifyGpsCheckIn()
                            },
                            enabled = !isCheckingGps,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("gps_verify_checkin_btn")
                        ) {
                            if (isCheckingGps) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(Modifier.width(6.dp))
                                Text("Checking...")
                            } else {
                                Icon(Icons.Outlined.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(if (state.workplaces.isEmpty()) "Setup GPS" else "GPS Check-In", maxLines = 1)
                            }
                        }

                        if (todayRecord != null && todayRecord.checkInTime.isNotBlank() && todayRecord.checkOutTime.isBlank()) {
                            OutlinedButton(
                                onClick = onRecordCheckOut,
                                enabled = !isCheckingGps,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("record_checkout_btn")
                            ) {
                                Icon(Icons.Outlined.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Check-Out", maxLines = 1)
                            }
                        } else {
                            OutlinedButton(
                                onClick = { onTapDate(todayIso) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("mark_today_manual_btn")
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Mark Today", maxLines = 1)
                            }
                        }
                    }

                    if (!gpsStatus.hasForegroundPermission || (!gpsStatus.hasBackgroundPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)) {
                        OutlinedButton(
                            onClick = onOpenLocationGuide,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("open_location_permission_guide_btn")
                        ) {
                            Icon(Icons.Outlined.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(
                                if (!gpsStatus.hasForegroundPermission) {
                                    "Setup Automatic GPS & Location Permissions"
                                } else {
                                    "Complete Step 2: Enable Background Location"
                                }
                            )
                        }
                    }
                }
            }
        }

        // Attendance Dashboard Metrics Grid
        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Attendance Dashboard",
                                style = MaterialTheme.typography.titleMedium
                            )
                            Text(
                                text = AttendanceCalculator.formatMonthLabel(summary.yearMonth),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = InrFormatter.formatPercent(summary.attendancePercent),
                                style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "Payable: ${InrFormatter.format(salary.finalPayableSalary)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = wealthColors.gold
                            )
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricMiniTile("Working Days", summary.totalWorkingDays.toString(), modifier = Modifier.weight(1f))
                        MetricMiniTile("Present", summary.presentDays.toString(), Color(0xFF15803D), Modifier.weight(1f))
                        MetricMiniTile("Absent", summary.absentDays.toString(), Color(0xFFDC2626), Modifier.weight(1f))
                        MetricMiniTile("Half Day", summary.halfDays.toString(), Color(0xFFD97706), Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricMiniTile("Paid Leave", summary.paidLeaveDays.toString(), Color(0xFF2563EB), Modifier.weight(1f))
                        MetricMiniTile("Unpaid Leave", summary.unpaidLeaveDays.toString(), Color(0xFF0284C7), Modifier.weight(1f))
                        MetricMiniTile("Weekly Off", summary.weeklyOffDays.toString(), Color(0xFF64748B), Modifier.weight(1f))
                        MetricMiniTile("Holidays", summary.publicHolidayDays.toString(), Color(0xFF475569), Modifier.weight(1f))
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricMiniTile(
                            "Total Hours",
                            "${String.format(Locale.US, "%.1f", summary.totalWorkingHours)}h",
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            "Overtime",
                            "${String.format(Locale.US, "%.1f", summary.totalOvertimeHours)}h",
                            wealthColors.gold,
                            Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            "Late / Early",
                            "${summary.lateArrivalCount} / ${summary.earlyDepartureCount}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Color-Coded Monthly Calendar
        item {
            MonthlyAttendanceCalendarCard(
                yearMonth = state.selectedYearMonth,
                todayIso = todayIso,
                recordsByDate = recordsByDate,
                onShiftMonth = onShiftMonth,
                onTapDate = onTapDate
            )
        }

        // Recent Attendance Audit History
        item {
            SectionHeader(
                title = "Attendance History & Audit Log",
                subtitle = "GPS verifications, auto-absent checks & manual corrections"
            )
        }
        if (state.auditLogs.isEmpty()) {
            item {
                WealthCard {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Outlined.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Tap any date in the calendar or use GPS Check-In to record your first day.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(state.auditLogs.take(8), key = { it.id }) { log ->
                WealthCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${log.date} • ${log.actionEnum.displayName}",
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = log.details,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        if (log.newStatus.isNotBlank()) {
                            val st = AttendanceStatus.fromName(log.newStatus)
                            val clr = attendanceStatusColor(st)
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = clr.copy(alpha = 0.14f)
                            ) {
                                Text(
                                    text = st.shortCode,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = clr,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun MonthlyAttendanceCalendarCard(
    yearMonth: String,
    todayIso: String,
    recordsByDate: Map<String, AttendanceRecord>,
    onShiftMonth: (Int) -> Unit,
    onTapDate: (String) -> Unit
) {
    val daysInMonth = remember(yearMonth) { AttendanceCalculator.daysInYearMonth(yearMonth) }
    val leadingBlanks = remember(yearMonth) { AttendanceCalculator.firstDayOfWeekOffsetMondayZero(yearMonth) }
    val totalCells = leadingBlanks + daysInMonth
    val rows = (totalCells + 6) / 7

    WealthCard {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                IconButton(
                    onClick = { onShiftMonth(-1) },
                    modifier = Modifier.testTag("calendar_prev_month_btn")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = AttendanceCalculator.formatMonthLabel(yearMonth),
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = "Tap any date to view or edit",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = { onShiftMonth(1) },
                    modifier = Modifier.testTag("calendar_next_month_btn")
                ) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
                }
            }

            // Weekday headers (Mon..Sun)
            Row(modifier = Modifier.fillMaxWidth()) {
                listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun").forEach { d ->
                    Text(
                        text = d,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Calendar Grid
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                for (r in 0 until rows) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        for (c in 0 until 7) {
                            val cellIndex = r * 7 + c
                            val dayNum = cellIndex - leadingBlanks + 1
                            if (dayNum < 1 || dayNum > daysInMonth) {
                                Spacer(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                )
                            } else {
                                val dateIso = "$yearMonth-${dayNum.toString().padStart(2, '0')}"
                                val record = recordsByDate[dateIso]
                                val isToday = dateIso == todayIso
                                val statusColor = record?.let { attendanceStatusColor(it.statusEnum) }

                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .aspectRatio(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(
                                            statusColor?.copy(alpha = 0.18f)
                                                ?: MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                                        )
                                        .border(
                                            width = if (isToday) 2.dp else 1.dp,
                                            color = if (isToday) MaterialTheme.colorScheme.primary
                                            else statusColor?.copy(alpha = 0.45f) ?: Color.Transparent,
                                            shape = RoundedCornerShape(10.dp)
                                        )
                                        .clickable { onTapDate(dateIso) }
                                        .testTag("calendar_day_$dateIso"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            text = dayNum.toString(),
                                            style = MaterialTheme.typography.labelMedium.copy(
                                                fontWeight = if (isToday || record != null) FontWeight.Bold else FontWeight.Normal
                                            ),
                                            color = statusColor ?: MaterialTheme.colorScheme.onSurface
                                        )
                                        if (record != null) {
                                            Text(
                                                text = record.statusEnum.shortCode,
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = statusColor ?: MaterialTheme.colorScheme.onSurface
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Color Legend
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val legend = listOf(
                    "Present" to AttendanceStatus.PRESENT,
                    "Absent" to AttendanceStatus.ABSENT,
                    "Half Day" to AttendanceStatus.HALF_DAY,
                    "Leave" to AttendanceStatus.PAID_LEAVE,
                    "Off / Holiday" to AttendanceStatus.WEEKLY_OFF
                )
                items(legend) { (label, status) ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .background(attendanceStatusColor(status), CircleShape)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(label, style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun GpsWorkplaceSetupTab(
    workplaces: List<WorkplaceLocation>,
    gpsStatus: GpsTrackingStatus,
    onRefreshGpsStatus: () -> Unit,
    onSyncGeofences: () -> Unit,
    onShowMessage: (String) -> Unit,
    onAddWorkplace: () -> Unit,
    onEditWorkplace: (WorkplaceLocation) -> Unit,
    onToggleGeofence: (WorkplaceLocation, Boolean) -> Unit,
    onDeleteWorkplace: (String) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Guided Fine + Background Location Permission Explainer & Request Component
        item {
            BackgroundLocationPermissionCard(
                activeGeofenceCount = gpsStatus.activeGeofenceCount,
                lastCheckTimeLabel = gpsStatus.lastCheckTimeLabel,
                onPermissionsChanged = { onRefreshGpsStatus() },
                onStatusMessage = onShowMessage,
                onSyncGeofences = if (workplaces.isNotEmpty()) onSyncGeofences else null
            )
        }

        item {
            SectionHeader(
                title = "Personal Workplaces (${workplaces.size})",
                subtitle = "Multiple offices or client sites • Default 100m radius",
                trailing = {
                    Button(
                        onClick = onAddWorkplace,
                        modifier = Modifier.testTag("add_workplace_btn")
                    ) {
                        Icon(Icons.Outlined.AddLocationAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add Site")
                    }
                }
            )
        }

        if (workplaces.isEmpty()) {
            item {
                WealthCard {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("No Workplace GPS Locations Saved", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Add your office or workplace coordinates (default 100m radius) with check-in start time, grace period, and absent cutoff time to enable automatic GPS check-in & check-out.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(workplaces, key = { it.id }) { wp ->
                WealthCard {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.LocationOn,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(wp.name, style = MaterialTheme.typography.titleMedium)
                                if (wp.address.isNotBlank()) {
                                    Text(
                                        wp.address,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Switch(
                                checked = wp.geofenceEnabled,
                                onCheckedChange = { onToggleGeofence(wp, it) }
                            )
                        }
                        Text(
                            text = "GPS: ${String.format(Locale.US, "%.5f", wp.latitude)}, ${String.format(Locale.US, "%.5f", wp.longitude)} • Radius: ${wp.radiusMeters.toInt()}m",
                            style = MoneySmallStyle,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "Shift: ${wp.checkInStartTime} – ${wp.checkOutEndTime} • Grace: ${wp.graceMinutes}m • Auto-Absent Cutoff: ${wp.absentCutoffTime}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            OutlinedButton(onClick = { onEditWorkplace(wp) }) {
                                Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Edit")
                            }
                            Spacer(Modifier.width(8.dp))
                            IconButton(onClick = { onDeleteWorkplace(wp.id) }) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Delete workplace",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun SalaryAttendanceTab(
    selectedYearMonth: String,
    summary: AttendanceMonthlySummary,
    salary: SalaryBreakdown,
    config: SalaryAttendanceConfig,
    advances: List<SalaryAdvance>,
    onShiftMonth: (Int) -> Unit,
    onSaveConfig: (SalaryAttendanceConfig) -> Unit,
    onSaveAdvance: (SalaryAdvance) -> Unit,
    onSaveAdvancePlan: (List<SalaryAdvance>) -> Unit = {},
    onDeferAdvance: (SalaryAdvance) -> Unit = {},
    onDeleteAdvance: (String) -> Unit,
    onDeleteUnpaidEmiPlan: (String) -> Unit = {},
    onApproveNetSalary: (() -> Unit)? = null,
    salaryApprovedForMonth: Boolean = false,
    fallbackEmployeeName: String = "",
    onShowMessage: (String) -> Unit = {}
) {
    val context = LocalContext.current
    val wealthColors = LocalWealthColors.current
    var salarySubTab by remember { mutableIntStateOf(0) } // 0 = Salary & Rules, 1 = Advance / ઉપાડ
    var showSalarySlipDialog by remember { mutableStateOf(false) }
    var showEditSlipProfileDialog by remember { mutableStateOf(false) }
    val monthAdvanceCount = remember(advances, selectedYearMonth) {
        advances.count { it.salaryYearMonth == selectedYearMonth }
    }

    var jobCompanyName by remember(config) { mutableStateOf(config.jobCompanyName) }
    var salaryMode by remember(config) { mutableStateOf(config.salaryModeEnum) }
    var monthlyBasicText by remember(config) { mutableStateOf(config.monthlyBasicSalary.toString()) }
    var dailyRateText by remember(config) { mutableStateOf(config.dailySalaryRate.toString()) }
    var workingDaysText by remember(config) { mutableStateOf(config.workingDaysPerMonth.toString()) }
    var dailyCalcMethod by remember(config) { mutableStateOf(config.dailyCalcMethodEnum) }
    var halfDayWeightText by remember(config) { mutableStateOf(config.halfDayWeight.toString()) }
    var paidLeavePaid by remember(config) { mutableStateOf(config.paidLeavePaid) }
    var weeklyOffPaid by remember(config) { mutableStateOf(config.weeklyOffPaid) }
    var publicHolidayPaid by remember(config) { mutableStateOf(config.publicHolidayPaid) }
    var standardHoursText by remember(config) { mutableStateOf(config.standardDailyHours.toString()) }
    var overtimeRateText by remember(config) { mutableStateOf(config.overtimeHourlyRate.toString()) }
    var manualOtherDeductionsText by remember(config) { mutableStateOf(config.manualOtherDeductions.toString()) }
    var manualIncludesAttendance by remember(config) { mutableStateOf(config.manualDeductionsIncludeAttendance) }
    var autoAbsentEnabled by remember(config) { mutableStateOf(config.autoAbsentEnabled) }
    var checkInReminder by remember(config) { mutableStateOf(config.checkInReminderTime) }
    var checkOutReminder by remember(config) { mutableStateOf(config.checkOutReminderTime) }

    Column(modifier = Modifier.fillMaxSize()) {
        SingleChoiceSegmentedButtonRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp)
        ) {
            val advanceTabLabel = if (monthAdvanceCount > 0) "Advance / ઉપાડ ($monthAdvanceCount)" else "Advance / ઉપાડ"
            listOf("Salary & Rules", advanceTabLabel).forEachIndexed { idx, label ->
                SegmentedButton(
                    selected = salarySubTab == idx,
                    onClick = { salarySubTab = idx },
                    shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                    modifier = Modifier.testTag("salary_subtab_$idx")
                ) {
                    Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }

        if (salarySubTab == 1) {
            SalaryAdvancePane(
                selectedYearMonth = selectedYearMonth,
                salary = salary,
                allAdvances = advances,
                onShiftMonth = onShiftMonth,
                onSaveAdvance = onSaveAdvance,
                onSaveAdvancePlan = onSaveAdvancePlan,
                onDeferAdvance = onDeferAdvance,
                onDeleteAdvance = onDeleteAdvance,
                onDeleteUnpaidEmiPlan = onDeleteUnpaidEmiPlan,
                onApproveNetSalary = onApproveNetSalary
            )
            return
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Payable Salary Breakdown Card
            item {
                WealthCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    text = "FINAL PAYABLE SALARY (${AttendanceCalculator.formatMonthLabel(salary.yearMonth)})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = wealthColors.gold
                                )
                                Text(
                                    text = InrFormatter.format(salary.finalPayableSalary, showDecimals = true),
                                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                                if (salary.totalSalaryAdvance > 0.0) {
                                    Text(
                                        text = "Attendance ${InrFormatter.format(salary.grossPayableBeforeAdvance)} − ઉપાડ ${InrFormatter.format(salary.totalSalaryAdvance)} = બાકી રકમ",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = wealthColors.loss
                                    )
                                }
                            }
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primaryContainer
                            ) {
                                Text(
                                    text = "${InrFormatter.format(salary.effectiveDailyRate)}/day",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }

                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile(
                                label = "Basic Salary",
                                value = InrFormatter.format(salary.monthlyBasicSalary),
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "Paid Days",
                                value = String.format(Locale.US, "%.1f", salary.totalPaidDays),
                                valueColor = wealthColors.profit,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "Unpaid Days",
                                value = String.format(Locale.US, "%.1f", salary.totalUnpaidDays),
                                valueColor = wealthColors.loss,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile(
                                label = "Absent Ded.",
                                value = "-${InrFormatter.format(salary.absentDeduction)}",
                                valueColor = wealthColors.loss,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "Advance / ઉપાડ",
                                value = "-${InrFormatter.format(salary.totalSalaryAdvance)}",
                                valueColor = if (salary.totalSalaryAdvance > 0.0) wealthColors.loss else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                label = "Overtime (+)",
                                value = "+${InrFormatter.format(salary.overtimeAmount)}",
                                valueColor = wealthColors.profit,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { salarySubTab = 1 },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("open_salary_advance_tab_btn")
                            ) {
                                Text("ઉપાડ એન્ટ્રી (${salary.advanceCount})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            if (onApproveNetSalary != null && salary.finalPayableSalary > 0.0) {
                                Button(
                                    onClick = onApproveNetSalary,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("approve_salary_from_salary_tab_btn")
                                ) {
                                    Text("Approve to Bank", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }

                        OutlinedButton(
                            onClick = { showSalarySlipDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("open_salary_slip_btn")
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Badge,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "ઓફિશિયલ સેલરી સ્લીપ (Salary Slip PDF)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                    if (salary.duplicateDeductionPrevented) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = wealthColors.profit.copy(alpha = 0.12f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.VerifiedUser,
                                    contentDescription = null,
                                    tint = wealthColors.profit,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Duplicate Deduction Guard Active: Automatic attendance deductions are skipped because your manual salary deductions already include them.",
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                    }
                }
            }
        }

        // Salary Rules Editor Card
        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text("Salary & Policy Rules", style = MaterialTheme.typography.titleMedium)

                    OutlinedTextField(
                        value = jobCompanyName,
                        onValueChange = { jobCompanyName = it },
                        label = { Text("Job / Company Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Text("Salary Mode", style = MaterialTheme.typography.labelMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SalaryMode.entries.forEach { mode ->
                            FilterChip(
                                selected = salaryMode == mode,
                                onClick = { salaryMode = mode },
                                label = { Text(mode.displayName) }
                            )
                        }
                    }

                    if (salaryMode == SalaryMode.MONTHLY) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = monthlyBasicText,
                                onValueChange = { monthlyBasicText = it },
                                label = { Text("Monthly Basic (₹)") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                singleLine = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("salary_monthly_basic_input")
                            )
                            OutlinedTextField(
                                value = workingDaysText,
                                onValueChange = { workingDaysText = it },
                                label = { Text("Working Days/Mo") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Text("Daily Rate Calculation Method", style = MaterialTheme.typography.labelMedium)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(DailyCalcMethod.entries) { method ->
                                FilterChip(
                                    selected = dailyCalcMethod == method,
                                    onClick = { dailyCalcMethod = method },
                                    label = { Text(method.displayName) }
                                )
                            }
                        }
                    } else {
                        OutlinedTextField(
                            value = dailyRateText,
                            onValueChange = { dailyRateText = it },
                            label = { Text("Daily Salary Rate (₹ / day)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = halfDayWeightText,
                            onValueChange = { halfDayWeightText = it },
                            label = { Text("Half-Day Weight (0.5)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = standardHoursText,
                            onValueChange = { standardHoursText = it },
                            label = { Text("Std Hours/Day") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = overtimeRateText,
                            onValueChange = { overtimeRateText = it },
                            label = { Text("Overtime (₹/hr)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = manualOtherDeductionsText,
                            onValueChange = { manualOtherDeductionsText = it },
                            label = { Text("Manual Deductions (₹)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    PolicySwitchRow(
                        title = "Paid Leave is Paid",
                        subtitle = "Do not deduct salary for approved Paid Leave",
                        checked = paidLeavePaid,
                        onCheckedChange = { paidLeavePaid = it }
                    )
                    PolicySwitchRow(
                        title = "Weekly Off is Paid",
                        subtitle = "Do not deduct salary for weekly offs",
                        checked = weeklyOffPaid,
                        onCheckedChange = { weeklyOffPaid = it }
                    )
                    PolicySwitchRow(
                        title = "Public Holidays are Paid",
                        subtitle = "Do not deduct salary for public holidays",
                        checked = publicHolidayPaid,
                        onCheckedChange = { publicHolidayPaid = it }
                    )
                    PolicySwitchRow(
                        title = "Prevent Duplicate Deductions",
                        subtitle = "Enable if manual deductions already include absent/half-day cuts",
                        checked = manualIncludesAttendance,
                        onCheckedChange = { manualIncludesAttendance = it }
                    )
                    PolicySwitchRow(
                        title = "Auto-Mark Absent After Cutoff",
                        subtitle = "Mark ABSENT only after workplace cutoff if no check-in exists",
                        checked = autoAbsentEnabled,
                        onCheckedChange = { autoAbsentEnabled = it }
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = checkInReminder,
                            onValueChange = { checkInReminder = it },
                            label = { Text("Check-In Reminder") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = checkOutReminder,
                            onValueChange = { checkOutReminder = it },
                            label = { Text("Check-Out Reminder") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Button(
                        onClick = {
                            onSaveConfig(
                                config.copy(
                                    jobCompanyName = jobCompanyName.trim(),
                                    salaryMode = salaryMode.name,
                                    monthlyBasicSalary = (monthlyBasicText.toDoubleOrNull() ?: config.monthlyBasicSalary).coerceAtLeast(0.0),
                                    dailySalaryRate = (dailyRateText.toDoubleOrNull() ?: config.dailySalaryRate).coerceAtLeast(0.0),
                                    workingDaysPerMonth = (workingDaysText.toLongOrNull() ?: config.workingDaysPerMonth).coerceIn(1L, 31L),
                                    dailyCalcMethod = dailyCalcMethod.name,
                                    halfDayWeight = (halfDayWeightText.toDoubleOrNull() ?: 0.5).coerceIn(0.0, 1.0),
                                    paidLeavePaid = paidLeavePaid,
                                    weeklyOffPaid = weeklyOffPaid,
                                    publicHolidayPaid = publicHolidayPaid,
                                    standardDailyHours = (standardHoursText.toDoubleOrNull() ?: 8.0).coerceIn(1.0, 24.0),
                                    overtimeHourlyRate = (overtimeRateText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                                    manualOtherDeductions = (manualOtherDeductionsText.toDoubleOrNull() ?: 0.0).coerceAtLeast(0.0),
                                    manualDeductionsIncludeAttendance = manualIncludesAttendance,
                                    autoAbsentEnabled = autoAbsentEnabled,
                                    checkInReminderTime = checkInReminder.trim().ifBlank { "09:00" },
                                    checkOutReminderTime = checkOutReminder.trim().ifBlank { "18:00" }
                                )
                            )
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("save_salary_config_btn")
                    ) {
                        Text("Save Salary & Attendance Rules")
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (showSalarySlipDialog) {
        val monthAdvances = remember(advances, selectedYearMonth) {
            advances.filter { it.salaryYearMonth == selectedYearMonth }
        }
        val slipData = remember(
            selectedYearMonth,
            summary,
            salary,
            config,
            monthAdvances,
            advances,
            salaryApprovedForMonth,
            fallbackEmployeeName
        ) {
            SalarySlipPdfGenerator.buildSalarySlipData(
                yearMonth = selectedYearMonth,
                summary = summary,
                salary = salary,
                config = config,
                advancesInMonth = monthAdvances,
                isApprovedToBank = salaryApprovedForMonth,
                fallbackEmployeeName = fallbackEmployeeName,
                allAdvances = advances
            )
        }
        OfficialSalarySlipDialog(
            slip = slipData,
            hasProfileInfo = config.hasSlipProfileInfo,
            onDismiss = { showSalarySlipDialog = false },
            onEditProfile = {
                showSalarySlipDialog = false
                showEditSlipProfileDialog = true
            },
            onPrint = { slip ->
                runCatching {
                    val pdf = SalarySlipPdfGenerator.generateSalarySlipPdf(context, slip)
                    SalarySlipPdfGenerator.printSalarySlipPdf(
                        context = context,
                        pdfFile = pdf,
                        jobName = "Salary_Slip_${slip.yearMonth}"
                    )
                }.onFailure {
                    onShowMessage("Salary Slip print failed: ${it.localizedMessage}")
                }
            },
            onShare = { slip ->
                runCatching {
                    val pdf = SalarySlipPdfGenerator.generateSalarySlipPdf(context, slip)
                    SalarySlipPdfGenerator.shareSalarySlipPdf(
                        context = context,
                        pdfFile = pdf,
                        chooserTitle = "Share Official Salary Slip PDF"
                    )
                }.onFailure {
                    onShowMessage("Salary Slip PDF failed: ${it.localizedMessage}")
                }
            }
        )
    }

    if (showEditSlipProfileDialog) {
        EditSalarySlipProfileDialog(
            config = config,
            onDismiss = {
                showEditSlipProfileDialog = false
                showSalarySlipDialog = true
            },
            onSave = { updated ->
                onSaveConfig(updated)
                showEditSlipProfileDialog = false
                showSalarySlipDialog = true
                onShowMessage("Salary slip profile saved.")
            }
        )
    }
}

@Composable
private fun PolicySwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AttendanceReportsTab(
    state: AttendanceUiState.Success,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val wealthColors = LocalWealthColors.current
    var selectedReport by remember { mutableStateOf(AttendanceReportType.MONTHLY) }

    val reportData = remember(selectedReport, state.selectedYearMonth, state.records, state.salaryConfig, state.salaryAdvances) {
        AttendanceCalculator.buildAttendanceReport(
            reportType = selectedReport,
            yearMonth = state.selectedYearMonth,
            allRecords = state.records,
            config = state.salaryConfig,
            advances = state.salaryAdvances
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Attendance Reminders
        item {
            SectionHeader(
                title = "Attendance Reminders",
                subtitle = "Check-in, check-out, missing days & monthly summary"
            )
        }
        items(state.reminders, key = { it.id }) { alert ->
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = if (alert.urgent) wealthColors.loss.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                border = BorderStroke(
                    1.dp,
                    if (alert.urgent) wealthColors.loss.copy(alpha = 0.35f) else MaterialTheme.colorScheme.outlineVariant
                ),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Outlined.NotificationsActive,
                        contentDescription = null,
                        tint = if (alert.urgent) wealthColors.loss else wealthColors.gold,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(alert.title, style = MaterialTheme.typography.titleSmall)
                        Text(
                            alert.subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        // Exportable Reports (PDF & Excel)
        item {
            Spacer(Modifier.height(4.dp))
            SectionHeader(
                title = "Attendance & Salary Reports",
                subtitle = "Export any report as PDF or Excel (.xlsx)"
            )
            Spacer(Modifier.height(8.dp))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                items(AttendanceReportType.entries) { type ->
                    FilterChip(
                        selected = selectedReport == type,
                        onClick = { selectedReport = type },
                        label = { Text(type.title) },
                        modifier = Modifier.testTag("attendance_report_chip_${type.name.lowercase()}")
                    )
                }
            }
        }

        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(reportData.title, style = MaterialTheme.typography.titleMedium)
                    Text(
                        reportData.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    reportData.summaryMetrics.chunked(2).forEach { pair ->
                        Row(modifier = Modifier.fillMaxWidth()) {
                            pair.forEach { (k, v) ->
                                MetricMiniTile(k, v, modifier = Modifier.weight(1f))
                            }
                            if (pair.size == 1) Spacer(Modifier.weight(1f))
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = {
                                runCatching {
                                    val pdf = ReportExporter.exportToPdf(context, reportData)
                                    ReportExporter.shareFile(context, pdf, "application/pdf", "Share Attendance PDF")
                                }.onFailure {
                                    onShowMessage("PDF export failed: ${it.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_attendance_pdf_btn")
                        ) {
                            Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export PDF")
                        }
                        OutlinedButton(
                            onClick = {
                                runCatching {
                                    val xlsx = ReportExporter.exportToExcelXlsx(context, reportData)
                                    ReportExporter.shareFile(
                                        context,
                                        xlsx,
                                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                        "Share Attendance Excel"
                                    )
                                }.onFailure {
                                    onShowMessage("Excel export failed: ${it.localizedMessage}")
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("export_attendance_xlsx_btn")
                        ) {
                            Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export Excel")
                        }
                    }
                }
            }
        }

        // Report Preview Rows
        items(reportData.rows.take(15)) { row ->
            WealthCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = row.firstOrNull().orEmpty(),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = row.drop(1).dropLast(1).joinToString(" • "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (row.size > 1) {
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = row.last(),
                            style = MoneySmallStyle.copy(fontWeight = FontWeight.SemiBold)
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }
}
