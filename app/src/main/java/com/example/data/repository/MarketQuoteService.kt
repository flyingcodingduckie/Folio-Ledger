package com.example.data.repository

import android.util.Log
import com.example.data.model.AssetType
import com.example.data.model.LiveQuote
import com.example.data.model.PortfolioHolding
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.net.URLEncoder
import java.util.Locale
import java.util.concurrent.TimeUnit

private const val TAG = "MarketQuoteService"

data class QuoteFetchResult(
    val quotes: Map<String, LiveQuote>,
    val failedSymbols: List<String>,
)

class MarketQuoteService {
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .build()

    suspend fun fetchQuotes(holdings: List<PortfolioHolding>): QuoteFetchResult =
        withContext(Dispatchers.IO) {
            if (holdings.isEmpty()) {
                return@withContext QuoteFetchResult(emptyMap(), emptyList())
            }
            val quotes = mutableMapOf<String, LiveQuote>()
            val failed = mutableListOf<String>()

            val cryptoHoldings = holdings.filter { it.parsedAssetType == AssetType.CRYPTO }
            val equityHoldings = holdings.filter { it.parsedAssetType != AssetType.CRYPTO }

            coroutineScope {
                val cryptoDeferred = async {
                    if (cryptoHoldings.isNotEmpty()) fetchCryptoQuotes(cryptoHoldings)
                    else emptyMap()
                }
                val equityDeferreds = equityHoldings.distinctBy { it.symbol.uppercase(Locale.US) }.map { h ->
                    async { h.symbol.uppercase(Locale.US) to fetchStockQuote(h.symbol.uppercase(Locale.US)) }
                }

                val cryptoMap = cryptoDeferred.await()
                quotes.putAll(cryptoMap)
                cryptoHoldings.forEach { h ->
                    val sym = h.symbol.uppercase(Locale.US)
                    if (!cryptoMap.containsKey(sym)) failed.add(sym)
                }

                equityDeferreds.awaitAll().forEach { (sym, quote) ->
                    if (quote != null) quotes[sym] = quote
                    else failed.add(sym)
                }
            }

            QuoteFetchResult(quotes = quotes, failedSymbols = failed.distinct())
        }

