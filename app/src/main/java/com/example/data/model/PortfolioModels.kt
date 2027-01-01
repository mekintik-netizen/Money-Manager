package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class InvestmentCategory(val displayName: String, val shortLabel: String) {
    MUTUAL_FUND("Mutual Funds & SIP", "MF & SIP"),
    STOCK("Stocks & Shares", "Stocks"),
    GOLD_SILVER("Gold & Silver", "Gold/Silver"),
    FD_RD("FD & RD", "FD / RD"),
    RETIREMENT("PPF, EPF & NPS", "Retirement"),
    BONDS_GOVT("Bonds & Govt Savings", "Bonds/Govt"),
    REAL_ESTATE("Real Estate & Assets", "Real Estate"),
    CUSTOM("Custom Assets", "Custom");

    companion object {
        fun fromName(raw: String): InvestmentCategory =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class InvestmentStatus(val displayName: String) {
    ACTIVE("Active"),
    PAUSED("Paused"),
    STOPPED("Stopped"),
    MATURED("Matured"),
    SOLD("Withdrawn / Sold");

    companion object {
        fun fromName(raw: String): InvestmentStatus =
            entries.firstOrNull { it.name == raw } ?: ACTIVE
    }
}

enum class PriceSource(val displayName: String) {
    MANUAL("Manual Entry"),
    ESTIMATED("Estimated Value"),
    VERIFIED_MARKET("Verified Market");

    companion object {
        fun fromName(raw: String): PriceSource =
            entries.firstOrNull { it.name == raw } ?: MANUAL
    }
}

enum class CompoundingFrequency(val displayName: String, val periodsPerYear: Int) {
    QUARTERLY("Quarterly (4x/yr)", 4),
    MONTHLY("Monthly (12x/yr)", 12),
    HALF_YEARLY("Half-Yearly (2x/yr)", 2),
    YEARLY("Yearly (1x/yr)", 1),
    SIMPLE("Simple Interest", 0);

    companion object {
        fun fromName(raw: String): CompoundingFrequency =
            entries.firstOrNull { it.name == raw } ?: QUARTERLY
    }
}

enum class AccountType(val displayName: String) {
    BANK("Bank Account"),
    CASH("Cash"),
    DEMAT("Demat / Broker"),
    WALLET("Wallet");

    companion object {
        fun fromName(raw: String): AccountType =
            entries.firstOrNull { it.name == raw } ?: BANK
    }
}

enum class TransactionType(val displayName: String) {
    BUY("Purchase / Lump Sum"),
    SIP_INSTALLMENT("SIP / RD Installment"),
    SELL("Sale / Redemption"),
    DIVIDEND("Dividend Received"),
    INTEREST("Interest Credited"),
    COUPON("Bond Coupon"),
    RENTAL("Rental Income"),
    FEE_TAX("Brokerage / Fee / Tax"),
    VALUATION_UPDATE("Price / NAV Update"),
    STATUS_CHANGE("SIP / Status Change"),
    CORRECTION("Manual Correction");

    companion object {
        fun fromName(raw: String): TransactionType =
            entries.firstOrNull { it.name == raw } ?: BUY
    }
}

enum class ReminderType(val displayName: String) {
    SIP_DUE("Monthly SIP Due"),
    SIP_MISSED("Missed SIP Alert"),
    FD_INTEREST_PAYOUT("FD Interest Payout"),
    FD_MATURITY("FD Maturity Alert"),
    EMI_DUE("Upcoming EMI Due"),
    RD_DEPOSIT("RD Deposit Reminder"),
    BOND_INTEREST("Bond Interest / Coupon"),
    PPF_CONTRIBUTION("PPF Contribution"),
    GOAL_TARGET("Investment Goal"),
    CUSTOM("Custom Reminder");

    companion object {
        fun fromName(raw: String): ReminderType =
            entries.firstOrNull { it.name == raw } ?: CUSTOM
    }
}

enum class ReportType(val title: String, val subtitle: String) {
    COMPLETE("Complete Investment Report", "All holdings, principal, market value, P&L & accounts"),
    MONTHLY("Monthly Investment Report", "Month-by-month investment cashflows & SIP summary"),
    YEARLY("Yearly Investment Report", "Financial year-wise investments, gains & income"),
    SIP_PERFORMANCE("SIP Performance Report", "Active/paused SIPs, NAV, units & expected growth"),
    STOCK_PORTFOLIO("Stock Portfolio Report", "NSE/BSE holdings, avg price, brokerage & realized/unrealized P&L"),
    GOLD_SILVER("Gold & Silver Report", "Physical, Digital, ETF & Silver grams, buy vs estimated value"),
    FD_RD("FD & RD Report", "Bank deposits, interest rates, compounding & maturity schedule"),
    PROFIT_LOSS("Profit & Loss Report", "Realized vs unrealized gains separated from dividends & interest"),
    ASSET_ALLOCATION("Asset Allocation Report", "Category-wise weightage, concentration & diversification")
}

@Keep
@IgnoreExtraProperties
data class BankAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val accountType: String = AccountType.BANK.name,
    val bankName: String = "",
    val balance: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val typeEnum: AccountType get() = AccountType.fromName(accountType)
}

@Keep
@IgnoreExtraProperties
data class Investment(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val category: String = InvestmentCategory.MUTUAL_FUND.name,
    val subType: String = "",
    val customCategory: String = "",
    val symbol: String = "",
    val exchange: String = "",
    val institution: String = "",
    val accountRef: String = "",
    val status: String = InvestmentStatus.ACTIVE.name,
    val priceSource: String = PriceSource.MANUAL.name,
    val priceUpdatedDate: String = "",
    val investedPrincipal: Double = 0.0,
    val currentValue: Double = 0.0,
    val realizedProfit: Double = 0.0,
    val incomeReceived: Double = 0.0,
    val feesAndTaxes: Double = 0.0,
    val unitsOrQuantity: Double = 0.0,
    val avgBuyPrice: Double = 0.0,
    val currentUnitPrice: Double = 0.0,
    val monthlySipAmount: Double = 0.0,
    val expectedReturnRate: Double = 12.0,
    val employerContribution: Double = 0.0,
    val monthlyRentalIncome: Double = 0.0,
    val additionalExpenses: Double = 0.0,
    val compounding: String = CompoundingFrequency.QUARTERLY.name,
    val startDate: String = "",
    val maturityDate: String = "",
    val linkedAccountId: String = "",
    val sipDayOfMonth: Long = 5L,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val categoryEnum: InvestmentCategory get() = InvestmentCategory.fromName(category)
    val statusEnum: InvestmentStatus get() = InvestmentStatus.fromName(status)
    val priceSourceEnum: PriceSource get() = PriceSource.fromName(priceSource)
    val compoundingEnum: CompoundingFrequency get() = CompoundingFrequency.fromName(compounding)

    // Unrealized P&L strictly separates market appreciation from principal, realized gains, and income
    val unrealizedProfit: Double get() = currentValue - investedPrincipal
    val unrealizedProfitPercent: Double
        get() = if (investedPrincipal > 0.0) (unrealizedProfit / investedPrincipal) * 100.0 else 0.0
    val netTotalGain: Double
        get() = unrealizedProfit + realizedProfit + incomeReceived - feesAndTaxes
    val categoryDisplayLabel: String
        get() = if (categoryEnum == InvestmentCategory.CUSTOM && customCategory.isNotBlank()) {
            customCategory
        } else {
            categoryEnum.displayName
        }

    /**
     * Returns true ONLY for currently held investments/SIPs.
     * Excludes redeemed/withdrawn holdings (`SOLD`) or zero-balance closed (`STOPPED`/`MATURED`) holdings.
     */
    val isCurrentlyHeld: Boolean
        get() = statusEnum != InvestmentStatus.SOLD &&
            !(statusEnum == InvestmentStatus.MATURED && currentValue <= 0.0 && investedPrincipal <= 0.0) &&
            !(statusEnum == InvestmentStatus.STOPPED && currentValue <= 0.0 && investedPrincipal <= 0.0)
}

@Keep
@IgnoreExtraProperties
data class InvestmentTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val investmentId: String = "",
    val investmentName: String = "",
    val category: String = InvestmentCategory.MUTUAL_FUND.name,
    val txType: String = TransactionType.BUY.name,
    val amount: Double = 0.0,
    val units: Double = 0.0,
    val unitPrice: Double = 0.0,
    val fees: Double = 0.0,
    val realizedGain: Double = 0.0,
    val txDate: String = "",
    val accountId: String = "",
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    val categoryEnum: InvestmentCategory get() = InvestmentCategory.fromName(category)
    val txTypeEnum: TransactionType get() = TransactionType.fromName(txType)
}

