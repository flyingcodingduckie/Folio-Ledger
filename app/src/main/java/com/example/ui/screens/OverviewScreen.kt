package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Logout
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.core.Formatters
import com.example.data.model.CategoryBudget
import com.example.data.model.DebtDirection
import com.example.data.model.DebtRecord
import com.example.data.model.DebtStatus
import com.example.data.model.EntryType
import com.example.data.model.LedgerTransaction
import com.example.data.model.LiveQuote
import com.example.data.model.PortfolioHolding
import com.example.data.model.UserPreferences
import com.example.ui.components.DeltaPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FolioCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpendForecastChart
import com.example.ui.components.TransactionRowItem
import com.example.ui.theme.FolioColors
import com.example.ui.theme.NumericCardStyle
import com.example.ui.theme.NumericHeroStyle
import java.util.Calendar
import java.util.Locale

@Composable
fun OverviewScreen(
    displayName: String,
    photoUrl: String?,
    preferences: UserPreferences,
    isDark: Boolean,
    transactions: List<LedgerTransaction>,
    debts: List<DebtRecord>,
    budgets: List<CategoryBudget>,
    holdings: List<PortfolioHolding>,
    liveQuotes: Map<String, LiveQuote>,
    onToggleTheme: () -> Unit,
    onOpenSettings: () -> Unit,
    onSignOut: () -> Unit,
    onScanReceipt: () -> Unit,
    onAddTransaction: () -> Unit,
    onEditTransaction: (LedgerTransaction) -> Unit,
    onNavigateTab: (Int) -> Unit,
) {
    val currency = preferences.currency
    val monthTx = remember(transactions) {
        transactions.filter { Formatters.isSameMonth(it.dateEpochMs) }
    }
    val monthIncome = remember(monthTx) {
        monthTx.filter { it.parsedEntryType == EntryType.INCOME }.sumOf { it.amount }
    }
    val monthExpense = remember(monthTx) {
        monthTx.filter { it.parsedEntryType == EntryType.EXPENSE }.sumOf { it.amount }
    }

    val openDebts = remember(debts) { debts.filter { it.parsedStatus == DebtStatus.OPEN } }
    val owedToMe = remember(openDebts) {
        openDebts.filter { it.parsedDirection == DebtDirection.OWED_TO_ME }.sumOf { it.remainingAmount }
    }
    val iOwe = remember(openDebts) {
        openDebts.filter { it.parsedDirection == DebtDirection.I_OWE }.sumOf { it.remainingAmount }
    }
    val netIou = owedToMe - iOwe

    val portfolioValue = remember(holdings, liveQuotes) {
        holdings.sumOf { h ->
            val p = liveQuotes[h.symbol.uppercase(Locale.US)]?.price ?: h.lastPrice ?: h.avgCost
            h.quantity * p
        }
    }
    val portfolioCost = remember(holdings) { holdings.sumOf { it.costBasis } }
    val portfolioGainPct = if (portfolioCost > 0.0) ((portfolioValue - portfolioCost) / portfolioCost) * 100.0 else 0.0

    val totalBudget = remember(budgets) { budgets.sumOf { it.monthlyLimit } }
    val dayOfMonth = remember { Formatters.dayOfMonth() }
    val daysInMonth = remember { Formatters.daysInCurrentMonth() }
    val dailyBurn = monthExpense / dayOfMonth.coerceAtLeast(1)
    val projectedSpend = dailyBurn * daysInMonth

    val cumulativeSeries = remember(monthTx, dayOfMonth) {
        val dailyTotals = DoubleArray(dayOfMonth.coerceAtLeast(1))
        val cal = Calendar.getInstance()
        monthTx.filter { it.parsedEntryType == EntryType.EXPENSE }.forEach { tx ->
            cal.timeInMillis = tx.dateEpochMs
            val d = cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, dailyTotals.size)
            dailyTotals[d - 1] += tx.amount
        }
        var running = 0.0
        dailyTotals.map { v ->
            running += v
            running
        }
    }

    // Tracked Net Position = Portfolio + Net IOUs + This Month Cashflow
    val netPosition = portfolioValue + netIou + (monthIncome - monthExpense)

    var showProfileMenu by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = Formatters.monthLabel(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = if (displayName.isNotBlank()) "Hello, ${displayName.substringBefore(" ")}" else "Folio Ledger",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onToggleTheme,
                        modifier = Modifier.testTag("theme_toggle_button"),
                    ) {
                        Icon(
                            imageVector = if (isDark) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                            contentDescription = "Toggle theme",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Box {
                        IconButton(
                            onClick = { showProfileMenu = true },
                            modifier = Modifier.testTag("profile_menu_button"),
                        ) {
                            if (!photoUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = photoUrl,
                                    contentDescription = "Profile menu",
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape),
                                )
                            } else {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .background(MaterialTheme.colorScheme.primaryContainer, CircleShape),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = displayName.firstOrNull()?.uppercase() ?: "F",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    )
                                }
                            }
                        }
                        DropdownMenu(
                            expanded = showProfileMenu,
                            onDismissRequest = { showProfileMenu = false },
                        ) {
                            DropdownMenuItem(
                                text = { Text("Forecast baseline") },
                                leadingIcon = { Icon(Icons.Rounded.Tune, contentDescription = null) },
                                onClick = {
                                    showProfileMenu = false
                                    onOpenSettings()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text("Sign out") },
                                leadingIcon = { Icon(Icons.Rounded.Logout, contentDescription = null) },
                                onClick = {
                                    showProfileMenu = false
                                    onSignOut()
                                },
                            )
                        }
                    }
                }
            }
        }

        // Hero Net Position Card
        item {
            val heroShape = RoundedCornerShape(26.dp)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(heroShape)
                    .background(
                        Brush.linearGradient(
                            colors = listOf(
                                MaterialTheme.colorScheme.primaryContainer,
                                MaterialTheme.colorScheme.surfaceContainerLow,
                            )
                        )
                    )
                    .border(1.dp, MaterialTheme.colorScheme.outline, heroShape)
                    .padding(22.dp)
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "TRACKED NET POSITION",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (holdings.isNotEmpty()) {
                            DeltaPill(
                                text = "Portfolio ${Formatters.percent(portfolioGainPct)}",
                                isPositive = portfolioGainPct >= 0.0,
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = Formatters.currency(netPosition, currency),
                        style = NumericHeroStyle,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(16.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        HeroMiniMetric(
                            label = "Month In",
                            value = Formatters.compactCurrency(monthIncome, currency),
                            color = FolioColors.current.positive,
                            modifier = Modifier.weight(1f),
                        )
                        HeroMiniMetric(
                            label = "Month Out",
                            value = Formatters.compactCurrency(monthExpense, currency),
                            color = FolioColors.current.negative,
                            modifier = Modifier.weight(1f),
                        )
                        HeroMiniMetric(
                            label = "Investments",
                            value = Formatters.compactCurrency(portfolioValue, currency),
                            color = FolioColors.current.gold,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }

        // Quick Actions Row
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Button(
                    onClick = onScanReceipt,
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("home_scan_receipt_button"),
                ) {
                    Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Scan Receipt", fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = onAddTransaction,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(52.dp)
                        .testTag("home_add_entry_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Entry")
                }
            }
        }

        // Monthly Pace & Forecast Card
        item {
            FolioCard(onClick = { onNavigateTab(3) }) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "Month-End Spend Forecast",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Day $dayOfMonth of $daysInMonth · ${Formatters.currency(dailyBurn, currency)}/day avg",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = Formatters.compactCurrency(projectedSpend, currency),
                            style = NumericCardStyle,
                            color = if (totalBudget > 0 && projectedSpend > totalBudget) {
                                FolioColors.current.negative
                            } else {
                                FolioColors.current.gold
                            },
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    SpendForecastChart(
                        dailyCumulative = cumulativeSeries,
                        projectedMonthEnd = projectedSpend,
                        budgetCap = totalBudget.takeIf { it > 0 } ?: preferences.monthlyIncome,
                        dayOfMonth = dayOfMonth,
                        daysInMonth = daysInMonth,
                    )
                    if (totalBudget > 0) {
                        val ratio = (monthExpense / totalBudget).toFloat().coerceIn(0f, 1f)
                        Spacer(Modifier.height(8.dp))
                        LinearProgressIndicator(
                            progress = { ratio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50)),
                            color = if (monthExpense > totalBudget) FolioColors.current.negative else FolioColors.current.positive,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = "${Formatters.currency(monthExpense, currency)} of ${Formatters.currency(totalBudget, currency)} budgeted",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Snapshot Cards: Debts & Portfolio
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                FolioCard(
                    onClick = { onNavigateTab(2) },
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.Handshake,
                            contentDescription = null,
                            tint = FolioColors.current.positive,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Net IOUs",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = Formatters.compactCurrency(netIou, currency),
                            style = NumericCardStyle,
                            color = if (netIou >= 0) FolioColors.current.positive else FolioColors.current.negative,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${openDebts.size} open",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                FolioCard(
                    onClick = { onNavigateTab(4) },
                    modifier = Modifier.weight(1f),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Icon(
                            imageVector = Icons.Rounded.ShowChart,
                            contentDescription = null,
                            tint = FolioColors.current.gold,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            text = "Portfolio",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = Formatters.compactCurrency(portfolioValue, currency),
                            style = NumericCardStyle,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "${holdings.size} tracked",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }

        // Recent Ledger Activity
        item {
            SectionHeader(
                title = "Recent Ledger",
                actionLabel = if (transactions.isNotEmpty()) "View all" else null,
                onActionClick = { onNavigateTab(1) },
            )
        }

        if (transactions.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.ReceiptLong,
                    title = "Your ledger is ready",
                    subtitle = "Scan your first receipt with AI OCR or add an expense manually to unlock live forecasts.",
                    actionLabel = "Scan a receipt",
                    onAction = onScanReceipt,
                )
            }
        } else {
            item {
                FolioCard {
                    Column {
                        transactions.take(5).forEachIndexed { idx, tx ->
                            TransactionRowItem(
                                transaction = tx,
                                currency = currency,
                                onClick = { onEditTransaction(tx) },
                            )
                            if (idx < transactions.take(5).lastIndex) {
                                HorizontalDivider(
                                    color = MaterialTheme.colorScheme.outlineVariant,
                                    modifier = Modifier.padding(horizontal = 16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMiniMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 9.dp)) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = value,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = color,
                maxLines = 1,
            )
        }
    }
}
