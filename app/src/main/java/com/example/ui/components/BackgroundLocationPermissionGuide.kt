package com.example.ui.components

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AccessTime
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.GpsFixed
import androidx.compose.material.icons.outlined.GpsOff
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.PhonelinkSetup
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.R
import com.example.attendance.GeofenceManager
import com.example.ui.theme.EmeraldDeep
import com.example.ui.theme.GoldBrushed
import com.example.ui.theme.GoldHighlight
import com.example.ui.theme.LocalWealthColors

data class LocationPermissionSnapshot(
    val hasFineLocation: Boolean,
    val hasCoarseLocation: Boolean,
    val hasBackgroundLocation: Boolean,
    val isDeviceLocationEnabled: Boolean,
    val requiresSeparateBackgroundStep: Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
) {
    val isApproximateOnly: Boolean get() = hasCoarseLocation && !hasFineLocation
    val isForegroundReady: Boolean get() = hasFineLocation
    val isFullyReady: Boolean
        get() = hasFineLocation && hasBackgroundLocation && isDeviceLocationEnabled

    val completedSteps: Int
        get() = when {
            !hasFineLocation -> 0
            !hasBackgroundLocation -> 1
            else -> 2
        }
}

fun readLocationPermissionSnapshot(context: Context): LocationPermissionSnapshot {
    val fine = GeofenceManager.hasFineLocationPermission(context)
    val coarse = GeofenceManager.hasForegroundLocationPermission(context)
    val bg = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        GeofenceManager.hasBackgroundLocationPermission(context)
    } else {
        fine
    }
    return LocationPermissionSnapshot(
        hasFineLocation = fine,
        hasCoarseLocation = coarse,
        hasBackgroundLocation = bg,
        isDeviceLocationEnabled = GeofenceManager.isLocationEnabled(context),
        requiresSeparateBackgroundStep = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun openAppLocationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", context.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openDeviceLocationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

/**
 * User-friendly, Google Play-compliant UI component that clearly explains why
 * fine & background location are necessary for automatic GPS workplace attendance
 * and guides the user step-by-step through granting both permissions (including
 * Android 10/11+ two-step flows, permanent denial recovery, and device GPS checks).
 */
@Composable
fun BackgroundLocationPermissionCard(
    modifier: Modifier = Modifier,
    activeGeofenceCount: Int = 0,
    lastCheckTimeLabel: String = "Not checked yet",
    onPermissionsChanged: (LocationPermissionSnapshot) -> Unit = {},
    onStatusMessage: (String) -> Unit = {},
    onSyncGeofences: (() -> Unit)? = null,
    onDismiss: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val wealthColors = LocalWealthColors.current

    var snapshot by remember { mutableStateOf(readLocationPermissionSnapshot(context)) }
    var fineRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var bgRequestedOnce by rememberSaveable { mutableStateOf(false) }
    var finePermanentlyDenied by rememberSaveable { mutableStateOf(false) }
    var bgPermanentlyDenied by rememberSaveable { mutableStateOf(false) }
    var showLimitations by rememberSaveable { mutableStateOf(false) }

    fun refreshState() {
        val latest = readLocationPermissionSnapshot(context)
        snapshot = latest
        if (latest.hasFineLocation) finePermanentlyDenied = false
        if (latest.hasBackgroundLocation) bgPermanentlyDenied = false
        onPermissionsChanged(latest)
    }

    // Automatically re-check when returning from Android Settings or Permission Dialogs
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                refreshState()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val finePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { grants ->
        fineRequestedOnce = true
        val fineGranted = grants[Manifest.permission.ACCESS_FINE_LOCATION] == true
        val coarseGranted = grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        val latest = readLocationPermissionSnapshot(context)
        snapshot = latest
        onPermissionsChanged(latest)

        if (fineGranted) {
            finePermanentlyDenied = false
            onSyncGeofences?.invoke()
            onStatusMessage(
                if (latest.hasBackgroundLocation) {
                    "Precise & background location active for automatic attendance."
                } else {
                    "Step 1 complete! Now enable Background Location for closed-app geofencing."
                }
            )
        } else {
            val canAskAgain = activity?.let {
                ActivityCompat.shouldShowRequestPermissionRationale(
                    it,
                    Manifest.permission.ACCESS_FINE_LOCATION
                )
            } ?: true
            finePermanentlyDenied = !canAskAgain
            if (coarseGranted) {
                onStatusMessage("Approximate location granted. Switch to Precise Location for 100m workplace accuracy.")
            } else {
                onStatusMessage("Location permission declined. You can grant it in Settings or mark attendance manually.")
            }
        }
    }

    val backgroundPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        bgRequestedOnce = true
        val latest = readLocationPermissionSnapshot(context)
        snapshot = latest
        onPermissionsChanged(latest)

        if (granted) {
            bgPermanentlyDenied = false
            onSyncGeofences?.invoke()
            onStatusMessage("Background location granted! Automatic workplace check-in & check-out is ready.")
        } else {
            val canAskAgain = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && activity != null) {
                ActivityCompat.shouldShowRequestPermissionRationale(
                    activity,
                    Manifest.permission.ACCESS_BACKGROUND_LOCATION
                )
            } else {
                false
            }
            bgPermanentlyDenied = !canAskAgain
            onStatusMessage("Background location not enabled yet. Foreground GPS check-in still works while the app is open.")
        }
    }

    val statusPillLabel = when {
        snapshot.isFullyReady -> "Auto GPS Active"
        snapshot.hasFineLocation && !snapshot.isDeviceLocationEnabled -> "Turn On GPS"
        snapshot.hasFineLocation -> "Step 2 Needed"
        snapshot.isApproximateOnly -> "Precise Needed"
        else -> "Setup Required"
    }
    val statusPillColor by animateColorAsState(
        targetValue = when {
            snapshot.isFullyReady -> Color(0xFF6EE7B7)
            snapshot.hasFineLocation -> GoldHighlight
            else -> Color(0xFFFCA5A5)
        },
        animationSpec = spring(),
        label = "statusPillColor"
    )

    WealthCard(
        modifier = modifier.testTag("background_location_permission_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // 1. Branded Emerald & Gold Visual Header with Animated Geofence Radar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                EmeraldDeep,
                                Color(0xFF14453A)
                            )
                        )
                    )
                    .padding(18.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        GeofenceRadarBadge(
                            isActive = snapshot.isFullyReady,
                            accentColor = statusPillColor
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = statusPillColor.copy(alpha = 0.18f),
                                border = BorderStroke(1.dp, statusPillColor.copy(alpha = 0.45f))
                            ) {
                                Text(
                                    text = statusPillLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = statusPillColor,
                                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                                )
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = stringResource(R.string.location_guide_title),
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = stringResource(R.string.location_guide_subtitle),
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.80f)
                            )
                        }
                    }

                    // Progress indicator (Step 0/2 -> 1/2 -> 2/2)
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Permission Setup: ${snapshot.completedSteps} of 2 completed",
                                style = MaterialTheme.typography.labelSmall,
                                color = GoldHighlight
                            )
                            Text(
                                text = if (activeGeofenceCount > 0) "$activeGeofenceCount active fence(s)" else "Last check: $lastCheckTimeLabel",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                        LinearProgressIndicator(
                            progress = { snapshot.completedSteps / 2f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = if (snapshot.isFullyReady) Color(0xFF6EE7B7) else GoldBrushed,
                            trackColor = Color.White.copy(alpha = 0.18f)
                        )
                    }
                }
            }

            // 2. Body: Why Background Location Is Necessary + Interactive 2-Step Permission Flow
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Why Background Location Is Necessary (Clear User-Friendly Benefits)
                Text(
                    text = "Why Background Location Is Needed",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface
                )

                PermissionReasonRow(
                    icon = Icons.Outlined.MyLocation,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = stringResource(R.string.location_reason_geofence_title),
                    description = stringResource(R.string.location_reason_geofence_body)
                )
                PermissionReasonRow(
                    icon = Icons.Outlined.AccessTime,
                    iconTint = wealthColors.gold,
                    title = stringResource(R.string.location_reason_salary_title),
                    description = stringResource(R.string.location_reason_salary_body)
                )
                PermissionReasonRow(
                    icon = Icons.Outlined.Lock,
                    iconTint = wealthColors.profit,
                    title = stringResource(R.string.location_reason_privacy_title),
                    description = stringResource(R.string.location_reason_privacy_body)
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // Step 1: Fine (Precise) Location Card
                PermissionStepCard(
                    stepNumber = 1,
                    title = stringResource(R.string.location_step1_title),
                    description = if (snapshot.isApproximateOnly) {
                        "Only Approximate location is enabled. Precise GPS is required to verify your 100m workplace boundary accurately."
                    } else {
                        stringResource(R.string.location_step1_body)
                    },
                    isGranted = snapshot.hasFineLocation,
                    isUnlocked = true,
                    grantedBadgeText = "Precise Granted",
                    actionContent = {
                        if (!snapshot.hasFineLocation) {
                            if (finePermanentlyDenied) {
                                OutlinedButton(
                                    onClick = { openAppLocationSettings(context) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_settings_for_fine_location_btn")
                                ) {
                                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.location_action_open_settings))
                                }
                            } else {
                                Button(
                                    onClick = {
                                        finePermissionLauncher.launch(
                                            arrayOf(
                                                Manifest.permission.ACCESS_FINE_LOCATION,
                                                Manifest.permission.ACCESS_COARSE_LOCATION
                                            )
                                        )
                                    },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("request_fine_location_btn")
                                ) {
                                    Icon(Icons.Outlined.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        if (snapshot.isApproximateOnly) {
                                            stringResource(R.string.location_action_upgrade_fine)
                                        } else {
                                            stringResource(R.string.location_action_grant_fine)
                                        }
                                    )
                                }
                            }
                        }
                    }
                )

                // Step 2: Background Location Card (Strictly gated after Step 1!)
                PermissionStepCard(
                    stepNumber = 2,
                    title = stringResource(R.string.location_step2_title),
                    description = stringResource(R.string.location_step2_body),
                    helperNote = if (snapshot.hasFineLocation && !snapshot.hasBackgroundLocation && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        stringResource(R.string.location_step2_android11_hint)
                    } else null,
                    isGranted = snapshot.hasBackgroundLocation,
                    isUnlocked = snapshot.hasFineLocation,
                    grantedBadgeText = "Allow All The Time",
                    actionContent = {
                        if (!snapshot.hasBackgroundLocation && snapshot.requiresSeparateBackgroundStep) {
                            if (!snapshot.hasFineLocation) {
                                Text(
                                    text = "Complete Step 1 first to unlock Background Location.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else if (bgPermanentlyDenied) {
                                OutlinedButton(
                                    onClick = { openAppLocationSettings(context) },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("open_settings_for_bg_location_btn")
                                ) {
                                    Icon(Icons.Outlined.Settings, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.location_action_open_settings))
                                }
                            } else {
                                Button(
                                    onClick = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                            backgroundPermissionLauncher.launch(
                                                Manifest.permission.ACCESS_BACKGROUND_LOCATION
                                            )
                                        }
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = EmeraldDeep,
                                        contentColor = Color.White
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .minimumInteractiveComponentSize()
                                        .testTag("request_background_location_btn")
                                ) {
                                    Icon(Icons.Outlined.PhonelinkSetup, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(8.dp))
                                    Text(stringResource(R.string.location_action_grant_bg))
                                }
                            }
                        }
                    }
                )

                // Step 3 (Conditional): Device GPS Service Turned Off Alert
                AnimatedVisibility(
                    visible = snapshot.hasFineLocation && !snapshot.isDeviceLocationEnabled,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = wealthColors.warning.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, wealthColors.warning.copy(alpha = 0.40f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.GpsOff,
                                    contentDescription = "Device GPS Off",
                                    tint = wealthColors.warning,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "Device Location (GPS) is Off",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                            }
                            Text(
                                text = "Permissions are ready, but your phone's Location toggle is turned off. Turn it on so workplace geofencing can detect arrivals.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            OutlinedButton(
                                onClick = { openDeviceLocationSettings(context) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .minimumInteractiveComponentSize()
                                    .testTag("enable_device_gps_btn")
                            ) {
                                Icon(Icons.Outlined.GpsFixed, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(stringResource(R.string.location_action_enable_gps))
                            }
                        }
                    }
                }

                // Ready Confirmation Banner + Sync Action
                AnimatedVisibility(
                    visible = snapshot.isFullyReady,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = wealthColors.profit.copy(alpha = 0.10f),
                        border = BorderStroke(1.dp, wealthColors.profit.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.VerifiedUser,
                                contentDescription = "Automatic Attendance Ready",
                                tint = wealthColors.profit,
                                modifier = Modifier.size(22.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Automatic GPS Attendance Enabled",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = wealthColors.profit
                                )
                                Text(
                                    text = "Your workplace geofences will automatically verify arrival and departure.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Expandable Android Reliability & Limitations Disclosure
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { showLimitations = !showLimitations }
                                .minimumInteractiveComponentSize()
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .testTag("toggle_location_limitations_btn"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = stringResource(R.string.location_limitations_title),
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                            Icon(
                                imageVector = if (showLimitations) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                                contentDescription = if (showLimitations) "Collapse limitations" else "Expand limitations",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        AnimatedVisibility(visible = showLimitations) {
                            Text(
                                text = stringResource(R.string.location_limitations_body),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp)
                            )
                        }
                    }
                }

                // Bottom Utility Actions (Sync Geofences & Optional Dismiss)
                if (onSyncGeofences != null || onDismiss != null) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (onDismiss != null) {
                            TextButton(
                                onClick = onDismiss,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("dismiss_location_guide_btn")
                            ) {
                                Text(
                                    if (snapshot.isFullyReady) "Done"
                                    else stringResource(R.string.location_action_use_manual)
                                )
                            }
                        }
                        if (onSyncGeofences != null && snapshot.hasFineLocation) {
                            OutlinedButton(
                                onClick = onSyncGeofences,
                                modifier = Modifier
                                    .weight(1f)
                                    .minimumInteractiveComponentSize()
                                    .testTag("sync_geofences_btn")
                            ) {
                                Text("Sync Geofences")
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * Modal Bottom Sheet presentation of [BackgroundLocationPermissionCard] for
 * guided onboarding when triggered from the Calendar tab or Workplace dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackgroundLocationPermissionSheet(
    activeGeofenceCount: Int,
    lastCheckTimeLabel: String,
    onDismiss: () -> Unit,
    onPermissionsChanged: (LocationPermissionSnapshot) -> Unit,
    onStatusMessage: (String) -> Unit,
    onSyncGeofences: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .navigationBarsPadding()
        ) {
            BackgroundLocationPermissionCard(
                activeGeofenceCount = activeGeofenceCount,
                lastCheckTimeLabel = lastCheckTimeLabel,
                onPermissionsChanged = onPermissionsChanged,
                onStatusMessage = onStatusMessage,
                onSyncGeofences = onSyncGeofences,
                onDismiss = onDismiss
            )
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GeofenceRadarBadge(
    isActive: Boolean,
    accentColor: Color
) {
    val transition = rememberInfiniteTransition(label = "radarPulse")
    val pulse by transition.animateFloat(
        initialValue = 0.55f,
        targetValue = 1.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseRadius"
    )

    Box(
        modifier = Modifier.size(58.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(58.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension / 2f
            drawCircle(
                color = accentColor.copy(alpha = 0.16f),
                radius = maxR * 0.78f,
                center = center
            )
            if (!isActive) {
                drawCircle(
                    color = accentColor.copy(alpha = (1f - pulse) * 0.65f),
                    radius = maxR * pulse,
                    center = center,
                    style = Stroke(width = 2.dp.toPx())
                )
            } else {
                drawCircle(
                    color = accentColor.copy(alpha = 0.5f),
                    radius = maxR * 0.92f,
                    center = center,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
        }
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(accentColor.copy(alpha = 0.22f), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isActive) Icons.Filled.CheckCircle else Icons.Outlined.GpsFixed,
                contentDescription = if (isActive) "Automatic GPS Ready" else "Configure GPS Attendance",
                tint = accentColor,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun PermissionReasonRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .background(iconTint.copy(alpha = 0.12f), RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(20.dp)
            )
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun PermissionStepCard(
    stepNumber: Int,
    title: String,
    description: String,
    isGranted: Boolean,
    isUnlocked: Boolean,
    grantedBadgeText: String,
    helperNote: String? = null,
    actionContent: @Composable () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    val borderColor by animateColorAsState(
        targetValue = when {
            isGranted -> wealthColors.profit.copy(alpha = 0.45f)
            isUnlocked -> MaterialTheme.colorScheme.primary.copy(alpha = 0.40f)
            else -> MaterialTheme.colorScheme.outlineVariant
        },
        animationSpec = spring(),
        label = "stepBorderColor"
    )
    val bgColor = when {
        isGranted -> wealthColors.profit.copy(alpha = 0.06f)
        isUnlocked -> MaterialTheme.colorScheme.surface
        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(28.dp)
                            .background(
                                color = when {
                                    isGranted -> wealthColors.profit
                                    isUnlocked -> MaterialTheme.colorScheme.primary
                                    else -> MaterialTheme.colorScheme.outline
                                },
                                shape = CircleShape
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isGranted) {
                            Icon(
                                imageVector = Icons.Filled.CheckCircle,
                                contentDescription = "Completed",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = stepNumber.toString(),
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = if (isUnlocked || isGranted) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }

                if (isGranted) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = wealthColors.profit.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = grantedBadgeText,
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.profit,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }

            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (!helperNote.isNullOrBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = helperNote,
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)
                    )
                }
            }

            actionContent()
        }
    }
}
