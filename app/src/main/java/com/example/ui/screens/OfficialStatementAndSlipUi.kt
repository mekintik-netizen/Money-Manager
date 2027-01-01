package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.model.SalaryAttendanceConfig
import com.example.domain.BankStatementEntry
import com.example.domain.InrFormatter
import com.example.domain.MonthlyBankStatement
import com.example.domain.OfficialSalarySlipData
import com.example.domain.SoundOrderBillPdfGenerator
import com.example.domain.StatementFilterMode
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.theme.MoneySmallStyle
import java.util.Locale

private val NavyDeep = Color(0xFF00132A)
private val NavyMid = Color(0xFF0A2458)
private val GoldAccent = Color(0xFFC8A24A)
private val GoldBright = Color(0xFFFDE68A)
private val IceBlue = Color(0xFFEEF5FC)
private val CreditGreen = Color(0xFF15803D)
private val DebitRed = Color(0xFFB91C1C)
private val AmberStamp = Color(0xFFB45309)

@Composable
fun BankStatementPassbookCard(
    statement: MonthlyBankStatement,
    accountHolderName: String,
    onExportPdf: () -> Unit,
    onPrint: () -> Unit,
    onExportExcel: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    var filterMode by remember { mutableStateOf(StatementFilterMode.ALL) }

    val visibleEntries = remember(statement.entries, filterMode) {
        when (filterMode) {
            StatementFilterMode.ALL -> statement.entries
            StatementFilterMode.CREDITS -> statement.entries.filter { it.creditAmount > 0.0 }
            StatementFilterMode.DEBITS -> statement.entries.filter { it.debitAmount > 0.0 }
        }
    }

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        tonalElevation = 1.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("bank_statement_passbook_card")
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Royal Navy Official Header Band
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(NavyDeep)
                    .padding(horizontal = 16.dp, vertical = 14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(GoldAccent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.AccountBalance,
                                contentDescription = "Bank Statement",
                                tint = GoldBright,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "બેંક સ્ટેટમેન્ટ પાસબુક",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Color.White,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${accountHolderName.ifBlank { "Personal Ledger" }} • ${statement.monthLabel}",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFDBEAFE),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = GoldAccent.copy(alpha = 0.18f),
                        border = BorderStroke(1.dp, GoldAccent)
                    ) {
                        Text(
                            text = "${statement.entries.size} entries",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = GoldBright,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .background(GoldAccent)
            )

            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // 4 KPI Summary Tiles (2x2 for crisp readability on phone widths)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatementKpiTile(
                        label = "શરૂઆત (Opening)",
                        amount = InrFormatter.format(statement.openingBalance, true),
                        accent = NavyMid,
                        modifier = Modifier.weight(1f)
                    )
                    StatementKpiTile(
                        label = "જમા (Credit +)",
                        amount = "+${InrFormatter.format(statement.totalCredits, true)}",
                        accent = CreditGreen,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatementKpiTile(
                        label = "ઉધાર (Debit −)",
                        amount = "-${InrFormatter.format(statement.totalDebits, true)}",
                        accent = DebitRed,
                        modifier = Modifier.weight(1f)
                    )
                    StatementKpiTile(
                        label = "અંત (Closing)",
                        amount = InrFormatter.format(statement.closingBalance, true),
                        accent = wealthColors.gold,
                        highlight = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Filter Chips: All / Credits / Debits
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatementFilterMode.entries.forEach { mode ->
                        val count = when (mode) {
                            StatementFilterMode.ALL -> statement.entries.size
                            StatementFilterMode.CREDITS -> statement.creditCount
                            StatementFilterMode.DEBITS -> statement.debitCount
                        }
                        FilterChip(
                            selected = filterMode == mode,
                            onClick = { filterMode = mode },
                            label = {
                                Text(
                                    text = "${mode.gujaratiLabel} ($count)",
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1
                                )
                            },
                            modifier = Modifier.testTag("statement_filter_${mode.name.lowercase()}")
                        )
                    }
                }

                // Passbook Table Column Header
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = NavyMid,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "તારીખ • વિગત (Date / Particulars)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            modifier = Modifier.weight(1.2f)
                        )
                        Text(
                            text = "જમા/ઉધાર",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = Color.White,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.65f)
                        )
                        Text(
                            text = "બેલેન્સ (₹)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = GoldBright,
                            textAlign = TextAlign.End,
                            modifier = Modifier.weight(0.65f)
                        )
                    }
                }

                // Opening Balance Row
                StatementBoundaryRow(
                    dateLabel = "01/${statement.yearMonth.takeLast(2)}/${statement.yearMonth.take(4)}",
                    title = "OPENING BALANCE (શરૂઆતનું બેલેન્સ)",
                    amountText = InrFormatter.format(statement.openingBalance, true),
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f),
                    balanceColor = MaterialTheme.colorScheme.onSurface
                )

                // Chronological Passbook Rows
                if (visibleEntries.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f))
                            .padding(vertical = 20.dp, horizontal = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = if (statement.entries.isEmpty()) {
                                "${statement.monthLabel} માં કોઈ બેંક-લિંક આવક, ખર્ચ કે SIP એન્ટ્રી નથી."
                            } else {
                                "આ ફિલ્ટર માટે કોઈ એન્ટ્રી ઉપલબ્ધ નથી."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                    }
                } else {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        visibleEntries.forEachIndexed { idx, entry ->
                            PassbookTransactionRow(
                                entry = entry,
                                isAlternate = idx % 2 == 1
                            )
                        }
                    }
                }

                // Closing Balance Row
                StatementBoundaryRow(
                    dateLabel = statement.yearMonth,
                    title = "CLOSING BALANCE (અંતનું બેલેન્સ)",
                    amountText = InrFormatter.format(statement.closingBalance, true),
                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    balanceColor = MaterialTheme.colorScheme.primary
                )

                // Export Action Bar: Statement PDF, Print, Excel
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = onExportPdf,
                        colors = ButtonDefaults.buttonColors(containerColor = NavyDeep),
                        modifier = Modifier
                            .weight(1.1f)
                            .heightIn(min = 48.dp)
                            .testTag("statement_export_pdf_btn")
                    ) {
                        Icon(
                            Icons.Outlined.PictureAsPdf,
                            contentDescription = "Share Statement PDF",
                            tint = GoldBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("Statement PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    OutlinedButton(
                        onClick = onPrint,
                        modifier = Modifier
                            .weight(0.8f)
                            .heightIn(min = 48.dp)
                            .testTag("statement_print_btn")
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = "Print Statement", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Print", maxLines = 1)
                    }
                    OutlinedButton(
                        onClick = onExportExcel,
                        modifier = Modifier
                            .weight(0.8f)
                            .heightIn(min = 48.dp)
                            .testTag("statement_export_excel_btn")
                    ) {
                        Icon(Icons.Outlined.TableChart, contentDescription = "Export Excel", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Excel", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatementKpiTile(
    label: String,
    amount: String,
    accent: Color,
    modifier: Modifier = Modifier,
    highlight: Boolean = false
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (highlight) NavyDeep else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, if (highlight) GoldAccent else MaterialTheme.colorScheme.outlineVariant),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                color = if (highlight) Color(0xFFCBD5E1) else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = amount,
                style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
                color = if (highlight) GoldBright else accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatementBoundaryRow(
    dateLabel: String,
    title: String,
    amountText: String,
    containerColor: Color,
    balanceColor: Color
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = containerColor,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = dateLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = amountText,
                style = MoneyMetricStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold),
                color = balanceColor
            )
        }
    }
}

