package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

enum class EntryType(val label: String) {
    EXPENSE("Expense"),
    INCOME("Income");

    companion object {
        fun fromRaw(raw: String?): EntryType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EXPENSE
    }
}

enum class EntrySource(val label: String) {
    MANUAL("Manual"),
    RECEIPT_OCR("Receipt OCR");

    companion object {
        fun fromRaw(raw: String?): EntrySource =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MANUAL
    }
}

enum class DebtDirection(val label: String, val shortLabel: String) {
    OWED_TO_ME("Owes me", "Owed to you"),
    I_OWE("I owe", "You owe");

    companion object {
        fun fromRaw(raw: String?): DebtDirection =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OWED_TO_ME
    }
}

enum class DebtStatus(val label: String) {
    OPEN("Open"),
    SETTLED("Settled");

    companion object {
        fun fromRaw(raw: String?): DebtStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OPEN
    }
}

enum class AssetType(val label: String) {
    STOCK("Stock"),
    ETF("ETF"),
    CRYPTO("Crypto");

    companion object {
        fun fromRaw(raw: String?): AssetType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: STOCK
    }
}

enum class LedgerCategory(val label: String, val isIncomeDefault: Boolean = false) {
    GROCERIES("Groceries"),
    DINING("Dining"),
    TRANSPORT("Transport"),
    HOUSING("Housing"),
    UTILITIES("Utilities"),
    SHOPPING("Shopping"),
    HEALTH("Health"),
    ENTERTAINMENT("Entertainment"),
    TRAVEL("Travel"),
    SUBSCRIPTIONS("Subscriptions"),
    SALARY("Salary", isIncomeDefault = true),
    FREELANCE("Freelance", isIncomeDefault = true),
    DIVIDENDS("Dividends", isIncomeDefault = true),
    OTHER("Other");

    companion object {
        val expenseCategories: List<LedgerCategory>
            get() = entries.filter { !it.isIncomeDefault }

        val incomeCategories: List<LedgerCategory>
            get() = entries.filter { it.isIncomeDefault || it == OTHER }

        fun fromRaw(raw: String?): LedgerCategory =
            entries.firstOrNull {
                it.name.equals(raw, ignoreCase = true) || it.label.equals(raw, ignoreCase = true)
            } ?: OTHER
    }
}

@Keep
@IgnoreExtraProperties
data class UserPreferences(
    @DocumentId val id: String = "preferences",
    val userId: String = "",
    val currency: String = "USD",
    val monthlyIncome: Double = 5500.0,
    val fixedMonthlyBills: Double = 1800.0,
    val savingsGoal: Double = 1200.0,
    val darkTheme: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
)

@Keep
@IgnoreExtraProperties
data class LedgerTransaction(
    @DocumentId val id: String = "",
    val userId: String = "",
    val merchant: String = "",
    val amount: Double = 0.0,
    val entryType: String = EntryType.EXPENSE.name,
    val category: String = LedgerCategory.OTHER.name,
    val dateEpochMs: Long = 0L,
    val source: String = EntrySource.MANUAL.name,
    val note: String? = null,
    val taxAmount: Double? = null,
    val lineItems: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedEntryType: EntryType get() = EntryType.fromRaw(entryType)
    val parsedCategory: LedgerCategory get() = LedgerCategory.fromRaw(category)
    val parsedSource: EntrySource get() = EntrySource.fromRaw(source)
}

@Keep
@IgnoreExtraProperties
data class DebtRecord(
    @DocumentId val id: String = "",
    val userId: String = "",
    val personName: String = "",
    val direction: String = DebtDirection.OWED_TO_ME.name,
    val totalAmount: Double = 0.0,
    val paidAmount: Double = 0.0,
    val status: String = DebtStatus.OPEN.name,
    val note: String? = null,
    val dueDateEpochMs: Long? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedDirection: DebtDirection get() = DebtDirection.fromRaw(direction)
    val parsedStatus: DebtStatus get() = DebtStatus.fromRaw(status)
    val remainingAmount: Double get() = (totalAmount - paidAmount).coerceAtLeast(0.0)
    val progress: Float
        get() = if (totalAmount > 0.0) (paidAmount / totalAmount).toFloat().coerceIn(0f, 1f) else 0f
}

@Keep
@IgnoreExtraProperties
data class CategoryBudget(
    @DocumentId val id: String = "",
    val userId: String = "",
    val category: String = LedgerCategory.OTHER.name,
    val monthlyLimit: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedCategory: LedgerCategory get() = LedgerCategory.fromRaw(category)
}

@Keep
@IgnoreExtraProperties
data class PortfolioHolding(
    @DocumentId val id: String = "",
    val userId: String = "",
    val symbol: String = "",
    val name: String = "",
    val assetType: String = AssetType.STOCK.name,
    val quantity: Double = 0.0,
    val avgCost: Double = 0.0,
    val coinGeckoId: String? = null,
    val lastPrice: Double? = null,
    val lastChangePct: Double? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null,
) {
    val parsedAssetType: AssetType get() = AssetType.fromRaw(assetType)
    val costBasis: Double get() = quantity * avgCost
}

data class LiveQuote(
    val symbol: String,
    val price: Double,
    val change24hPct: Double,
    val sparkline: List<Double> = emptyList(),
    val updatedAtMs: Long = System.currentTimeMillis(),
)

data class ReceiptScanResult(
    val merchant: String,
    val totalAmount: Double,
    val dateEpochMs: Long,
    val category: LedgerCategory,
    val entryType: EntryType,
    val taxAmount: Double?,
    val lineItems: List<String>,
    val note: String?,
)

data class PortfolioSummary(
    val totalValue: Double,
    val totalCostBasis: Double,
    val totalUnrealizedGain: Double,
    val totalGainPct: Double,
    val dayChangeValue: Double,
    val stocksValue: Double,
    val etfValue: Double,
    val cryptoValue: Double,
)
