package com.example.attendance

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.util.Log
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.AttendanceAuditAction
import com.example.data.model.AttendanceStatus
import com.example.data.model.GpsTrackingStatus
import com.example.data.model.WorkplaceLocation
import com.example.domain.AttendanceCalculator
import com.example.domain.InrFormatter
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val TAG = "PersonalGeofence"
private const val PREFS_NAME = "personal_gps_attendance_prefs"
private const val KEY_LAST_CHECK_TIME = "last_check_time"
private const val KEY_LAST_STATUS_DETAIL = "last_status_detail"
private const val KEY_LAST_EXIT_PENDING_MS = "last_exit_pending_ms"
private const val EXIT_GRACE_MS = 3 * 60 * 1000L // 3-min grace to ignore brief GPS signal loss

data class GpsVerificationResult(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val matchedWorkplace: WorkplaceLocation?,
    val nearestWorkplace: WorkplaceLocation?,
    val nearestDistanceMeters: Double?
)

object GeofenceManager {

    fun hasForegroundLocationPermission(context: Context): Boolean {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        return fine || coarse
    }

    fun hasFineLocationPermission(context: Context): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundLocationPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return hasForegroundLocationPermission(context)
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isLocationEnabled(context: Context): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    fun readBaseTrackingStatus(context: Context, workplaces: List<WorkplaceLocation>): GpsTrackingStatus {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val fg = hasForegroundLocationPermission(context)
        val bg = hasBackgroundLocationPermission(context)
        val gpsOn = isLocationEnabled(context)
        val enabledCount = workplaces.count { it.geofenceEnabled }
        val detail = when {
            !fg -> "Location permission disabled. Automatic GPS attendance is paused."
            !gpsOn -> "Device GPS/Location is turned off. Enable GPS to verify workplace arrival."
            enabledCount == 0 -> "Add and enable a workplace location to activate automatic geofencing."
            !bg && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                "Foreground GPS active. Allow 'All the time' background location for closed-app geofencing."
            else -> prefs.getString(KEY_LAST_STATUS_DETAIL, "Monitoring $enabledCount workplace geofence(s).")
                ?: "Monitoring $enabledCount workplace geofence(s)."
        }
        return GpsTrackingStatus(
            hasForegroundPermission = fg,
            hasBackgroundPermission = bg,
            gpsEnabled = gpsOn,
            activeGeofenceCount = if (fg && gpsOn) enabledCount else 0,
            lastCheckTimeLabel = prefs.getString(KEY_LAST_CHECK_TIME, "Not checked yet") ?: "Not checked yet",
            statusDetail = detail
        )
    }

