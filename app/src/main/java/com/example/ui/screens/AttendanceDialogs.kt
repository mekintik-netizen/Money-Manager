package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.attendance.GeofenceManager
import com.example.data.model.AttendanceAuditLog
import com.example.data.model.AttendanceRecord
import com.example.data.model.AttendanceStatus
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.WorkplaceLocation
import com.example.domain.AttendanceCalculator
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun attendanceStatusColor(status: AttendanceStatus): Color = when (status) {
    AttendanceStatus.PRESENT -> Color(0xFF15803D)       // Green: Present
    AttendanceStatus.ABSENT -> Color(0xFFDC2626)        // Red: Absent
    AttendanceStatus.HALF_DAY -> Color(0xFFD97706)      // Yellow/Amber: Half Day
    AttendanceStatus.PAID_LEAVE -> Color(0xFF2563EB)    // Blue: Paid Leave
    AttendanceStatus.UNPAID_LEAVE -> Color(0xFF0284C7)  // Deep Blue: Unpaid Leave
    AttendanceStatus.WEEKLY_OFF -> Color(0xFF64748B)    // Grey: Weekly Off
    AttendanceStatus.PUBLIC_HOLIDAY -> Color(0xFF475569)// Slate Grey: Public Holiday
}

@Composable
fun AttendanceDayEditorDialog(
    dateIso: String,
    existing: AttendanceRecord?,
    config: SalaryAttendanceConfig,
    workplaces: List<WorkplaceLocation>,
    dayAuditLogs: List<AttendanceAuditLog>,
    onDismiss: () -> Unit,
    onSave: (AttendanceRecord) -> Unit,
    onDelete: (() -> Unit)? = null
) {
    var selectedStatus by remember(existing, dateIso) {
        mutableStateOf(existing?.statusEnum ?: AttendanceStatus.PRESENT)
    }
    var checkInTime by remember(existing, dateIso) {
        mutableStateOf(
            existing?.checkInTime?.takeIf { it.isNotBlank() }
                ?: if (existing == null) config.checkInReminderTime else ""
        )
    }
    var checkOutTime by remember(existing, dateIso) {
        mutableStateOf(existing?.checkOutTime.orEmpty())
    }
    var jobName by remember(existing, dateIso) {
        mutableStateOf(existing?.jobName?.ifBlank { config.jobCompanyName } ?: config.jobCompanyName)
    }
    var locationLabel by remember(existing, dateIso) {
        mutableStateOf(existing?.locationLabel?.ifBlank { workplaces.firstOrNull()?.name.orEmpty() } ?: workplaces.firstOrNull()?.name.orEmpty())
    }
    var notes by remember(existing, dateIso) { mutableStateOf(existing?.notes.orEmpty()) }
    var correctionNote by remember(existing, dateIso) { mutableStateOf(existing?.manualCorrectionNote.orEmpty()) }

    val computedHours = remember(checkInTime, checkOutTime) {
        if (checkInTime.isNotBlank() && checkOutTime.isNotBlank()) {
            AttendanceCalculator.calculateWorkingHours(checkInTime, checkOutTime)
        } else {
            existing?.workingHours ?: 0.0
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    text = if (existing == null) "Mark Attendance" else "Edit Attendance",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = dateIso,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existing?.gpsVerified == true) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFF15803D).copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, Color(0xFF15803D).copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Outlined.VerifiedUser,
                                contentDescription = "GPS Verified",
                                tint = Color(0xFF15803D),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(
                                    text = "GPS Verified Check-In",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color(0xFF15803D)
                                )
                                Text(
                                    text = "${String.format(Locale.US, "%.5f", existing.gpsLat)}, ${String.format(Locale.US, "%.5f", existing.gpsLng)} (±${existing.gpsAccuracyMeters.toInt()}m)",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                Text("Attendance Status", style = MaterialTheme.typography.labelMedium)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AttendanceStatus.entries) { status ->
                        FilterChip(
                            selected = selectedStatus == status,
                            onClick = { selectedStatus = status },
                            label = { Text(status.displayName) },
                            modifier = Modifier.testTag("status_chip_${status.name.lowercase()}")
                        )
                    }
                }

                if (selectedStatus == AttendanceStatus.PRESENT || selectedStatus == AttendanceStatus.HALF_DAY) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = checkInTime,
                            onValueChange = { checkInTime = it },
                            label = { Text("Check-In (HH:mm)") },
                            placeholder = { Text("09:00") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attendance_checkin_input")
                        )
                        OutlinedTextField(
                            value = checkOutTime,
                            onValueChange = { checkOutTime = it },
                            label = { Text("Check-Out (HH:mm)") },
                            placeholder = { Text("18:00") },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("attendance_checkout_input")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Working Hours: ${String.format(Locale.US, "%.2f", computedHours)} hrs",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        TextButton(
                            onClick = {
                                val now = AttendanceCalculator.currentTimeHHmm()
                                if (checkInTime.isBlank()) checkInTime = now else checkOutTime = now
                            }
                        ) {
                            Text(if (checkInTime.isBlank()) "Set In = Now" else "Set Out = Now")
                        }
                    }
                }

                OutlinedTextField(
                    value = jobName,
                    onValueChange = { jobName = it },
                    label = { Text("Job / Company Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = locationLabel,
                    onValueChange = { locationLabel = it },
                    label = { Text("Location (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes") },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )

                if (existing != null) {
                    OutlinedTextField(
                        value = correctionNote,
                        onValueChange = { correctionNote = it },
                        label = { Text("Correction Reason (logged to audit history)") },
                        placeholder = { Text("e.g. Forgot phone at home / WFH approved") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (dayAuditLogs.isNotEmpty()) {
                    HorizontalDivider()
                    Text(
                        text = "Audit Trail (${dayAuditLogs.size})",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    dayAuditLogs.take(4).forEach { log ->
                        Text(
                            text = "• ${log.actionEnum.displayName}: ${log.details}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (existing != null && onDelete != null) {
                    TextButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_attendance_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Delete,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Remove Entry for $dateIso", color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val preserveGps = existing?.gpsVerified == true &&
                        selectedStatus == AttendanceStatus.PRESENT &&
                        existing.gpsAccuracyMeters > 0.0
                    val updated = AttendanceRecord(
                        id = dateIso,
                        date = dateIso,
                        status = selectedStatus.name,
                        checkInTime = if (selectedStatus == AttendanceStatus.PRESENT || selectedStatus == AttendanceStatus.HALF_DAY) {
                            checkInTime.trim()
                        } else "",
                        checkOutTime = if (selectedStatus == AttendanceStatus.PRESENT || selectedStatus == AttendanceStatus.HALF_DAY) {
                            checkOutTime.trim()
                        } else "",
                        workingHours = if (selectedStatus == AttendanceStatus.PRESENT || selectedStatus == AttendanceStatus.HALF_DAY) {
                            computedHours
                        } else 0.0,
                        overtimeHours = 0.0,
                        jobName = jobName.trim(),
                        notes = notes.trim(),
                        locationLabel = locationLabel.trim(),
                        workplaceId = existing?.workplaceId.orEmpty(),
                        gpsVerified = preserveGps,
                        gpsLat = if (preserveGps) existing?.gpsLat ?: 0.0 else 0.0,
                        gpsLng = if (preserveGps) existing?.gpsLng ?: 0.0 else 0.0,
                        gpsAccuracyMeters = if (preserveGps) existing?.gpsAccuracyMeters ?: 0.0 else 0.0,
                        lateArrival = existing?.lateArrival ?: false,
                        earlyDeparture = existing?.earlyDeparture ?: false,
                        autoMarked = false,
                        manualCorrectionNote = correctionNote.trim()
                    )
                    onSave(updated)
                },
                modifier = Modifier.testTag("save_attendance_btn")
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun AddEditWorkplaceDialog(
    existing: WorkplaceLocation?,
    onDismiss: () -> Unit,
    onSave: (WorkplaceLocation) -> Unit,
    onNeedLocationPermission: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var address by remember(existing) { mutableStateOf(existing?.address.orEmpty()) }
    var latText by remember(existing) { mutableStateOf(existing?.latitude?.takeIf { it != 0.0 }?.toString().orEmpty()) }
    var lngText by remember(existing) { mutableStateOf(existing?.longitude?.takeIf { it != 0.0 }?.toString().orEmpty()) }
    var radiusText by remember(existing) { mutableStateOf((existing?.radiusMeters ?: 100.0).toInt().toString()) }
    var checkInStart by remember(existing) { mutableStateOf(existing?.checkInStartTime ?: "09:00") }
    var checkOutEnd by remember(existing) { mutableStateOf(existing?.checkOutEndTime ?: "18:00") }
    var graceText by remember(existing) { mutableStateOf((existing?.graceMinutes ?: 15L).toString()) }
    var absentCutoff by remember(existing) { mutableStateOf(existing?.absentCutoffTime ?: "11:30") }
    var geofenceEnabled by remember(existing) { mutableStateOf(existing?.geofenceEnabled ?: true) }
    var fetchingGps by remember { mutableStateOf(false) }
    var gpsHint by remember { mutableStateOf<String?>(null) }

    val parsedLat = latText.toDoubleOrNull()
    val parsedLng = lngText.toDoubleOrNull()
    val validCoords = parsedLat != null && parsedLng != null &&
        parsedLat in -90.0..90.0 && parsedLng in -180.0..180.0 &&
        (parsedLat != 0.0 || parsedLng != 0.0)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Personal Workplace" else "Edit Workplace") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Workplace Name (e.g. Main Office)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("workplace_name_input")
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it },
                    label = { Text("Address / Area (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedButton(
                    onClick = {
                        if (!GeofenceManager.hasForegroundLocationPermission(context)) {
                            gpsHint = "Grant location permission first to capture current GPS coordinates."
                            onNeedLocationPermission()
                            return@OutlinedButton
                        }
                        scope.launch {
                            fetchingGps = true
                            gpsHint = null
                            GeofenceManager.getCurrentGpsLocation(context)
                                .onSuccess { loc ->
                                    latText = String.format(Locale.US, "%.6f", loc.latitude)
                                    lngText = String.format(Locale.US, "%.6f", loc.longitude)
                                    gpsHint = "Captured GPS (±${loc.accuracy.toInt()}m accuracy)"
                                }
                                .onFailure { err ->
                                    gpsHint = err.localizedMessage ?: "Unable to fetch GPS right now."
                                }
                            fetchingGps = false
                        }
                    },
                    enabled = !fetchingGps,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("capture_current_gps_btn")
                ) {
                    if (fetchingGps) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("Fetching GPS Fix...")
                    } else {
                        Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Use Current GPS Coordinates")
                    }
                }

                gpsHint?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("workplace_lat_input")
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier
                            .weight(1f)
                            .testTag("workplace_lng_input")
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = radiusText,
                        onValueChange = { radiusText = it },
                        label = { Text("Radius (m)") },
                        placeholder = { Text("100") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = graceText,
                        onValueChange = { graceText = it },
                        label = { Text("Grace (min)") },
                        placeholder = { Text("15") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = checkInStart,
                        onValueChange = { checkInStart = it },
                        label = { Text("Shift Start") },
                        placeholder = { Text("09:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = checkOutEnd,
                        onValueChange = { checkOutEnd = it },
                        label = { Text("Shift End") },
                        placeholder = { Text("18:00") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                OutlinedTextField(
                    value = absentCutoff,
                    onValueChange = { absentCutoff = it },
                    label = { Text("Auto-Absent Cutoff Time (HH:mm)") },
                    placeholder = { Text("11:30") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Enable Automatic Geofence", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = "Detect workplace arrival & exit within radius",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = geofenceEnabled, onCheckedChange = { geofenceEnabled = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = parsedLat ?: return@Button
                    val lng = parsedLng ?: return@Button
                    val wp = WorkplaceLocation(
                        id = existing?.id.orEmpty(),
                        name = name.trim(),
                        address = address.trim(),
                        latitude = lat,
                        longitude = lng,
                        radiusMeters = (radiusText.toDoubleOrNull() ?: 100.0).coerceIn(30.0, 5000.0),
                        checkInStartTime = checkInStart.trim().ifBlank { "09:00" },
                        checkOutEndTime = checkOutEnd.trim().ifBlank { "18:00" },
                        graceMinutes = (graceText.toLongOrNull() ?: 15L).coerceIn(0L, 180L),
                        absentCutoffTime = absentCutoff.trim().ifBlank { "11:30" },
                        geofenceEnabled = geofenceEnabled
                    )
                    onSave(wp)
                },
                enabled = name.isNotBlank() && validCoords,
                modifier = Modifier.testTag("save_workplace_btn")
            ) {
                Text("Save Workplace")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
fun BackgroundLocationDisclosureDialog(
    onDismiss: () -> Unit,
    onContinueToPermission: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        icon = {
            Icon(
                imageVector = Icons.Outlined.GpsFixed,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        title = { Text("Background Location for Auto Attendance") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "MY MONEY MANAGER uses background location solely to detect when you arrive at or leave your personal saved workplace geofences and automatically record your daily check-in and check-out even when the app is closed.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Text(
                    text = "Important Android Limitations:",
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    text = "• Automatic geofencing pauses if device GPS is disabled, permissions are revoked, or the app is force-stopped.\n" +
                        "• Aggressive battery optimization on some Android phones can delay geofence triggers.\n" +
                        "• Your coordinates stay strictly inside your private Firebase account and are never shared.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onContinueToPermission,
                modifier = Modifier.testTag("confirm_bg_location_disclosure_btn")
            ) {
                Text("Allow All the Time")
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Not Now") }
        }
    )
}
