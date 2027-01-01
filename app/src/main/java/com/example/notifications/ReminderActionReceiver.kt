package com.example.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import com.example.domain.InrFormatter

/**
 * Handles inline notification actions (Snooze 1 Day) directly from the Android notification shade.
 */
class ReminderActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_SNOOZE_ONE_DAY) return
        val dedupeKey = intent.getStringExtra(EXTRA_DEDUPE_KEY).orEmpty()
        val notificationId = intent.getIntExtra(EXTRA_NOTIFICATION_ID, -1)

        if (dedupeKey.isNotBlank()) {
            ReminderNotificationPrefs.snoozeOneDay(
                context = context,
                dedupeKey = dedupeKey,
                todayIso = InrFormatter.todayIso()
            )
        }
        if (notificationId >= 0) {
            NotificationManagerCompat.from(context).cancel(notificationId)
        }
    }

    companion object {
        const val ACTION_SNOOZE_ONE_DAY = "com.example.notifications.ACTION_SNOOZE_ONE_DAY"
        const val EXTRA_DEDUPE_KEY = "extra_dedupe_key"
        const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    }
}