    fun recordLastCheck(context: Context, detail: String) {
        val stamp = SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date())
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_CHECK_TIME, stamp)
            .putString(KEY_LAST_STATUS_DETAIL, detail)
            .apply()
    }

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val res = FloatArray(1)
        Location.distanceBetween(lat1, lng1, lat2, lng2, res)
        return res[0].toDouble()
    }

    @SuppressLint("MissingPermission")
    suspend fun getCurrentGpsLocation(context: Context): Result<Location> {
        if (!hasForegroundLocationPermission(context)) {
            return Result.failure(SecurityException("Location permission is not granted."))
        }
        if (!isLocationEnabled(context)) {
            return Result.failure(IllegalStateException("Device GPS / Location services are turned off."))
        }
        return try {
            val client = LocationServices.getFusedLocationProviderClient(context)
            val cts = CancellationTokenSource()
            val loc = client.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, cts.token).await()
                ?: client.lastLocation.await()
            if (loc != null && loc.accuracy > 0f) {
                Result.success(loc)
            } else {
                Result.failure(IllegalStateException("Unable to acquire a valid GPS fix. Move near an open window and retry."))
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch GPS location", e)
            Result.failure(e)
        }
    }

    suspend fun verifyAgainstWorkplaces(
        context: Context,
        workplaces: List<WorkplaceLocation>
    ): Result<GpsVerificationResult> {
        val locRes = getCurrentGpsLocation(context)
        val loc = locRes.getOrElse { return Result.failure(it) }
        var nearest: WorkplaceLocation? = null
        var minDist: Double? = null
        var matched: WorkplaceLocation? = null

        for (wp in workplaces) {
            val d = distanceMeters(loc.latitude, loc.longitude, wp.latitude, wp.longitude)
            if (minDist == null || d < minDist) {
                minDist = d
                nearest = wp
            }
            if (d <= wp.radiusMeters && matched == null) {
                matched = wp
            }
        }

        val summary = if (matched != null) {
            "Verified inside ${matched.name} (${minDist?.toInt() ?: 0}m away, ±${loc.accuracy.toInt()}m)"
        } else if (nearest != null && minDist != null) {
            "Outside ${nearest.name} (${minDist.toInt()}m away; allowed ${nearest.radiusMeters.toInt()}m)"
        } else {
            "GPS acquired (${String.format(Locale.US, "%.5f", loc.latitude)}, ${String.format(Locale.US, "%.5f", loc.longitude)})"
        }
        recordLastCheck(context, summary)

        return Result.success(
            GpsVerificationResult(
                latitude = loc.latitude,
                longitude = loc.longitude,
                accuracyMeters = loc.accuracy.toDouble(),
                matchedWorkplace = matched,
                nearestWorkplace = nearest,
                nearestDistanceMeters = minDist
            )
        )
    }

    private fun geofencePendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, GeofenceBroadcastReceiver::class.java)
        val flags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        return PendingIntent.getBroadcast(context, 4401, intent, flags)
    }

    @SuppressLint("MissingPermission")
    suspend fun registerWorkplaces(context: Context, workplaces: List<WorkplaceLocation>): Result<Int> {
        if (!hasFineLocationPermission(context)) {
            return Result.failure(SecurityException("Precise location permission is required for geofencing."))
        }
        val geofencingClient = LocationServices.getGeofencingClient(context)
        val pendingIntent = geofencePendingIntent(context)
        return try {
            try {
                geofencingClient.removeGeofences(pendingIntent).await()
            } catch (_: Exception) {
                // Ignore if none registered yet
            }
            val enabled = workplaces.filter { it.geofenceEnabled && it.id.isNotBlank() }
            if (enabled.isEmpty()) {
                recordLastCheck(context, "No active workplace geofences.")
                return Result.success(0)
            }
            val geofences = enabled.map { wp ->
                Geofence.Builder()
                    .setRequestId(wp.id)
                    .setCircularRegion(wp.latitude, wp.longitude, wp.radiusMeters.toFloat().coerceIn(30f, 5000f))
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setLoiteringDelay(180_000) // 3 min dwell confirmation
                    .setTransitionTypes(
                        Geofence.GEOFENCE_TRANSITION_ENTER or
                            Geofence.GEOFENCE_TRANSITION_DWELL or
                            Geofence.GEOFENCE_TRANSITION_EXIT
                    )
                    .build()
            }
            val request = GeofencingRequest.Builder()
                .setInitialTrigger(GeofencingRequest.INITIAL_TRIGGER_ENTER or GeofencingRequest.INITIAL_TRIGGER_DWELL)
                .addGeofences(geofences)
                .build()
            geofencingClient.addGeofences(request, pendingIntent).await()
            recordLastCheck(context, "Registered ${geofences.size} workplace geofence(s).")
            Result.success(geofences.size)
        } catch (e: Exception) {
            Log.e(TAG, "Geofence registration failed", e)
            Result.failure(e)
        }
    }
}

class GeofenceBroadcastReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val event = GeofencingEvent.fromIntent(intent) ?: return
        if (event.hasError()) {
            Log.w(TAG, "GeofencingEvent error code=${event.errorCode}")
            return
        }
        val uid = Firebase.auth.currentUser?.uid ?: return
        val triggerLoc = event.triggeringLocation
        if (triggerLoc == null || triggerLoc.accuracy <= 0f || triggerLoc.accuracy > 250f) {
            // Never mark attendance without valid GPS evidence
            Log.w(TAG, "Ignoring geofence transition without valid GPS accuracy.")
            return
        }
        val transition = event.geofenceTransition
        val workplaceId = event.triggeringGeofences?.firstOrNull()?.requestId ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val dbId = context.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(dbId)
                val userDoc = db.collection("users").document(uid)
                val wpSnap = userDoc.collection("workplaces").document(workplaceId).get().await()
                val wp = wpSnap.toObject(WorkplaceLocation::class.java) ?: return@launch

                val today = InrFormatter.todayIso()
                val nowHHmm = AttendanceCalculator.currentTimeHHmm()
                val attRef = userDoc.collection("attendance").document(today)
                val existingSnap = attRef.get().await()
                val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

                when (transition) {
                    Geofence.GEOFENCE_TRANSITION_ENTER, Geofence.GEOFENCE_TRANSITION_DWELL -> {
                        // Clear any pending transient GPS exit marker
                        prefs.edit().remove(KEY_LAST_EXIT_PENDING_MS).apply()
                        val dist = GeofenceManager.distanceMeters(
                            triggerLoc.latitude, triggerLoc.longitude, wp.latitude, wp.longitude
                        )
                        if (dist > wp.radiusMeters + triggerLoc.accuracy.coerceAtMost(30f)) return@launch

                        if (!existingSnap.exists()) {
                            val late = AttendanceCalculator.isLateArrival(nowHHmm, wp)
                            val batch = db.batch()
                            batch.set(
                                attRef,
                                mapOf(
                                    "userId" to uid,
                                    "date" to today,
                                    "status" to AttendanceStatus.PRESENT.name,
                                    "checkInTime" to nowHHmm,
                                    "checkOutTime" to "",
                                    "workingHours" to 0.0,
                                    "overtimeHours" to 0.0,
                                    "jobName" to wp.name.take(100),
                                    "notes" to "Automatic GPS geofence check-in",
                                    "locationLabel" to wp.name.take(120),
                                    "workplaceId" to workplaceId,
                                    "gpsVerified" to true,
                                    "gpsLat" to triggerLoc.latitude,
                                    "gpsLng" to triggerLoc.longitude,
                                    "gpsAccuracyMeters" to triggerLoc.accuracy.toDouble(),
                                    "lateArrival" to late,
                                    "earlyDeparture" to false,
                                    "autoMarked" to true,
                                    "manualCorrectionNote" to "",
                                    "createdAt" to FieldValue.serverTimestamp(),
                                    "updatedAt" to FieldValue.serverTimestamp()
                                )
                            )
                            val audRef = userDoc.collection("attendance_audit").document()
                            batch.set(
                                audRef,
                                mapOf(
                                    "userId" to uid,
                                    "date" to today,
                                    "action" to AttendanceAuditAction.GPS_CHECK_IN.name,
                                    "previousStatus" to "",
                                    "newStatus" to AttendanceStatus.PRESENT.name,
                                    "details" to "Auto GPS check-in at ${wp.name} (±${triggerLoc.accuracy.toInt()}m)",
                                    "createdAt" to FieldValue.serverTimestamp()
                                )
                            )
                            batch.commit().await()
                            GeofenceManager.recordLastCheck(context, "Auto GPS Check-In at ${wp.name} ($nowHHmm)")
                        }
                    }

                    Geofence.GEOFENCE_TRANSITION_EXIT -> {
                        if (existingSnap.exists()) {
                            val checkIn = existingSnap.getString("checkInTime").orEmpty()
                            if (checkIn.isNotBlank()) {
                                val firstExitMs = prefs.getLong(KEY_LAST_EXIT_PENDING_MS, 0L)
                                val nowMs = System.currentTimeMillis()
                                if (firstExitMs == 0L) {
                                    // Record initial exit timestamp; ignore brief GPS glitches
                                    prefs.edit().putLong(KEY_LAST_EXIT_PENDING_MS, nowMs).apply()
                                }
                                if (firstExitMs == 0L || nowMs - firstExitMs >= EXIT_GRACE_MS) {
                                    val hrs = AttendanceCalculator.calculateWorkingHours(checkIn, nowHHmm)
                                    val ot = AttendanceCalculator.calculateOvertimeHours(hrs, 8.0)
                                    val early = AttendanceCalculator.isEarlyDeparture(nowHHmm, wp)
                                    val batch = db.batch()
                                    batch.update(
                                        attRef,
                                        mapOf(
                                            "checkOutTime" to nowHHmm,
                                            "workingHours" to hrs,
                                            "overtimeHours" to ot,
                                            "earlyDeparture" to early,
                                            "updatedAt" to FieldValue.serverTimestamp()
                                        )
                                    )
                                    val audRef = userDoc.collection("attendance_audit").document()
                                    batch.set(
                                        audRef,
                                        mapOf(
                                            "userId" to uid,
                                            "date" to today,
                                            "action" to AttendanceAuditAction.GPS_CHECK_OUT.name,
                                            "previousStatus" to (existingSnap.getString("status") ?: "PRESENT"),
                                            "newStatus" to (existingSnap.getString("status") ?: "PRESENT"),
                                            "details" to "Auto GPS check-out leaving ${wp.name} ($nowHHmm, ${String.format(Locale.US, "%.2f", hrs)} hrs)",
                                            "createdAt" to FieldValue.serverTimestamp()
                                        )
                                    )
                                    batch.commit().await()
                                    GeofenceManager.recordLastCheck(context, "Auto GPS Check-Out at ${wp.name} ($nowHHmm)")
                                }
                            }
                        }
                    }
                }
            } catch (e: Exception) {
                Log.e(TAG, "Geofence transition write failed", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}