@Keep
@IgnoreExtraProperties
data class InvestmentReminder(
    @DocumentId val id: String = "",
    val userId: String = "",
    val investmentId: String = "",
    val title: String = "",
    val reminderType: String = ReminderType.SIP_DUE.name,
    val dueDate: String = "",
    val amount: Double = 0.0,
    val recurringMonthly: Boolean = false,
    val completed: Boolean = false,
    val notes: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    val reminderTypeEnum: ReminderType get() = ReminderType.fromName(reminderType)
}

@Keep
@IgnoreExtraProperties
data class InvestmentGoal(
    @DocumentId val id: String = "",
    val userId: String = "",
    val name: String = "",
    val targetAmount: Double = 1000000.0,
    val currentAllocated: Double = 0.0,
    val targetYear: Long = 2030L,
    val expectedReturn: Double = 12.0,
    val inflationRate: Double = 6.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

// Derived Analytics Models (in-memory)
data class CashFlowEntry(
    val dateIso: String,
    val amount: Double // Negative for outflows (buys/SIPs), positive for inflows (sales/dividends/current value)
)

data class CategoryPerformance(
    val category: InvestmentCategory,
    val label: String,
    val count: Int,
    val investedPrincipal: Double,
    val currentValue: Double,
    val unrealizedProfit: Double,
    val realizedProfit: Double,
    val incomeReceived: Double,
    val feesAndTaxes: Double,
    val allocationPercent: Double
) {
    val unrealizedPercent: Double
        get() = if (investedPrincipal > 0.0) (unrealizedProfit / investedPrincipal) * 100.0 else 0.0
}

data class YearPerformance(
    val year: String,
    val totalInvested: Double,
    val totalRedeemed: Double,
    val realizedProfit: Double,
    val incomeReceived: Double,
    val feesAndTaxes: Double
)

data class MonthlyGrowthPoint(
    val label: String,
    val investedCumulative: Double,
    val estimatedValue: Double
)

data class SmartAlert(
    val id: String,
    val title: String,
    val subtitle: String,
    val type: ReminderType,
    val dueDate: String,
    val amount: Double,
    val urgent: Boolean
)

data class PortfolioSummary(
    val totalInvestedPrincipal: Double = 0.0,
    val totalCurrentValue: Double = 0.0,
    val unrealizedProfit: Double = 0.0,
    val unrealizedProfitPercent: Double = 0.0,
    val realizedProfit: Double = 0.0,
    val totalIncomeReceived: Double = 0.0,
    val totalFeesAndTaxes: Double = 0.0,
    val netProfitLoss: Double = 0.0,
    val netProfitLossPercent: Double = 0.0,
    val portfolioXirrPercent: Double? = null,
    val activeMonthlySipTotal: Double = 0.0,
    val monthlyInvestmentCurrentMonth: Double = 0.0,
    val yearlyInvestmentCurrentYear: Double = 0.0,
    val totalBankCashBalance: Double = 0.0,
    val categoryBreakdown: List<CategoryPerformance> = emptyList(),
    val yearPerformance: List<YearPerformance> = emptyList(),
    val growthSeries: List<MonthlyGrowthPoint> = emptyList(),
    val smartAlerts: List<SmartAlert> = emptyList()
)

data class ProjectionHorizon(
    val years: Int,
    val totalInvested: Double,
    val conservativeValue: Double,
    val moderateValue: Double,
    val optimisticValue: Double
)
