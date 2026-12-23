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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Handshake
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.data.model.DebtDirection
import com.example.data.model.DebtRecord
import com.example.data.model.DebtStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FolioCard
import com.example.ui.theme.FolioColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericCardStyle
import com.example.ui.theme.NumericHeroStyle

private enum class DebtFilter(val label: String) {
    ALL("All Open"),
    OWED_TO_ME("Owed to You"),
    I_OWE("You Owe"),
    SETTLED("Settled"),
}

@Composable
fun DebtsScreen(
    debts: List<DebtRecord>,
    currency: String,
    onAddDebt: () -> Unit,
    onEditDebt: (DebtRecord) -> Unit,
    onLogPayment: (DebtRecord) -> Unit,
    onSettleDebt: (DebtRecord) -> Unit,
    onDeleteDebt: (DebtRecord) -> Unit,
) {
    var filter by remember { mutableStateOf(DebtFilter.ALL) }
    var pendingSettle by remember { mutableStateOf<DebtRecord?>(null) }

    val openDebts = remember(debts) { debts.filter { it.parsedStatus == DebtStatus.OPEN } }
    val owedToMe = remember(openDebts) {
        openDebts.filter { it.parsedDirection == DebtDirection.OWED_TO_ME }.sumOf { it.remainingAmount }
    }
    val iOwe = remember(openDebts) {
        openDebts.filter { it.parsedDirection == DebtDirection.I_OWE }.sumOf { it.remainingAmount }
    }
    val netBalance = owedToMe - iOwe

    val filtered = remember(debts, filter) {
        when (filter) {
            DebtFilter.ALL -> debts.filter { it.parsedStatus == DebtStatus.OPEN }
            DebtFilter.OWED_TO_ME -> debts.filter {
                it.parsedStatus == DebtStatus.OPEN && it.parsedDirection == DebtDirection.OWED_TO_ME
            }
            DebtFilter.I_OWE -> debts.filter {
                it.parsedStatus == DebtStatus.OPEN && it.parsedDirection == DebtDirection.I_OWE
            }
            DebtFilter.SETTLED -> debts.filter { it.parsedStatus == DebtStatus.SETTLED }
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
                Column {
                    Text(
                        text = "Debts & IOUs",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "People you owe & those who owe you",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Button(
                    onClick = onAddDebt,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.testTag("debts_add_button"),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("New IOU")
                }
            }
        }

        // Net Summary Card
        item {
            FolioCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Text(
                        text = "NET IOU POSITION",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = Formatters.currency(netBalance, currency, showSign = true),
                        style = NumericHeroStyle,
                        color = if (netBalance >= 0) FolioColors.current.positive else FolioColors.current.negative,
                    )
                    Spacer(Modifier.height(14.dp))
                    val totalPool = (owedToMe + iOwe).coerceAtLeast(0.01)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50))
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                    ) {
                        if (owedToMe > 0) {
                            Box(
                                modifier = Modifier
                                    .weight((owedToMe / totalPool).toFloat().coerceAtLeast(0.02f))
                                    .fillMaxSize()
                                    .background(FolioColors.current.positive)
                            )
                        }
                        if (iOwe > 0) {
                            Box(
                                modifier = Modifier
                                    .weight((iOwe / totalPool).toFloat().coerceAtLeast(0.02f))
                                    .fillMaxSize()
                                    .background(FolioColors.current.negative)
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FolioColors.current.positiveContainer.copy(alpha = 0.7f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("Owed to you", style = MaterialTheme.typography.labelMedium, color = FolioColors.current.positive)
                                Text(
                                    Formatters.currency(owedToMe, currency),
                                    style = NumericCardStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = FolioColors.current.negativeContainer.copy(alpha = 0.7f),
                            modifier = Modifier.weight(1f),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("You owe", style = MaterialTheme.typography.labelMedium, color = FolioColors.current.negative)
                                Text(
                                    Formatters.currency(iOwe, currency),
                                    style = NumericCardStyle,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(DebtFilter.entries) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) },
                        modifier = Modifier.testTag("debt_filter_${f.name.lowercase()}"),
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.Handshake,
                    title = if (filter == DebtFilter.SETTLED) "No settled IOUs yet" else "All clear here",
                    subtitle = "Track shared trips, rent splits, dinners, and personal loans with friends and family.",
                    actionLabel = "Add an IOU",
                    onAction = onAddDebt,
                )
            }
        } else {
            items(filtered, key = { it.id }) { debt ->
                DebtRecordCard(
                    debt = debt,
                    currency = currency,
                    onEdit = { onEditDebt(debt) },
                    onLogPayment = { onLogPayment(debt) },
                    onRequestSettle = { pendingSettle = debt },
                    onDelete = { onDeleteDebt(debt) },
                )
            }
        }
    }

    pendingSettle?.let { target ->
        AlertDialog(
            onDismissRequest = { pendingSettle = null },
            title = { Text("Mark as Settled?") },
            text = {
                Text(
                    "Confirm that the remaining ${Formatters.currency(target.remainingAmount, currency)} " +
                        "with ${target.personName} is paid in full. Settled IOUs are locked for record integrity."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        onSettleDebt(target)
                        pendingSettle = null
                    },
                ) {
                    Text("Mark Settled")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingSettle = null }) {
                    Text("Cancel")
                }
            },
        )
    }
}

@Composable
private fun DebtRecordCard(
    debt: DebtRecord,
    currency: String,
    onEdit: () -> Unit,
    onLogPayment: () -> Unit,
    onRequestSettle: () -> Unit,
    onDelete: () -> Unit,
) {
    val isOwedToMe = debt.parsedDirection == DebtDirection.OWED_TO_ME
    val isSettled = debt.parsedStatus == DebtStatus.SETTLED
    val accent = when {
        isSettled -> MaterialTheme.colorScheme.onSurfaceVariant
        isOwedToMe -> FolioColors.current.positive
        else -> FolioColors.current.negative
    }
    val accentBg = when {
        isSettled -> MaterialTheme.colorScheme.surfaceContainerHigh
        isOwedToMe -> FolioColors.current.positiveContainer
        else -> FolioColors.current.negativeContainer
    }

    FolioCard {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(accentBg, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    if (isSettled) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Settled", tint = FolioColors.current.positive)
                    } else {
                        Text(
                            text = debt.personName.firstOrNull()?.uppercase() ?: "?",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = accent,
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = debt.personName,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = buildString {
                            append(if (isSettled) "Settled" else debt.parsedDirection.shortLabel)
                            debt.dueDateEpochMs?.let { append(" · Due ${Formatters.dateShort(it)}") }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = accent,
                    )
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        text = Formatters.currency(if (isSettled) debt.totalAmount else debt.remainingAmount, currency),
                        style = NumericBodyStyle,
                        color = accent,
                    )
                    if (!isSettled && debt.paidAmount > 0.0) {
                        Text(
                            text = "of ${Formatters.compactCurrency(debt.totalAmount, currency)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            if (!debt.note.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = debt.note.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { if (isSettled) 1f else debt.progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (isSettled) FolioColors.current.positive else accent,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            )

            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!isSettled) {
                        Button(
                            onClick = onLogPayment,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Log Payment")
                        }
                        OutlinedButton(
                            onClick = onRequestSettle,
                            shape = RoundedCornerShape(10.dp),
                        ) {
                            Text("Settle")
                        }
                    }
                }
                Row {
                    if (!isSettled) {
                        IconButton(onClick = onEdit) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = "Edit IOU",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                        }
                    }
                    IconButton(onClick = onDelete) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete IOU",
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
            }
        }
    }
}
