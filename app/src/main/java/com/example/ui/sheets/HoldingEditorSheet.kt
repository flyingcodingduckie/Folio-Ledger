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
import com.example.data.model.AssetType
import com.example.data.model.PortfolioHolding
import com.example.data.repository.MarketQuoteService
import com.example.ui.theme.FolioColors
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun HoldingEditorSheet(
    existing: PortfolioHolding?,
    isSaving: Boolean,
    onSave: (
        symbol: String,
        name: String,
        assetType: AssetType,
        quantity: Double,
        avgCost: Double,
        coinGeckoId: String?,
    ) -> Unit,
    onDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var assetType by remember(existing) { mutableStateOf(existing?.parsedAssetType ?: AssetType.STOCK) }
    var symbol by remember(existing) { mutableStateOf(existing?.symbol.orEmpty()) }
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var qtyText by remember(existing) {
        mutableStateOf(existing?.quantity?.toString().orEmpty())
    }
    var avgCostText by remember(existing) {
        mutableStateOf(existing?.let { String.format(Locale.US, "%.2f", it.avgCost) }.orEmpty())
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = if (existing == null) "Track Asset" else "Edit ${existing.symbol}",
                    style = MaterialTheme.typography.headlineSmall,
                )
                if (existing != null && onDelete != null) {
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("delete_holding_button")) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove asset",
                            tint = FolioColors.current.negative,
                        )
                    }
                }
            }

            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                AssetType.entries.forEachIndexed { idx, type ->
                    SegmentedButton(
                        selected = assetType == type,
                        onClick = { assetType = type },
                        shape = SegmentedButtonDefaults.itemShape(idx, AssetType.entries.size),
                        label = { Text(type.label) },
                    )
                }
            }

            if (existing == null) {
                Text("Quick pick", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MarketQuoteService.POPULAR_TICKERS
                        .filter { it.third == assetType }
                        .forEach { (sym, fullName, type) ->
                            FilterChip(
                                selected = symbol.equals(sym, ignoreCase = true),
                                onClick = {
                                    symbol = sym
                                    name = fullName
                                    assetType = type
                                },
                                label = { Text(sym) },
                            )
                        }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = symbol,
                    onValueChange = { symbol = it.uppercase(Locale.US).take(20) },
                    label = { Text("Ticker") },
                    singleLine = true,
                    modifier = Modifier.weight(0.9f).testTag("holding_symbol_input"),
                )
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Asset Name") },
                    singleLine = true,
                    modifier = Modifier.weight(1.4f).testTag("holding_name_input"),
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = qtyText,
                    onValueChange = { qtyText = it },
                    label = { Text("Quantity") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("holding_qty_input"),
                )
                OutlinedTextField(
                    value = avgCostText,
                    onValueChange = { avgCostText = it },
                    label = { Text("Avg Cost") },
                    prefix = { Text("$") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("holding_cost_input"),
                )
            }

            if (errorMsg != null) {
                Text(errorMsg.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                enabled = !isSaving,
                onClick = {
                    val qty = qtyText.toDoubleOrNull()
                    val cost = avgCostText.toDoubleOrNull()
                    val cleanSym = symbol.trim().uppercase(Locale.US)
                    when {
                        cleanSym.isBlank() -> errorMsg = "Enter a ticker symbol (e.g., AAPL, BTC)."
                        qty == null || qty <= 0.0 -> errorMsg = "Enter a positive quantity."
                        cost == null || cost < 0.0 -> errorMsg = "Enter a valid average cost."
                        else -> {
                            errorMsg = null
                            val geckoId = if (assetType == AssetType.CRYPTO) {
                                MarketQuoteService.KNOWN_COINGECKO_IDS[cleanSym]
                                    ?: existing?.coinGeckoId
                            } else null
                            onSave(cleanSym, name.ifBlank { cleanSym }, assetType, qty, cost, geckoId)
                        }
                    }
                },
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(52.dp).testTag("holding_save_button"),
            ) {
                Text(if (isSaving) "Saving..." else if (existing == null) "Track Asset" else "Update Asset")
            }
        }
    }
}
