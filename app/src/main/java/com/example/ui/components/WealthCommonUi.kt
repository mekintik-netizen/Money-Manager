package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalance
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Diamond
import androidx.compose.material.icons.outlined.Gavel
import androidx.compose.material.icons.outlined.Savings
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.InvestmentCategory
import com.example.data.model.InvestmentStatus
import com.example.data.model.PriceSource
import com.example.ui.theme.LocalWealthColors
import com.example.ui.theme.MoneyMetricStyle

fun categoryIcon(category: InvestmentCategory): ImageVector = when (category) {
    InvestmentCategory.MUTUAL_FUND -> Icons.Outlined.TrendingUp
    InvestmentCategory.STOCK -> Icons.Outlined.ShowChart
    InvestmentCategory.GOLD_SILVER -> Icons.Outlined.Diamond
    InvestmentCategory.FD_RD -> Icons.Outlined.AccountBalance
    InvestmentCategory.RETIREMENT -> Icons.Outlined.Savings
    InvestmentCategory.BONDS_GOVT -> Icons.Outlined.Gavel
    InvestmentCategory.REAL_ESTATE -> Icons.Outlined.Apartment
    InvestmentCategory.CUSTOM -> Icons.Outlined.Category
}

@Composable
fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        if (trailing != null) {
            trailing()
        }
    }
}

@Composable
fun WealthCard(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        content()
    }
}

@Composable
fun PriceSourceBadge(
    source: PriceSource,
    updatedDate: String,
    modifier: Modifier = Modifier
) {
    val wealthColors = LocalWealthColors.current
    val (bg, fg, label) = when (source) {
        PriceSource.MANUAL -> Triple(
            MaterialTheme.colorScheme.surfaceVariant,
            MaterialTheme.colorScheme.onSurfaceVariant,
            "Manual"
        )
        PriceSource.ESTIMATED -> Triple(
            wealthColors.warning.copy(alpha = 0.14f),
            wealthColors.warning,
            "Estimated"
        )
        PriceSource.VERIFIED_MARKET -> Triple(
            wealthColors.profit.copy(alpha = 0.14f),
            wealthColors.profit,
            "Verified"
        )
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(6.dp),
        color = bg
    ) {
        Text(
            text = if (updatedDate.isNotBlank()) "$label • $updatedDate" else label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
        )
    }
}

@Composable
fun StatusPill(
    status: InvestmentStatus,
    modifier: Modifier = Modifier
) {
    val wealthColors = LocalWealthColors.current
    val (bg, fg) = when (status) {
        InvestmentStatus.ACTIVE -> wealthColors.profit.copy(alpha = 0.14f) to wealthColors.profit
        InvestmentStatus.PAUSED -> wealthColors.warning.copy(alpha = 0.16f) to wealthColors.warning
        InvestmentStatus.STOPPED -> wealthColors.loss.copy(alpha = 0.14f) to wealthColors.loss
        InvestmentStatus.MATURED -> wealthColors.gold.copy(alpha = 0.2f) to wealthColors.gold
        InvestmentStatus.SOLD -> MaterialTheme.colorScheme.surfaceVariant to MaterialTheme.colorScheme.onSurfaceVariant
    }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg
    ) {
        Text(
            text = status.displayName,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
fun MetricMiniTile(
    label: String,
    value: String,
    valueColor: Color = MaterialTheme.colorScheme.onSurface,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            style = MoneyMetricStyle,
            color = valueColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun EmptyPortfolioBanner(
    title: String,
    description: String,
    icon: ImageVector = Icons.Outlined.AutoAwesome,
    action: (@Composable () -> Unit)? = null
) {
    WealthCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(
                        MaterialTheme.colorScheme.primaryContainer,
                        RoundedCornerShape(14.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (action != null) {
                Spacer(Modifier.height(4.dp))
                action()
            }
        }
    }
}

@Composable
fun ComplianceDisclaimerBanner(
    text: String,
    modifier: Modifier = Modifier
) {
    val wealthColors = LocalWealthColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = wealthColors.goldSoft.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, wealthColors.gold.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Outlined.Gavel,
                contentDescription = "Disclosure",
                tint = wealthColors.gold,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(10.dp))
            Text(
                text = text,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
