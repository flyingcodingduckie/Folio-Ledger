package com.example.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.data.model.CategoryBudget
import com.example.data.model.EntryType
import com.example.data.model.LedgerTransaction
import com.example.data.model.UserPreferences
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FolioCard
import com.example.ui.components.SavingsProjectionBars
import com.example.ui.components.SectionHeader
import com.example.ui.components.SpendForecastChart
import com.example.ui.components.categoryIcon
import com.example.ui.components.categoryTint
import com.example.ui.theme.FolioColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericCardStyle
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun BudgetScreen(
    preferences: UserPreferences,
    transactions: List<LedgerTransaction>,
    budgets: List<CategoryBudget>,
    onAddBudget: () -> Unit,
    onEditBudget: (CategoryBudget) -> Unit,
    onDeleteBudget: (String) -> Unit,
    onOpenSettings: () -> Unit,
) {
    val currency = preferences.currency
    var whatIfPct by remember { mutableFloatStateOf(0f) } // -50% .. +50% adjustment

    val monthTx = remember(transactions) {
        transactions.filter { Formatters.isSameMonth(it.dateEpochMs) }
    }
    val monthExpenses = remember(monthTx) {
        monthTx.filter { it.parsedEntryType == EntryType.EXPENSE }
    }
    val monthIncome = remember(monthTx, preferences) {
        val logged = monthTx.filter { it.parsedEntryType == EntryType.INCOME }.sumOf { it.amount }
        if (logged > 0.0) logged else preferences.monthlyIncome
    }
    val spentSoFar = remember(monthExpenses) { monthExpenses.sumOf { it.amount } }
    val spentByCategory = remember(monthExpenses) {
        monthExpenses.groupBy { it.parsedCategory.name }.mapValues { (_, list) -> list.sumOf { it.amount } }
    }
    val totalBudget = remember(budgets) { budgets.sumOf { it.monthlyLimit } }

    val dayOfMonth = remember { Formatters.dayOfMonth() }
    val daysInMonth = remember { Formatters.daysInCurrentMonth() }
    val remainingDays = (daysInMonth - dayOfMonth).coerceAtLeast(0)
    val baseDailyBurn = spentSoFar / dayOfMonth.coerceAtLeast(1)
    val adjustedDailyBurn = (baseDailyBurn * (1.0 + whatIfPct / 100.0)).coerceAtLeast(0.0)
    val projectedMonthEndSpend = spentSoFar + (adjustedDailyBurn * remainingDays)
    val effectiveMonthlyOutflow = projectedMonthEndSpend.coerceAtLeast(preferences.fixedMonthlyBills)
    val projectedMonthlyNet = monthIncome - effectiveMonthlyOutflow

    val cumulativeSeries = remember(monthExpenses, dayOfMonth) {
        val dailyTotals = DoubleArray(dayOfMonth.coerceAtLeast(1))
        val cal = Calendar.getInstance()
        monthExpenses.forEach { tx ->
            cal.timeInMillis = tx.dateEpochMs
            val d = cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, dailyTotals.size)
            dailyTotals[d - 1] += tx.amount
        }
        var running = 0.0
        dailyTotals.map { v -> running += v; running }
    }

    // 6-month cumulative savings projection
    val sixMonthLabelsAndValues = remember(projectedMonthlyNet) {
        val sdf = SimpleDateFormat("MMM", Locale.US)
        val cal = Calendar.getInstance()
        (1..6).map { offset ->
            cal.timeInMillis = System.currentTimeMillis()
            cal.add(Calendar.MONTH, offset)
            sdf.format(cal.time) to (projectedMonthlyNet * offset)
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 12.dp, bottom = 100.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Budget & Forecast",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "$remainingDays days left in ${Formatters.monthLabel()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                OutlinedButton(
                    onClick = onOpenSettings,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.testTag("budget_settings_button"),
                ) {
                    Icon(Icons.Rounded.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Baseline")
                }
            }
        }

        // Forecast Engine Card with Interactive What-If Slider
        item {
            FolioCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column {
                            Text(
                                text = "PROJECTED MONTH-END SPEND",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                text = Formatters.currency(projectedMonthEndSpend, currency),
                                style = MaterialTheme.typography.headlineMedium,
                                color = if (totalBudget > 0 && projectedMonthEndSpend > totalBudget) {
                                    FolioColors.current.negative
                                } else {
                                    FolioColors.current.gold
                                },
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = if (projectedMonthlyNet >= 0) {
                                FolioColors.current.positiveContainer
                            } else {
                                FolioColors.current.negativeContainer
                            },
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                horizontalAlignment = Alignment.End,
                            ) {
                                Text(
                                    text = if (projectedMonthlyNet >= 0) "Proj. Surplus" else "Proj. Deficit",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                Text(
                                    text = Formatters.compactCurrency(projectedMonthlyNet, currency),
                                    style = NumericBodyStyle,
                                    color = if (projectedMonthlyNet >= 0) {
                                        FolioColors.current.positive
                                    } else {
                                        FolioColors.current.negative
                                    },
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(12.dp))
                    SpendForecastChart(
                        dailyCumulative = cumulativeSeries,
                        projectedMonthEnd = projectedMonthEndSpend,
                        budgetCap = totalBudget.takeIf { it > 0 } ?: preferences.monthlyIncome,
                        dayOfMonth = dayOfMonth,
                        daysInMonth = daysInMonth,
                    )

                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "What-if daily spend pace",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        val sign = if (whatIfPct > 0) "+" else ""
                        Text(
                            text = "$sign${whatIfPct.roundToInt()}% (${Formatters.currency(adjustedDailyBurn, currency)}/d)",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = FolioColors.current.gold,
                        )
                    }
                    Slider(
                        value = whatIfPct,
                        onValueChange = { whatIfPct = it },
                        valueRange = -50f..50f,
                        steps = 19,
                        colors = SliderDefaults.colors(
                            thumbColor = FolioColors.current.gold,
                            activeTrackColor = FolioColors.current.gold,
                        ),
                        modifier = Modifier.testTag("forecast_slider"),
                    )
                }
            }
        }

        // 6-Month Savings Trajectory
        item {
            FolioCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column {
                            Text(
                                text = "6-Month Savings Trajectory",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "Income ${Formatters.compactCurrency(monthIncome, currency)} vs bills & pace",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(
                            text = Formatters.compactCurrency(sixMonthLabelsAndValues.lastOrNull()?.second ?: 0.0, currency),
                            style = NumericCardStyle,
                            color = if (projectedMonthlyNet >= 0) FolioColors.current.positive else FolioColors.current.negative,
                        )
                    }
                    Spacer(Modifier.height(14.dp))
                    SavingsProjectionBars(monthlyValues = sixMonthLabelsAndValues.map { it.second })
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        sixMonthLabelsAndValues.forEach { (lbl, _) ->
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }

        // Category Budgets Header
        item {
            SectionHeader(
                title = "Category Budgets",
                actionLabel = "+ Set Budget",
                onActionClick = onAddBudget,
            )
        }

        if (budgets.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    title = "No category caps set",
                    subtitle = "Assign monthly spending limits for Groceries, Dining, Travel, or Housing to track burn rate.",
                    actionLabel = "Create First Budget",
                    onAction = onAddBudget,
                )
            }
        } else {
            items(budgets, key = { it.id }) { budget ->
                val cat = budget.parsedCategory
                val spent = spentByCategory[cat.name] ?: 0.0
                val ratio = if (budget.monthlyLimit > 0.0) (spent / budget.monthlyLimit).toFloat() else 0f
                val over = spent > budget.monthlyLimit
                val barColor = when {
                    over -> FolioColors.current.negative
                    ratio >= 0.8f -> FolioColors.current.warning
                    else -> FolioColors.current.positive
                }
                val tint = categoryTint(cat)

                FolioCard(onClick = { onEditBudget(budget) }) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(40.dp)
                                    .background(tint.copy(alpha = 0.16f), RoundedCornerShape(12.dp)),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(categoryIcon(cat), contentDescription = cat.label, tint = tint, modifier = Modifier.size(20.dp))
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cat.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    text = if (over) {
                                        "Over by ${Formatters.currency(spent - budget.monthlyLimit, currency)}"
                                    } else {
                                        "${Formatters.currency(budget.monthlyLimit - spent, currency)} remaining"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = barColor,
                                )
                            }
                            Text(
                                text = "${Formatters.compactCurrency(spent, currency)} / ${Formatters.compactCurrency(budget.monthlyLimit, currency)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            IconButton(onClick = { onDeleteBudget(budget.id) }) {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = "Delete budget",
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { ratio.coerceIn(0f, 1f) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(7.dp)
                                .clip(RoundedCornerShape(50)),
                            color = barColor,
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        )
                    }
                }
            }
        }
    }
}
