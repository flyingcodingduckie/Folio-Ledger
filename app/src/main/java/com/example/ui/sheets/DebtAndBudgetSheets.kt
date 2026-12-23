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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.data.model.CategoryBudget
import com.example.data.model.DebtDirection
import com.example.data.model.DebtRecord
import com.example.data.model.LedgerCategory
import com.example.data.model.UserPreferences
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DebtEditorSheet(
    existing: DebtRecord?,
    isSaving: Boolean,
    onSave: (
        personName: String,
        direction: DebtDirection,
        totalAmount: Double,
        paidAmount: Double,
        note: String?,
        dueDateEpochMs: Long?,
    ) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var direction by remember(existing) { mutableStateOf(existing?.parsedDirection ?: DebtDirection.OWED_TO_ME) }
    var personName by remember(existing) { mutableStateOf(existing?.personName.orEmpty()) }
    var totalText by remember(existing) {
        mutableStateOf(existing?.let { String.format(Locale.US, "%.2f", it.totalAmount) }.orEmpty())
    }
    var paidText by remember(existing) {
        mutableStateOf(existing?.let { String.format(Locale.US, "%.2f", it.paidAmount) } ?: "0")
    }
    var dueInDaysText by remember { mutableStateOf("") }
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
            Text(
                text = if (existing == null) "Record New IOU" else "Edit IOU",
                style = MaterialTheme.typography.headlineSmall,
            )

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                DebtDirection.entries.forEachIndexed { idx, dir ->
                    SegmentedButton(
                        selected = direction == dir,
                        onClick = { direction = dir },
                        shape = SegmentedButtonDefaults.itemShape(idx, DebtDirection.entries.size),
                        label = { Text(dir.shortLabel) },
                    )
                }
            }

            OutlinedTextField(
                value = personName,
                onValueChange = { personName = it },
                label = { Text("Person's name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("debt_person_input"),
            )

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = totalText,
                    onValueChange = { totalText = it },
                    label = { Text("Total Amount") },
                    prefix = { Text("$") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("debt_total_input"),
                )
                OutlinedTextField(
                    value = paidText,
                    onValueChange = { paidText = it },
                    label = { Text("Paid So Far") },
                    prefix = { Text("$") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                )
            }

            OutlinedTextField(
                value = dueInDaysText,
                onValueChange = { dueInDaysText = it },
                label = { Text("Due in days (optional)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            OutlinedTextField(
                value = note,
                onValueChange = { note = it },
                label = { Text("Reason / note (optional)") },
                maxLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )

            if (errorMsg != null) {
                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val total = totalText.toDoubleOrNull()
                    val paid = paidText.toDoubleOrNull() ?: 0.0
                    val days = dueInDaysText.toLongOrNull()
                    when {
                        personName.isBlank() -> errorMsg = "Enter a person's name."
                        total == null || total < 0.01 -> errorMsg = "Enter a total amount greater than $0."
                        paid < 0 || paid > total -> errorMsg = "Paid amount must be between $0 and total."
                        else -> {
                            errorMsg = null
                            val dueMs = when {
                                days != null && days >= 0 -> System.currentTimeMillis() + days * 86_400_000L
                                else -> existing?.dueDateEpochMs
                            }
                            onSave(personName, direction, total, paid, note.ifBlank { null }, dueMs)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("debt_save_button"),
            ) {
                Text(if (isSaving) "Saving..." else if (existing == null) "Save IOU" else "Update IOU")
            }
        }
    }
}

@Composable
fun LogPaymentDialog(
    debt: DebtRecord,
    currency: String,
    isSaving: Boolean,
    onConfirm: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var paymentText by remember(debt) {
        mutableStateOf(String.format(Locale.US, "%.2f", debt.remainingAmount))
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Log Payment · ${debt.personName}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Remaining balance: ${Formatters.currency(debt.remainingAmount, currency)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedTextField(
                    value = paymentText,
                    onValueChange = { paymentText = it },
                    label = { Text("Payment Amount") },
                    prefix = { Text("$") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("payment_amount_input"),
                )
                if (errorMsg != null) {
                    Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    val amt = paymentText.toDoubleOrNull()
                    if (amt == null || amt <= 0.0 || amt > debt.remainingAmount + 0.01) {
                        errorMsg = "Enter a value up to ${Formatters.currency(debt.remainingAmount, currency)}."
                    } else {
                        errorMsg = null
                        onConfirm(amt)
                    }
                },
            ) {
                Text(if (isSaving) "Saving..." else "Log Payment")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BudgetEditorSheet(
    existing: CategoryBudget?,
    existingCategories: Set<String>,
    isSaving: Boolean,
    onSave: (category: LedgerCategory, limit: Double, exists: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedCategory by remember(existing) {
        mutableStateOf(
            existing?.parsedCategory
                ?: LedgerCategory.expenseCategories.firstOrNull { it.name !in existingCategories }
                ?: LedgerCategory.GROCERIES
        )
    }
    var limitText by remember(existing) {
        mutableStateOf(existing?.let { String.format(Locale.US, "%.0f", it.monthlyLimit) }.orEmpty())
    }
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
            Text(
                text = if (existing == null) "Set Category Budget" else "Update ${existing.parsedCategory.label} Budget",
                style = MaterialTheme.typography.headlineSmall,
            )

            if (existing == null) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    LedgerCategory.expenseCategories.forEach { cat ->
                        FilterChip(
                            selected = selectedCategory == cat,
                            onClick = { selectedCategory = cat },
                            label = { Text(cat.label) },
                        )
                    }
                }
            }

            OutlinedTextField(
                value = limitText,
                onValueChange = { limitText = it },
                label = { Text("Monthly Limit") },
                prefix = { Text("$") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("budget_limit_input"),
            )

            if (errorMsg != null) {
                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val limit = limitText.toDoubleOrNull()
                    if (limit == null || limit < 1.0) {
                        errorMsg = "Monthly limit must be at least $1."
                    } else {
                        errorMsg = null
                        val exists = existing != null || selectedCategory.name in existingCategories
                        onSave(selectedCategory, limit, exists)
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("budget_save_button"),
            ) {
                Text(if (isSaving) "Saving..." else "Save Budget")
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ForecastSettingsSheet(
    preferences: UserPreferences,
    isSaving: Boolean,
    onSave: (monthlyIncome: Double, fixedBills: Double, savingsGoal: Double, currency: String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var incomeText by remember(preferences) { mutableStateOf(String.format(Locale.US, "%.0f", preferences.monthlyIncome)) }
    var billsText by remember(preferences) { mutableStateOf(String.format(Locale.US, "%.0f", preferences.fixedMonthlyBills)) }
    var goalText by remember(preferences) { mutableStateOf(String.format(Locale.US, "%.0f", preferences.savingsGoal)) }
    var currencyText by remember(preferences) { mutableStateOf(preferences.currency) }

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
            Text("Forecast Baseline", style = MaterialTheme.typography.headlineSmall)
            Text(
                "Used to project your monthly surplus and 6-month savings trajectory.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            OutlinedTextField(
                value = incomeText,
                onValueChange = { incomeText = it },
                label = { Text("Monthly Net Income") },
                prefix = { Text("$") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = billsText,
                onValueChange = { billsText = it },
                label = { Text("Fixed Monthly Bills (Rent, etc.)") },
                prefix = { Text("$") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = goalText,
                onValueChange = { goalText = it },
                label = { Text("Monthly Savings Goal") },
                prefix = { Text("$") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = currencyText,
                onValueChange = { currencyText = it.uppercase(Locale.US).take(3) },
                label = { Text("Currency Code (e.g., USD, EUR, GBP)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )

            Button(
                enabled = !isSaving,
                onClick = {
                    onSave(
                        incomeText.toDoubleOrNull() ?: preferences.monthlyIncome,
                        billsText.toDoubleOrNull() ?: preferences.fixedMonthlyBills,
                        goalText.toDoubleOrNull() ?: preferences.savingsGoal,
                        currencyText.ifBlank { "USD" },
                    )
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp),
            ) {
                Text(if (isSaving) "Saving..." else "Save Baseline")
            }
        }
    }
}
