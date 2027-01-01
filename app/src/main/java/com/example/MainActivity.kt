package com.example

import android.app.Application
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Calculate
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Calculate
import androidx.compose.material.icons.outlined.Dashboard
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Storefront
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.firebase.authStateFlow
import com.example.data.firebase.configureAppCheck
import com.example.data.firebase.signOutUser
import com.example.data.model.AccountType
import com.example.data.model.DailyExpense
import com.example.data.model.ExpenseCategory
import com.example.data.model.IncomeSource
import com.example.data.model.InvestmentCategory
import com.example.data.model.MonthlyIncome
import com.example.data.model.PaymentMethod
import com.example.data.model.PendingSalaryApproval
import com.example.data.model.ReminderType
import com.example.data.model.SalaryAttendanceConfig
import com.example.data.model.SalaryMode
import com.example.data.model.TransactionType
import com.example.data.repository.AttendanceRepository
import com.example.data.repository.BankBalanceLedgerRepository
import com.example.data.repository.BusinessRepository
import com.example.data.repository.ExpenseRepository
import com.example.data.repository.IncomeRepository
import com.example.data.repository.PortfolioRepository
import com.example.data.repository.WealthAiRepository
import com.example.domain.AttendanceCalculator
import com.example.domain.BankStatementCalculator
import com.example.domain.InrFormatter
import com.example.domain.PrePlanCalculator
import com.example.domain.RecurringAlertScheduler
import com.example.domain.SalarySlipPdfGenerator
import com.example.domain.SavingsReportCalculator
import com.example.notifications.DueNotificationDispatcher
import com.example.notifications.DueReminderCheckWorker
import com.example.notifications.ReminderNotificationPrefs
import com.example.ui.screens.AddAccountDialog
import com.example.ui.screens.AddEditExpenseDialog
import com.example.ui.screens.AddEditIncomeDialog
import com.example.ui.screens.AddInvestmentDialog
import com.example.ui.screens.AiAssistantScreen
import com.example.ui.screens.ApproveSalaryToBankDialog
import com.example.ui.screens.AttendanceScreen
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.BusinessScreen
import com.example.ui.screens.DashboardScreen
import com.example.ui.screens.EditSalarySlipProfileDialog
import com.example.ui.screens.ExpensesScreen
import com.example.ui.screens.OfficialSalarySlipDialog
import com.example.ui.screens.PortfolioScreen
import com.example.ui.screens.SavingsReportScreen
import com.example.ui.screens.ToolsAndReportsScreen
import com.example.ui.theme.MoneyManagerTheme
import com.example.ui.viewmodel.AttendanceUiState
import com.example.ui.viewmodel.AttendanceViewModel
import com.example.ui.viewmodel.BusinessUiState
import com.example.ui.viewmodel.BusinessViewModel
import com.example.ui.viewmodel.ExpenseUiState
import com.example.ui.viewmodel.ExpenseViewModel
import com.example.ui.viewmodel.IncomeUiState
import com.example.ui.viewmodel.IncomeViewModel
import com.example.ui.viewmodel.PortfolioUiState
import com.example.ui.viewmodel.PortfolioViewModel
import com.example.ui.viewmodel.WealthAiViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

private enum class AppTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    DASHBOARD("Dashboard", Icons.Filled.Dashboard, Icons.Outlined.Dashboard, "nav_dashboard"),
    EXPENSES("Expenses", Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_expenses"),
    BUSINESS("Business", Icons.Filled.Storefront, Icons.Outlined.Storefront, "nav_business"),
    PORTFOLIO("Portfolio", Icons.Filled.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_portfolio"),
    ATTENDANCE("Attendance", Icons.Filled.EventAvailable, Icons.Outlined.EventAvailable, "nav_attendance"),
    TOOLS("Tools", Icons.Filled.Calculate, Icons.Outlined.Calculate, "nav_tools"),
    AI("AI Advisor", Icons.Filled.AutoAwesome, Icons.Outlined.AutoAwesome, "nav_ai")
}

private val MobileBottomTabs = listOf(
    AppTab.DASHBOARD,
    AppTab.EXPENSES,
    AppTab.BUSINESS,
    AppTab.PORTFOLIO,
    AppTab.ATTENDANCE
)

class MainActivity : ComponentActivity() {
    private var openRemindersRequestToken by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // App Check MUST be configured first before any Firebase / AI Logic / ViewModel access
        configureAppCheck(this, intent)
        DueNotificationDispatcher.ensureChannel(this)
        if (intent?.getBooleanExtra(DueNotificationDispatcher.EXTRA_OPEN_REMINDERS, false) == true) {
            openRemindersRequestToken++
        }
        enableEdgeToEdge()

        setContent {
            MoneyManagerTheme {
                AppRoot(openRemindersToken = openRemindersRequestToken)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.getBooleanExtra(DueNotificationDispatcher.EXTRA_OPEN_REMINDERS, false)) {
            openRemindersRequestToken++
        }
    }
}

@Composable
private fun AppRoot(openRemindersToken: Int) {
    val authUser by remember { Firebase.auth.authStateFlow() }
        .collectAsStateWithLifecycle(initialValue = Firebase.auth.currentUser)

    val user = authUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            AuthenticatedMoneyManagerApp(
                userId = user.uid,
                userDisplayName = user.displayName ?: user.email?.substringBefore("@") ?: "Investor",
                openRemindersToken = openRemindersToken
            )
        }
    }
}

