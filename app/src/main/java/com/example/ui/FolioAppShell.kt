package com.example.ui

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Handshake
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CategoryBudget
import com.example.data.model.DebtRecord
import com.example.data.model.LedgerTransaction
import com.example.data.model.PortfolioHolding
import com.example.data.model.UiState
import com.example.data.model.UserPreferences
import com.example.ui.components.EmptyStateCard
import com.example.ui.screens.BudgetScreen
import com.example.ui.screens.DebtsScreen
import com.example.ui.screens.LedgerScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.PortfolioScreen
import com.example.ui.sheets.BudgetEditorSheet
import com.example.ui.sheets.DebtEditorSheet
import com.example.ui.sheets.ForecastSettingsSheet
import com.example.ui.sheets.HoldingEditorSheet
import com.example.ui.sheets.LogPaymentDialog
import com.example.ui.sheets.ReceiptScannerSheet
import com.example.ui.sheets.TransactionEditorSheet

private data class NavDestination(
    val index: Int,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String,
)

private val Destinations = listOf(
    NavDestination(0, "Overview", Icons.Rounded.Home, Icons.Outlined.Home, "nav_overview"),
    NavDestination(1, "Ledger", Icons.Rounded.ReceiptLong, Icons.Outlined.ReceiptLong, "nav_ledger"),
    NavDestination(2, "Debts", Icons.Rounded.Handshake, Icons.Outlined.Handshake, "nav_debts"),
    NavDestination(3, "Budget", Icons.Rounded.AccountBalanceWallet, Icons.Outlined.AccountBalanceWallet, "nav_budget"),
    NavDestination(4, "Portfolio", Icons.Rounded.ShowChart, Icons.Outlined.ShowChart, "nav_portfolio"),
)

