package com.example.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.example.MainActivity
import com.example.R
import com.example.data.model.ReminderType
import com.example.domain.InrFormatter
import com.example.domain.RecurringAlertScheduler
import com.example.domain.UpcomingDueAlert

object DueNotificationDispatcher {

    const val CHANNEL_ID = "sip_fd_emi_due_alerts"
    private const val CHANNEL_NAME = "SIP, FD Payout & EMI Reminders"
    private const val CHANNEL_DESC = "Recurring 3-day advance notifications for upcoming SIP installments, FD interest payouts, and EMIs."
    private const val GROUP_KEY = "com.example.DUE_REMINDERS_GROUP"
    const val EXTRA_OPEN_REMINDERS = "extra_open_reminders_tab"
    private const val TEST_NOTIFICATION_ID = 99001

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
                ?: return
            val existing = manager.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    CHANNEL_NAME,
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = CHANNEL_DESC
                    enableVibration(true)
                }
                manager.createNotificationChannel(channel)
            }
        }
    }

    fun hasNotificationPermission(context: Context): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    /**
     * Evaluates upcoming alerts against snooze and daily deduplication records and posts
     * actionable Android notifications for all items inside the 3-day advance window.
     */
    @SuppressLint("MissingPermission")
    fun dispatchUpcomingNotifications(
        context: Context,
        alerts: List<UpcomingDueAlert>,
        todayIso: String = InrFormatter.todayIso()
    ): Int {
        if (!ReminderNotificationPrefs.isEnabled(context)) return 0
        if (!hasNotificationPermission(context)) return 0
        ensureChannel(context)

        val snoozedMap = ReminderNotificationPrefs.getSnoozedUntilMap(context)
        val notifiedMap = ReminderNotificationPrefs.getLastNotifiedMap(context)
        val toNotify = RecurringAlertScheduler.filterDueForNotification(
            alerts = alerts,
            todayIso = todayIso,
            snoozedUntilMap = snoozedMap,
            lastNotifiedDateMap = notifiedMap
        )

        if (toNotify.isEmpty()) return 0

        val nm = NotificationManagerCompat.from(context)
        var sentCount = 0

        toNotify.take(6).forEach { alert ->
            val notificationId = stableNotificationId(alert.notificationDedupeKey)
            val contentIntent = createOpenRemindersPendingIntent(context, notificationId)
            val snoozeIntent = createSnoozePendingIntent(
                context = context,
                dedupeKey = alert.notificationDedupeKey,
                notificationId = notificationId
            )

            val amountSegment = if (alert.amount > 0.0) " • ${InrFormatter.format(alert.amount)}" else ""
            val headline = "${alert.countdownLabel}$amountSegment"
            val bodyText = buildNotificationBody(alert)

            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle(alert.title)
                .setContentText(headline)
                .setStyle(NotificationCompat.BigTextStyle().bigText("$headline\n$bodyText"))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setCategory(NotificationCompat.CATEGORY_REMINDER)
                .setAutoCancel(true)
                .setGroup(GROUP_KEY)
                .setContentIntent(contentIntent)
                .addAction(
                    android.R.drawable.ic_menu_recent_history,
                    "Snooze 1 Day",
                    snoozeIntent
                )
                .build()

            nm.notify(notificationId, notification)
            ReminderNotificationPrefs.markNotifiedToday(context, alert.notificationDedupeKey, todayIso)
            sentCount++
        }

        return sentCount
    }

    @SuppressLint("MissingPermission")
    fun sendTestNotification(context: Context): Boolean {
        if (!hasNotificationPermission(context)) return false
        ensureChannel(context)

        val leadDays = ReminderNotificationPrefs.getLeadDays(context)
        val hour = ReminderNotificationPrefs.getReminderHour(context)
        val contentIntent = createOpenRemindersPendingIntent(context, TEST_NOTIFICATION_ID)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("3-Day Due Alerts Active")
            .setContentText("Daily check at ${formatHour(hour)} • Alerts $leadDays days before SIP, FD Payout & EMI")
            .setStyle(
                NotificationCompat.BigTextStyle().bigText(
                    "You will be notified $leadDays days before upcoming SIP installments, Fixed Deposit interest payouts, and EMI due dates so your Bank Balance stays ready."
                )
            )
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setAutoCancel(true)
            .setContentIntent(contentIntent)
            .build()

        NotificationManagerCompat.from(context).notify(TEST_NOTIFICATION_ID, notification)
        return true
    }

    private fun buildNotificationBody(alert: UpcomingDueAlert): String {
        val bankNote = when (alert.reminderType) {
            ReminderType.SIP_DUE, ReminderType.SIP_MISSED ->
                "Due ${alert.dueDate}. Keep sufficient Bank Balance ready (deducts from Bank, not Salary)."
            ReminderType.EMI_DUE ->
                "EMI due ${alert.dueDate}. Tap to pay & deduct from your Bank Balance."
            ReminderType.FD_INTEREST_PAYOUT ->
                "FD interest payout expected on ${alert.dueDate}. Tap to record credit to your Bank Balance."
            ReminderType.FD_MATURITY ->
                "Fixed Deposit matures on ${alert.dueDate}. Tap to review renewal or bank credit."
            else ->
                "Scheduled for ${alert.dueDate}. ${alert.subtitle}"
        }
        return bankNote
    }

    private fun createOpenRemindersPendingIntent(context: Context, requestCode: Int): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_OPEN_REMINDERS, true)
        }
        return PendingIntent.getActivity(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createSnoozePendingIntent(
        context: Context,
        dedupeKey: String,
        notificationId: Int
    ): PendingIntent {
        val intent = Intent(context, ReminderActionReceiver::class.java).apply {
            action = ReminderActionReceiver.ACTION_SNOOZE_ONE_DAY
            putExtra(ReminderActionReceiver.EXTRA_DEDUPE_KEY, dedupeKey)
            putExtra(ReminderActionReceiver.EXTRA_NOTIFICATION_ID, notificationId)
        }
        return PendingIntent.getBroadcast(
            context,
            notificationId + 10000,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    fun stableNotificationId(dedupeKey: String): Int =
        (dedupeKey.hashCode() and 0x0FFFFFFF) + 2000

    fun formatHour(hour24: Int): String {
        val h = hour24.coerceIn(0, 23)
        val suffix = if (h >= 12) "PM" else "AM"
        val display = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }
        return "$display:00 $suffix"
    }
}
