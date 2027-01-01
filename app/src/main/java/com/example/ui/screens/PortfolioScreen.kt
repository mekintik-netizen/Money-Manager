package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.BankAccount
import com.example.data.model.Investment
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentStatus
import com.example.data.model.InvestmentTransaction
import com.example.data.model.PortfolioSummary
import com.example.data.model.PriceSource
import com.example.data.model.TransactionType
import com.example.domain.InrFormatter
import com.example.ui.components.EmptyPortfolioBanner
import com.example.ui.components.MetricMiniTile
import com.example.ui.components.PriceSourceBadge
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.components.WealthCard
import com.example.ui.components.categoryColor
import com.example.ui.components.categoryIcon
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle

@Composable
fun PortfolioScreen(
    summary: PortfolioSummary,
    investments: List<Investment>,
    transactions: List<InvestmentTransaction>,
    accounts: List<BankAccount>,
    selectedCategory: InvestmentCategory?,
    onSelectCategory: (InvestmentCategory?) -> Unit,
    onOpenAddInvestment: () -> Unit,
    onUpdateValuation: (Investment, Double, Double, PriceSource, String) -> Unit,
    onUpdateStatus: (Investment, InvestmentStatus) -> Unit,
    onRecordTransaction: (Investment, TransactionType, Double, Double, Double, Double, String, BankAccount?, String) -> Unit,
    onManualCorrection: (Investment, String) -> Unit,
    onDeleteInvestment: (String) -> Unit,
    onQuickAddAccount: (() -> Unit)? = null
) {
    val wealthColors = LocalWealthColors.current
    var subTab by remember { mutableIntStateOf(0) } // 0 = Holdings, 1 = Profit & Loss Analysis
    var showWithdrawnHistory by remember { mutableStateOf(false) }
    var selectedInvestmentId by remember { mutableStateOf<String?>(null) }

    val heldInvestments = remember(investments) { investments.filter { it.isCurrentlyHeld } }
    val withdrawnInvestments = remember(investments) { investments.filter { !it.isCurrentlyHeld } }
    val scopedInvestments = if (showWithdrawnHistory) withdrawnInvestments else heldInvestments

    val filtered = remember(scopedInvestments, selectedCategory) {
        if (selectedCategory == null) scopedInvestments else scopedInvestments.filter { it.categoryEnum == selectedCategory }
    }
    val activeDetailHolding = remember(investments, selectedInvestmentId) {
        investments.firstOrNull { it.id == selectedInvestmentId }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            SectionHeader(
                title = "Investment Portfolio",
                subtitle = "${heldInvestments.size} currently held • ${InrFormatter.format(summary.totalCurrentValue)}",
                trailing = {
                    Button(
                        onClick = onOpenAddInvestment,
                        modifier = Modifier.testTag("portfolio_add_btn")
                    ) {
                        Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            )
        }

        item {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                listOf("Holdings", "P&L Analysis").forEachIndexed { idx, label ->
                    SegmentedButton(
                        selected = subTab == idx,
                        onClick = { subTab = idx },
                        shape = SegmentedButtonDefaults.itemShape(index = idx, count = 2),
                        modifier = Modifier.testTag("portfolio_subtab_$idx")
                    ) {
                        Text(label)
                    }
                }
            }
        }

        if (subTab == 0) {
            if (withdrawnInvestments.isNotEmpty()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = !showWithdrawnHistory,
                            onClick = { showWithdrawnHistory = false },
                            label = { Text("Current Held (${heldInvestments.size})") },
                            modifier = Modifier.testTag("portfolio_filter_held")
                        )
                        FilterChip(
                            selected = showWithdrawnHistory,
                            onClick = { showWithdrawnHistory = true },
                            label = { Text("Withdrawn History (${withdrawnInvestments.size})") },
                            modifier = Modifier.testTag("portfolio_filter_withdrawn")
                        )
                    }
                }
            }

            item {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    item {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("All (${scopedInvestments.size})") }
                        )
                    }
                    items(InvestmentCategory.entries) { cat ->
                        val cnt = scopedInvestments.count { it.categoryEnum == cat }
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { onSelectCategory(cat) },
                            label = { Text(if (cnt > 0) "${cat.shortLabel} ($cnt)" else cat.shortLabel) }
                        )
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    EmptyPortfolioBanner(
                        title = when {
                            showWithdrawnHistory -> "No Withdrawn / Closed Holdings"
                            selectedCategory == null -> "No Active Investments Yet"
                            else -> "No Active ${selectedCategory.displayName}"
                        },
                        description = if (showWithdrawnHistory) {
                            "Withdrawn or redeemed SIPs appear here for reference only and are excluded from Yearly Investment totals."
                        } else {
                            "Only currently held SIPs & investments are shown here. Add your Mutual Funds/SIP, Stocks, Gold/Silver, FD/RD, or Retirement holdings."
                        },
                        action = {
                            if (!showWithdrawnHistory) {
                                Button(onClick = onOpenAddInvestment) {
                                    Icon(Icons.Outlined.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Investment")
                                }
                            }
                        }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { inv ->
                    HoldingCard(
                        investment = inv,
                        onClick = { selectedInvestmentId = inv.id }
                    )
                }
            }
        } else {
            // PROFIT & LOSS ANALYSIS (Module 15 K)
            item {
                WealthCard {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Overall Profit & Loss Summary", style = MaterialTheme.typography.titleMedium)
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile("Total Principal", InrFormatter.format(summary.totalInvestedPrincipal), modifier = Modifier.weight(1f))
                            MetricMiniTile("Est. Market Value", InrFormatter.format(summary.totalCurrentValue), modifier = Modifier.weight(1f))
                        }
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile(
                                "Unrealized Gain/Loss",
                                "${InrFormatter.formatSigned(summary.unrealizedProfit)} (${InrFormatter.formatPercent(summary.unrealizedProfitPercent, true)})",
                                valueColor = if (summary.unrealizedProfit >= 0) wealthColors.profit else wealthColors.loss,
                                modifier = Modifier.weight(1f)
                            )
                            MetricMiniTile(
                                "Realized Profit",
                                InrFormatter.formatSigned(summary.realizedProfit),
                                valueColor = if (summary.realizedProfit >= 0) wealthColors.profit else wealthColors.loss,
                                modifier = Modifier.weight(1f)
                            )
                        }
                        HorizontalDivider()
                        Row(modifier = Modifier.fillMaxWidth()) {
                            MetricMiniTile("Dividends / Interest / Rent", InrFormatter.format(summary.totalIncomeReceived), valueColor = wealthColors.gold, modifier = Modifier.weight(1f))
                            MetricMiniTile("Fees & Taxes", InrFormatter.format(summary.totalFeesAndTaxes), modifier = Modifier.weight(1f))
                        }
                        Text(
                            "Principal, market appreciation, realized gains, dividends/interest, and fees/taxes are tracked in strictly separate ledgers.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { SectionHeader(title = "Category-Wise Performance") }
            items(summary.categoryBreakdown, key = { "pnl_cat_${it.category.name}" }) { cat ->
                WealthCard {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(cat.label, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${InrFormatter.formatSigned(cat.unrealizedProfit)} (${InrFormatter.formatPercent(cat.unrealizedPercent, true)})",
                                style = MoneyMetricStyle,
                                color = if (cat.unrealizedProfit >= 0) wealthColors.profit else wealthColors.loss
                            )
                        }
                        Text(
                            "Principal: ${InrFormatter.format(cat.investedPrincipal)} • Value: ${InrFormatter.format(cat.currentValue)} • Realized: ${InrFormatter.formatSigned(cat.realizedProfit)} • Income: ${InrFormatter.format(cat.incomeReceived)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            item { SectionHeader(title = "Year-Wise Performance") }
            if (summary.yearPerformance.isEmpty()) {
                item {
                    WealthCard {
                        Text(
                            "Year-wise statistics appear once transactions are logged.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(summary.yearPerformance, key = { "yr_${it.year}" }) { yp ->
                    WealthCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text("Year ${yp.year}", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Invested ${InrFormatter.format(yp.totalInvested)} • Redeemed ${InrFormatter.format(yp.totalRedeemed)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    InrFormatter.formatSigned(yp.realizedProfit),
                                    style = MoneyMetricStyle,
                                    color = if (yp.realizedProfit >= 0) wealthColors.profit else wealthColors.loss
                                )
                                Text(
                                    "Inc ${InrFormatter.formatCompact(yp.incomeReceived)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = wealthColors.gold
                                )
                            }
                        }
                    }
                }
            }

            item { SectionHeader(title = "Investment-Wise Performance") }
            items(investments.sortedByDescending { it.unrealizedProfit }, key = { "inv_pnl_${it.id}" }) { inv ->
                HoldingCard(investment = inv, onClick = { selectedInvestmentId = inv.id })
            }
        }

        item { Spacer(Modifier.height(24.dp)) }
    }

    activeDetailHolding?.let { inv ->
        InvestmentDetailDialog(
            investment = inv,
            transactions = transactions,
            accounts = accounts,
            onDismiss = { selectedInvestmentId = null },
            onUpdateValuation = { up, tv, src, dt -> onUpdateValuation(inv, up, tv, src, dt) },
            onUpdateStatus = { st -> onUpdateStatus(inv, st) },
            onRecordTransaction = { type, amt, units, price, fees, dt, acct, note ->
                onRecordTransaction(inv, type, amt, units, price, fees, dt, acct, note)
            },
            onManualCorrection = { edited, reason -> onManualCorrection(edited, reason) },
            onDelete = {
                onDeleteInvestment(inv.id)
                selectedInvestmentId = null
            },
            onQuickAddAccount = onQuickAddAccount
        )
    }
}

@Composable
private fun HoldingCard(
    investment: Investment,
    onClick: () -> Unit
) {
    val wealthColors = LocalWealthColors.current
    val pnlColor = if (investment.unrealizedProfit >= 0) wealthColors.profit else wealthColors.loss

    WealthCard(
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag("holding_card_${investment.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .background(categoryColor(investment.categoryEnum).copy(alpha = 0.14f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = categoryIcon(investment.categoryEnum),
                        contentDescription = null,
                        tint = categoryColor(investment.categoryEnum),
                        modifier = Modifier.size(20.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = investment.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = buildString {
                            append(investment.subType.ifBlank { investment.categoryDisplayLabel })
                            if (investment.symbol.isNotBlank()) append(" • ${investment.symbol}")
                            if (investment.exchange.isNotBlank()) append(" (${investment.exchange})")
                            if (investment.institution.isNotBlank()) append(" • ${investment.institution}")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                StatusPill(investment.statusEnum)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                MetricMiniTile("Principal", InrFormatter.format(investment.investedPrincipal))
                MetricMiniTile("Current Value", InrFormatter.format(investment.currentValue))
                MetricMiniTile(
                    "Unrealized P&L",
                    "${InrFormatter.formatSigned(investment.unrealizedProfit)} (${InrFormatter.formatPercent(investment.unrealizedProfitPercent, true)})",
                    valueColor = pnlColor
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                PriceSourceBadge(investment.priceSourceEnum, investment.priceUpdatedDate)
                if (investment.monthlySipAmount > 0.0) {
                    Text(
                        text = "SIP ${InrFormatter.format(investment.monthlySipAmount)}/mo",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else if (investment.maturityDate.isNotBlank()) {
                    Text(
                        text = "Mat: ${investment.maturityDate}",
                        style = MaterialTheme.typography.labelSmall,
                        color = wealthColors.gold
                    )
                }
            }
        }
    }
}