    private fun fetchCryptoQuotes(cryptoHoldings: List<PortfolioHolding>): Map<String, LiveQuote> {
        val result = mutableMapOf<String, LiveQuote>()
        val symbolToId = mutableMapOf<String, String>()

        for (holding in cryptoHoldings) {
            val sym = holding.symbol.uppercase(Locale.US)
            val resolvedId = holding.coinGeckoId?.takeIf { it.isNotBlank() }
                ?: KNOWN_COINGECKO_IDS[sym]
                ?: searchCoinGeckoId(sym)
            if (!resolvedId.isNullOrBlank()) {
                symbolToId[sym] = resolvedId
            }
        }
        if (symbolToId.isEmpty()) return result

        val idsParam = symbolToId.values.distinct().joinToString(",")
        val url = "https://api.coingecko.com/api/v3/simple/price?ids=${
            URLEncoder.encode(idsParam, "UTF-8")
        }&vs_currencies=usd&include_24hr_change=true"

        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "FolioLedger/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "CoinGecko HTTP ${response.code}")
                    return result
                }
                val body = response.body?.string() ?: return result
                val json = JSONObject(body)
                symbolToId.forEach { (sym, geckoId) ->
                    val entry = json.optJSONObject(geckoId)
                    if (entry != null) {
                        val price = entry.optDouble("usd", Double.NaN)
                        val change = entry.optDouble("usd_24h_change", 0.0)
                        if (!price.isNaN() && price > 0.0) {
                            result[sym] = LiveQuote(
                                symbol = sym,
                                price = price,
                                change24hPct = if (change.isNaN()) 0.0 else change,
                            )
                        }
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "CoinGecko quote fetch failed", e)
        }
        return result
    }

    private fun searchCoinGeckoId(symbol: String): String? {
        return try {
            val url = "https://api.coingecko.com/api/v3/search?query=${
                URLEncoder.encode(symbol, "UTF-8")
            }"
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "FolioLedger/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return null
                val body = response.body?.string() ?: return null
                val coins = JSONObject(body).optJSONArray("coins") ?: return null
                for (i in 0 until coins.length()) {
                    val coin = coins.optJSONObject(i) ?: continue
                    if (coin.optString("symbol").equals(symbol, ignoreCase = true)) {
                        return coin.optString("id").takeIf { it.isNotBlank() }
                    }
                }
                coins.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "CoinGecko search failed for $symbol", e)
            null
        }
    }

    private fun fetchStockQuote(symbol: String): LiveQuote? {
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/${
            URLEncoder.encode(symbol, "UTF-8")
        }?range=5d&interval=1d"
        return try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/json")
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) FolioLedger/1.0")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "Yahoo Finance HTTP ${response.code} for $symbol")
                    return null
                }
                val body = response.body?.string() ?: return null
                val resultObj = JSONObject(body)
                    .optJSONObject("chart")
                    ?.optJSONArray("result")
                    ?.optJSONObject(0) ?: return null
                val meta = resultObj.optJSONObject("meta") ?: return null
                val price = meta.optDouble("regularMarketPrice", Double.NaN)
                if (price.isNaN() || price <= 0.0) return null

                val prevClose = meta.optDouble("previousClose", meta.optDouble("chartPreviousClose", price))
                val changePct = if (!prevClose.isNaN() && prevClose > 0.0) {
                    ((price - prevClose) / prevClose) * 100.0
                } else {
                    0.0
                }

                val sparkline = mutableListOf<Double>()
                val closes = resultObj.optJSONObject("indicators")
                    ?.optJSONArray("quote")
                    ?.optJSONObject(0)
                    ?.optJSONArray("close")
                if (closes != null) {
                    for (i in 0 until closes.length()) {
                        val v = closes.optDouble(i, Double.NaN)
                        if (!v.isNaN() && v > 0.0) sparkline.add(v)
                    }
                }
                sparkline.add(price)

                LiveQuote(
                    symbol = symbol,
                    price = price,
                    change24hPct = changePct,
                    sparkline = sparkline,
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Yahoo Finance quote fetch failed for $symbol", e)
            null
        }
    }

    companion object {
        val KNOWN_COINGECKO_IDS = mapOf(
            "BTC" to "bitcoin",
            "ETH" to "ethereum",
            "SOL" to "solana",
            "BNB" to "binancecoin",
            "XRP" to "ripple",
            "ADA" to "cardano",
            "DOGE" to "dogecoin",
            "AVAX" to "avalanche-2",
            "DOT" to "polkadot",
            "LINK" to "chainlink",
            "MATIC" to "polygon-ecosystem-token",
            "POL" to "polygon-ecosystem-token",
            "LTC" to "litecoin",
            "UNI" to "uniswap",
            "ATOM" to "cosmos",
            "NEAR" to "near",
            "SUI" to "sui",
            "ARB" to "arbitrum",
            "OP" to "optimism",
            "SHIB" to "shiba-inu",
            "USDC" to "usd-coin",
            "USDT" to "tether",
            "BCH" to "bitcoin-cash",
            "XLM" to "stellar",
        )

        val POPULAR_TICKERS = listOf(
            Triple("AAPL", "Apple Inc.", AssetType.STOCK),
            Triple("MSFT", "Microsoft Corp.", AssetType.STOCK),
            Triple("NVDA", "NVIDIA Corp.", AssetType.STOCK),
            Triple("GOOGL", "Alphabet Inc.", AssetType.STOCK),
            Triple("AMZN", "Amazon.com Inc.", AssetType.STOCK),
            Triple("VOO", "Vanguard S&P 500 ETF", AssetType.ETF),
            Triple("SPY", "SPDR S&P 500 ETF", AssetType.ETF),
            Triple("QQQ", "Invesco QQQ Trust", AssetType.ETF),
            Triple("BTC", "Bitcoin", AssetType.CRYPTO),
            Triple("ETH", "Ethereum", AssetType.CRYPTO),
            Triple("SOL", "Solana", AssetType.CRYPTO),
        )
    }
}
