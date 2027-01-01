package com.example.notifications

import android.content.Context
import com.example.domain.InrFormatter
import com.example.domain.RecurringAlertScheduler

/**
 * Local preference & deduplication store for recurring 3-day advance SIP, FD interest payout,
 * and EMI notifications. Keeps per-day dispatch keys and 1-day snooze entries cleanly separated
 * from Firestore data so background WorkManager checks never spam duplicate alerts.
 */
object ReminderNotificationPrefs {
    private const val PREFS_NAME = "money_manager_due_notifications"
    private const val KEY_ENABLED = "notifications_enabled"
    private const val KEY_LEAD_DAYS = "lead_days"
    private const val KEY_REMINDER_HOUR = "reminder_hour"
    private const val KEY_LAST_CHECK_MS = "last_check_ms"
    private const val PREFIX_NOTIFIED = "notified_"
    private const val PREFIX_SNOOZED = "snoozed_"

    private fun prefs(context: Context) =
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean =
        prefs(context).getBoolean(KEY_ENABLED, true)

    fun setEnabled(context: Context, enabled: Boolean) {
        prefs(context).edit().putBoolean(KEY_ENABLED, enabled).apply()
    }

    fun getLeadDays(context: Context): Int =
        prefs(context).getInt(KEY_LEAD_DAYS, RecurringAlertScheduler.DEFAULT_LEAD_DAYS).coerceIn(1, 7)

    fun setLeadDays(context: Context, days: Int) {
        prefs(context).edit().putInt(KEY_LEAD_DAYS, days.coerceIn(1, 7)).apply()
    }

    fun getReminderHour(context: Context): Int =
        prefs(context).getInt(KEY_REMINDER_HOUR, RecurringAlertScheduler.DEFAULT_REMINDER_HOUR).coerceIn(6, 22)

    fun setReminderHour(context: Context, hour: Int) {
        prefs(context).edit().putInt(KEY_REMINDER_HOUR, hour.coerceIn(6, 22)).apply()
    }

    fun recordLastCheck(context: Context, nowMs: Long = System.currentTimeMillis()) {
        prefs(context).edit().putLong(KEY_LAST_CHECK_MS, nowMs).apply()
    }

    fun getLastCheckMs(context: Context): Long =
        prefs(context).getLong(KEY_LAST_CHECK_MS, 0L)

    fun getLastNotifiedMap(context: Context): Map<String, String> {
        val all = prefs(context).all
        val out = mutableMapOf<String, String>()
        all.forEach { (key, value) ->
            if (key.startsWith(PREFIX_NOTIFIED) && value is String) {
                out[key.removePrefix(PREFIX_NOTIFIED)] = value
            }
        }
        return out
    }

    fun markNotifiedToday(context: Context, dedupeKey: String, todayIso: String = InrFormatter.todayIso()) {
        prefs(context).edit().putString("$PREFIX_NOTIFIED$dedupeKey", todayIso).apply()
    }

    fun getSnoozedUntilMap(context: Context): Map<String, String> {
        val all = prefs(context).all
        val out = mutableMapOf<String, String>()
        all.forEach { (key, value) ->
            if (key.startsWith(PREFIX_SNOOZED) && value is String) {
                out[key.removePrefix(PREFIX_SNOOZED)] = value
            }
        }
        return out
    }

    fun snoozeOneDay(context: Context, dedupeKey: String, todayIso: String = InrFormatter.todayIso()): String {
        val tomorrowIso = InrFormatter.addDaysIso(todayIso, 1)
        prefs(context).edit().putString("$PREFIX_SNOOZED$dedupeKey", tomorrowIso).apply()
        return tomorrowIso
    }

    fun clearSnooze(context: Context, dedupeKey: String) {
        prefs(context).edit().remove("$PREFIX_SNOOZED$dedupeKey").apply()
    }
}
