package com.example.ui.sheets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.EntrySource
import com.example.data.model.EntryType
import com.example.data.model.LedgerCategory
import com.example.data.model.LedgerTransaction
import com.example.ui.theme.FolioColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TransactionEditorSheet(
    existing: LedgerTransaction?,
    isSaving: Boolean,
    onSave: (
        merchant: String,
        amount: Double,
        entryType: EntryType,
        category: LedgerCategory,
        dateEpochMs: Long,
        source: EntrySource,
        note: String?,
        taxAmount: Double?,
        lineItems: List<String>,
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var entryType by remember(existing) { mutableStateOf(existing?.parsedEntryType ?: EntryType.EXPENSE) }
    var merchant by remember(existing) { mutableStateOf(existing?.merchant.orEmpty()) }
    var amountText by remember(existing) {
        mutableStateOf(existing?.let { String.format(Locale.US, "%.2f", it.amount) }.orEmpty())
    }
    var category by remember(existing) {
        mutableStateOf(existing?.parsedCategory ?: LedgerCategory.GROCERIES)
    }
    var note by remember(existing) { mutableStateOf(existing?.note.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (existing == null) "New Ledger Entry" else "Edit Entry",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                if (existing != null && onDelete != null) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.testTag("delete_transaction_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete entry",
                            tint = FolioColors.current.negative,
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                EntryType.entries.forEachIndexed { idx, type ->
                    SegmentedButton(
                        selected = entryType == type,
                        onClick = {
                            entryType = type
                            category = if (type == EntryType.INCOME && !category.isIncomeDefault) {
                                LedgerCategory.SALARY
                            } else if (type == EntryType.EXPENSE && category.isIncomeDefault) {
                                LedgerCategory.GROCERIES
                            } else category
                        },
                        shape = SegmentedButtonDefaults.itemShape(idx, EntryType.entries.size),
                        label = { Text(type.label) },
                    )
                }
            }

            OutlinedTextField(
                value = merchant,
                onValueChange = { merchant = it },
                label = { Text(if (entryType == EntryType.INCOME) "Source" else "Merchant") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tx_merchant_input"),
            )

            OutlinedTextField(
                value = amountText,
                onValueChange = { amountText = it },
                label = { Text("Amount") },
                prefix = { Text("$") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tx_amount_input"),
            )

            Text("Category", style = MaterialTheme.typography.labelLarge)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                val options = if (entryType == EntryType.INCOME) {
                    LedgerCategory.incomeCategories
                } else {
                    LedgerCategory.expenseCategories
                }
                options.forEach { cat ->
                    FilterChip(
                        selected = category == cat,
                        onClick = { category = cat },
                        label = { Text(cat.label) },
                    )
                }
            }

            if (existing != null && existing.lineItems.isNotEmpty()) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("Receipt Line Items", style = MaterialTheme.typography.labelMedium, color = FolioColors.current.gold)
                        existing.lineItems.forEach { line ->
                            Text("• $line", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Note (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            if (errorMsg != null) {
                Text(
                    text = errorMsg.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val amt = amountText.toDoubleOrNull()
                    if (merchant.isBlank()) {
                        errorMsg = "Please enter a merchant or source name."
                    } else if (amt == null || amt < 0.01) {
                        errorMsg = "Please enter an amount greater than $0.00."
                    } else {
                        errorMsg = null
                        onSave(
                            merchant,
                            amt,
                            entryType,
                            category,
                            existing?.dateEpochMs ?: System.currentTimeMillis(),
                            existing?.parsedSource ?: EntrySource.MANUAL,
                            note.ifBlank { null },
                            existing?.taxAmount,
                            existing?.lineItems ?: emptyList(),
                        )
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("tx_save_button"),
            ) {
                Text(if (isSaving) "Saving..." else if (existing == null) "Add Entry" else "Update Entry")
            }
        }
    }
}
