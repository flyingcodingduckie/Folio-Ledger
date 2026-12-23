package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.CardGiftcard
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flight
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.LocalHospital
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.Restaurant
import androidx.compose.material.icons.rounded.ShoppingBag
import androidx.compose.material.icons.rounded.ShoppingCart
import androidx.compose.material.icons.rounded.Subscriptions
import androidx.compose.material.icons.rounded.Work
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.data.model.EntrySource
import com.example.data.model.EntryType
import com.example.data.model.LedgerCategory
import com.example.data.model.LedgerTransaction
import com.example.ui.theme.FolioColors
import com.example.ui.theme.NumericBodyStyle

fun categoryIcon(category: LedgerCategory): ImageVector = when (category) {
    LedgerCategory.GROCERIES -> Icons.Rounded.ShoppingCart
    LedgerCategory.DINING -> Icons.Rounded.Restaurant
    LedgerCategory.TRANSPORT -> Icons.Rounded.DirectionsCar
    LedgerCategory.HOUSING -> Icons.Rounded.Home
    LedgerCategory.UTILITIES -> Icons.Rounded.Bolt
    LedgerCategory.SHOPPING -> Icons.Rounded.ShoppingBag
    LedgerCategory.HEALTH -> Icons.Rounded.LocalHospital
    LedgerCategory.ENTERTAINMENT -> Icons.Rounded.Movie
    LedgerCategory.TRAVEL -> Icons.Rounded.Flight
    LedgerCategory.SUBSCRIPTIONS -> Icons.Rounded.Subscriptions
    LedgerCategory.SALARY -> Icons.Rounded.Payments
    LedgerCategory.FREELANCE -> Icons.Rounded.Work
    LedgerCategory.DIVIDENDS -> Icons.Rounded.AccountBalance
    LedgerCategory.OTHER -> Icons.Rounded.CardGiftcard
}

fun categoryTint(category: LedgerCategory): Color = when (category) {
    LedgerCategory.GROCERIES -> Color(0xFF4ADE80)
    LedgerCategory.DINING -> Color(0xFFFB923C)
    LedgerCategory.TRANSPORT -> Color(0xFF38BDF8)
    LedgerCategory.HOUSING -> Color(0xFFA78BFA)
    LedgerCategory.UTILITIES -> Color(0xFFFACC15)
    LedgerCategory.SHOPPING -> Color(0xFFF472B6)
    LedgerCategory.HEALTH -> Color(0xFFFB7185)
    LedgerCategory.ENTERTAINMENT -> Color(0xFFC084FC)
    LedgerCategory.TRAVEL -> Color(0xFF2DD4BF)
    LedgerCategory.SUBSCRIPTIONS -> Color(0xFF818CF8)
    LedgerCategory.SALARY -> Color(0xFF34D399)
    LedgerCategory.FREELANCE -> Color(0xFF22D3EE)
    LedgerCategory.DIVIDENDS -> Color(0xFFE8BA6E)
    LedgerCategory.OTHER -> Color(0xFF94A3B8)
}

@Composable
fun FolioCard(
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.65f), shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 1.dp,
    ) {
        content()
    }
}

@Composable
fun SectionHeader(
    title: String,
    actionLabel: String? = null,
    onActionClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
        if (actionLabel != null && onActionClick != null) {
            TextButton(onClick = onActionClick) {
                Text(
                    text = actionLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
fun DeltaPill(
    text: String,
    isPositive: Boolean,
    modifier: Modifier = Modifier,
) {
    val extra = FolioColors.current
    val fg = if (isPositive) extra.positive else extra.negative
    val bg = if (isPositive) extra.positiveContainer else extra.negativeContainer
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(50),
        color = bg,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
    }
}

@Composable
fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    FolioCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp),
                )
            }
            Spacer(Modifier.height(14.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (actionLabel != null && onAction != null) {
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onAction,
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
fun TransactionRowItem(
    transaction: LedgerTransaction,
    currency: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val category = transaction.parsedCategory
    val tint = categoryTint(category)
    val isIncome = transaction.parsedEntryType == EntryType.INCOME
    val amountColor = if (isIncome) FolioColors.current.positive else MaterialTheme.colorScheme.onSurface
    val amountText = Formatters.currency(
        if (isIncome) transaction.amount else -transaction.amount,
        currencyCode = currency,
        showSign = isIncome,
    )

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .background(tint.copy(alpha = 0.16f), RoundedCornerShape(13.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = categoryIcon(category),
                contentDescription = category.label,
                tint = tint,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = transaction.merchant,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (transaction.parsedSource == EntrySource.RECEIPT_OCR) {
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = FolioColors.current.goldContainer,
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.AutoAwesome,
                                contentDescription = "Scanned receipt",
                                tint = FolioColors.current.gold,
                                modifier = Modifier.size(10.dp),
                            )
                            Text(
                                text = "OCR",
                                style = MaterialTheme.typography.labelSmall,
                                color = FolioColors.current.gold,
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                text = buildString {
                    append(category.label)
                    append(" · ")
                    append(Formatters.dateShort(transaction.dateEpochMs))
                    if (transaction.lineItems.isNotEmpty()) {
                        append(" · ${transaction.lineItems.size} items")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = amountText,
            style = NumericBodyStyle,
            color = amountColor,
        )
    }
}

@Composable
fun LoadingBanner(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(24.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = Icons.Rounded.ReceiptLong,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