@Composable
private fun PassbookTransactionRow(
    entry: BankStatementEntry,
    isAlternate: Boolean
) {
    val bg = if (isAlternate) MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.28f) else Color.Transparent
    val amountColor = if (entry.isCredit) CreditGreen else DebitRed
    val amountText = if (entry.isCredit) {
        "+${InrFormatter.format(entry.creditAmount, true)}"
    } else {
        "-${InrFormatter.format(entry.debitAmount, true)}"
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(6.dp))
            .background(bg)
            .padding(horizontal = 8.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1.2f)) {
            Text(
                text = entry.particulars,
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "${SoundOrderBillPdfGenerator.formatDisplayDate(entry.date)} • ${entry.sourceType.gujaratiLabel} • ${entry.accountName}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(4.dp))
        Text(
            text = amountText,
            style = MoneySmallStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = amountColor,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.weight(0.65f)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = InrFormatter.format(entry.runningBalance, true),
            style = MoneySmallStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Bold),
            color = MaterialTheme.colorScheme.onSurface,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.weight(0.65f)
        )
    }
}

@Composable
fun OfficialSalarySlipDialog(
    slip: OfficialSalarySlipData,
    hasProfileInfo: Boolean,
    onDismiss: () -> Unit,
    onEditProfile: () -> Unit,
    onPrint: (OfficialSalarySlipData) -> Unit,
    onShare: (OfficialSalarySlipData) -> Unit
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = Color.White,
            border = BorderStroke(1.5.dp, NavyMid),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                // Dialog Top Bar
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyDeep)
                        .padding(start = 16.dp, end = 6.dp, top = 8.dp, bottom = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ઓફિશિયલ સેલરી સ્લીપ",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = GoldBright
                        )
                        Text(
                            text = "${slip.monthLabel} • ${slip.slipNumber}",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFDBEAFE)
                        )
                    }
                    TextButton(
                        onClick = onEditProfile,
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("salary_slip_edit_profile_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Edit,
                            contentDescription = "Edit Employee Details",
                            tint = GoldBright,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("વિગત", color = GoldBright)
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("salary_slip_close_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Close",
                            tint = Color.White
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(3.dp)
                        .background(GoldAccent)
                )

                // Scrollable Paper Preview
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!hasProfileInfo) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Color(0xFFFFFBEB),
                            border = BorderStroke(1.dp, Color(0xFFF59E0B)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.Info,
                                    contentDescription = null,
                                    tint = AmberStamp,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = "કંપની સરનામું, કર્મચારી ID, PAN અને બેંક A/C ઉમેરવા 'વિગત' બટન દબાવો.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFF78350F),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // Company Letterhead + Status Stamp
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = IceBlue,
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Top
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = slip.companyName.uppercase(),
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                    color = NavyDeep
                                )
                                if (slip.companyAddress.isNotBlank()) {
                                    Text(
                                        text = slip.companyAddress,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF475569)
                                    )
                                }
                                if (slip.companyPhone.isNotBlank()) {
                                    Text(
                                        text = "Ph: ${slip.companyPhone}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = NavyMid
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            val stampColor = if (slip.isPaidCredited) CreditGreen else AmberStamp
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = stampColor.copy(alpha = 0.12f),
                                border = BorderStroke(1.5.dp, stampColor)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    if (slip.isPaidCredited) {
                                        Icon(
                                            Icons.Outlined.CheckCircle,
                                            contentDescription = null,
                                            tint = stampColor,
                                            modifier = Modifier.size(14.dp)
                                        )
                                    }
                                    Text(
                                        text = slip.statusStamp,
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = stampColor
                                    )
                                }
                            }
                        }
                    }

                    // Employee Details Card
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Color(0xFFF8FAFC),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(Icons.Outlined.Badge, contentDescription = null, tint = NavyMid, modifier = Modifier.size(16.dp))
                                Text(
                                    text = "કર્મચારીની વિગત (Employee Details)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = NavyMid
                                )
                            }
                            SlipPreviewKv("Employee", slip.employeeName)
                            if (slip.employeeId.isNotBlank()) SlipPreviewKv("Emp ID", slip.employeeId)
                            if (slip.designation.isNotBlank()) SlipPreviewKv("Designation", slip.designation)
                            if (slip.department.isNotBlank()) SlipPreviewKv("Department", slip.department)
                            SlipPreviewKv("Pay Mode", slip.paymentModeLabel)
                            if (slip.bankAccountNo.isNotBlank()) SlipPreviewKv("Bank A/C", slip.bankAccountNo)
                            if (slip.panNumber.isNotBlank()) SlipPreviewKv("PAN", slip.panNumber)
                            if (slip.uanNumber.isNotBlank()) SlipPreviewKv("UAN / PF", slip.uanNumber)
                        }
                    }

                    // Attendance Strip
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SlipMiniBox("Working", "${slip.workingDays}", NavyMid, Modifier.weight(1f))
                        SlipMiniBox("Present", "${slip.presentDays}", CreditGreen, Modifier.weight(1f))
                        SlipMiniBox("Paid Days", String.format(Locale.US, "%.1f", slip.paidDays), CreditGreen, Modifier.weight(1f))
                        SlipMiniBox("Unpaid", String.format(Locale.US, "%.1f", slip.unpaidAbsentDays), DebitRed, Modifier.weight(1f))
                    }

                    // Earnings & Deductions Cards
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(NavyMid)
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "EARNINGS (આવક)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                slip.earnings.forEach { item ->
                                    SlipPreviewKv(item.label, InrFormatter.format(item.amount, true), CreditGreen)
                                }
                                HorizontalDivider(color = Color(0xFFE2E8F0))
                                SlipPreviewKv("Gross Earnings", InrFormatter.format(slip.grossEarnings, true), CreditGreen, bold = true)
                            }
                        }
                    }

                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
                        color = Color.White,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.fillMaxWidth()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(Color(0xFF7F1D1D))
                                    .padding(horizontal = 12.dp, vertical = 7.dp)
                            ) {
                                Text(
                                    text = "DEDUCTIONS (કપાત અને ઉપાડ)",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = Color.White
                                )
                            }
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (slip.deductions.isEmpty()) {
                                    Text(
                                        text = "કોઈ કપાત કે ઉપાડ નથી (Nil)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF64748B)
                                    )
                                } else {
                                    slip.deductions.forEach { item ->
                                        SlipPreviewKv(item.label, "-${InrFormatter.format(item.amount, true)}", DebitRed)
                                    }
                                }
                                HorizontalDivider(color = Color(0xFFE2E8F0))
                                SlipPreviewKv("Total Deductions", "-${InrFormatter.format(slip.totalDeductions, true)}", DebitRed, bold = true)
                                if (slip.remainingAdvanceBalanceAfterMonth > 0.0) {
                                    Text(
                                        text = "આ મહિના પછી બાકી Advance/EMI: ${InrFormatter.format(slip.remainingAdvanceBalanceAfterMonth, true)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = NavyMid
                                    )
                                }
                                if (slip.uncoveredAdvanceAmount > 0.0) {
                                    Text(
                                        text = "નોંધ: EMI પગાર કરતાં ${InrFormatter.format(slip.uncoveredAdvanceAmount, true)} વધુ છે (નેટ પગાર ₹0).",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                        color = AmberStamp
                                    )
                                }
                            }
                        }
                    }

                    // Net Payable Highlight Band
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = NavyDeep,
                        border = BorderStroke(1.5.dp, GoldAccent),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "NET PAYABLE SALARY (ચોખ્ખો મળવાપાત્ર પગાર)",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = GoldBright
                            )
                            Text(
                                text = InrFormatter.format(slip.netPayableSalary, true),
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                color = Color.White
                            )
                            Text(
                                text = slip.amountInGujaratiWords,
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
                                color = GoldBright
                            )
                            Text(
                                text = "(${slip.amountInEnglishWords})",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFCBD5E1)
                            )
                        }
                    }

                    Text(
                        text = slip.notes,
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF64748B),
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                // Bottom Print & Share Actions
                HorizontalDivider(color = Color(0xFFE2E8F0))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFFF8FAFC))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onPrint(slip) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("salary_slip_print_btn")
                    ) {
                        Icon(Icons.Outlined.Print, contentDescription = "Print Salary Slip", modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("પ્રિન્ટ કરો", maxLines = 1)
                    }
                    Button(
                        onClick = { onShare(slip) },
                        colors = ButtonDefaults.buttonColors(containerColor = NavyDeep),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("salary_slip_share_pdf_btn")
                    ) {
                        Icon(
                            Icons.Outlined.Share,
                            contentDescription = "Share Salary Slip PDF",
                            tint = GoldBright,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text("શેર PDF", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlipPreviewKv(
    label: String,
    value: String,
    valueColor: Color = Color(0xFF0F172A),
    bold: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall.copy(
                fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal
            ),
            color = Color(0xFF334155),
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = value,
            style = MoneySmallStyle.copy(fontWeight = FontWeight.Bold),
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun SlipMiniBox(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = IceBlue,
        border = BorderStroke(1.dp, Color(0xFFCBD5E1)),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 7.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF475569),
                maxLines = 1
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                color = color
            )
        }
    }
}

@Composable
fun EditSalarySlipProfileDialog(
    config: SalaryAttendanceConfig,
    onDismiss: () -> Unit,
    onSave: (SalaryAttendanceConfig) -> Unit
) {
    var companyName by remember(config) { mutableStateOf(config.jobCompanyName) }
    var companyAddress by remember(config) { mutableStateOf(config.companyAddress) }
    var companyPhone by remember(config) { mutableStateOf(config.companyPhone) }
    var employeeName by remember(config) { mutableStateOf(config.employeeName) }
    var employeeId by remember(config) { mutableStateOf(config.employeeId) }
    var designation by remember(config) { mutableStateOf(config.designation) }
    var department by remember(config) { mutableStateOf(config.department) }
    var bankAccountNo by remember(config) { mutableStateOf(config.bankAccountNo) }
    var panNumber by remember(config) { mutableStateOf(config.panNumber) }
    var uanNumber by remember(config) { mutableStateOf(config.uanNumber) }
    var paymentModeLabel by remember(config) { mutableStateOf(config.paymentModeLabel) }
    var slipNotes by remember(config) { mutableStateOf(config.slipNotes) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 20.dp)
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(NavyDeep)
                        .padding(start = 16.dp, end = 6.dp, top = 10.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "સેલરી સ્લીપ વિગત (Slip Profile)",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = GoldBright
                        )
                        Text(
                            text = "Optional official company & employee details",
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFDBEAFE)
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Outlined.Close, contentDescription = "Close", tint = Color.White)
                    }
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Company Header",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = companyName,
                        onValueChange = { companyName = it },
                        label = { Text("Company / Employer Name") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slip_company_name_input")
                    )
                    OutlinedTextField(
                        value = companyAddress,
                        onValueChange = { companyAddress = it },
                        label = { Text("Company Address") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = companyPhone,
                        onValueChange = { companyPhone = it },
                        label = { Text("Company Phone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )

                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "Employee & Banking Details",
                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = employeeName,
                        onValueChange = { employeeName = it },
                        label = { Text("Employee Name (કર્મચારીનું નામ)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("slip_employee_name_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = employeeId,
                            onValueChange = { employeeId = it },
                            label = { Text("Employee ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = paymentModeLabel,
                            onValueChange = { paymentModeLabel = it },
                            label = { Text("Pay Mode") },
                            singleLine = true,
                            placeholder = { Text("Bank Transfer") },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = designation,
                            onValueChange = { designation = it },
                            label = { Text("Designation") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = department,
                            onValueChange = { department = it },
                            label = { Text("Department") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = bankAccountNo,
                        onValueChange = { bankAccountNo = it },
                        label = { Text("Bank Account No.") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = panNumber,
                            onValueChange = { panNumber = it.uppercase() },
                            label = { Text("PAN Number") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = uanNumber,
                            onValueChange = { uanNumber = it },
                            label = { Text("UAN / PF No.") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = slipNotes,
                        onValueChange = { slipNotes = it },
                        label = { Text("Slip Footer Note (Optional)") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                HorizontalDivider()
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                    ) {
                        Text("રદ કરો")
                    }
                    Button(
                        onClick = {
                            onSave(
                                config.copy(
                                    jobCompanyName = companyName.trim().take(120),
                                    companyAddress = companyAddress.trim().take(240),
                                    companyPhone = companyPhone.trim().take(40),
                                    employeeName = employeeName.trim().take(120),
                                    employeeId = employeeId.trim().take(40),
                                    designation = designation.trim().take(80),
                                    department = department.trim().take(80),
                                    bankAccountNo = bankAccountNo.trim().take(50),
                                    panNumber = panNumber.trim().uppercase().take(20),
                                    uanNumber = uanNumber.trim().take(30),
                                    paymentModeLabel = paymentModeLabel.trim().take(40),
                                    slipNotes = slipNotes.trim().take(240)
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("save_slip_profile_btn")
                    ) {
                        Text("સેવ કરો")
                    }
                }
            }
        }
    }
}
