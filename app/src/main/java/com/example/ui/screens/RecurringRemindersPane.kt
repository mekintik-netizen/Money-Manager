package com.example.ui.screens

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Snooze
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BankAccount
import com.example.data.model.Investment
import com.example.data.model.InvestmentGoal
import com.example.data.model.InvestmentReminder
import com.example.data.model.ReminderType
import com.example.domain.AlertUrgency
import com.example.domain.InrFormatter
import com.example.domain.UpcomingDueAlert
import com.example.notifications.DueNotificationDispatcher
import com.example.notifications.DueReminderCheckWorker
import com.example.notifications.ReminderNotificationPrefs
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneySmallStyle

private enum class AlertFilter(val label: String) {
    ALL("All"),
    DUE_SOON("Due ≤ 3d"),
    SIP("SIP"),
    FD_PAYOUT("FD Payout"),
    EMI("EMI")
}

@Composable
fun RecurringRemindersPane(
    upcomingAlerts: List<UpcomingDueAlert>,
    investments: List<Investment>,
    accounts: List<BankAccount>,
    reminders: List<InvestmentReminder>,
    goals: List<InvestmentGoal>,
    onAddReminder: (InvestmentReminder) -> Unit,
    onToggleReminder: (InvestmentReminder) -> Unit,
    onDeleteReminder: (String) -> Unit,
    onAddGoal: (InvestmentGoal) -> Unit,
    onDeleteGoal: (String) -> Unit,
    onSettleAlertWithBank: (UpcomingDueAlert, BankAccount) -> Unit,
    onQuickAddAccount: () -> Unit,
    onShowMessage: (String) -> Unit,
    onNotificationScheduleChanged: () -> Unit
) {
    val context = LocalContext.current
    val wealthColors = LocalWealthColors.current

    var notificationsEnabled by remember { mutableStateOf(ReminderNotificationPrefs.isEnabled(context)) }
    var hasPermission by remember { mutableStateOf(DueNotificationDispatcher.hasNotificationPermission(context)) }
    var leadDays by remember { mutableIntStateOf(ReminderNotificationPrefs.getLeadDays(context)) }
    var reminderHour by remember { mutableIntStateOf(ReminderNotificationPrefs.getReminderHour(context)) }
    var snoozeVersion by remember { mutableIntStateOf(0) }

    var selectedFilter by remember { mutableStateOf(AlertFilter.ALL) }
    var addReminderInitialType by remember { mutableStateOf<ReminderType?>(null) }
    var showAddGoal by remember { mutableStateOf(false) }
    var settlingAlert by remember { mutableStateOf<UpcomingDueAlert?>(null) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasPermission = granted || DueNotificationDispatcher.hasNotificationPermission(context)
        if (hasPermission) {
            notificationsEnabled = true
            ReminderNotificationPrefs.setEnabled(context, true)
            DueReminderCheckWorker.scheduleDailyCheck(context)
            onNotificationScheduleChanged()
            onShowMessage("3-day recurring alerts enabled (daily ${DueNotificationDispatcher.formatHour(reminderHour)}).")
        } else {
            onShowMessage("Notification permission denied. Enable notifications in Android Settings to receive alerts.")
        }
    }

    val todayIso = InrFormatter.todayIso()
    val snoozedMap = remember(snoozeVersion) { ReminderNotificationPrefs.getSnoozedUntilMap(context) }

    val filteredAlerts = remember(upcomingAlerts, selectedFilter, snoozedMap, todayIso) {
        upcomingAlerts.filter { alert ->
            when (selectedFilter) {
                AlertFilter.ALL -> true
                AlertFilter.DUE_SOON -> alert.shouldNotifyNow
                AlertFilter.SIP -> alert.reminderType == ReminderType.SIP_DUE || alert.reminderType == ReminderType.SIP_MISSED
                AlertFilter.FD_PAYOUT -> alert.reminderType == ReminderType.FD_INTEREST_PAYOUT || alert.reminderType == ReminderType.FD_MATURITY
                AlertFilter.EMI -> alert.reminderType == ReminderType.EMI_DUE
            }
        }
    }

    val urgentCount = remember(upcomingAlerts) { upcomingAlerts.count { it.shouldNotifyNow } }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. Recurring 3-Day Notification Settings & Test Controls
        item {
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
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = if (notificationsEnabled && hasPermission) {
                                    Icons.Outlined.NotificationsActive
                                } else {
                                    Icons.Outlined.NotificationsOff
                                },
                                contentDescription = "Recurring notifications status",
                                tint = if (notificationsEnabled && hasPermission) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    wealthColors.warning
                                },
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = "Recurring Due Alerts ($leadDays-Day Notice)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = if (notificationsEnabled && hasPermission) {
                                        "Active • Checks daily at ${DueNotificationDispatcher.formatHour(reminderHour)} for SIP, FD Payout & EMI"
                                    } else if (!hasPermission) {
                                        "Tap toggle to allow Android notifications"
                                    } else {
                                        "Paused • Turn on for 3-day advance alerts"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Switch(
                            checked = notificationsEnabled && hasPermission,
                            onCheckedChange = { wantEnabled ->
                                if (wantEnabled) {
                                    if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    } else {
                                        notificationsEnabled = true
                                        ReminderNotificationPrefs.setEnabled(context, true)
                                        DueReminderCheckWorker.scheduleDailyCheck(context)
                                        onNotificationScheduleChanged()
                                        onShowMessage("Daily $leadDays-day advance alerts enabled.")
                                    }
                                } else {
                                    notificationsEnabled = false
                                    ReminderNotificationPrefs.setEnabled(context, false)
                                    DueReminderCheckWorker.cancelDailyCheck(context)
                                    onShowMessage("Recurring alerts paused.")
                                }
                            },
                            modifier = Modifier.testTag("toggle_recurring_notifications")
                        )
                    }

                    HorizontalDivider()

                    // Advance Notice Window & Daily Check Hour
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Alert before:",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(1, 3, 5).forEach { days ->
                            FilterChip(
                                selected = leadDays == days,
                                onClick = {
                                    leadDays = days
                                    ReminderNotificationPrefs.setLeadDays(context, days)
                                    DueReminderCheckWorker.scheduleDailyCheck(context)
                                    onNotificationScheduleChanged()
                                    onShowMessage("Advance notice set to $days day${if (days > 1) "s" else ""} before due date.")
                                },
                                label = { Text("${days}d") }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Schedule,
                            contentDescription = null,
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        listOf(8, 9, 19).forEach { hr ->
                            FilterChip(
                                selected = reminderHour == hr,
                                onClick = {
                                    reminderHour = hr
                                    ReminderNotificationPrefs.setReminderHour(context, hr)
                                    DueReminderCheckWorker.scheduleDailyCheck(context)
                                    onShowMessage("Daily reminder check scheduled at ${DueNotificationDispatcher.formatHour(hr)}.")
                                },
                                label = { Text(DueNotificationDispatcher.formatHour(hr)) }
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                if (!hasPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                } else {
                                    val sent = DueNotificationDispatcher.sendTestNotification(context)
                                    onShowMessage(
                                        if (sent) "Test notification sent! Check your notification shade."
                                        else "Please allow notification permission first."
                                    )
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("send_test_notification_btn")
                        ) {
                            Icon(Icons.Outlined.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Test Alert", maxLines = 1)
                        }
                        Button(
                            onClick = { addReminderInitialType = ReminderType.EMI_DUE },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("add_emi_reminder_btn")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add EMI", maxLines = 1)
                        }
                    }
                }
            }
        }

        // 2. Upcoming SIP, FD Interest Payout & EMI Schedule
        item {
            SectionHeader(
                title = "Upcoming SIP, FD & EMI Alerts",
                subtitle = if (urgentCount > 0) {
                    "$urgentCount item${if (urgentCount > 1) "s" else ""} due within $leadDays days or overdue"
                } else {
                    "Auto-tracked SIPs, FD interest payouts & scheduled EMIs"
                }
            )
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(AlertFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("alert_filter_${filter.name.lowercase()}")
                    )
                }
            }
        }

        if (filteredAlerts.isEmpty()) {
            item {
                WealthCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "No upcoming alerts in this view",
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            text = "Add a monthly SIP, a Fixed Deposit with interest rate, or tap \"Add EMI\" above to receive automatic $leadDays-day advance reminders.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredAlerts, key = { "${it.alertId}_${it.dueDate}" }) { alert ->
                val snoozedUntil = snoozedMap[alert.notificationDedupeKey]
                val isSnoozedToday = !snoozedUntil.isNullOrBlank() &&
                    InrFormatter.daysBetween(todayIso, snoozedUntil) > 0L

                val accentColor = when {
                    alert.urgency == AlertUrgency.OVERDUE || alert.urgency == AlertUrgency.DUE_TODAY -> wealthColors.loss
                    alert.isInterestInflow -> wealthColors.profit
                    alert.urgency == AlertUrgency.WITHIN_LEAD_WINDOW -> wealthColors.gold
                    else -> MaterialTheme.colorScheme.primary
                }

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (alert.shouldNotifyNow) accentColor.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        1.dp,
                        if (alert.shouldNotifyNow) accentColor.copy(alpha = 0.45f)
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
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
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = accentColor.copy(alpha = 0.16f)
                                ) {
                                    Text(
                                        text = alert.countdownLabel,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = accentColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant
                                ) {
                                    Text(
                                        text = alert.reminderType.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                if (isSnoozedToday) {
                                    Text(
                                        text = "Snoozed",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (alert.amount > 0.0) {
                                Text(
                                    text = if (alert.isInterestInflow) {
                                        "+${InrFormatter.format(alert.amount)}"
                                    } else {
                                        InrFormatter.format(alert.amount)
                                    },
                                    style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                    color = accentColor
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = alert.title,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = alert.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (alert.amount > 0.0 && (alert.isBankOutflow || alert.isInterestInflow)) {
                                Button(
                                    onClick = { settlingAlert = alert },
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.AccountBalance,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Spacer(Modifier.width(6.dp))
                                    Text(
                                        text = if (alert.isInterestInflow) "Credit to Bank" else "Pay from Bank",
                                        maxLines = 1
                                    )
                                }
                            } else if (alert.reminderDocId.isNotBlank()) {
                                val matchingRem = reminders.firstOrNull { it.id == alert.reminderDocId }
                                if (matchingRem != null) {
                                    Button(
                                        onClick = { onToggleReminder(matchingRem) },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(if (matchingRem.recurringMonthly) "Done (Next Mo)" else "Mark Done")
                                    }
                                }
                            }

                            OutlinedButton(
                                onClick = {
                                    val until = ReminderNotificationPrefs.snoozeOneDay(
                                        context = context,
                                        dedupeKey = alert.notificationDedupeKey,
                                        todayIso = todayIso
                                    )
                                    snoozeVersion++
                                    onShowMessage("Snoozed \"${alert.title}\" until $until.")
                                }
                            ) {
                                Icon(Icons.Outlined.Snooze, contentDescription = "Snooze 1 day", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Snooze 1d")
                            }
                        }
                    }
                }
            }
        }

        // 3. Saved Recurring & Custom Reminders (EMI, FD Payout, SIP, Custom)
        item {
            SectionHeader(
                title = "Scheduled EMI & Custom Reminders",
                subtitle = "Monthly recurring items advance automatically when paid",
                trailing = {
                    OutlinedButton(
                        onClick = { addReminderInitialType = ReminderType.SIP_DUE },
                        modifier = Modifier.testTag("add_custom_reminder_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Reminder")
                    }
                }
            )
        }

        if (reminders.isEmpty()) {
            item {
                WealthCard {
                    Text(
                        text = "No manual EMI, FD payout, or custom reminders saved yet. Tap \"Add EMI\" or \"+ Reminder\" to schedule one.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(reminders, key = { it.id }) { rem ->
                WealthCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = rem.completed, onCheckedChange = { onToggleReminder(rem) })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rem.title, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${rem.reminderTypeEnum.displayName} • Due ${rem.dueDate}" +
                                    (if (rem.recurringMonthly) " • Monthly" else "") +
                                    if (rem.amount > 0.0) " • ${InrFormatter.format(rem.amount)}" else "",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(onClick = { onDeleteReminder(rem.id) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "Delete reminder")
                        }
                    }
                }
            }
        }

        // 4. Investment Goals (Preserved)
        item {
            SectionHeader(
                title = "Investment Goals",
                trailing = {
                    OutlinedButton(onClick = { showAddGoal = true }) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Goal")
                    }
                }
            )
        }
        items(goals, key = { it.id }) { g ->
            val pct = if (g.targetAmount > 0.0) ((g.currentAllocated / g.targetAmount) * 100.0).coerceIn(0.0, 100.0) else 0.0
            WealthCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(g.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Target ${InrFormatter.format(g.targetAmount)} by ${g.targetYear} • ${InrFormatter.formatPercent(pct)} funded",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(onClick = { onDeleteGoal(g.id) }) {
                        Icon(Icons.Outlined.Delete, contentDescription = "Delete goal")
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }

    // Add Recurring Reminder Dialog (with EMI / FD Interest Payout / SIP presets)
    val initialType = addReminderInitialType
    if (initialType != null) {
        AddRecurringReminderDialog(
            initialType = initialType,
            leadDays = leadDays,
            onDismiss = { addReminderInitialType = null },
            onSave = { reminder ->
                onAddReminder(reminder)
                addReminderInitialType = null
                onNotificationScheduleChanged()
            }
        )
    }

    // Settle SIP / EMI / FD Interest Payout directly against Bank Balance
    val alertToSettle = settlingAlert
    if (alertToSettle != null) {
        SettleAlertWithBankDialog(
            alert = alertToSettle,
            accounts = accounts,
            preferredAccountId = alertToSettle.linkedAccountId.ifBlank {
                investments.firstOrNull { it.id == alertToSettle.linkedInvestmentId }?.linkedAccountId.orEmpty()
            },
            onDismiss = { settlingAlert = null },
            onConfirm = { account ->
                onSettleAlertWithBank(alertToSettle, account)
                settlingAlert = null
            },
            onQuickAddAccount = {
                settlingAlert = null
                onQuickAddAccount()
            }
        )
    }

    if (showAddGoal) {
        AddGoalDialog(
            onDismiss = { showAddGoal = false },
            onSave = {
                onAddGoal(it)
                showAddGoal = false
            }
        )
    }
}

@Composable
private fun AddRecurringReminderDialog(
    initialType: ReminderType,
    leadDays: Int,
    onDismiss: () -> Unit,
    onSave: (InvestmentReminder) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(initialType) }
    var dueDate by remember { mutableStateOf(InrFormatter.addDaysIso(InrFormatter.todayIso(), 3)) }
    var amountText by remember { mutableStateOf("") }
    var recurring by remember {
        mutableStateOf(
            initialType == ReminderType.EMI_DUE ||
                initialType == ReminderType.SIP_DUE ||
                initialType == ReminderType.RD_DEPOSIT
        )
    }
    var notes by remember { mutableStateOf("") }

    val orderedTypes = remember {
        listOf(
            ReminderType.EMI_DUE,
            ReminderType.SIP_DUE,
            ReminderType.FD_INTEREST_PAYOUT,
            ReminderType.FD_MATURITY,
            ReminderType.RD_DEPOSIT,
            ReminderType.BOND_INTEREST,
            ReminderType.PPF_CONTRIBUTION,
            ReminderType.CUSTOM
        )
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (type) {
                    ReminderType.EMI_DUE -> "Add Upcoming EMI Reminder"
                    ReminderType.FD_INTEREST_PAYOUT -> "Add FD Interest Payout Alert"
                    ReminderType.SIP_DUE -> "Add Monthly SIP Reminder"
                    else -> "Add Recurring Reminder"
                }
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(orderedTypes) { rt ->
                        FilterChip(
                            selected = type == rt,
                            onClick = {
                                type = rt
                                if (rt == ReminderType.EMI_DUE || rt == ReminderType.SIP_DUE || rt == ReminderType.RD_DEPOSIT) {
                                    recurring = true
                                }
                            },
                            label = { Text(rt.displayName) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = {
                        Text(
                            when (type) {
                                ReminderType.EMI_DUE -> "EMI Name (e.g. Home Loan EMI) *"
                                ReminderType.FD_INTEREST_PAYOUT -> "FD Name (e.g. HDFC Quarterly FD) *"
                                else -> "Reminder Title *"
                            }
                        )
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("reminder_title_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = dueDate,
                        onValueChange = { dueDate = it },
                        label = { Text("Due Date (YYYY-MM-DD)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = amountText,
                        onValueChange = { amountText = it },
                        label = { Text("Amount (₹)") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Recurring Monthly", style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "Notifies $leadDays days before each due date",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(checked = recurring, onCheckedChange = { recurring = it })
                }
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Bank / Loan Note (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (title.isNotBlank()) {
                        onSave(
                            InvestmentReminder(
                                title = title.trim(),
                                reminderType = type.name,
                                dueDate = dueDate.trim().ifBlank { InrFormatter.todayIso() },
                                amount = amountText.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0,
                                recurringMonthly = recurring,
                                notes = notes.trim()
                            )
                        )
                    }
                },
                enabled = title.isNotBlank(),
                modifier = Modifier.testTag("save_reminder_btn")
            ) { Text("Save Alert") }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SettleAlertWithBankDialog(
    alert: UpcomingDueAlert,
    accounts: List<BankAccount>,
    preferredAccountId: String,
    onDismiss: () -> Unit,
    onConfirm: (BankAccount) -> Unit,
    onQuickAddAccount: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    var selectedAccountId by remember(accounts, preferredAccountId) {
        mutableStateOf(
            accounts.firstOrNull { it.id == preferredAccountId }?.id
                ?: accounts.firstOrNull()?.id.orEmpty()
        )
    }
    val selectedAccount = accounts.firstOrNull { it.id == selectedAccountId }
    val isCredit = alert.isInterestInflow

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (isCredit) "Credit Payout to Bank Balance" else "Pay Directly from Bank Balance")
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${alert.title} • ${InrFormatter.format(alert.amount)}",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                )
                Text(
                    text = if (isCredit) {
                        "This FD interest payout will be credited directly to your selected Bank Account."
                    } else {
                        "This ${alert.reminderType.displayName} will be deducted directly from your Bank Balance (never from Gross Salary)."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                if (accounts.isEmpty()) {
                    Text(
                        text = "No Bank Account found yet. Add a Bank Account first.",
                        style = MaterialTheme.typography.bodySmall,
                        color = wealthColors.loss
                    )
                    TextButton(onClick = onQuickAddAccount) {
                        Text("+ Add Bank Account")
                    }
                } else {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(accounts, key = { it.id }) { acct ->
                            FilterChip(
                                selected = acct.id == selectedAccountId,
                                onClick = { selectedAccountId = acct.id },
                                label = { Text("${acct.name} (${InrFormatter.formatCompact(acct.balance)})") }
                            )
                        }
                    }
                    if (selectedAccount != null) {
                        val afterBal = if (isCredit) {
                            selectedAccount.balance + alert.amount
                        } else {
                            selectedAccount.balance - alert.amount
                        }
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("Balance after:", style = MaterialTheme.typography.bodySmall)
                                Text(
                                    text = InrFormatter.format(afterBal),
                                    style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                    color = if (afterBal < 0.0) wealthColors.loss else MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { selectedAccount?.let(onConfirm) },
                enabled = selectedAccount != null
            ) {
                Text(if (isCredit) "Credit Bank" else "Confirm & Deduct")
            }
        },
        dismissButton = { OutlinedButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