@Composable
fun FolioAppShell(
    viewModel: FolioViewModel,
    userId: String,
    displayName: String,
    photoUrl: String?,
    isDark: Boolean,
    onSignOut: () -> Unit,
) {
    val prefsState by viewModel.preferencesState.collectAsStateWithLifecycle()
    val txState by viewModel.transactionsState.collectAsStateWithLifecycle()
    val debtsState by viewModel.debtsState.collectAsStateWithLifecycle()
    val budgetsState by viewModel.budgetsState.collectAsStateWithLifecycle()
    val holdingsState by viewModel.holdingsState.collectAsStateWithLifecycle()
    val scanState by viewModel.receiptScanState.collectAsStateWithLifecycle()
    val liveQuotes by viewModel.liveQuotes.collectAsStateWithLifecycle()
    val quotesStatus by viewModel.quotesStatus.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()
    val snackbarMessage by viewModel.snackbarMessage.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    LaunchedEffect(snackbarMessage) {
        val msg = snackbarMessage ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(msg)
        viewModel.clearSnackbar()
    }

    var selectedTab by remember { mutableIntStateOf(0) }
    var showScannerSheet by remember { mutableStateOf(false) }
    var showTxSheet by remember { mutableStateOf(false) }
    var editingTx by remember { mutableStateOf<LedgerTransaction?>(null) }
    var showDebtSheet by remember { mutableStateOf(false) }
    var editingDebt by remember { mutableStateOf<DebtRecord?>(null) }
    var payingDebt by remember { mutableStateOf<DebtRecord?>(null) }
    var showBudgetSheet by remember { mutableStateOf(false) }
    var editingBudget by remember { mutableStateOf<CategoryBudget?>(null) }
    var showHoldingSheet by remember { mutableStateOf(false) }
    var editingHolding by remember { mutableStateOf<PortfolioHolding?>(null) }
    var showSettingsSheet by remember { mutableStateOf(false) }

    val prefsRaw = (prefsState as? UiState.Success)?.data
    val preferences = prefsRaw ?: UserPreferences(userId = userId, darkTheme = isDark)
    val transactions = (txState as? UiState.Success)?.data ?: emptyList()
    val debts = (debtsState as? UiState.Success)?.data ?: emptyList()
    val budgets = (budgetsState as? UiState.Success)?.data ?: emptyList()
    val holdings = (holdingsState as? UiState.Success)?.data ?: emptyList()

    val anyError = listOfNotNull(
        (txState as? UiState.Error)?.message,
        (debtsState as? UiState.Error)?.message,
        (budgetsState as? UiState.Error)?.message,
        (holdingsState as? UiState.Error)?.message,
    ).firstOrNull()

    val isColdLoading = txState is UiState.Loading &&
        debtsState is UiState.Loading &&
        budgetsState is UiState.Loading &&
        holdingsState is UiState.Loading

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    ) {
                        Destinations.forEach { dest ->
                            val selected = selectedTab == dest.index
                            NavigationBarItem(
                                selected = selected,
                                onClick = { selectedTab = dest.index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                    indicatorColor = MaterialTheme.colorScheme.primaryContainer,
                                ),
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxHeight(),
                    ) {
                        Destinations.forEach { dest ->
                            val selected = selectedTab == dest.index
                            NavigationRailItem(
                                selected = selected,
                                onClick = { selectedTab = dest.index },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = dest.label,
                                    )
                                },
                                label = { Text(dest.label) },
                                modifier = Modifier.testTag(dest.testTag),
                            )
                        }
                    }
                }

                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .widthIn(max = 720.dp),
                    ) {
                        when {
                            isColdLoading -> {
                                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                    CircularProgressIndicator()
                                }
                            }
                            anyError != null -> {
                                Box(
                                    modifier = Modifier.fillMaxSize().padding(24.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.ReceiptLong,
                                        title = "Unable to sync your ledger",
                                        subtitle = anyError,
                                    )
                                }
                            }
                            else -> {
                                Crossfade(targetState = selectedTab, label = "tab_crossfade") { tab ->
                                    when (tab) {
                                        0 -> OverviewScreen(
                                            displayName = displayName,
                                            photoUrl = photoUrl,
                                            preferences = preferences,
                                            isDark = isDark,
                                            transactions = transactions,
                                            debts = debts,
                                            budgets = budgets,
                                            holdings = holdings,
                                            liveQuotes = liveQuotes,
                                            onToggleTheme = { viewModel.toggleTheme(prefsRaw, isDark) },
                                            onOpenSettings = { showSettingsSheet = true },
                                            onSignOut = onSignOut,
                                            onScanReceipt = {
                                                viewModel.resetReceiptScan()
                                                showScannerSheet = true
                                            },
                                            onAddTransaction = {
                                                editingTx = null
                                                showTxSheet = true
                                            },
                                            onEditTransaction = {
                                                editingTx = it
                                                showTxSheet = true
                                            },
                                            onNavigateTab = { selectedTab = it },
                                        )

                                        1 -> LedgerScreen(
                                            transactions = transactions,
                                            currency = preferences.currency,
                                            onScanReceipt = {
                                                viewModel.resetReceiptScan()
                                                showScannerSheet = true
                                            },
                                            onAddTransaction = {
                                                editingTx = null
                                                showTxSheet = true
                                            },
                                            onEditTransaction = {
                                                editingTx = it
                                                showTxSheet = true
                                            },
                                        )

                                        2 -> DebtsScreen(
                                            debts = debts,
                                            currency = preferences.currency,
                                            onAddDebt = {
                                                editingDebt = null
                                                showDebtSheet = true
                                            },
                                            onEditDebt = {
                                                editingDebt = it
                                                showDebtSheet = true
                                            },
                                            onLogPayment = { payingDebt = it },
                                            onSettleDebt = { viewModel.settleDebt(it) },
                                            onDeleteDebt = { viewModel.deleteDebt(it.id) },
                                        )

                                        3 -> BudgetScreen(
                                            preferences = preferences,
                                            transactions = transactions,
                                            budgets = budgets,
                                            onAddBudget = {
                                                editingBudget = null
                                                showBudgetSheet = true
                                            },
                                            onEditBudget = {
                                                editingBudget = it
                                                showBudgetSheet = true
                                            },
                                            onDeleteBudget = { viewModel.deleteBudget(it) },
                                            onOpenSettings = { showSettingsSheet = true },
                                        )

                                        4 -> PortfolioScreen(
                                            holdings = holdings,
                                            liveQuotes = liveQuotes,
                                            quotesStatus = quotesStatus,
                                            currency = preferences.currency,
                                            onRefreshQuotes = { viewModel.refreshQuotes() },
                                            onAddHolding = {
                                                editingHolding = null
                                                showHoldingSheet = true
                                            },
                                            onEditHolding = {
                                                editingHolding = it
                                                showHoldingSheet = true
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScannerSheet) {
        ReceiptScannerSheet(
            scanState = scanState,
            isSaving = isSaving,
            onScanImage = { ctx, uri -> viewModel.scanReceiptImage(ctx, uri) },
            onSaveEntry = { merchant, amount, entryType, category, dateMs, source, note, tax, items ->
                viewModel.addTransaction(
                    merchant = merchant,
                    amount = amount,
                    entryType = entryType,
                    category = category,
                    dateEpochMs = dateMs,
                    source = source,
                    note = note,
                    taxAmount = tax,
                    lineItems = items,
                    onDone = { showScannerSheet = false },
                )
            },
            onReset = { viewModel.resetReceiptScan() },
            onDismiss = {
                showScannerSheet = false
                viewModel.resetReceiptScan()
            },
        )
    }

    if (showTxSheet) {
        val current = editingTx
        TransactionEditorSheet(
            existing = current,
            isSaving = isSaving,
            onSave = { merchant, amount, entryType, category, dateMs, source, note, tax, items ->
                if (current == null) {
                    viewModel.addTransaction(
                        merchant, amount, entryType, category, dateMs, source, note, tax, items,
                        onDone = { showTxSheet = false },
                    )
                } else {
                    viewModel.updateTransaction(
                        current.id, merchant, amount, entryType, category, dateMs, source, note, tax, items,
                        onDone = { showTxSheet = false; editingTx = null },
                    )
                }
            },
            onDelete = current?.let { tx ->
                {
                    viewModel.deleteTransaction(tx.id)
                    showTxSheet = false
                    editingTx = null
                }
            },
            onDismiss = { showTxSheet = false; editingTx = null },
        )
    }

    if (showDebtSheet) {
        val current = editingDebt
        DebtEditorSheet(
            existing = current,
            isSaving = isSaving,
            onSave = { person, dir, total, paid, note, dueMs ->
                if (current == null) {
                    viewModel.addDebt(person, dir, total, paid, note, dueMs, onDone = { showDebtSheet = false })
                } else {
                    viewModel.updateDebt(
                        current.id, person, dir, total, paid, note, dueMs,
                        onDone = { showDebtSheet = false; editingDebt = null },
                    )
                }
            },
            onDismiss = { showDebtSheet = false; editingDebt = null },
        )
    }

    payingDebt?.let { debt ->
        LogPaymentDialog(
            debt = debt,
            currency = preferences.currency,
            isSaving = isSaving,
            onConfirm = { amount ->
                viewModel.recordDebtPayment(debt, amount, onDone = { payingDebt = null })
            },
            onDismiss = { payingDebt = null },
        )
    }

    if (showBudgetSheet) {
        BudgetEditorSheet(
            existing = editingBudget,
            existingCategories = budgets.map { it.parsedCategory.name }.toSet(),
            isSaving = isSaving,
            onSave = { cat, limit, exists ->
                viewModel.upsertBudget(cat, limit, exists, onDone = { showBudgetSheet = false; editingBudget = null })
            },
            onDismiss = { showBudgetSheet = false; editingBudget = null },
        )
    }

    if (showHoldingSheet) {
        val current = editingHolding
        HoldingEditorSheet(
            existing = current,
            isSaving = isSaving,
            onSave = { sym, name, type, qty, cost, geckoId ->
                if (current == null) {
                    viewModel.addHolding(sym, name, type, qty, cost, geckoId, onDone = { showHoldingSheet = false })
                } else {
                    viewModel.updateHolding(
                        current.id, sym, name, type, qty, cost, geckoId,
                        onDone = { showHoldingSheet = false; editingHolding = null },
                    )
                }
            },
            onDelete = current?.let { h ->
                {
                    viewModel.deleteHolding(h.id)
                    showHoldingSheet = false
                    editingHolding = null
                }
            },
            onDismiss = { showHoldingSheet = false; editingHolding = null },
        )
    }

    if (showSettingsSheet) {
        ForecastSettingsSheet(
            preferences = preferences,
            isSaving = isSaving,
            onSave = { income, bills, goal, curr ->
                viewModel.savePreferences(
                    currentPrefs = prefsRaw,
                    monthlyIncome = income,
                    fixedMonthlyBills = bills,
                    savingsGoal = goal,
                    currency = curr,
                    onDone = { showSettingsSheet = false },
                )
            },
            onDismiss = { showSettingsSheet = false },
        )
    }
}