@Composable
private fun AuthenticatedMoneyManagerApp(
    userId: String,
    userDisplayName: String,
    openRemindersToken: Int
) {
    val context = LocalContext.current
    val app = context.applicationContext as Application
    val scope = rememberCoroutineScope()
    val credentialManager = remember { CredentialManager.create(context) }

    val db = remember(app) {
        val dbId = app.getString(R.string.firestore_database_id)
        FirebaseFirestore.getInstance(dbId)
    }

    val ledgerRepository = remember(db) {
        BankBalanceLedgerRepository(db)
    }

    val portfolioViewModel: PortfolioViewModel = viewModel(
        key = "portfolio_$userId",
        factory = viewModelFactory {
            initializer {
                PortfolioViewModel(
                    repository = PortfolioRepository(db, ledgerRepository = ledgerRepository),
                    currentUserId = userId
                )
            }
        }
    )

    val attendanceViewModel: AttendanceViewModel = viewModel(
        key = "attendance_$userId",
        factory = viewModelFactory {
            initializer {
                AttendanceViewModel(
                    repository = AttendanceRepository(db),
                    currentUserId = userId
                )
            }
        }
    )

    val expenseViewModel: ExpenseViewModel = viewModel(
        key = "expenses_$userId",
        factory = viewModelFactory {
            initializer {
                ExpenseViewModel(
                    repository = ExpenseRepository(db, ledgerRepository = ledgerRepository),
                    currentUserId = userId
                )
            }
        }
    )

    val incomeViewModel: IncomeViewModel = viewModel(
        key = "incomes_$userId",
        factory = viewModelFactory {
            initializer {
                IncomeViewModel(
                    repository = IncomeRepository(db, ledgerRepository = ledgerRepository),
                    currentUserId = userId
                )
            }
        }
    )

    val businessViewModel: BusinessViewModel = viewModel(
        key = "business_$userId",
        factory = viewModelFactory {
            initializer {
                BusinessViewModel(
                    repository = BusinessRepository(db),
                    currentUserId = userId
                )
            }
        }
    )

    val aiViewModel: WealthAiViewModel = viewModel(
        key = "ai_$userId",
        factory = viewModelFactory {
            initializer {
                WealthAiViewModel(aiRepository = WealthAiRepository())
            }
        }
    )

    val portfolioState by portfolioViewModel.uiState.collectAsStateWithLifecycle()
    val attendanceState by attendanceViewModel.uiState.collectAsStateWithLifecycle()
    val expenseState by expenseViewModel.uiState.collectAsStateWithLifecycle()
    val incomeState by incomeViewModel.uiState.collectAsStateWithLifecycle()
    val businessState by businessViewModel.uiState.collectAsStateWithLifecycle()
    val gpsStatus by attendanceViewModel.gpsStatus.collectAsStateWithLifecycle()
    val isCheckingGps by attendanceViewModel.isCheckingGps.collectAsStateWithLifecycle()
    val portfolioMsg by portfolioViewModel.statusMessage.collectAsStateWithLifecycle()
    val attendanceMsg by attendanceViewModel.statusMessage.collectAsStateWithLifecycle()
    val expenseMsg by expenseViewModel.statusMessage.collectAsStateWithLifecycle()
    val incomeMsg by incomeViewModel.statusMessage.collectAsStateWithLifecycle()
    val businessMsg by businessViewModel.statusMessage.collectAsStateWithLifecycle()

    var currentTab by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var previousTabBeforeAi by rememberSaveable { mutableStateOf(AppTab.DASHBOARD) }
    var showSavingsReport by rememberSaveable { mutableStateOf(false) }
    var savingsReportMonth by rememberSaveable { mutableStateOf(InrFormatter.currentYearMonth()) }
    var selectedPortfolioCategory by remember { mutableStateOf<InvestmentCategory?>(null) }
    var toolsInitialTab by remember { mutableIntStateOf(0) }
    var reminderScheduleVersion by remember { mutableIntStateOf(0) }
    var showAddInvestmentDialog by remember { mutableStateOf(false) }
    var showAddExpenseDialog by remember { mutableStateOf(false) }
    var showApproveSalaryDialog by remember { mutableStateOf(false) }
    var salaryApprovalOverride by remember { mutableStateOf<PendingSalaryApproval?>(null) }
    var showQuickAddIncomeDialog by remember { mutableStateOf(false) }
    var showQuickAddAccountDialog by remember { mutableStateOf(false) }
    var showReportSalarySlipDialog by remember { mutableStateOf(false) }
    var showReportEditSlipProfileDialog by remember { mutableStateOf(false) }

    // Deep-link from Android 3-day SIP/FD/EMI notification directly to Alerts tab
    LaunchedEffect(openRemindersToken) {
        if (openRemindersToken > 0) {
            showSavingsReport = false
            toolsInitialTab = 2
            currentTab = AppTab.TOOLS
        }
    }

    val openAiAdvisor: () -> Unit = {
        showSavingsReport = false
        if (currentTab != AppTab.AI) {
            previousTabBeforeAi = currentTab
        }
        currentTab = AppTab.AI
    }

    val openSavingsReport: () -> Unit = {
        showSavingsReport = true
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(portfolioMsg) {
        portfolioMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            portfolioViewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(attendanceMsg) {
        attendanceMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            attendanceViewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(expenseMsg) {
        expenseMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            expenseViewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(incomeMsg) {
        incomeMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            incomeViewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(businessMsg) {
        businessMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            businessViewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(businessMsg) {
        businessMsg?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            businessViewModel.clearStatusMessage()
        }
    }

    // Back press closes Savings Report overlay first, then handles secondary tabs
    BackHandler(enabled = showSavingsReport || currentTab != AppTab.DASHBOARD) {
        if (showSavingsReport) {
            showSavingsReport = false
        } else {
            currentTab = if (currentTab == AppTab.AI) previousTabBeforeAi else AppTab.DASHBOARD
        }
    }

    val onSignOut: () -> Unit = {
        signOutUser(credentialManager = credentialManager, scope = scope)
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useNavRail) {
                    NavigationBar {
                        MobileBottomTabs.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = !showSavingsReport && selected,
                                onClick = {
                                    showSavingsReport = false
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (!showSavingsReport) {
                    when (currentTab) {
                        AppTab.DASHBOARD, AppTab.PORTFOLIO -> {
                            FloatingActionButton(
                                onClick = { showAddInvestmentDialog = true },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("fab_add_investment")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add Investment")
                            }
                        }

                        AppTab.EXPENSES -> {
                            FloatingActionButton(
                                onClick = { showAddExpenseDialog = true },
                                containerColor = MaterialTheme.colorScheme.primary,
                                contentColor = MaterialTheme.colorScheme.onPrimary,
                                modifier = Modifier.testTag("fab_add_expense")
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = "Add Daily Expense")
                            }
                        }

                        else -> Unit
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useNavRail) {
                    NavigationRail {
                        Spacer(Modifier.height(8.dp))
                        AppTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationRailItem(
                                selected = !showSavingsReport && selected,
                                onClick = {
                                    showSavingsReport = false
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label, maxLines = 1) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }

                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 920.dp)
                        ) {
                            val portSuccess = portfolioState as? PortfolioUiState.Success
                            val attSuccess = attendanceState as? AttendanceUiState.Success
                            val expenseSuccess = expenseState as? ExpenseUiState.Success
                            val incomeSuccess = incomeState as? IncomeUiState.Success
                            val bizSuccess = businessState as? BusinessUiState.Success
                            val currentAccounts = portSuccess?.accounts.orEmpty()

                            val currentMonthKey = InrFormatter.currentYearMonth()
                            val currentMonthSavingsReport = remember(
                                currentMonthKey,
                                incomeSuccess?.incomes,
                                expenseSuccess?.allExpenses,
                                expenseSuccess?.allBudgets,
                                portSuccess?.transactions,
                                attSuccess?.records,
                                attSuccess?.salaryConfig,
                                attSuccess?.salaryAdvances,
                                currentAccounts
                            ) {
                                SavingsReportCalculator.computeReport(
                                    yearMonth = currentMonthKey,
                                    allIncomes = incomeSuccess?.incomes.orEmpty(),
                                    allExpenses = expenseSuccess?.allExpenses.orEmpty(),
                                    allBudgets = expenseSuccess?.allBudgets.orEmpty(),
                                    allTransactions = portSuccess?.transactions.orEmpty(),
                                    allAttendanceRecords = attSuccess?.records.orEmpty(),
                                    salaryConfig = attSuccess?.salaryConfig,
                                    accounts = currentAccounts,
                                    allSalaryAdvances = attSuccess?.salaryAdvances.orEmpty()
                                )
                            }

                            val selectedSavingsReport = remember(
                                savingsReportMonth,
                                incomeSuccess?.incomes,
                                expenseSuccess?.allExpenses,
                                expenseSuccess?.allBudgets,
                                portSuccess?.transactions,
                                attSuccess?.records,
                                attSuccess?.salaryConfig,
                                attSuccess?.salaryAdvances,
                                currentAccounts
                            ) {
                                SavingsReportCalculator.computeReport(
                                    yearMonth = savingsReportMonth,
                                    allIncomes = incomeSuccess?.incomes.orEmpty(),
                                    allExpenses = expenseSuccess?.allExpenses.orEmpty(),
                                    allBudgets = expenseSuccess?.allBudgets.orEmpty(),
                                    allTransactions = portSuccess?.transactions.orEmpty(),
                                    allAttendanceRecords = attSuccess?.records.orEmpty(),
                                    salaryConfig = attSuccess?.salaryConfig,
                                    accounts = currentAccounts,
                                    allSalaryAdvances = attSuccess?.salaryAdvances.orEmpty()
                                )
                            }

                            val selectedBankStatement = remember(
                                savingsReportMonth,
                                currentAccounts,
                                incomeSuccess?.incomes,
                                expenseSuccess?.allExpenses,
                                portSuccess?.transactions,
                                bizSuccess?.allEntries,
                                bizSuccess?.allOrders
                            ) {
                                BankStatementCalculator.buildMonthlyStatement(
                                    yearMonth = savingsReportMonth,
                                    accounts = currentAccounts,
                                    allIncomes = incomeSuccess?.incomes.orEmpty(),
                                    allExpenses = expenseSuccess?.allExpenses.orEmpty(),
                                    allTransactions = portSuccess?.transactions.orEmpty(),
                                    allBusinessEntries = bizSuccess?.allEntries.orEmpty(),
                                    allSoundOrders = bizSuccess?.allOrders.orEmpty()
                                )
                            }

                            val pendingSalaryApproval = remember(
                                incomeSuccess?.incomes,
                                attSuccess?.records,
                                attSuccess?.salaryConfig,
                                attSuccess?.salaryAdvances
                            ) {
                                SavingsReportCalculator.computePendingSalaryApproval(
                                    allIncomes = incomeSuccess?.incomes.orEmpty(),
                                    allAttendanceRecords = attSuccess?.records.orEmpty(),
                                    salaryConfig = attSuccess?.salaryConfig,
                                    allSalaryAdvances = attSuccess?.salaryAdvances.orEmpty()
                                )
                            }

                            val upcomingDueAlerts = remember(
                                portSuccess?.investments,
                                portSuccess?.transactions,
                                portSuccess?.reminders,
                                reminderScheduleVersion
                            ) {
                                if (portSuccess == null) emptyList()
                                else RecurringAlertScheduler.computeUpcomingAlerts(
                                    todayIso = InrFormatter.todayIso(),
                                    investments = portSuccess.investments,
                                    transactions = portSuccess.transactions,
                                    reminders = portSuccess.reminders,
                                    leadDays = ReminderNotificationPrefs.getLeadDays(context)
                                )
                            }

                            // Keep WorkManager daily 3-day alert check scheduled & evaluate live Firestore data
                            LaunchedEffect(userId, upcomingDueAlerts, reminderScheduleVersion) {
                                DueReminderCheckWorker.scheduleDailyCheck(context)
                                if (upcomingDueAlerts.isNotEmpty()) {
                                    DueNotificationDispatcher.dispatchUpcomingNotifications(
                                        context = context,
                                        alerts = upcomingDueAlerts
                                    )
                                }
                            }

                            if (showSavingsReport) {
                                SavingsReportScreen(
                                    report = selectedSavingsReport,
                                    accounts = currentAccounts,
                                    onShiftMonth = { delta ->
                                        savingsReportMonth = AttendanceCalculator.shiftYearMonth(savingsReportMonth, delta)
                                    },
                                    onAddIncome = { inc, acct ->
                                        incomeViewModel.addIncome(inc, acct?.name)
                                    },
                                    onUpdateIncome = incomeViewModel::updateIncome,
                                    onDeleteIncome = incomeViewModel::deleteIncome,
                                    onApproveSalaryToBank = incomeViewModel::approveSalaryToBank,
                                    onQuickAddAccount = { showQuickAddAccountDialog = true },
                                    onOpenAttendance = {
                                        showSavingsReport = false
                                        currentTab = AppTab.ATTENDANCE
                                    },
                                    onOpenExpenses = {
                                        showSavingsReport = false
                                        currentTab = AppTab.EXPENSES
                                    },
                                    onOpenAiAdvisor = openAiAdvisor,
                                    onNavigateBack = { showSavingsReport = false },
                                    onShowMessage = incomeViewModel::showMessage,
                                    bankStatement = selectedBankStatement,
                                    accountHolderName = userDisplayName,
                                    onOpenSalarySlip = { showReportSalarySlipDialog = true }
                                )

                                if (showReportSalarySlipDialog) {
                                    val cfg = attSuccess?.salaryConfig ?: SalaryAttendanceConfig(userId = userId)
                                    val records = attSuccess?.records.orEmpty()
                                    val advances = attSuccess?.salaryAdvances.orEmpty()
                                    val monthAdvances = remember(advances, savingsReportMonth) {
                                        advances.filter { it.salaryYearMonth == savingsReportMonth }
                                    }
                                    val reportSlip = remember(
                                        savingsReportMonth,
                                        records,
                                        advances,
                                        cfg,
                                        selectedSavingsReport.salaryApprovedForMonth,
                                        userDisplayName
                                    ) {
                                        val summary = AttendanceCalculator.computeMonthlySummary(savingsReportMonth, records, cfg)
                                        val salary = AttendanceCalculator.computeSalaryBreakdown(summary, cfg, advances)
                                        SalarySlipPdfGenerator.buildSalarySlipData(
                                            yearMonth = savingsReportMonth,
                                            summary = summary,
                                            salary = salary,
                                            config = cfg,
                                            advancesInMonth = monthAdvances,
                                            isApprovedToBank = selectedSavingsReport.salaryApprovedForMonth,
                                            fallbackEmployeeName = userDisplayName,
                                            allAdvances = advances
                                        )
                                    }
                                    OfficialSalarySlipDialog(
                                        slip = reportSlip,
                                        hasProfileInfo = cfg.hasSlipProfileInfo,
                                        onDismiss = { showReportSalarySlipDialog = false },
                                        onEditProfile = {
                                            showReportSalarySlipDialog = false
                                            showReportEditSlipProfileDialog = true
                                        },
                                        onPrint = { slip ->
                                            runCatching {
                                                val pdf = SalarySlipPdfGenerator.generateSalarySlipPdf(context, slip)
                                                SalarySlipPdfGenerator.printSalarySlipPdf(
                                                    context = context,
                                                    pdfFile = pdf,
                                                    jobName = "Salary_Slip_${slip.yearMonth}"
                                                )
                                            }.onFailure {
                                                incomeViewModel.showMessage("Salary Slip print failed: ${it.localizedMessage}")
                                            }
                                        },
                                        onShare = { slip ->
                                            runCatching {
                                                val pdf = SalarySlipPdfGenerator.generateSalarySlipPdf(context, slip)
                                                SalarySlipPdfGenerator.shareSalarySlipPdf(
                                                    context = context,
                                                    pdfFile = pdf,
                                                    chooserTitle = "Share Official Salary Slip PDF"
                                                )
                                            }.onFailure {
                                                incomeViewModel.showMessage("Salary Slip PDF failed: ${it.localizedMessage}")
                                            }
                                        }
                                    )
                                }

                                if (showReportEditSlipProfileDialog) {
                                    val cfg = attSuccess?.salaryConfig ?: SalaryAttendanceConfig(userId = userId)
                                    EditSalarySlipProfileDialog(
                                        config = cfg,
                                        onDismiss = {
                                            showReportEditSlipProfileDialog = false
                                            showReportSalarySlipDialog = true
                                        },
                                        onSave = { updated ->
                                            attendanceViewModel.saveSalaryConfig(updated)
                                            showReportEditSlipProfileDialog = false
                                            showReportSalarySlipDialog = true
                                            incomeViewModel.showMessage("Salary slip profile saved.")
                                        }
                                    )
                                }
                            } else when (currentTab) {
                                AppTab.EXPENSES -> {
                                    when (val exp = expenseState) {
                                        is ExpenseUiState.Loading -> LoadingPane("Loading your daily expenses...")
                                        is ExpenseUiState.Error -> ErrorPane(exp.message, onSignOut)
                                        is ExpenseUiState.Success -> {
                                            val prePlanSummary = remember(
                                                exp.selectedYearMonth,
                                                exp.prePlanItems,
                                                exp.prePlanPayments,
                                                exp.monthExpenses,
                                                attSuccess?.records,
                                                attSuccess?.salaryConfig,
                                                attSuccess?.salaryAdvances,
                                                incomeSuccess?.incomes
                                            ) {
                                                val cfg = attSuccess?.salaryConfig
                                                val attConfigured = cfg != null && (
                                                    (cfg.salaryModeEnum == SalaryMode.MONTHLY && cfg.monthlyBasicSalary > 0.0) ||
                                                        (cfg.salaryModeEnum == SalaryMode.DAILY && cfg.dailySalaryRate > 0.0)
                                                    )
                                                val attNetSalary = if (attConfigured && cfg != null) {
                                                    val attSum = AttendanceCalculator.computeMonthlySummary(
                                                        yearMonth = exp.selectedYearMonth,
                                                        allRecords = attSuccess.records,
                                                        config = cfg
                                                    )
                                                    AttendanceCalculator.computeSalaryBreakdown(
                                                        summary = attSum,
                                                        config = cfg,
                                                        advances = attSuccess.salaryAdvances
                                                    ).finalPayableSalary
                                                } else 0.0

                                                val salaryDocId = MonthlyIncome.salaryApprovalDocId(exp.selectedYearMonth)
                                                val approvedSalaryInMonth = incomeSuccess?.incomes
                                                    ?.filter {
                                                        it.id == salaryDocId ||
                                                            (it.incomeDate.startsWith(exp.selectedYearMonth) &&
                                                                it.sourceEnum == IncomeSource.SALARY_MANUAL)
                                                    }
                                                    ?.sumOf { it.amount } ?: 0.0

                                                val (expectedSalary, sourceLabel, configured) = when {
                                                    approvedSalaryInMonth > 0.0 -> Triple(
                                                        approvedSalaryInMonth,
                                                        "Approved Salary",
                                                        true
                                                    )
                                                    attConfigured -> Triple(
                                                        attNetSalary,
                                                        "Attendance Net Salary",
                                                        true
                                                    )
                                                    else -> Triple(0.0, "Set Salary", false)
                                                }

                                                PrePlanCalculator.computeMonthlySummary(
                                                    yearMonth = exp.selectedYearMonth,
                                                    allPrePlanItems = exp.prePlanItems,
                                                    allPayments = exp.prePlanPayments,
                                                    monthExpenses = exp.monthExpenses,
                                                    expectedNetSalary = expectedSalary,
                                                    salarySourceLabel = sourceLabel,
                                                    salaryConfigured = configured
                                                )
                                            }

                                            ExpensesScreen(
                                                state = exp,
                                                accounts = currentAccounts,
                                                prePlanSummary = prePlanSummary,
                                                onShiftMonth = expenseViewModel::shiftMonth,
                                                onAddExpense = { expense, acct ->
                                                    expenseViewModel.addExpense(expense, acct?.name)
                                                },
                                                onUpdateExpense = expenseViewModel::updateExpense,
                                                onDeleteExpense = expenseViewModel::deleteExpense,
                                                onSaveBudget = expenseViewModel::saveBudget,
                                                onDeleteBudget = expenseViewModel::deleteBudget,
                                                onSavePrePlanItem = expenseViewModel::savePrePlanItem,
                                                onDeletePrePlanItem = expenseViewModel::deletePrePlanItem,
                                                onMarkPrePlanPaid = expenseViewModel::markPrePlanPaid,
                                                onUnmarkPrePlanPaid = expenseViewModel::unmarkPrePlanPaid,
                                                onOpenSalarySetup = { currentTab = AppTab.ATTENDANCE },
                                                onOpenAiAdvisor = openAiAdvisor,
                                                onOpenSavingsReport = {
                                                    savingsReportMonth = exp.selectedYearMonth
                                                    openSavingsReport()
                                                },
                                                onQuickAddAccount = { showQuickAddAccountDialog = true },
                                                onShowMessage = expenseViewModel::showMessage
                                            )
                                        }
                                    }
                                }

                                AppTab.BUSINESS -> {
                                    when (val biz = businessState) {
                                        is BusinessUiState.Loading -> LoadingPane("Loading your Business & Profit/Loss ledger...")
                                        is BusinessUiState.Error -> ErrorPane(biz.message, onSignOut)
                                        is BusinessUiState.Success -> BusinessScreen(
                                            state = biz,
                                            accounts = currentAccounts,
                                            onSelectBusiness = businessViewModel::selectBusiness,
                                            onSelectPeriodMode = businessViewModel::selectPeriodMode,
                                            onShiftPeriod = businessViewModel::shiftPeriod,
                                            onQuickCreateSoundBusiness = {
                                                val defaultBankId = currentAccounts
                                                    .firstOrNull { it.typeEnum == AccountType.BANK }?.id
                                                    ?: currentAccounts.firstOrNull()?.id.orEmpty()
                                                businessViewModel.quickCreateSoundBusiness(defaultBankId)
                                            },
                                            onSaveBusinessProfile = businessViewModel::saveBusinessProfile,
                                            onDeleteBusinessProfile = { profile ->
                                                businessViewModel.deleteBusinessProfile(profile.id, profile.name)
                                            },
                                            onAddBusinessEntry = { entry, acct ->
                                                businessViewModel.addBusinessEntry(entry, acct?.name)
                                            },
                                            onUpdateBusinessEntry = businessViewModel::updateBusinessEntry,
                                            onDeleteBusinessEntry = businessViewModel::deleteBusinessEntry,
                                            onSaveSoundOrder = businessViewModel::saveSoundOrder,
                                            onAddQuickOrderExpense = businessViewModel::addQuickOrderExpense,
                                            onDeleteQuickOrderExpense = businessViewModel::deleteQuickOrderExpense,
                                            onMarkOrderCompleted = businessViewModel::markOrderCompleted,
                                            onUpdateOrderPaymentStatus = businessViewModel::updateOrderPaymentStatus,
                                            onDeleteSoundOrder = businessViewModel::deleteSoundOrder,
                                            onQuickAddAccount = { showQuickAddAccountDialog = true },
                                            onShowMessage = businessViewModel::showMessage
                                        )
                                    }
                                }

                                AppTab.ATTENDANCE -> {
                                    when (val att = attendanceState) {
                                        is AttendanceUiState.Loading -> LoadingPane("Loading attendance & GPS data...")
                                        is AttendanceUiState.Error -> ErrorPane(att.message, onSignOut)
                                        is AttendanceUiState.Success -> AttendanceScreen(
                                            state = att,
                                            gpsStatus = gpsStatus,
                                            isCheckingGps = isCheckingGps,
                                            onShiftMonth = attendanceViewModel::shiftMonth,
                                            onRefreshGpsStatus = {
                                                attendanceViewModel.refreshGpsStatus(context, att.workplaces)
                                            },
                                            onSyncGeofences = {
                                                attendanceViewModel.syncGeofences(context, att.workplaces)
                                            },
                                            onVerifyGpsCheckIn = {
                                                attendanceViewModel.verifyGpsAndCheckIn(
                                                    context = context,
                                                    workplaces = att.workplaces,
                                                    records = att.records,
                                                    config = att.salaryConfig
                                                )
                                            },
                                            onRecordCheckOut = {
                                                attendanceViewModel.recordCheckOutToday(
                                                    context = context,
                                                    records = att.records,
                                                    workplaces = att.workplaces,
                                                    config = att.salaryConfig
                                                )
                                            },
                                            onEvaluateAutoAbsent = {
                                                attendanceViewModel.evaluateAutoAbsentIfPastDeadline(
                                                    records = att.records,
                                                    workplaces = att.workplaces,
                                                    config = att.salaryConfig
                                                )
                                            },
                                            onSaveAttendance = { rec, existing ->
                                                attendanceViewModel.saveManualAttendance(
                                                    record = rec,
                                                    existingRecord = existing,
                                                    config = att.salaryConfig,
                                                    workplaces = att.workplaces
                                                )
                                            },
                                            onDeleteAttendance = attendanceViewModel::deleteAttendance,
                                            onSaveWorkplace = { wp ->
                                                attendanceViewModel.saveWorkplace(context, wp, att.workplaces)
                                            },
                                            onToggleWorkplaceGeofence = { wp, enabled ->
                                                attendanceViewModel.toggleWorkplaceGeofence(context, wp, enabled, att.workplaces)
                                            },
                                            onDeleteWorkplace = attendanceViewModel::deleteWorkplace,
                                            onSaveSalaryConfig = attendanceViewModel::saveSalaryConfig,
                                            onSaveSalaryAdvance = attendanceViewModel::saveSalaryAdvance,
                                            onSaveSalaryAdvancePlan = attendanceViewModel::saveSalaryAdvancePlan,
                                            onDeferSalaryAdvance = attendanceViewModel::deferSalaryAdvanceToNextMonth,
                                            onDeleteSalaryAdvance = attendanceViewModel::deleteSalaryAdvance,
                                            onDeleteUnpaidEmiPlan = attendanceViewModel::deleteUnpaidEmiPlan,
                                            onApproveSalaryForMonth = { ym, breakdown ->
                                                salaryApprovalOverride = PendingSalaryApproval(
                                                    yearMonth = ym,
                                                    monthLabel = AttendanceCalculator.formatMonthLabel(ym),
                                                    payableSalary = breakdown.finalPayableSalary,
                                                    isFirstOfMonth = false,
                                                    grossPayableSalary = breakdown.grossPayableBeforeAdvance,
                                                    totalSalaryAdvance = breakdown.totalSalaryAdvance,
                                                    advanceCount = breakdown.advanceCount
                                                )
                                                showApproveSalaryDialog = true
                                            },
                                            onShowMessage = attendanceViewModel::showMessage,
                                            salaryApprovedForMonth = incomeSuccess?.incomes?.any {
                                                it.id == MonthlyIncome.salaryApprovalDocId(att.selectedYearMonth)
                                            } == true,
                                            fallbackEmployeeName = userDisplayName
                                        )
                                    }
                                }

                                else -> {
                                    when (val port = portfolioState) {
                                        is PortfolioUiState.Loading -> LoadingPane("Syncing your INR wealth portfolio...")
                                        is PortfolioUiState.Error -> ErrorPane(port.message, onSignOut)
                                        is PortfolioUiState.Success -> {
                                            val todayIso = InrFormatter.todayIso()
                                            val todayAtt = attSuccess?.records?.firstOrNull { it.date == todayIso }

                                            when (currentTab) {
                                                AppTab.DASHBOARD -> DashboardScreen(
                                                    userDisplayName = userDisplayName,
                                                    summary = port.summary,
                                                    investments = port.investments,
                                                    transactions = port.transactions,
                                                    accounts = port.accounts,
                                                    attendanceSummary = attSuccess?.monthlySummary,
                                                    salaryBreakdown = attSuccess?.salaryBreakdown,
                                                    todayAttendance = todayAtt,
                                                    expenseSummary = expenseSuccess?.summary,
                                                    savingsReport = currentMonthSavingsReport,
                                                    pendingSalaryApproval = pendingSalaryApproval,
                                                    upcomingDueAlerts = upcomingDueAlerts,
                                                    onAddAccount = portfolioViewModel::addAccount,
                                                    onUpdateAccountBalance = portfolioViewModel::updateAccountBalance,
                                                    onOpenPortfolioCategory = { cat ->
                                                        selectedPortfolioCategory = cat
                                                        currentTab = AppTab.PORTFOLIO
                                                    },
                                                    onOpenAddInvestment = { showAddInvestmentDialog = true },
                                                    onOpenReminders = {
                                                        toolsInitialTab = 2
                                                        currentTab = AppTab.TOOLS
                                                    },
                                                    onOpenAttendance = { currentTab = AppTab.ATTENDANCE },
                                                    onOpenExpenses = { currentTab = AppTab.EXPENSES },
                                                    onOpenSavingsReport = {
                                                        savingsReportMonth = currentMonthKey
                                                        openSavingsReport()
                                                    },
                                                    onOpenApproveSalary = {
                                                        salaryApprovalOverride = null
                                                        showApproveSalaryDialog = true
                                                    },
                                                    onOpenAddIncome = { showQuickAddIncomeDialog = true },
                                                    onOpenTools = {
                                                        toolsInitialTab = 0
                                                        currentTab = AppTab.TOOLS
                                                    },
                                                    onOpenAiAdvisor = openAiAdvisor,
                                                    onSignOut = onSignOut
                                                )

                                                AppTab.PORTFOLIO -> PortfolioScreen(
                                                    summary = port.summary,
                                                    investments = port.investments,
                                                    transactions = port.transactions,
                                                    accounts = port.accounts,
                                                    selectedCategory = selectedPortfolioCategory,
                                                    onSelectCategory = { selectedPortfolioCategory = it },
                                                    onOpenAddInvestment = { showAddInvestmentDialog = true },
                                                    onUpdateValuation = portfolioViewModel::updateValuation,
                                                    onUpdateStatus = portfolioViewModel::updateStatus,
                                                    onRecordTransaction = portfolioViewModel::recordTransaction,
                                                    onManualCorrection = portfolioViewModel::updateInvestmentManualCorrection,
                                                    onDeleteInvestment = portfolioViewModel::deleteInvestment,
                                                    onQuickAddAccount = { showQuickAddAccountDialog = true }
                                                )

                                                AppTab.TOOLS -> ToolsAndReportsScreen(
                                                    initialTab = toolsInitialTab,
                                                    summary = port.summary,
                                                    investments = port.investments,
                                                    transactions = port.transactions,
                                                    accounts = port.accounts,
                                                    reminders = port.reminders,
                                                    goals = port.goals,
                                                    upcomingAlerts = upcomingDueAlerts,
                                                    savingsReport = currentMonthSavingsReport,
                                                    onAddReminder = portfolioViewModel::addReminder,
                                                    onToggleReminder = portfolioViewModel::toggleReminder,
                                                    onDeleteReminder = portfolioViewModel::deleteReminder,
                                                    onAddGoal = portfolioViewModel::addGoal,
                                                    onDeleteGoal = portfolioViewModel::deleteGoal,
                                                    onSettleAlertWithBank = { alert, acct ->
                                                        val todayDate = InrFormatter.todayIso()
                                                        val linkedInv = port.investments.firstOrNull { it.id == alert.linkedInvestmentId }
                                                        val linkedRem = port.reminders.firstOrNull { it.id == alert.reminderDocId }

                                                        when {
                                                            alert.isInterestInflow -> {
                                                                if (linkedInv != null) {
                                                                    portfolioViewModel.recordTransaction(
                                                                        investment = linkedInv,
                                                                        txType = TransactionType.INTEREST,
                                                                        amount = alert.amount,
                                                                        units = 0.0,
                                                                        unitPrice = 0.0,
                                                                        fees = 0.0,
                                                                        txDate = todayDate,
                                                                        account = acct,
                                                                        notes = "FD interest payout credited to ${acct.name}"
                                                                    )
                                                                } else {
                                                                    incomeViewModel.addIncome(
                                                                        MonthlyIncome(
                                                                            title = alert.title,
                                                                            amount = alert.amount,
                                                                            source = IncomeSource.INTEREST_DIVIDEND.name,
                                                                            incomeDate = todayDate,
                                                                            linkedAccountId = acct.id,
                                                                            creditedToAccount = true,
                                                                            notes = "FD interest payout due ${alert.dueDate}"
                                                                        ),
                                                                        acct.name
                                                                    )
                                                                }
                                                                linkedRem?.let { portfolioViewModel.toggleReminder(it) }
                                                            }

                                                            (alert.reminderType == ReminderType.SIP_DUE || alert.reminderType == ReminderType.SIP_MISSED) && linkedInv != null -> {
                                                                portfolioViewModel.recordTransaction(
                                                                    investment = linkedInv,
                                                                    txType = TransactionType.SIP_INSTALLMENT,
                                                                    amount = alert.amount,
                                                                    units = 0.0,
                                                                    unitPrice = linkedInv.currentUnitPrice,
                                                                    fees = 0.0,
                                                                    txDate = todayDate,
                                                                    account = acct,
                                                                    notes = "Monthly SIP due ${alert.dueDate} deducted from ${acct.name}"
                                                                )
                                                                linkedRem?.let { portfolioViewModel.toggleReminder(it) }
                                                            }

                                                            else -> {
                                                                // EMI Due or standalone recurring outflow -> deduct atomically from Bank Balance
                                                                expenseViewModel.addExpense(
                                                                    DailyExpense(
                                                                        title = alert.title,
                                                                        amount = alert.amount,
                                                                        category = if (alert.reminderType == ReminderType.EMI_DUE) {
                                                                            ExpenseCategory.EMI_LOAN.name
                                                                        } else {
                                                                            ExpenseCategory.OTHER.name
                                                                        },
                                                                        paymentMethod = PaymentMethod.BANK_TRANSFER.name,
                                                                        expenseDate = todayDate,
                                                                        linkedAccountId = acct.id,
                                                                        deductedFromAccount = true,
                                                                        notes = "${alert.reminderType.displayName} (due ${alert.dueDate})"
                                                                    ),
                                                                    acct.name
                                                                )
                                                                linkedRem?.let { portfolioViewModel.toggleReminder(it) }
                                                            }
                                                        }
                                                        ReminderNotificationPrefs.clearSnooze(context, alert.notificationDedupeKey)
                                                        reminderScheduleVersion++
                                                    },
                                                    onQuickAddAccount = { showQuickAddAccountDialog = true },
                                                    onNotificationScheduleChanged = { reminderScheduleVersion++ },
                                                    onOpenSavingsReport = {
                                                        savingsReportMonth = currentMonthKey
                                                        openSavingsReport()
                                                    },
                                                    onShowMessage = portfolioViewModel::showMessage
                                                )

                                                AppTab.AI -> AiAssistantScreen(
                                                    aiViewModel = aiViewModel,
                                                    summary = port.summary,
                                                    investments = port.investments,
                                                    accounts = port.accounts,
                                                    goals = port.goals,
                                                    expenseSummary = expenseSuccess?.summary,
                                                    savingsReport = currentMonthSavingsReport,
                                                    onNavigateBack = if (!useNavRail) {
                                                        { currentTab = previousTabBeforeAi }
                                                    } else null
                                                )

                                                AppTab.EXPENSES, AppTab.BUSINESS, AppTab.ATTENDANCE -> Unit
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val currentAccounts = (portfolioState as? PortfolioUiState.Success)?.accounts.orEmpty()
    val attSuccessForDialogs = attendanceState as? AttendanceUiState.Success
    val incomeSuccessForDialogs = incomeState as? IncomeUiState.Success
    val pendingSalaryForDialog = remember(
        incomeSuccessForDialogs?.incomes,
        attSuccessForDialogs?.records,
        attSuccessForDialogs?.salaryConfig,
        attSuccessForDialogs?.salaryAdvances
    ) {
        SavingsReportCalculator.computePendingSalaryApproval(
            allIncomes = incomeSuccessForDialogs?.incomes.orEmpty(),
            allAttendanceRecords = attSuccessForDialogs?.records.orEmpty(),
            salaryConfig = attSuccessForDialogs?.salaryConfig,
            allSalaryAdvances = attSuccessForDialogs?.salaryAdvances.orEmpty()
        )
    }

    if (showAddInvestmentDialog) {
        AddInvestmentDialog(
            initialCategory = selectedPortfolioCategory ?: InvestmentCategory.MUTUAL_FUND,
            accounts = currentAccounts,
            onDismiss = { showAddInvestmentDialog = false },
            onSave = { inv, acct ->
                portfolioViewModel.addInvestment(inv, acct)
                showAddInvestmentDialog = false
            },
            onQuickAddAccount = { showQuickAddAccountDialog = true }
        )
    }

    if (showAddExpenseDialog) {
        AddEditExpenseDialog(
            accounts = currentAccounts,
            onDismiss = { showAddExpenseDialog = false },
            onSave = { expense, acct ->
                expenseViewModel.addExpense(expense, acct?.name)
                showAddExpenseDialog = false
            },
            onQuickAddAccount = { showQuickAddAccountDialog = true }
        )
    }

    val activeSalaryApproval = salaryApprovalOverride ?: pendingSalaryForDialog
    if (showApproveSalaryDialog && activeSalaryApproval != null) {
        ApproveSalaryToBankDialog(
            yearMonth = activeSalaryApproval.yearMonth,
            monthLabel = activeSalaryApproval.monthLabel,
            defaultAmount = activeSalaryApproval.payableSalary,
            accounts = currentAccounts,
            grossSalaryAmount = activeSalaryApproval.grossPayableSalary,
            totalSalaryAdvance = activeSalaryApproval.totalSalaryAdvance,
            advanceCount = activeSalaryApproval.advanceCount,
            onDismiss = {
                showApproveSalaryDialog = false
                salaryApprovalOverride = null
            },
            onConfirmApprove = { amt, acct, notes ->
                incomeViewModel.approveSalaryToBank(
                    yearMonth = activeSalaryApproval.yearMonth,
                    monthLabel = activeSalaryApproval.monthLabel,
                    amount = amt,
                    account = acct,
                    notes = notes
                )
                showApproveSalaryDialog = false
                salaryApprovalOverride = null
            },
            onQuickAddAccount = { showQuickAddAccountDialog = true }
        )
    }

    if (showQuickAddIncomeDialog) {
        AddEditIncomeDialog(
            defaultYearMonth = InrFormatter.currentYearMonth(),
            accounts = currentAccounts,
            onDismiss = { showQuickAddIncomeDialog = false },
            onSave = { income, acct ->
                incomeViewModel.addIncome(income, acct?.name)
                showQuickAddIncomeDialog = false
            },
            onQuickAddAccount = { showQuickAddAccountDialog = true }
        )
    }

    if (showQuickAddAccountDialog) {
        AddAccountDialog(
            onDismiss = { showQuickAddAccountDialog = false },
            onSave = { name, type, bank, bal ->
                portfolioViewModel.addAccount(name, type, bank, bal)
                showQuickAddAccountDialog = false
            }
        )
    }
}

@Composable
private fun LoadingPane(label: String) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        CircularProgressIndicator()
        Spacer(Modifier.height(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun ErrorPane(message: String, onSignOut: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = "Unable to sync data",
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.error
        )
        Spacer(Modifier.height(8.dp))
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(16.dp))
        Button(onClick = onSignOut) {
            Text("Switch Account")
        }
    }
}
