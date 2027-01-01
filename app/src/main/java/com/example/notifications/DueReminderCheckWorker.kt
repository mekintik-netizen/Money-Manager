package com.example.notifications

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.example.R
import com.example.data.model.Investment
import com.example.data.model.InvestmentReminder
import com.example.data.model.InvestmentTransaction
import com.example.domain.InrFormatter
import com.example.domain.RecurringAlertScheduler
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * Daily Jetpack WorkManager worker that reads the signed-in user's SIP holdings,
 * Fixed Deposit holdings, and EMI/custom reminders from Firestore, then dispatches
 * 3-day advance notifications without requiring restricted exact-alarm permissions.
 */
class DueReminderCheckWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!ReminderNotificationPrefs.isEnabled(applicationContext)) {
            return Result.success()
        }
        if (!DueNotificationDispatcher.hasNotificationPermission(applicationContext)) {
            return Result.success()
        }

        val uid = Firebase.auth.currentUser?.uid ?: return Result.success()

        return try {
            val dbId = applicationContext.getString(R.string.firestore_database_id)
            val db = FirebaseFirestore.getInstance(dbId)
            val userDoc = db.collection("users").document(uid)

            val investments = userDoc.collection("investments").get().await()
                .toObjects(Investment::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val transactions = userDoc.collection("transactions").get().await()
                .toObjects(InvestmentTransaction::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)
            val reminders = userDoc.collection("reminders").get().await()
                .toObjects(InvestmentReminder::class.java, DocumentSnapshot.ServerTimestampBehavior.ESTIMATE)

            val todayIso = InrFormatter.todayIso()
            val leadDays = ReminderNotificationPrefs.getLeadDays(applicationContext)
            val alerts = RecurringAlertScheduler.computeUpcomingAlerts(
                todayIso = todayIso,
                investments = investments,
                transactions = transactions,
                reminders = reminders,
                leadDays = leadDays
            )

            DueNotificationDispatcher.dispatchUpcomingNotifications(
                context = applicationContext,
                alerts = alerts,
                todayIso = todayIso
            )
            ReminderNotificationPrefs.recordLastCheck(applicationContext)
            Result.success()
        } catch (e: Exception) {
            Log.w(TAG, "Due reminder check failed; will retry", e)
            if (runAttemptCount < 3) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val TAG = "DueReminderWorker"
        private const val UNIQUE_PERIODIC_WORK = "daily_sip_fd_emi_due_check"

        fun scheduleDailyCheck(context: Context) {
            val appCtx = context.applicationContext
            if (!ReminderNotificationPrefs.isEnabled(appCtx)) {
                cancelDailyCheck(appCtx)
                return
            }

            val targetHour = ReminderNotificationPrefs.getReminderHour(appCtx)
            val initialDelayMs = computeInitialDelayToHourMillis(targetHour)
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<DueReminderCheckWorker>(24, TimeUnit.HOURS)
                .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(appCtx).enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                request
            )
        }

        fun cancelDailyCheck(context: Context) {
            WorkManager.getInstance(context.applicationContext).cancelUniqueWork(UNIQUE_PERIODIC_WORK)
        }

        fun runImmediateCheckNow(context: Context) {
            val appCtx = context.applicationContext
            val request = OneTimeWorkRequestBuilder<DueReminderCheckWorker>().build()
            WorkManager.getInstance(appCtx).enqueue(request)
        }

        internal fun computeInitialDelayToHourMillis(targetHour: Int, nowMillis: Long = System.currentTimeMillis()): Long {
            val now = Calendar.getInstance().apply { timeInMillis = nowMillis }
            val next = Calendar.getInstance().apply {
                timeInMillis = nowMillis
                set(Calendar.HOUR_OF_DAY, targetHour.coerceIn(0, 23))
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }
            if (!next.after(now)) {
                next.add(Calendar.DAY_OF_YEAR, 1)
            }
            return (next.timeInMillis - nowMillis).coerceAtLeast(60_000L)
        }
    }
}
