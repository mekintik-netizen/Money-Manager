package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.outlined.Payments
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Print
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BankAccount
import com.example.data.model.SoundOrderExpense
import com.example.data.model.SoundOrderStatus
import com.example.data.model.SoundOrderWithExpenses
import com.example.data.model.SoundOrdersSummary
import com.example.domain.InrFormatter
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.WealthCard
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle

@Composable
fun SoundOrdersHeroCard(
    summary: SoundOrdersSummary,
    showMissingBillHeaderPrompt: Boolean = false,
    onConfigureBillHeader: (() -> Unit)? = null,
    onAddNewOrder: () -> Unit,
    onExportOrderPdf: () -> Unit,
    onExportOrderExcel: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    val isProfit = summary.totalNetSaving >= 0.0
    val heroTint = Brush.linearGradient(
        colors = listOf(
            wealthColors.profit.copy(alpha = 0.10f),
            wealthColors.gold.copy(alpha = 0.08f)
        )
    )

    WealthCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroTint)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "ઓર્ડર મોનિટર • ${summary.periodLabel}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = wealthColors.gold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = InrFormatter.formatSigned(summary.totalNetSaving, showDecimals = false),
                        style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                        color = if (isProfit) wealthColors.profit else wealthColors.loss
                    )
                    Text(
                        text = if (isProfit) {
                            "કુલ ચોખ્ખી બચત (Net Saving) • Margin ${InrFormatter.formatPercent(summary.profitMarginPercent)}"
                        } else {
                            "કુલ નુકસાન (Net Loss)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = wealthColors.profit.copy(alpha = 0.15f)
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = "${summary.completedOrderCount}",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.profit
                        )
                        Text(
                            text = "પૂરા ઓર્ડર",
                            style = MaterialTheme.typography.labelSmall,
                            color = wealthColors.profit
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

            Row(modifier = Modifier.fillMaxWidth()) {
                MetricMiniTile(
                    label = "કુલ આવક (Income)",
                    value = "+${InrFormatter.format(summary.totalOrderIncome)}",
                    valueColor = wealthColors.profit,
                    modifier = Modifier.weight(1f)
                )
                MetricMiniTile(
                    label = "કુલ ખર્ચ (Expense)",
                    value = "-${InrFormatter.format(summary.totalOrderExpense)}",
                    valueColor = wealthColors.loss,
                    modifier = Modifier.weight(1f)
                )
                MetricMiniTile(
                    label = "આગામી બુકિંગ",
                    value = "${summary.upcomingOrderCount} Booked",
                    valueColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
            }

            AnimatedVisibility(visible = summary.totalPendingAmount > 0.0) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = wealthColors.gold.copy(alpha = 0.16f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "બાકી ઉઘરાણી (Pending Collection)",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = InrFormatter.format(summary.totalPendingAmount),
                            style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.gold
                        )
                    }
                }
            }

            Button(
                onClick = onAddNewOrder,
                colors = ButtonDefaults.buttonColors(containerColor = wealthColors.profit),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("sound_add_order_btn")
            ) {
                Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(6.dp))
                Text("+ નવો ઓર્ડર ઉમેરો (New Sound Order)")
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onExportOrderPdf,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sound_export_order_pdf_btn")
                ) {
                    Icon(Icons.Outlined.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Order PDF", maxLines = 1)
                }
                OutlinedButton(
                    onClick = onExportOrderExcel,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("sound_export_order_excel_btn")
                ) {
                    Icon(Icons.Outlined.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Order Excel", maxLines = 1)
                }
            }

            if (showMissingBillHeaderPrompt && onConfigureBillHeader != null) {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.65f),
                    border = BorderStroke(1.dp, wealthColors.gold.copy(alpha = 0.45f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConfigureBillHeader() }
                        .testTag("sound_setup_bill_header_banner")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Storefront,
                            contentDescription = null,
                            tint = wealthColors.gold,
                            modifier = Modifier.size(18.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "ઓફિશિયલ બિલ માટે મોબાઇલ અને એડ્રેસ ઉમેરો",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "દરેક કસ્ટમર PDF બિલ અને બુકિંગ રસીદમાં પ્રિન્ટ થશે",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = "સેટ કરો",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoundOrderCard(
    item: SoundOrderWithExpenses,
    accountsById: Map<String, BankAccount>,
    onEditOrder: () -> Unit,
    onQuickAddExpense: () -> Unit,
    onDeleteExpense: (SoundOrderExpense) -> Unit,
    onMarkCompleted: () -> Unit,
    onUpdatePaymentStatus: () -> Unit,
    onOpenOfficialBill: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    val order = item.order
    val status = order.statusEnum
    val savingPositive = item.netSaving >= 0.0
    val statusColor = when (status) {
        SoundOrderStatus.COMPLETED -> wealthColors.profit
        SoundOrderStatus.BOOKED -> wealthColors.gold
        SoundOrderStatus.CANCELLED -> MaterialTheme.colorScheme.outline
    }
    val acctName = accountsById[order.linkedAccountId]?.name

    WealthCard(
        modifier = Modifier
            .clickable { onEditOrder() }
            .testTag("sound_order_card_${order.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Top Header Row: Event Name, Date, Venue & Status Badge
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(statusColor.copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Outlined.MusicNote,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = order.orderTitle,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val subtitleParts = buildList {
                        add(order.eventDate)
                        if (order.clientName.isNotBlank()) add(order.clientName)
                        if (order.venue.isNotBlank()) add(order.venue)
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Event,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(13.dp)
                        )
                        Text(
                            text = subtitleParts.joinToString(" • "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = statusColor.copy(alpha = 0.15f)
                ) {
                    Text(
                        text = "${status.gujaratiLabel} • ${status.displayName}",
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = statusColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            // 3-Column Financial Bar: આવક | ખર્ચ | બચત
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "આવક (Income)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = InrFormatter.format(order.totalAmount),
                            style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.profit
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "ખર્ચ (Expense)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = "-${InrFormatter.format(item.effectiveTotalExpense)}",
                            style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                            color = wealthColors.loss
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "બચત (Saving)",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = if (status == SoundOrderStatus.CANCELLED) "—"
                            else InrFormatter.formatSigned(item.netSaving),
                            style = MoneyMetricStyle.copy(fontWeight = FontWeight.Bold),
                            color = if (status == SoundOrderStatus.CANCELLED) {
                                MaterialTheme.colorScheme.outline
                            } else if (savingPositive) {
                                wealthColors.profit
                            } else {
                                wealthColors.loss
                            }
                        )
                    }
                }
            }

            // Interactive Payment Status Bar (PAYMENT PENDING / PAYMENT DONE) + Bank Sync badge
            if (status != SoundOrderStatus.CANCELLED) {
                val isPaymentDone = item.pendingAmount <= 0.01 && order.totalAmount > 0.0
                val paymentStatusColor = if (isPaymentDone) wealthColors.profit else wealthColors.loss
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = paymentStatusColor.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, paymentStatusColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onUpdatePaymentStatus() }
                        .testTag("order_payment_status_${order.id}")
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 9.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Outlined.Payments,
                                contentDescription = null,
                                tint = paymentStatusColor,
                                modifier = Modifier.size(18.dp)
                            )
                            Column {
                                Text(
                                    text = if (isPaymentDone) {
                                        "PAYMENT DONE • પેમેન્ટ પૂર્ણ"
                                    } else {
                                        "PAYMENT PENDING • પેમેન્ટ બાકી"
                                    },
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = paymentStatusColor
                                )
                                Text(
                                    text = if (isPaymentDone) {
                                        "મળેલ: ${InrFormatter.format(order.receivedAmount)} (${order.paymentMethodEnum.displayName})"
                                    } else {
                                        "જમા: ${InrFormatter.format(order.receivedAmount)} • બાકી: ${InrFormatter.format(item.pendingAmount)}"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = paymentStatusColor.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = if (isPaymentDone) "બદલો" else "અપડેટ કરો",
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = paymentStatusColor,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                }
            }

            if (order.syncedToBank) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Outlined.AccountBalance,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Synced: ${acctName ?: "Bank"}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }

            // Itemized Order Expenses Chips (e.g., ટેમ્પો ભાડું ₹300)
            if (item.expenses.isNotEmpty()) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    item.expenses.forEach { exp ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = wealthColors.loss.copy(alpha = 0.09f),
                            border = BorderStroke(0.8.dp, wealthColors.loss.copy(alpha = 0.25f))
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.padding(start = 8.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                            ) {
                                Text(
                                    text = "${exp.title}: ${InrFormatter.format(exp.amount)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(Modifier.width(2.dp))
                                Icon(
                                    imageVector = Icons.Outlined.Close,
                                    contentDescription = "Remove expense ${exp.title}",
                                    tint = wealthColors.loss,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { onDeleteExpense(exp) }
                                )
                            }
                        }
                    }
                }
            }

            // Quick Action Bar
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onQuickAddExpense,
                        border = BorderStroke(1.dp, wealthColors.loss.copy(alpha = 0.55f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("order_quick_add_expense_${order.id}")
                    ) {
                        Icon(
                            Icons.Outlined.ReceiptLong,
                            contentDescription = null,
                            tint = wealthColors.loss,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("+ ખર્ચ", color = wealthColors.loss, maxLines = 1)
                    }

                    OutlinedButton(
                        onClick = onOpenOfficialBill,
                        border = BorderStroke(1.dp, wealthColors.gold.copy(alpha = 0.7f)),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("order_official_bill_${order.id}")
                    ) {
                        Icon(
                            Icons.Outlined.Print,
                            contentDescription = null,
                            tint = wealthColors.gold,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("બિલ PDF", color = wealthColors.gold, maxLines = 1)
                    }
                }

                if (status == SoundOrderStatus.BOOKED) {
                    Button(
                        onClick = onMarkCompleted,
                        colors = ButtonDefaults.buttonColors(containerColor = wealthColors.profit),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("order_mark_complete_${order.id}")
                    ) {
                        Icon(Icons.Outlined.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("પૂર્ણ કરો (Complete & Settle)", maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun SoundOrderExpenseCategoryCard(
    summary: SoundOrdersSummary
) {
    val wealthColors = LocalWealthColors.current
    if (summary.expenseCategoryBreakdown.isEmpty()) return

    WealthCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "ઓર્ડર ખર્ચનો સારાંશ (Order Expense Breakdown)",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
            )
            summary.expenseCategoryBreakdown.forEach { cat ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "${cat.category} (${cat.entryCount})",
                            style = MaterialTheme.typography.bodySmall
                        )
                        Text(
                            text = "-${InrFormatter.format(cat.totalAmount)} (${InrFormatter.formatPercent(cat.sharePercent)})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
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
