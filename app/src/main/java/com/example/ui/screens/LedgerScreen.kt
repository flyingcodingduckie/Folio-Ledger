package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DocumentScanner
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.data.model.EntrySource
import com.example.data.model.EntryType
import com.example.data.model.LedgerTransaction
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FolioCard
import com.example.ui.components.TransactionRowItem
import com.example.ui.theme.FolioColors
import com.example.ui.theme.NumericCardStyle

private enum class LedgerFilter(val label: String) {
    ALL("All"),
    EXPENSES("Expenses"),
    INCOME("Income"),
    OCR("Scanned OCR"),
}

@Composable
fun LedgerScreen(
    transactions: List<LedgerTransaction>,
    currency: String,
    onScanReceipt: () -> Unit,
    onAddTransaction: () -> Unit,
    onEditTransaction: (LedgerTransaction) -> Unit,
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedFilter by remember { mutableStateOf(LedgerFilter.ALL) }

    val filtered = remember(transactions, searchQuery, selectedFilter) {
        val q = searchQuery.trim()
        transactions.filter { tx ->
            val matchesFilter = when (selectedFilter) {
                LedgerFilter.ALL -> true
                LedgerFilter.EXPENSES -> tx.parsedEntryType == EntryType.EXPENSE
                LedgerFilter.INCOME -> tx.parsedEntryType == EntryType.INCOME
                LedgerFilter.OCR -> tx.parsedSource == EntrySource.RECEIPT_OCR
            }
            val matchesSearch = q.isEmpty() ||
                tx.merchant.contains(q, ignoreCase = true) ||
                tx.parsedCategory.label.contains(q, ignoreCase = true) ||
                tx.note.orEmpty().contains(q, ignoreCase = true)
            matchesFilter && matchesSearch
        }
    }

    val grouped = remember(filtered) {
        filtered.groupBy { Formatters.dateGroupHeader(it.dateEpochMs) }
    }

    val monthTx = remember(transactions) { transactions.filter { Formatters.isSameMonth(it.dateEpochMs) } }
    val monthIncome = remember(monthTx) { monthTx.filter { it.parsedEntryType == EntryType.INCOME }.sumOf { it.amount } }
    val monthExpense = remember(monthTx) { monthTx.filter { it.parsedEntryType == EntryType.EXPENSE }.sumOf { it.amount } }
    val netMonth = monthIncome - monthExpense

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
                Column {
                    Text(
                        text = "Ledger",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "${transactions.size} entries · ${Formatters.monthLabel()}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Action Buttons
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Button(
                    onClick = onScanReceipt,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ledger_scan_button"),
                ) {
                    Icon(Icons.Rounded.DocumentScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Scan Receipt")
                }
                OutlinedButton(
                    onClick = onAddTransaction,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("ledger_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add Manual")
                }
            }
        }

        // Monthly Summary Card
        item {
            FolioCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Income", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            Formatters.compactCurrency(monthIncome, currency),
                            style = NumericCardStyle,
                            color = FolioColors.current.positive,
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("Expenses", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            Formatters.compactCurrency(monthExpense, currency),
                            style = NumericCardStyle,
                            color = FolioColors.current.negative,
                        )
                    }
                    Column(modifier = Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                        Text("Net", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            Formatters.compactCurrency(netMonth, currency),
                            style = NumericCardStyle,
                            color = if (netMonth >= 0) FolioColors.current.positive else FolioColors.current.negative,
                        )
                    }
                }
            }
        }

        // Search input
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search merchant, category, or note") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("ledger_search_input"),
            )
        }

        // Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(LedgerFilter.entries) { filter ->
                    FilterChip(
                        selected = selectedFilter == filter,
                        onClick = { selectedFilter = filter },
                        label = { Text(filter.label) },
                        modifier = Modifier.testTag("ledger_filter_${filter.name.lowercase()}"),
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.ReceiptLong,
                    title = if (transactions.isEmpty()) "No entries yet" else "No matching entries",
                    subtitle = if (transactions.isEmpty()) {
                        "Snap a receipt photo for automatic AI categorization or record a transaction manually."
                    } else {
                        "Try adjusting your search term or filter chips."
                    },
                    actionLabel = if (transactions.isEmpty()) "Scan Receipt" else null,
                    onAction = if (transactions.isEmpty()) onScanReceipt else null,
                )
            }
        } else {
            grouped.forEach { (dateLabel, itemsInDay) ->
                item(key = "header_$dateLabel") {
                    Text(
                        text = dateLabel.uppercase(),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp, start = 4.dp),
                    )
                }
                item(key = "group_$dateLabel") {
                    FolioCard {
                        Column {
                            itemsInDay.forEachIndexed { idx, tx ->
                                TransactionRowItem(
                                    transaction = tx,
                                    currency = currency,
                                    onClick = { onEditTransaction(tx) },
                                )
                                if (idx < itemsInDay.lastIndex) {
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
}
