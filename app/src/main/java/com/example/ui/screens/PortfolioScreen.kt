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
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.ShowChart
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.Formatters
import com.example.data.model.AssetType
import com.example.data.model.LiveQuote
import com.example.data.model.PortfolioHolding
import com.example.ui.QuotesStatus
import com.example.ui.components.AllocationDonutChart
import com.example.ui.components.DeltaPill
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.FolioCard
import com.example.ui.components.SparklineMini
import com.example.ui.theme.FolioColors
import com.example.ui.theme.NumericBodyStyle
import com.example.ui.theme.NumericHeroStyle
import kotlinx.coroutines.delay
import java.util.Locale

private enum class PortfolioFilter(val label: String) {
    ALL("All Assets"),
    STOCK("Stocks"),
    ETF("ETFs"),
    CRYPTO("Crypto"),
}

@Composable
fun PortfolioScreen(
    holdings: List<PortfolioHolding>,
    liveQuotes: Map<String, LiveQuote>,
    quotesStatus: QuotesStatus,
    currency: String,
    onRefreshQuotes: () -> Unit,
    onAddHolding: () -> Unit,
    onEditHolding: (PortfolioHolding) -> Unit,
) {
    var filter by remember { mutableStateOf(PortfolioFilter.ALL) }

    // Periodically refresh real-time public market quotes while viewing portfolio
    LaunchedEffect(holdings.size) {
        if (holdings.isNotEmpty()) {
            while (true) {
                delay(60_000L)
                onRefreshQuotes()
            }
        }
    }

    val stockColor = FolioColors.current.positive
    val etfColor = Color(0xFF60A5FA)
    val cryptoColor = FolioColors.current.gold

    var totalValue = 0.0
    var totalCost = 0.0
    var stocksValue = 0.0
    var etfValue = 0.0
    var cryptoValue = 0.0

    holdings.forEach { h ->
        val quote = liveQuotes[h.symbol.uppercase(Locale.US)]
        val unitPrice = quote?.price ?: h.lastPrice ?: h.avgCost
        val posVal = h.quantity * unitPrice
        totalValue += posVal
        totalCost += h.costBasis
        when (h.parsedAssetType) {
            AssetType.STOCK -> stocksValue += posVal
            AssetType.ETF -> etfValue += posVal
            AssetType.CRYPTO -> cryptoValue += posVal
        }
    }

    val totalGain = totalValue - totalCost
    val totalGainPct = if (totalCost > 0.0) (totalGain / totalCost) * 100.0 else 0.0

    val filtered = remember(holdings, filter) {
        when (filter) {
            PortfolioFilter.ALL -> holdings
            PortfolioFilter.STOCK -> holdings.filter { it.parsedAssetType == AssetType.STOCK }
            PortfolioFilter.ETF -> holdings.filter { it.parsedAssetType == AssetType.ETF }
            PortfolioFilter.CRYPTO -> holdings.filter { it.parsedAssetType == AssetType.CRYPTO }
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
                        text = "Portfolio",
                        style = MaterialTheme.typography.headlineLarge,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "Read-only stock, ETF & crypto tracker",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefreshQuotes,
                        enabled = quotesStatus !is QuotesStatus.Refreshing,
                        modifier = Modifier.testTag("portfolio_refresh_button"),
                    ) {
                        if (quotesStatus is QuotesStatus.Refreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh live quotes")
                        }
                    }
                    Button(
                        onClick = onAddHolding,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("portfolio_add_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Track")
                    }
                }
            }
        }

        // Hero Value + Allocation Donut
        item {
            FolioCard {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "PORTFOLIO MARKET VALUE",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = Formatters.currency(totalValue, currency),
                                style = NumericHeroStyle,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                DeltaPill(
                                    text = "${Formatters.currency(totalGain, currency, showSign = true)} (${Formatters.percent(totalGainPct)})",
                                    isPositive = totalGain >= 0.0,
                                )
                            }
                        }

                        AllocationDonutChart(
                            slices = listOf(
                                stocksValue to stockColor,
                                etfValue to etfColor,
                                cryptoValue to cryptoColor,
                            ),
                            trackColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(92.dp),
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        AllocationLegend("Stocks", stocksValue, totalValue, stockColor)
                        AllocationLegend("ETFs", etfValue, totalValue, etfColor)
                        AllocationLegend("Crypto", cryptoValue, totalValue, cryptoColor)
                    }
                }
            }
        }

        // Live Quote Status Banner
        if (holdings.isNotEmpty()) {
            item {
                val (statusText, isWarn) = when (quotesStatus) {
                    is QuotesStatus.Refreshing -> "Fetching real-time quotes..." to false
                    is QuotesStatus.Error -> "Market feed unavailable · showing last saved prices" to true
                    is QuotesStatus.Updated -> {
                        if (quotesStatus.failedSymbols.isNotEmpty()) {
                            "Updated ${Formatters.timeAgo(quotesStatus.updatedAtMs)} · unavailable: ${quotesStatus.failedSymbols.joinToString()}" to true
                        } else {
                            "Live quotes updated ${Formatters.timeAgo(quotesStatus.updatedAtMs)} (CoinGecko & Yahoo)" to false
                        }
                    }
                    is QuotesStatus.Idle -> "Quotes refresh automatically every 60s" to false
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isWarn) FolioColors.current.goldContainer else MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (isWarn) {
                            Icon(
                                Icons.Rounded.WarningAmber,
                                contentDescription = null,
                                tint = FolioColors.current.gold,
                                modifier = Modifier.size(16.dp),
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(FolioColors.current.positive, CircleShape)
                            )
                        }
                        Text(
                            text = statusText,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }

        // Filter Chips
        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(PortfolioFilter.entries) { f ->
                    FilterChip(
                        selected = filter == f,
                        onClick = { filter = f },
                        label = { Text(f.label) },
                        modifier = Modifier.testTag("portfolio_filter_${f.name.lowercase()}"),
                    )
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                EmptyStateCard(
                    icon = Icons.Rounded.ShowChart,
                    title = if (holdings.isEmpty()) "No holdings tracked yet" else "No assets in this filter",
                    subtitle = "Add stocks, ETFs, or crypto tickers to track live market prices, allocation, and unrealized P&L.",
                    actionLabel = "Track First Asset",
                    onAction = onAddHolding,
                )
            }
        } else {
            items(filtered, key = { it.id }) { holding ->
                val quote = liveQuotes[holding.symbol.uppercase(Locale.US)]
                HoldingCard(
                    holding = holding,
                    quote = quote,
                    currency = currency,
                    onClick = { onEditHolding(holding) },
                )
            }
        }

        item {
            Text(
                text = "Read-only portfolio tracking powered by public market quotes. Folio Ledger does not hold custody, wallets, or execute trades.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun AllocationLegend(
    label: String,
    value: Double,
    total: Double,
    color: Color,
) {
    val pct = if (total > 0.0) (value / total) * 100.0 else 0.0
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape)
        )
        Text(
            text = "$label ${String.format(Locale.US, "%.0f%%", pct)}",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun HoldingCard(
    holding: PortfolioHolding,
    quote: LiveQuote?,
    currency: String,
    onClick: () -> Unit,
) {
    val price = quote?.price ?: holding.lastPrice ?: holding.avgCost
    val change24h = quote?.change24hPct ?: holding.lastChangePct ?: 0.0
    val marketValue = holding.quantity * price
    val gain = marketValue - holding.costBasis
    val gainPct = if (holding.costBasis > 0.0) (gain / holding.costBasis) * 100.0 else 0.0
    val badgeColor = when (holding.parsedAssetType) {
        AssetType.STOCK -> FolioColors.current.positive
        AssetType.ETF -> Color(0xFF60A5FA)
        AssetType.CRYPTO -> FolioColors.current.gold
    }

    FolioCard(onClick = onClick) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(15.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(badgeColor.copy(alpha = 0.16f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = holding.symbol.take(4),
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = badgeColor,
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = holding.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "${Formatters.quantity(holding.quantity)} @ ${Formatters.price(holding.avgCost)} · ${holding.parsedAssetType.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(4.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = Formatters.price(price),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "24h ${Formatters.percent(change24h)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (change24h >= 0.0) FolioColors.current.positive else FolioColors.current.negative,
                    )
                }
            }

            if (quote != null && quote.sparkline.size >= 2) {
                SparklineMini(
                    points = quote.sparkline,
                    isPositive = change24h >= 0.0,
                    modifier = Modifier
                        .width(46.dp)
                        .height(26.dp)
                        .padding(end = 8.dp),
                )
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.currency(marketValue, currency),
                    style = NumericBodyStyle,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.height(3.dp))
                DeltaPill(
                    text = Formatters.percent(gainPct),
                    isPositive = gain >= 0.0,
                )
            }
        }
    }
}
