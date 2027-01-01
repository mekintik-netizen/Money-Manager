package com.example.ui.screens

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowDownward
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BankAccount
import com.example.data.model.BusinessEntry
import com.example.data.model.BusinessEntryType
import com.example.data.model.BusinessPeriodMode
import com.example.data.model.BusinessProfile
import com.example.data.model.DraftOrderExpense
import com.example.data.model.PaymentMethod
import com.example.data.model.SoundOrder
import com.example.data.model.SoundOrderExpense
import com.example.data.model.SoundOrderFilterMode
import com.example.data.model.SoundOrderStatus
import com.example.data.model.SoundOrderWithExpenses
import com.example.domain.BusinessPnlCalculator
import com.example.domain.InrFormatter
import com.example.domain.ReportExporter
import com.example.domain.SoundOrderBillPdfGenerator
import com.example.domain.SoundOrderCalculator
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.SectionHeader
import com.example.ui.components.WealthCard
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle
import com.example.ui.viewmodel.BusinessUiState

@Composable
fun BusinessScreen(
    state: BusinessUiState.Success,
    accounts: List<BankAccount>,
    onSelectBusiness: (String?) -> Unit,
    onSelectPeriodMode: (BusinessPeriodMode) -> Unit,
    onShiftPeriod: (Int) -> Unit,
    onQuickCreateSoundBusiness: () -> Unit,
    onSaveBusinessProfile: (BusinessProfile) -> Unit,
    onDeleteBusinessProfile: (BusinessProfile) -> Unit,
    onAddBusinessEntry: (BusinessEntry, BankAccount?) -> Unit,
    onUpdateBusinessEntry: (BusinessEntry, BusinessEntry) -> Unit,
    onDeleteBusinessEntry: (BusinessEntry) -> Unit,
    onSaveSoundOrder: (SoundOrder?, SoundOrder, List<SoundOrderExpense>, List<DraftOrderExpense>) -> Unit,
    onAddQuickOrderExpense: (SoundOrder, List<SoundOrderExpense>, DraftOrderExpense) -> Unit,
    onDeleteQuickOrderExpense: (SoundOrder, SoundOrderExpense, List<SoundOrderExpense>) -> Unit,
    onMarkOrderCompleted: (SoundOrder, List<SoundOrderExpense>, Double, Boolean, String, PaymentMethod) -> Unit,
    onUpdateOrderPaymentStatus: (SoundOrder, List<SoundOrderExpense>, Double, PaymentMethod) -> Unit,
    onDeleteSoundOrder: (SoundOrder, List<SoundOrderExpense>) -> Unit,
    onQuickAddAccount: () -> Unit,
    onShowMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val wealthColors = LocalWealthColors.current

    var subTab by remember { mutableIntStateOf(0) } // 0 = Sound Orders, 1 = General Ledger, 2 = Combined P&L
    var orderFilter by remember { mutableStateOf(SoundOrderFilterMode.ALL) }
    var showAddBusinessDialog by remember { mutableStateOf(false) }
    var editingBusiness by remember { mutableStateOf<BusinessProfile?>(null) }
    var newEntryDialogType by remember { mutableStateOf<BusinessEntryType?>(null) }
    var editingEntry by remember { mutableStateOf<BusinessEntry?>(null) }

    var showNewOrderDialog by remember { mutableStateOf(false) }
    var editingOrderItem by remember { mutableStateOf<SoundOrderWithExpenses?>(null) }
    var quickExpenseOrderItem by remember { mutableStateOf<SoundOrderWithExpenses?>(null) }
    var completingOrderItem by remember { mutableStateOf<SoundOrderWithExpenses?>(null) }
    var paymentStatusOrderId by remember { mutableStateOf<String?>(null) }
    var billingOrderId by remember { mutableStateOf<String?>(null) }

    val accountsById = remember(accounts) { accounts.associateBy { it.id } }
    val selectedBusiness = remember(state.businesses, state.selectedBusinessId) {
        state.businesses.firstOrNull { it.id == state.selectedBusinessId }
    }
    val activeBusinessForHeader = selectedBusiness ?: state.businesses.firstOrNull()
    val summary = state.pnlSummary
    val ordersSummary = state.ordersSummary

    val visibleOrders = remember(ordersSummary.ordersWithExpenses, orderFilter) {
        when (orderFilter) {
            SoundOrderFilterMode.ALL -> ordersSummary.ordersWithExpenses
            SoundOrderFilterMode.COMPLETED -> ordersSummary.ordersWithExpenses.filter {
                it.order.statusEnum == SoundOrderStatus.COMPLETED
            }
            SoundOrderFilterMode.BOOKED -> ordersSummary.ordersWithExpenses.filter {
                it.order.statusEnum == SoundOrderStatus.BOOKED
            }
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Screen Header
        item {
            SectionHeader(
                title = "Sound Business • ધંધો / ઓર્ડર",
                subtitle = "દરેક ઓર્ડરની આવક, ખર્ચ, બચત અને મહિના/વર્ષનો PDF રિપોર્ટ",
                trailing = {
                    OutlinedButton(
                        onClick = { showAddBusinessDialog = true },
                        modifier = Modifier.testTag("add_business_profile_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Business")
                    }
                }
            )
        }

        // Zero-State Onboarding for Sound Business
        if (state.businesses.isEmpty()) {
            item {
                WealthCard {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(56.dp)
                                .background(wealthColors.gold.copy(alpha = 0.16f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Storefront,
                                contentDescription = null,
                                tint = wealthColors.gold,
                                modifier = Modifier.size(30.dp)
                            )
                        }
                        Text(
                            text = "તમારો સાઉન્ડ બિઝનેસ ઓર્ડર બુક શરૂ કરો",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = "દરેક ઓર્ડર (જેમ કે નવચંડી, લગ્ન, ગરબા) ની આવક, ટેમ્પો-હેલ્પર ખર્ચ, ચોખ્ખી બચત અને મહિના/વર્ષનો PDF રિપોર્ટ એક જ જગ્યાએ મેળવો.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(
                            onClick = onQuickCreateSoundBusiness,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("quick_create_sound_business_btn")
                        ) {
                            Icon(Icons.Outlined.Storefront, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create Sound Business (સાઉન્ડ નો ધંધો)")
                        }
                        OutlinedButton(
                            onClick = { showAddBusinessDialog = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Add Custom Business / Side Job")
                        }
                    }
                }
            }
            return@LazyColumn
        }

        // Business Selector Chips + Edit Selected Business
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    item {
                        FilterChip(
                            selected = state.selectedBusinessId == null,
                            onClick = { onSelectBusiness(null) },
                            label = { Text("All (${state.businesses.size})") },
                            modifier = Modifier.testTag("biz_chip_all")
                        )
                    }
                    items(state.businesses, key = { it.id }) { biz ->
                        FilterChip(
                            selected = state.selectedBusinessId == biz.id,
                            onClick = { onSelectBusiness(biz.id) },
                            label = { Text(biz.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            modifier = Modifier.testTag("biz_chip_${biz.id}")
                        )
                    }
                }
                if (selectedBusiness != null) {
                    IconButton(
                        onClick = { editingBusiness = selectedBusiness },
                        modifier = Modifier.testTag("edit_selected_business_btn")
                    ) {
                        Icon(Icons.Outlined.Edit, contentDescription = "Edit business profile")
                    }
                }
            }
        }

        // Period Filter (Month / Year / FY Apr-Mar / All) + Shift Controls
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    BusinessPeriodMode.entries.forEachIndexed { idx, mode ->
                        SegmentedButton(
                            selected = state.periodMode == mode,
                            onClick = { onSelectPeriodMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index = idx, count = BusinessPeriodMode.entries.size),
                            modifier = Modifier.testTag("biz_period_${mode.name.lowercase()}")
                        ) {
                            Text(mode.shortLabel, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                if (state.periodMode != BusinessPeriodMode.ALL_TIME) {
                    WealthCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconButton(
                                onClick = { onShiftPeriod(-1) },
                                modifier = Modifier.testTag("biz_period_prev_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "Previous period")
                            }
                            Text(
                                text = ordersSummary.periodLabel,
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            IconButton(
                                onClick = { onShiftPeriod(1) },
                                modifier = Modifier.testTag("biz_period_next_btn")
                            ) {
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = "Next period")
                            }
                        }
                    }
                }
            }
        }

        // 3 Sub-Tabs: Sound Orders | General Ledger | Combined P&L
        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf(
                    "ઓર્ડર (${ordersSummary.totalOrderCount})",
                    "અન્ય (${state.filteredEntries.size})",
                    "P&L"
                ).forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 3),
                        modifier = Modifier.testTag("biz_subtab_$idx")
                    ) {
                        Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }

        when (subTab) {
            // =================================================================
            // SUB-TAB 0: SOUND BUSINESS ORDERS (ઓર્ડર બુક)
            // =================================================================
            0 -> {
                item {
                    SoundOrdersHeroCard(
                        summary = ordersSummary,
                        showMissingBillHeaderPrompt = activeBusinessForHeader != null && !activeBusinessForHeader.hasOfficialContactInfo,
                        onConfigureBillHeader = activeBusinessForHeader?.let { biz ->
                            { editingBusiness = biz }
                        },
                        onAddNewOrder = { showNewOrderDialog = true },
                        onExportOrderPdf = {
                            val report = SoundOrderCalculator.buildOrderReportTable(ordersSummary)
                            runCatching {
                                val file = ReportExporter.exportToPdf(context, report)
                                ReportExporter.shareFile(context, file, "application/pdf", report.title)
                            }.onSuccess {
                                onShowMessage("Sound Orders PDF (${ordersSummary.periodLabel}) ready.")
                            }.onFailure { err ->
                                onShowMessage(err.localizedMessage ?: "Failed to export Order PDF.")
                            }
                        },
                        onExportOrderExcel = {
                            val report = SoundOrderCalculator.buildOrderReportTable(ordersSummary)
                            runCatching {
                                val file = ReportExporter.exportToExcelXlsx(context, report)
                                ReportExporter.shareFile(
                                    context,
                                    file,
                                    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                    report.title
                                )
                            }.onSuccess {
                                onShowMessage("Sound Orders Excel (${ordersSummary.periodLabel}) ready.")
                            }.onFailure { err ->
                                onShowMessage(err.localizedMessage ?: "Failed to export Order Excel.")
                            }
                        }
                    )
                }

                // Order Status Filter Row
                item {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(SoundOrderFilterMode.entries) { mode ->
                            val count = when (mode) {
                                SoundOrderFilterMode.ALL -> ordersSummary.ordersWithExpenses.size
                                SoundOrderFilterMode.COMPLETED -> ordersSummary.completedOrderCount
                                SoundOrderFilterMode.BOOKED -> ordersSummary.upcomingOrderCount
                            }
                            FilterChip(
                                selected = orderFilter == mode,
                                onClick = { orderFilter = mode },
                                label = { Text("${mode.gujaratiLabel} ($count)") },
                                modifier = Modifier.testTag("order_filter_${mode.name.lowercase()}")
                            )
                        }
                    }
                }

                if (visibleOrders.isEmpty()) {
                    item {
                        WealthCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    Icons.Outlined.MusicNote,
                                    contentDescription = null,
                                    tint = wealthColors.gold,
                                    modifier = Modifier.size(32.dp)
                                )
                                Text(
                                    text = "${ordersSummary.periodLabel} માં કોઈ ઓર્ડર નથી",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                )
                                Text(
                                    text = "'+ નવો ઓર્ડર ઉમેરો' પર ટૅપ કરીને પ્રસંગનું નામ (દા.ત. નવચંડી), તારીખ, કુલ આવક અને ટેમ્પો/હેલ્પર ખર્ચ ઉમેરો — બચત આપમેળે ગણાશે.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(visibleOrders, key = { it.order.id }) { item ->
                        SoundOrderCard(
                            item = item,
                            accountsById = accountsById,
                            onEditOrder = { editingOrderItem = item },
                            onQuickAddExpense = { quickExpenseOrderItem = item },
                            onDeleteExpense = { exp ->
                                val remaining = item.expenses.filterNot { it.id == exp.id }
                                onDeleteQuickOrderExpense(item.order, exp, remaining)
                            },
                            onMarkCompleted = { completingOrderItem = item },
                            onUpdatePaymentStatus = { paymentStatusOrderId = item.order.id },
                            onOpenOfficialBill = { billingOrderId = item.order.id }
                        )
                    }
                }

                // Month-by-Month Orders Summary when viewing Year / FY / All-Time
                if (state.periodMode != BusinessPeriodMode.MONTH && ordersSummary.monthlyBreakdown.isNotEmpty()) {
                    item { SectionHeader(title = "મહિના મુજબ ઓર્ડર હિસાબ (${ordersSummary.periodLabel})") }
                    items(ordersSummary.monthlyBreakdown, key = { "ord_mo_${it.yearMonth}" }) { mo ->
                        val moPos = mo.totalNetSaving >= 0.0
                        WealthCard {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${mo.monthLabel} • ${mo.completedOrders} પૂર્ણ ઓર્ડર",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = InrFormatter.formatSigned(mo.totalNetSaving),
                                        style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                        color = if (moPos) wealthColors.profit else wealthColors.loss
                                    )
                                }
                                Text(
                                    text = "આવક +${InrFormatter.format(mo.totalIncome)}  •  ખર્ચ -${InrFormatter.format(mo.totalExpense)}  •  કુલ ઓર્ડર: ${mo.totalOrders}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                // Order Expense Category Breakdown Card
                if (ordersSummary.expenseCategoryBreakdown.isNotEmpty()) {
                    item { SoundOrderExpenseCategoryCard(summary = ordersSummary) }
                }
            }

            // =================================================================
            // SUB-TAB 1: GENERAL BUSINESS LEDGER (અન્ય ધંધાની આવક/ખર્ચ)
            // =================================================================
            1 -> {
                item {
                    val isProfit = summary.netProfitLoss >= 0.0
                    WealthCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "અન્ય ધંધાની આવક / ખર્ચ • ${summary.periodLabel}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = wealthColors.gold
                                    )
                                    Text(
                                        text = InrFormatter.formatSigned(summary.netProfitLoss),
                                        style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                                        color = if (isProfit) wealthColors.profit else wealthColors.loss
                                    )
                                    Text(
                                        text = "નવા સ્પીકર, દુકાન ભાડું, રિપેરિંગ કે અન્ય સામાન્ય વ્યવહાર",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth()) {
                                MetricMiniTile(
                                    label = "અન્ય આવક (${summary.incomeCount})",
                                    value = "+${InrFormatter.format(summary.totalIncome)}",
                                    valueColor = wealthColors.profit,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricMiniTile(
                                    label = "અન્ય ખર્ચ (${summary.expenseCount})",
                                    value = "-${InrFormatter.format(summary.totalExpense)}",
                                    valueColor = wealthColors.loss,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Button(
                                    onClick = { newEntryDialogType = BusinessEntryType.INCOME },
                                    colors = ButtonDefaults.buttonColors(containerColor = wealthColors.profit),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("biz_add_income_btn")
                                ) {
                                    Icon(Icons.Outlined.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("+ આવક", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = { newEntryDialogType = BusinessEntryType.EXPENSE },
                                    border = BorderStroke(1.dp, wealthColors.loss.copy(alpha = 0.65f)),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("biz_add_expense_btn")
                                ) {
                                    Icon(
                                        Icons.Outlined.ArrowUpward,
                                        contentDescription = null,
                                        tint = wealthColors.loss,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text("+ ખર્ચ", color = wealthColors.loss, maxLines = 1)
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        val report = BusinessPnlCalculator.buildBusinessReportTable(
                                            summary = summary,
                                            filteredEntries = state.filteredEntries,
                                            accounts = accounts
                                        )
                                        runCatching {
                                            val file = ReportExporter.exportToPdf(context, report)
                                            ReportExporter.shareFile(context, file, "application/pdf", report.title)
                                        }.onSuccess {
                                            onShowMessage("General Business PDF report ready.")
                                        }.onFailure { err ->
                                            onShowMessage(err.localizedMessage ?: "Failed to export Business PDF.")
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("biz_export_pdf_btn")
                                ) {
                                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ledger PDF", maxLines = 1)
                                }
                                OutlinedButton(
                                    onClick = {
                                        val report = BusinessPnlCalculator.buildBusinessReportTable(
                                            summary = summary,
                                            filteredEntries = state.filteredEntries,
                                            accounts = accounts
                                        )
                                        runCatching {
                                            val file = ReportExporter.exportToExcelXlsx(context, report)
                                            ReportExporter.shareFile(
                                                context,
                                                file,
                                                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                                                report.title
                                            )
                                        }.onSuccess {
                                            onShowMessage("General Business Excel report ready.")
                                        }.onFailure { err ->
                                            onShowMessage(err.localizedMessage ?: "Failed to export Business Excel.")
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("biz_export_excel_btn")
                                ) {
                                    Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Ledger Excel", maxLines = 1)
                                }
                            }
                        }
                    }
                }

                if (state.filteredEntries.isEmpty()) {
                    item {
                        WealthCard {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(20.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "${summary.periodLabel} માં કોઈ અન્ય એન્ટ્રી નથી",
                                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    text = "દુકાન ભાડું, નવા સ્પીકર કે રિપેરિંગ જેવા ઓર્ડર સિવાયના ખર્ચ અહીં નોંધી શકાય છે.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    items(state.filteredEntries, key = { it.id }) { entry ->
                        val entryIsIncome = entry.entryTypeEnum == BusinessEntryType.INCOME
                        val acctName = accountsById[entry.linkedAccountId]?.name
                        WealthCard(
                            modifier = Modifier
                                .clickable { editingEntry = entry }
                                .testTag("biz_entry_card_${entry.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .background(
                                            color = (if (entryIsIncome) wealthColors.profit else wealthColors.loss).copy(alpha = 0.14f),
                                            shape = CircleShape
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (entryIsIncome) Icons.Outlined.ArrowDownward else Icons.Outlined.ArrowUpward,
                                        contentDescription = null,
                                        tint = if (entryIsIncome) wealthColors.profit else wealthColors.loss,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = entry.title,
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${entry.entryDate} • ${entry.businessName} • ${entry.category}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (entry.syncedToBank) {
                                        Row(
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Icon(
                                                Icons.Outlined.AccountBalance,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.primary,
                                                modifier = Modifier.size(12.dp)
                                            )
                                            Text(
                                                text = if (entryIsIncome) {
                                                    "Credited to ${acctName ?: "Bank"}"
                                                } else {
                                                    "Deducted from ${acctName ?: "Bank"}"
                                                },
                                                style = MaterialTheme.typography.labelSmall,
                                                color = MaterialTheme.colorScheme.primary
                                            )
                                        }
                                    }
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text(
                                        text = if (entryIsIncome) "+${InrFormatter.format(entry.amount)}" else "-${InrFormatter.format(entry.amount)}",
                                        style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                        color = if (entryIsIncome) wealthColors.profit else wealthColors.loss
                                    )
                                    Text(
                                        text = entry.paymentMethodEnum.displayName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // =================================================================
            // SUB-TAB 2: COMBINED PROFIT & LOSS SUMMARY (ઓર્ડર + અન્ય કુલ P&L)
            // =================================================================
            else -> {
                item {
                    val combinedIncome = ordersSummary.totalOrderIncome + summary.totalIncome
                    val combinedExpense = ordersSummary.totalOrderExpense + summary.totalExpense
                    val combinedNet = combinedIncome - combinedExpense
                    val combinedProfit = combinedNet >= 0.0
                    val combinedMargin = if (combinedIncome > 0.0) (combinedNet / combinedIncome) * 100.0 else 0.0

                    WealthCard {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = "કુલ ધંધાનો નફો-નુકસાન • ${ordersSummary.periodLabel}",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = wealthColors.gold
                            )
                            Text(
                                text = InrFormatter.formatSigned(combinedNet),
                                style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                                color = if (combinedProfit) wealthColors.profit else wealthColors.loss
                            )
                            Text(
                                text = "Combined Margin ${InrFormatter.formatPercent(combinedMargin)} • ${ordersSummary.completedOrderCount} પૂરા ઓર્ડર",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            HorizontalDivider()
                            Row(modifier = Modifier.fillMaxWidth()) {
                                MetricMiniTile(
                                    label = "કુલ આવક",
                                    value = "+${InrFormatter.format(combinedIncome)}",
                                    valueColor = wealthColors.profit,
                                    modifier = Modifier.weight(1f)
                                )
                                MetricMiniTile(
                                    label = "કુલ ખર્ચ",
                                    value = "-${InrFormatter.format(combinedExpense)}",
                                    valueColor = wealthColors.loss,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(10.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    Text(
                                        text = "• સાઉન્ડ ઓર્ડર (${ordersSummary.totalOrderCount}): આવક +${InrFormatter.format(ordersSummary.totalOrderIncome)} | ખર્ચ -${InrFormatter.format(ordersSummary.totalOrderExpense)} | બચત ${InrFormatter.formatSigned(ordersSummary.totalNetSaving)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "• અન્ય ખાતું (${state.filteredEntries.size}): આવક +${InrFormatter.format(summary.totalIncome)} | ખર્ચ -${InrFormatter.format(summary.totalExpense)} | નેટ ${InrFormatter.formatSigned(summary.netProfitLoss)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                if (ordersSummary.monthlyBreakdown.isNotEmpty()) {
                    item { SectionHeader(title = "મહિના મુજબ ઓર્ડર સારાંશ") }
                    items(ordersSummary.monthlyBreakdown, key = { "pnl_ord_mo_${it.yearMonth}" }) { mo ->
                        WealthCard {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        text = "${mo.monthLabel} (${mo.completedOrders} પૂર્ણ)",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                                    )
                                    Text(
                                        text = InrFormatter.formatSigned(mo.totalNetSaving),
                                        style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                                        color = if (mo.totalNetSaving >= 0.0) wealthColors.profit else wealthColors.loss
                                    )
                                }
                                Text(
                                    text = "આવક +${InrFormatter.format(mo.totalIncome)} • ખર્ચ -${InrFormatter.format(mo.totalExpense)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }

                if (ordersSummary.expenseCategoryBreakdown.isNotEmpty()) {
                    item { SoundOrderExpenseCategoryCard(summary = ordersSummary) }
                }

                if (summary.expenseCategoryBreakdown.isNotEmpty()) {
                    item { SectionHeader(title = "અન્ય ખર્ચનો સારાંશ (General Expense)") }
                    items(summary.expenseCategoryBreakdown, key = { "biz_exp_cat_${it.category}" }) { cat ->
                        WealthCard {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${cat.category} (${cat.entryCount})", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        text = "-${InrFormatter.format(cat.totalAmount)} (${InrFormatter.formatPercent(cat.sharePercent)})",
                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                                        color = wealthColors.loss
                                    )
                                }
                                LinearProgressIndicator(
                                    progress = { (cat.sharePercent / 100.0).toFloat().coerceIn(0f, 1f) },
                                    color = wealthColors.loss,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        item { Spacer(Modifier.height(72.dp)) }
    }

    // Dialogs
    if (showAddBusinessDialog || editingBusiness != null) {
        AddEditBusinessProfileDialog(
            existing = editingBusiness,
            accounts = accounts,
            onDismiss = {
                showAddBusinessDialog = false
                editingBusiness = null
            },
            onSave = { biz ->
                onSaveBusinessProfile(biz)
                showAddBusinessDialog = false
                editingBusiness = null
            },
            onDelete = editingBusiness?.let { biz ->
                {
                    onDeleteBusinessProfile(biz)
                    editingBusiness = null
                }
            }
        )
    }

    val entryTypeForModal = newEntryDialogType
    if (entryTypeForModal != null || editingEntry != null) {
        AddEditBusinessEntryDialog(
            existing = editingEntry,
            initialEntryType = entryTypeForModal ?: editingEntry?.entryTypeEnum ?: BusinessEntryType.INCOME,
            businesses = state.businesses,
            defaultBusinessId = state.selectedBusinessId,
            accounts = accounts,
            onDismiss = {
                newEntryDialogType = null
                editingEntry = null
            },
            onSave = { saved, acct ->
                val orig = editingEntry
                if (orig == null) {
                    onAddBusinessEntry(saved, acct)
                } else {
                    onUpdateBusinessEntry(orig, saved)
                }
                newEntryDialogType = null
                editingEntry = null
            },
            onDelete = editingEntry?.let { entry ->
                {
                    onDeleteBusinessEntry(entry)
                    editingEntry = null
                }
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }

    if (showNewOrderDialog || editingOrderItem != null) {
        val currentEdit = editingOrderItem
        AddEditSoundOrderDialog(
            existingOrder = currentEdit?.order,
            existingExpenses = currentEdit?.expenses.orEmpty(),
            businesses = state.businesses,
            defaultBusinessId = state.selectedBusinessId,
            accounts = accounts,
            onDismiss = {
                showNewOrderDialog = false
                editingOrderItem = null
            },
            onSave = { updatedOrder, draftExpenses ->
                onSaveSoundOrder(
                    currentEdit?.order,
                    updatedOrder,
                    currentEdit?.expenses.orEmpty(),
                    draftExpenses
                )
                showNewOrderDialog = false
                editingOrderItem = null
            },
            onDelete = currentEdit?.let { item ->
                {
                    onDeleteSoundOrder(item.order, item.expenses)
                    editingOrderItem = null
                }
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }

    val quickExpTarget = quickExpenseOrderItem
    if (quickExpTarget != null) {
        QuickAddOrderExpenseDialog(
            order = quickExpTarget.order,
            currentTotalExpense = quickExpTarget.effectiveTotalExpense,
            onDismiss = { quickExpenseOrderItem = null },
            onAdd = { draft ->
                onAddQuickOrderExpense(quickExpTarget.order, quickExpTarget.expenses, draft)
                quickExpenseOrderItem = null
            }
        )
    }

    val completeTarget = completingOrderItem
    if (completeTarget != null) {
        CompleteSoundOrderDialog(
            order = completeTarget.order,
            effectiveTotalExpense = completeTarget.effectiveTotalExpense,
            accounts = accounts,
            onDismiss = { completingOrderItem = null },
            onConfirmComplete = { finalReceived, syncToBank, accountId, method ->
                onMarkOrderCompleted(
                    completeTarget.order,
                    completeTarget.expenses,
                    finalReceived,
                    syncToBank,
                    accountId,
                    method
                )
                completingOrderItem = null
            }
        )
    }

    val activePaymentStatusItem = paymentStatusOrderId?.let { id ->
        ordersSummary.ordersWithExpenses.firstOrNull { it.order.id == id }
    }
    if (activePaymentStatusItem != null) {
        UpdateOrderPaymentStatusDialog(
            order = activePaymentStatusItem.order,
            onDismiss = { paymentStatusOrderId = null },
            onSavePaymentStatus = { newReceived, method ->
                onUpdateOrderPaymentStatus(
                    activePaymentStatusItem.order,
                    activePaymentStatusItem.expenses,
                    newReceived,
                    method
                )
                paymentStatusOrderId = null
            }
        )
    }

    val activeBillItem = billingOrderId?.let { id ->
        ordersSummary.ordersWithExpenses.firstOrNull { it.order.id == id }
    }
    if (activeBillItem != null) {
        val activeBillOrder = activeBillItem.order
        val billBusiness = state.businesses.firstOrNull { it.id == activeBillOrder.businessId }
            ?: state.businesses.firstOrNull()
        OfficialOrderBillDialog(
            order = activeBillOrder,
            business = billBusiness,
            onDismiss = { billingOrderId = null },
            onEditBusinessHeader = {
                if (billBusiness != null) {
                    editingBusiness = billBusiness
                } else {
                    showAddBusinessDialog = true
                }
            },
            onUpdatePaymentStatus = { newReceived, method ->
                onUpdateOrderPaymentStatus(
                    activeBillOrder,
                    activeBillItem.expenses,
                    newReceived,
                    method
                )
            },
            onPrintBill = { billData ->
                runCatching {
                    val file = SoundOrderBillPdfGenerator.generateOfficialBillPdf(context, billData)
                    SoundOrderBillPdfGenerator.printOfficialBillPdf(
                        context = context,
                        pdfFile = file,
                        jobName = "${billData.businessName} - ${billData.invoiceNumber}"
                    )
                }.onSuccess {
                    onShowMessage("Print preview opened (${billData.invoiceNumber}).")
                }.onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Failed to print official PDF bill.")
                }
            },
            onShareBill = { billData ->
                runCatching {
                    val file = SoundOrderBillPdfGenerator.generateOfficialBillPdf(context, billData)
                    SoundOrderBillPdfGenerator.shareOfficialBillPdf(
                        context = context,
                        pdfFile = file,
                        chooserTitle = "${billData.receiptTitleEnglish} - ${billData.invoiceNumber}"
                    )
                }.onSuccess {
                    onShowMessage("Official PDF Bill ready to share (${billData.invoiceNumber}).")
                }.onFailure { err ->
                    onShowMessage(err.localizedMessage ?: "Failed to share official PDF bill.")
                }
            }
        )
    }
}
