package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.ScheduleSend
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.AdvancePaymentMode
import com.example.data.model.SalaryAdvance
import com.example.data.model.SalaryBreakdown
import com.example.domain.AdvanceEmiCalculator
import com.example.domain.AdvanceEmiInputMode
import com.example.domain.AdvanceEmiPlanSummary
import com.example.domain.AttendanceCalculator
import com.example.domain.InrFormatter
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.theme.MoneySmallStyle
import java.util.Locale

@Composable
internal fun SalaryAdvancePane(
    selectedYearMonth: String,
    salary: SalaryBreakdown,
    allAdvances: List<SalaryAdvance>,
    onShiftMonth: (Int) -> Unit,
    onSaveAdvance: (SalaryAdvance) -> Unit,
    onSaveAdvancePlan: (List<SalaryAdvance>) -> Unit = { it.firstOrNull()?.let(onSaveAdvance) },
    onDeferAdvance: (SalaryAdvance) -> Unit = {},
    onDeleteAdvance: (String) -> Unit,
    onDeleteUnpaidEmiPlan: (String) -> Unit = {},
    onApproveNetSalary: (() -> Unit)? = null
) {
    val wealthColors = LocalWealthColors.current
    var showAddDialog by remember { mutableStateOf(false) }
    var editingAdvance by remember { mutableStateOf<SalaryAdvance?>(null) }
    var deleteTarget by remember { mutableStateOf<SalaryAdvance?>(null) }
    var expandedPlanGroupId by remember { mutableStateOf<String?>(null) }

    val monthAdvances = remember(allAdvances, selectedYearMonth) {
        allAdvances
            .filter { it.salaryYearMonth == selectedYearMonth }
            .sortedWith(compareBy<SalaryAdvance> { !it.isEmiInstallment }.thenBy { it.emiIndex }.thenByDescending { it.advanceDate })
    }
    val emiPlans = remember(allAdvances) { AdvanceEmiCalculator.summarizeEmiPlans(allAdvances) }
    val activeEmiPlans = remember(emiPlans) { emiPlans.filter { !it.isCompleted } }
    val monthLabel = AttendanceCalculator.formatMonthLabel(selectedYearMonth)
    val firstUnpaidMonthAdvance = monthAdvances.firstOrNull { !it.isSettled }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Month Switcher
        item {
            WealthCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    IconButton(
                        onClick = { onShiftMonth(-1) },
                        modifier = Modifier.testTag("advance_prev_month_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous month")
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = monthLabel,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "પગાર એડવાન્સ / ઉપાડ અને EMI હપ્તા",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    IconButton(
                        onClick = { onShiftMonth(1) },
                        modifier = Modifier.testTag("advance_next_month_btn")
                    ) {
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next month")
                    }
                }
            }
        }

        // Net Payable Summary Card (Gross - Advance/EMI = Net Remaining to Bank)
        item {
            WealthCard {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "પગાર એપ્રૂવલ માટે બાકી રકમ (NET AFTER ADVANCE / EMI)",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = wealthColors.gold
                    )
                    Row(modifier = Modifier.fillMaxWidth()) {
                        MetricMiniTile(
                            label = "Attendance Salary",
                            value = InrFormatter.format(salary.grossPayableBeforeAdvance),
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            label = if (salary.hasEmiAdvanceInMonth) "ઉપાડ / EMI" else "ઉપાડ / Advance",
                            value = "-${InrFormatter.format(salary.totalSalaryAdvance)}",
                            valueColor = wealthColors.loss,
                            modifier = Modifier.weight(1f)
                        )
                        MetricMiniTile(
                            label = "બાકી પગાર (Net)",
                            value = InrFormatter.format(salary.finalPayableSalary),
                            valueColor = wealthColors.profit,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    if (salary.remainingAdvanceBalanceAfterMonth > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "આ મહિના પછી બાકી રહેતા EMI હપ્તા",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Text(
                                    text = InrFormatter.format(salary.remainingAdvanceBalanceAfterMonth, true),
                                    style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }

                    // Salary Shortfall Warning Banner (EMI > Gross Salary)
                    if (salary.uncoveredAdvanceAmount > 0.0) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = wealthColors.warning.copy(alpha = 0.14f),
                            border = BorderStroke(1.dp, wealthColors.warning),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("emi_shortfall_warning")
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Outlined.WarningAmber,
                                        contentDescription = "Shortfall warning",
                                        tint = wealthColors.warning,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Text(
                                        text = "આ મહિનાનો પગાર EMI કરતાં ${InrFormatter.format(salary.uncoveredAdvanceAmount, true)} ઓછો છે. નેટ પગાર ₹0 રહેશે.",
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                if (firstUnpaidMonthAdvance != null) {
                                    OutlinedButton(
                                        onClick = { onDeferAdvance(firstUnpaidMonthAdvance) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 48.dp)
                                            .testTag("shift_shortfall_emi_btn")
                                    ) {
                                        Icon(Icons.Outlined.ScheduleSend, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text(
                                            text = "બાકી ${InrFormatter.format(firstUnpaidMonthAdvance.amount)} આવતા મહિને ખસેડો (+1M)",
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Text(
                        text = "પગાર એપ્રૂ કરતી વખતે માત્ર આ મહિનાનો હપ્તો/ઉપાડ (${InrFormatter.format(salary.totalSalaryAdvance)}) જ કપાશે — આવતા મહિનાના EMI આપમેળે બાકી રહેશે.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = { showAddDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("add_salary_advance_btn")
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("ઉપાડ / EMI ઉમેરો", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        if (onApproveNetSalary != null && salary.finalPayableSalary > 0.0) {
                            OutlinedButton(
                                onClick = onApproveNetSalary,
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("approve_net_salary_from_advance_btn")
                            ) {
                                Icon(Icons.Outlined.AccountBalance, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Approve Net", maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }

        // Advance / EMI Entries for Selected Month
        item {
            SectionHeader(
                title = "આ મહિનાના ઉપાડ / EMI (${monthAdvances.size})",
                subtitle = if (monthAdvances.isEmpty()) {
                    "No advance or EMI due for $monthLabel"
                } else {
                    "Total due in $monthLabel: ${InrFormatter.format(salary.totalSalaryAdvance)}"
                }
            )
        }

        if (monthAdvances.isEmpty()) {
            item {
                WealthCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .background(wealthColors.gold.copy(alpha = 0.14f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Payments,
                                contentDescription = null,
                                tint = wealthColors.gold,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Text(
                            text = "આ મહિનામાં કોઈ એડવાન્સ કે EMI નથી",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = "એકસાથે ઉપાડ અથવા ₹15,000 ના 3 EMI જેવા માસિક હપ્તા બનાવવા 'ઉપાડ / EMI ઉમેરો' પર ક્લિક કરો.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(monthAdvances, key = { it.id }) { adv ->
                val remainingAfterThisMonth = if (adv.isEmiInstallment) {
                    AdvanceEmiCalculator.remainingBalanceForGroupAfterMonth(
                        allAdvances = allAdvances,
                        groupId = adv.emiGroupId,
                        yearMonth = adv.salaryYearMonth
                    )
                } else 0.0

                WealthCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(
                                        color = if (adv.isSettled) wealthColors.profit.copy(alpha = 0.14f) else wealthColors.warning.copy(alpha = 0.16f),
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = if (adv.isSettled) Icons.Outlined.CheckCircle else Icons.Outlined.Payments,
                                    contentDescription = null,
                                    tint = if (adv.isSettled) wealthColors.profit else wealthColors.warning,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = "-${InrFormatter.format(adv.amount)}",
                                        style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                        color = wealthColors.loss
                                    )
                                    if (adv.isEmiInstallment) {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = MaterialTheme.colorScheme.primaryContainer
                                        ) {
                                            Text(
                                                text = "EMI ${adv.emiIndex}/${adv.emiTotalCount}",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = if (adv.isSettled) wealthColors.profit.copy(alpha = 0.14f) else wealthColors.warning.copy(alpha = 0.16f)
                                    ) {
                                        Text(
                                            text = if (adv.isSettled) "Settled ✓" else "Pending",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (adv.isSettled) wealthColors.profit else wealthColors.warning,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${adv.advanceDate} • ${adv.paymentModeEnum.displayName} (${adv.paymentModeEnum.gujaratiLabel})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (adv.isEmiInstallment) {
                                    Text(
                                        text = "કુલ એડવાન્સ: ${InrFormatter.format(adv.emiTotalAmount)} • આ હપ્તા પછી બાકી: ${InrFormatter.format(remainingAfterThisMonth)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                if (adv.notes.isNotBlank()) {
                                    Text(
                                        text = adv.notes,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (!adv.isSettled) {
                                TextButton(
                                    onClick = { onDeferAdvance(adv) },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("defer_advance_${adv.id}")
                                ) {
                                    Icon(Icons.Outlined.ScheduleSend, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+1 Month")
                                }
                            }
                            IconButton(
                                onClick = { editingAdvance = adv },
                                modifier = Modifier.testTag("edit_advance_${adv.id}")
                            ) {
                                Icon(Icons.Outlined.Edit, contentDescription = "Edit advance")
                            }
                            IconButton(
                                onClick = {
                                    if (adv.isEmiInstallment) {
                                        deleteTarget = adv
                                    } else {
                                        onDeleteAdvance(adv.id)
                                    }
                                },
                                modifier = Modifier.testTag("delete_advance_${adv.id}")
                            ) {
                                Icon(
                                    Icons.Outlined.Delete,
                                    contentDescription = "Delete advance",
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }
                }
            }
        }

        // Active Multi-Month EMI Plans Overview
        if (emiPlans.isNotEmpty()) {
            item {
                SectionHeader(
                    title = "Active EMI Plans (${activeEmiPlans.size} ચાલુ / ${emiPlans.size} કુલ)",
                    subtitle = "ટેપ કરીને દરેક મહિનાના હપ્તાનું શેડ્યૂલ જુઓ"
                )
            }
            items(emiPlans, key = { it.groupId }) { plan ->
                EmiPlanSummaryCard(
                    plan = plan,
                    expanded = expandedPlanGroupId == plan.groupId,
                    onToggleExpand = {
                        expandedPlanGroupId = if (expandedPlanGroupId == plan.groupId) null else plan.groupId
                    },
                    onDeferInstallment = onDeferAdvance,
                    onDeleteUnpaidPlan = { onDeleteUnpaidEmiPlan(plan.groupId) }
                )
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    if (showAddDialog || editingAdvance != null) {
        AddEditSalaryAdvanceDialog(
            existing = editingAdvance,
            defaultYearMonth = selectedYearMonth,
            onDismiss = {
                showAddDialog = false
                editingAdvance = null
            },
            onSaveSingle = { adv ->
                onSaveAdvance(adv)
                showAddDialog = false
                editingAdvance = null
            },
            onSaveEmiPlan = { installments ->
                onSaveAdvancePlan(installments)
                showAddDialog = false
                editingAdvance = null
            }
        )
    }

    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("EMI હપ્તો કાઢી નાખો?") },
            text = {
                Text(
                    "આ ${target.emiProgressLabel} (${InrFormatter.format(target.amount)}) એ ${InrFormatter.format(target.emiTotalAmount)} ના EMI પ્લાનનો ભાગ છે. ફક્ત આ મહિનાનો હપ્તો કાઢી નાખવો છે કે બધા બાકી (Pending) હપ્તા?"
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onDeleteAdvance(target.id)
                        deleteTarget = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    modifier = Modifier.testTag("confirm_delete_single_emi_btn")
                ) {
                    Text("ફક્ત આ હપ્તો")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(
                        onClick = {
                            onDeleteUnpaidEmiPlan(target.emiGroupId)
                            deleteTarget = null
                        },
                        modifier = Modifier.testTag("confirm_delete_all_unpaid_emi_btn")
                    ) {
                        Text("બધા બાકી EMI", color = MaterialTheme.colorScheme.error)
                    }
                    OutlinedButton(onClick = { deleteTarget = null }) {
                        Text("રદ")
                    }
                }
            }
        )
    }
}

@Composable
private fun EmiPlanSummaryCard(
    plan: AdvanceEmiPlanSummary,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onDeferInstallment: (SalaryAdvance) -> Unit,
    onDeleteUnpaidPlan: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    WealthCard {
        Column(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onToggleExpand)
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.CalendarMonth,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                            Text(
                                text = plan.notes,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "${plan.settledCount}/${plan.totalCount} હપ્તા પૂર્ણ • કુલ ${InrFormatter.format(plan.totalAmount)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(
                            text = if (plan.isCompleted) "પૂર્ણ ✓" else "બાકી ${InrFormatter.format(plan.remainingAmount)}",
                            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                            color = if (plan.isCompleted) wealthColors.profit else wealthColors.loss
                        )
                        plan.nextUnpaidMonth?.let { nextYm ->
                            Text(
                                text = "Next: ${AttendanceCalculator.formatMonthLabel(nextYm)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    Icon(
                        imageVector = if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                        contentDescription = if (expanded) "Collapse EMI schedule" else "Expand EMI schedule"
                    )
                }

                LinearProgressIndicator(
                    progress = { plan.progressFraction },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(4.dp)),
                    color = if (plan.isCompleted) wealthColors.profit else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    plan.installments.forEach { inst ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "EMI ${inst.emiIndex}/${inst.emiTotalCount} • ${AttendanceCalculator.formatMonthLabel(inst.salaryYearMonth)}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = if (inst.isSettled) "Settled in ${inst.settledInSalaryDocId.removePrefix("salary_")}" else "Pending salary deduction",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (inst.isSettled) wealthColors.profit else wealthColors.warning
                                )
                            }
                            Text(
                                text = InrFormatter.format(inst.amount, true),
                                style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                                color = if (inst.isSettled) wealthColors.profit else MaterialTheme.colorScheme.onSurface
                            )
                            if (!inst.isSettled) {
                                TextButton(
                                    onClick = { onDeferInstallment(inst) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("+1M")
                                }
                            }
                        }
                    }
                    if (!plan.isCompleted) {
                        OutlinedButton(
                            onClick = onDeleteUnpaidPlan,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(
                                Icons.Outlined.Delete,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text("બધા બાકી (Pending) હપ્તા કાઢી નાખો", color = MaterialTheme.colorScheme.error)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AddEditSalaryAdvanceDialog(
    existing: SalaryAdvance?,
    defaultYearMonth: String,
    onDismiss: () -> Unit,
    onSaveSingle: (SalaryAdvance) -> Unit,
    onSaveEmiPlan: (List<SalaryAdvance>) -> Unit
) {
    val today = InrFormatter.todayIso()
    val defaultDate = remember(existing, defaultYearMonth) {
        existing?.advanceDate?.ifBlank { today }
            ?: if (today.startsWith(defaultYearMonth)) today else "$defaultYearMonth-01"
    }

    var isEmiMode by remember(existing) { mutableStateOf(false) } // Creation toggle: false=One-Time, true=Monthly EMI
    var emiInputMode by remember { mutableStateOf(AdvanceEmiInputMode.BY_MONTHS) }
    var emiMonthsText by remember { mutableStateOf("3") }
    var emiMonthlyAmountText by remember { mutableStateOf("5000") }

    var amountText by remember(existing) {
        mutableStateOf(existing?.amount?.takeIf { it > 0 }?.let { String.format(Locale.US, "%.0f", it) }.orEmpty())
    }
    var advanceDate by remember(existing) { mutableStateOf(defaultDate) }
    var salaryYearMonth by remember(existing, defaultYearMonth) {
        mutableStateOf(existing?.salaryYearMonth?.ifBlank { defaultYearMonth } ?: defaultYearMonth)
    }
    var paymentMode by remember(existing) { mutableStateOf(existing?.paymentModeEnum ?: AdvancePaymentMode.CASH) }
    var notes by remember(existing) { mutableStateOf(existing?.notes.orEmpty()) }

    val parsedAmount = amountText.toDoubleOrNull() ?: 0.0
    val parsedMonths = emiMonthsText.toIntOrNull() ?: 0
    val parsedMonthlyEmi = emiMonthlyAmountText.toDoubleOrNull() ?: 0.0
    val dateValid = Regex("^[0-9]{4}-[0-9]{2}-[0-9]{2}$").matches(advanceDate.trim())
    val ymValid = Regex("^[0-9]{4}-[0-9]{2}$").matches(salaryYearMonth.trim())

    val emiPreview = remember(isEmiMode, emiInputMode, parsedAmount, salaryYearMonth, parsedMonths, parsedMonthlyEmi, ymValid) {
        if (!isEmiMode || !ymValid || parsedAmount <= 0.0) {
            emptyList()
        } else {
            when (emiInputMode) {
                AdvanceEmiInputMode.BY_MONTHS ->
                    if (parsedMonths in AdvanceEmiCalculator.MIN_EMI_MONTHS..AdvanceEmiCalculator.MAX_EMI_MONTHS) {
                        AdvanceEmiCalculator.buildScheduleByMonths(parsedAmount, salaryYearMonth, parsedMonths)
                    } else emptyList()
                AdvanceEmiInputMode.BY_MONTHLY_AMOUNT ->
                    if (parsedMonthlyEmi > 0.0 && parsedMonthlyEmi < parsedAmount) {
                        AdvanceEmiCalculator.buildScheduleByMonthlyAmount(parsedAmount, salaryYearMonth, parsedMonthlyEmi)
                    } else emptyList()
            }
        }
    }

    val emiWithinMaxTenure = emiInputMode != AdvanceEmiInputMode.BY_MONTHLY_AMOUNT ||
        AdvanceEmiCalculator.isWithinMaxTenure(parsedAmount, parsedMonthlyEmi)

    val canSave = if (existing == null && isEmiMode) {
        parsedAmount > 0.0 && dateValid && ymValid && emiPreview.size >= 2
    } else {
        parsedAmount > 0.0 && dateValid && ymValid
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(
                    when {
                        existing != null -> "એડવાન્સ / હપ્તો સુધારો"
                        isEmiMode -> "પગાર એડવાન્સ EMI પ્લાન"
                        else -> "પગાર એડવાન્સ ઉપાડ ઉમેરો"
                    }
                )
                Text(
                    text = if (isEmiMode && existing == null) {
                        "દર મહિને EMI આપમેળે પગારમાંથી કપાશે"
                    } else {
                        "Will auto-deduct when approving $salaryYearMonth salary"
                    },
                    style = MaterialTheme.typography.labelSmall,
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
                // Mode toggle (only when creating a new advance)
                if (existing == null) {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = !isEmiMode,
                            onClick = { isEmiMode = false },
                            shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                            modifier = Modifier.testTag("advance_mode_onetime_btn")
                        ) {
                            Text("એકસાથે (One-Time)", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SegmentedButton(
                            selected = isEmiMode,
                            onClick = { isEmiMode = true },
                            shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                            modifier = Modifier.testTag("advance_mode_emi_btn")
                        ) {
                            Text("EMI હપ્તા", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = {
                        Text(if (isEmiMode && existing == null) "Total Advance / કુલ ઉપાડ (₹) *" else "Advance / ઉપાડ રકમ (₹) *")
                    },
                    placeholder = { Text("e.g. 15000") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("salary_advance_amount_input")
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = advanceDate,
                        onValueChange = { advanceDate = it },
                        label = { Text("Date (YYYY-MM-DD)") },
                        singleLine = true,
                        isError = !dateValid,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = salaryYearMonth,
                        onValueChange = { salaryYearMonth = it },
                        label = {
                            Text(if (isEmiMode && existing == null) "1st EMI Month" else "Salary Month")
                        },
                        singleLine = true,
                        isError = !ymValid,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Animated EMI Setup & Live Preview Section
                AnimatedVisibility(visible = existing == null && isEmiMode) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = "EMI કેવી રીતે સેટ કરવો?",
                                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold)
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    AdvanceEmiInputMode.entries.forEach { mode ->
                                        FilterChip(
                                            selected = emiInputMode == mode,
                                            onClick = { emiInputMode = mode },
                                            label = { Text(mode.gujaratiLabel) },
                                            modifier = Modifier.testTag("emi_input_mode_${mode.name.lowercase()}")
                                        )
                                    }
                                }

                                if (emiInputMode == AdvanceEmiInputMode.BY_MONTHS) {
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        items(listOf(2, 3, 4, 6, 9, 12)) { m ->
                                            FilterChip(
                                                selected = parsedMonths == m,
                                                onClick = { emiMonthsText = m.toString() },
                                                label = { Text("$m EMI") }
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = emiMonthsText,
                                        onValueChange = { emiMonthsText = it.filter(Char::isDigit).take(2) },
                                        label = { Text("Months / મહિના (2–36)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        isError = parsedMonths !in AdvanceEmiCalculator.MIN_EMI_MONTHS..AdvanceEmiCalculator.MAX_EMI_MONTHS,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("emi_months_input")
                                    )
                                } else {
                                    OutlinedTextField(
                                        value = emiMonthlyAmountText,
                                        onValueChange = { emiMonthlyAmountText = it },
                                        label = { Text("Monthly EMI Amount / માસિક હપ્તો (₹)") },
                                        placeholder = { Text("e.g. 5000") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                        singleLine = true,
                                        isError = parsedMonthlyEmi <= 0.0 || (parsedAmount > 0.0 && parsedMonthlyEmi >= parsedAmount),
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("emi_monthly_amount_input")
                                    )
                                    if (!emiWithinMaxTenure && parsedAmount > 0.0 && parsedMonthlyEmi > 0.0 && parsedMonthlyEmi < parsedAmount) {
                                        Text(
                                            text = "નોંધ: 36 મહિનાની મર્યાદાને કારણે છેલ્લા હપ્તામાં બાકી રકમ ઉમેરાશે.",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }

                                // Live Month-by-Month Schedule Preview
                                if (emiPreview.isNotEmpty()) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                                    Text(
                                        text = "EMI શેડ્યૂલ પ્રીવ્યૂ (${emiPreview.size} મહિના)",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                    emiPreview.take(6).forEach { row ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = "EMI ${row.index}/${row.totalCount} • ${row.monthLabel}",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                            Text(
                                                text = "${InrFormatter.format(row.amount, true)}  (બાકી ${InrFormatter.format(row.remainingAfter)})",
                                                style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold)
                                            )
                                        }
                                    }
                                    if (emiPreview.size > 6) {
                                        val last = emiPreview.last()
                                        Text(
                                            text = "... +${emiPreview.size - 6} વધુ હપ્તા (${last.monthLabel} સુધી, છેલ્લો: ${InrFormatter.format(last.amount, true)})",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Text(
                    text = "Payment Mode (કેવી રીતે ઉપાડ લીધો?)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(AdvancePaymentMode.entries) { mode ->
                        FilterChip(
                            selected = paymentMode == mode,
                            onClick = { paymentMode = mode },
                            label = { Text("${mode.displayName} • ${mode.gujaratiLabel}") }
                        )
                    }
                }

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes / કારણ (Optional)") },
                    placeholder = { Text("e.g. Festival advance, Medical, Bike repair") },
                    maxLines = 2,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("salary_advance_notes_input")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (existing == null && isEmiMode) {
                        val docs = AdvanceEmiCalculator.buildInstallmentDocuments(
                            totalAmount = parsedAmount,
                            startYearMonth = salaryYearMonth.trim(),
                            advanceDate = advanceDate.trim(),
                            paymentMode = paymentMode,
                            notes = notes,
                            schedule = emiPreview
                        )
                        onSaveEmiPlan(docs)
                    } else {
                        onSaveSingle(
                            SalaryAdvance(
                                id = existing?.id.orEmpty(),
                                salaryYearMonth = salaryYearMonth.trim(),
                                advanceDate = advanceDate.trim(),
                                amount = parsedAmount,
                                paymentMode = paymentMode.name,
                                notes = notes.trim(),
                                settledInSalaryDocId = existing?.settledInSalaryDocId.orEmpty(),
                                emiEnabled = existing?.emiEnabled ?: false,
                                emiGroupId = existing?.emiGroupId.orEmpty(),
                                emiIndex = existing?.emiIndex ?: 1L,
                                emiTotalCount = existing?.emiTotalCount ?: 1L,
                                emiTotalAmount = existing?.emiTotalAmount ?: parsedAmount,
                                emiStartMonth = existing?.emiStartMonth.orEmpty()
                            )
                        )
                    }
                },
                enabled = canSave,
                modifier = Modifier.testTag("confirm_save_advance_btn")
            ) {
                Text(
                    when {
                        existing != null -> "Update"
                        isEmiMode -> "Save ${emiPreview.size} EMIs"
                        else -> "Save Advance"
                    }
                )
            }
        },
        dismissButton = {
            OutlinedButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
