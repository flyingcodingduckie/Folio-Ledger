package com.example.ui

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.AssetType
import com.example.data.model.CategoryBudget
import com.example.data.model.DebtDirection
import com.example.data.model.DebtRecord
import com.example.data.model.EntrySource
import com.example.data.model.EntryType
import com.example.data.model.LedgerCategory
import com.example.data.model.LedgerTransaction
import com.example.data.model.LiveQuote
import com.example.data.model.PortfolioHolding
import com.example.data.model.ReceiptScanResult
import com.example.data.model.UiState
import com.example.data.model.UserPreferences
import com.example.data.repository.FolioRepository
import com.example.data.repository.MarketQuoteService
import com.example.data.repository.ReceiptOcrRepository
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.abs

private const val TAG = "FolioVM"
private const val STOP_TIMEOUT_MS = 5_000L

sealed interface ReceiptScanUiState {
    data object Idle : ReceiptScanUiState
    data class Scanning(val imageUri: Uri) : ReceiptScanUiState
    data class Ready(val result: ReceiptScanResult, val imageUri: Uri) : ReceiptScanUiState
    data class Error(val message: String, val imageUri: Uri? = null) : ReceiptScanUiState
}

sealed interface QuotesStatus {
    data object Idle : QuotesStatus
    data object Refreshing : QuotesStatus
    data class Updated(val updatedAtMs: Long, val failedSymbols: List<String>) : QuotesStatus
    data class Error(val message: String) : QuotesStatus
}

class FolioViewModel(
    private val repository: FolioRepository,
    private val ocrRepository: ReceiptOcrRepository,
    private val quoteService: MarketQuoteService,
    private val currentUserId: String,
) : ViewModel() {

    private fun <T> Flow<T>.asUiStateFlow(label: String): StateFlow<UiState<T>> =
        this.map<T, UiState<T>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Error observing $label", rootError)
                emit(UiState.Error(rootError.message ?: "Failed to load $label."))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MS),
                initialValue = UiState.Loading,
            )

    val preferencesState: StateFlow<UiState<UserPreferences?>> =
        repository.observePreferences(currentUserId).asUiStateFlow("preferences")

    val transactionsState: StateFlow<UiState<List<LedgerTransaction>>> =
        repository.observeTransactions(currentUserId).asUiStateFlow("transactions")

    val debtsState: StateFlow<UiState<List<DebtRecord>>> =
        repository.observeDebts(currentUserId).asUiStateFlow("debts")

    val budgetsState: StateFlow<UiState<List<CategoryBudget>>> =
        repository.observeBudgets(currentUserId).asUiStateFlow("budgets")

    val holdingsState: StateFlow<UiState<List<PortfolioHolding>>> =
        repository.observeHoldings(currentUserId).asUiStateFlow("holdings")

    private val _receiptScanState = MutableStateFlow<ReceiptScanUiState>(ReceiptScanUiState.Idle)
    val receiptScanState: StateFlow<ReceiptScanUiState> = _receiptScanState.asStateFlow()

    private val _liveQuotes = MutableStateFlow<Map<String, LiveQuote>>(emptyMap())
    val liveQuotes: StateFlow<Map<String, LiveQuote>> = _liveQuotes.asStateFlow()

    private val _quotesStatus = MutableStateFlow<QuotesStatus>(QuotesStatus.Idle)
    val quotesStatus: StateFlow<QuotesStatus> = _quotesStatus.asStateFlow()

    private val _snackbarMessage = MutableStateFlow<String?>(null)
    val snackbarMessage: StateFlow<String?> = _snackbarMessage.asStateFlow()

    private val _isSaving = MutableStateFlow(false)
    val isSaving: StateFlow<Boolean> = _isSaving.asStateFlow()

    private val _localDarkOverride = MutableStateFlow<Boolean?>(null)
    val localDarkOverride: StateFlow<Boolean?> = _localDarkOverride.asStateFlow()

    private var lastFetchedSymbols: Set<String> = emptySet()

    init {
        viewModelScope.launch {
            holdingsState.collect { state ->
                if (state is UiState.Success) {
                    val symbols = state.data.map { it.symbol.uppercase(Locale.US) }.toSet()
                    if (symbols.isNotEmpty() && symbols != lastFetchedSymbols) {
                        lastFetchedSymbols = symbols
                        refreshQuotes(state.data)
                    } else if (symbols.isEmpty()) {
                        lastFetchedSymbols = emptySet()
                    }
                }
            }
        }
    }

    fun clearSnackbar() {
        _snackbarMessage.value = null
    }

    fun showMessage(msg: String) {
        _snackbarMessage.value = msg
    }

    fun resetReceiptScan() {
        _receiptScanState.value = ReceiptScanUiState.Idle
    }

    fun scanReceiptImage(context: Context, imageUri: Uri) {
        viewModelScope.launch {
            _receiptScanState.value = ReceiptScanUiState.Scanning(imageUri)
            val result = ocrRepository.scanReceipt(context.applicationContext, imageUri)
            result.onSuccess { scan ->
                _receiptScanState.value = ReceiptScanUiState.Ready(scan, imageUri)
            }.onFailure { err ->
                _receiptScanState.value = ReceiptScanUiState.Error(
                    message = err.localizedMessage ?: "Failed to scan receipt.",
                    imageUri = imageUri,
                )
            }
        }
    }

    fun toggleTheme(currentPrefs: UserPreferences?, currentDark: Boolean) {
        val nextDark = !currentDark
        _localDarkOverride.value = nextDark
        viewModelScope.launch {
            val base = currentPrefs ?: UserPreferences(userId = currentUserId)
            repository.savePreferences(
                currency = base.currency,
                monthlyIncome = base.monthlyIncome,
                fixedMonthlyBills = base.fixedMonthlyBills,
                savingsGoal = base.savingsGoal,
                darkTheme = nextDark,
                exists = currentPrefs != null,
            ).onFailure {
                _snackbarMessage.value = "Could not sync theme preference."
            }
        }
    }

    fun savePreferences(
        currentPrefs: UserPreferences?,
        monthlyIncome: Double,
        fixedMonthlyBills: Double,
        savingsGoal: Double,
        currency: String = "USD",
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            val dark = _localDarkOverride.value ?: currentPrefs?.darkTheme ?: true
            repository.savePreferences(
                currency = currency,
                monthlyIncome = monthlyIncome,
                fixedMonthlyBills = fixedMonthlyBills,
                savingsGoal = savingsGoal,
                darkTheme = dark,
                exists = currentPrefs != null,
            ).onSuccess {
                _snackbarMessage.value = "Forecast baseline saved."
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save settings."
            }
            _isSaving.value = false
        }
    }

    fun addTransaction(
        merchant: String,
        amount: Double,
        entryType: EntryType,
        category: LedgerCategory,
        dateEpochMs: Long,
        source: EntrySource,
        note: String?,
        taxAmount: Double?,
        lineItems: List<String>,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.addTransaction(
                merchant = merchant,
                amount = amount,
                entryType = entryType,
                category = category,
                dateEpochMs = dateEpochMs,
                source = source,
                note = note,
                taxAmount = taxAmount,
                lineItems = lineItems,
            ).onSuccess {
                _snackbarMessage.value = if (source == EntrySource.RECEIPT_OCR) {
                    "Scanned receipt saved to ledger."
                } else {
                    "Entry added."
                }
                resetReceiptScan()
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to save entry."
            }
            _isSaving.value = false
        }
    }

    fun updateTransaction(
        transactionId: String,
        merchant: String,
        amount: Double,
        entryType: EntryType,
        category: LedgerCategory,
        dateEpochMs: Long,
        source: EntrySource,
        note: String?,
        taxAmount: Double?,
        lineItems: List<String>,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.updateTransaction(
                transactionId = transactionId,
                merchant = merchant,
                amount = amount,
                entryType = entryType,
                category = category,
                dateEpochMs = dateEpochMs,
                source = source,
                note = note,
                taxAmount = taxAmount,
                lineItems = lineItems,
            ).onSuccess {
                _snackbarMessage.value = "Entry updated."
                onDone()
            }.onFailure {
                _snackbarMessage.value = it.localizedMessage ?: "Failed to update entry."
            }
            _isSaving.value = false
        }
    }

    fun deleteTransaction(transactionId: String) {
        viewModelScope.launch {
            repository.deleteTransaction(transactionId)
                .onSuccess { _snackbarMessage.value = "Entry deleted." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Delete failed." }
        }
    }

    fun addDebt(
        personName: String,
        direction: DebtDirection,
        totalAmount: Double,
        paidAmount: Double,
        note: String?,
        dueDateEpochMs: Long?,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.addDebt(personName, direction, totalAmount, paidAmount, note, dueDateEpochMs)
                .onSuccess {
                    _snackbarMessage.value = "IOU recorded."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save IOU." }
            _isSaving.value = false
        }
    }

    fun updateDebt(
        debtId: String,
        personName: String,
        direction: DebtDirection,
        totalAmount: Double,
        paidAmount: Double,
        note: String?,
        dueDateEpochMs: Long?,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.updateDebt(debtId, personName, direction, totalAmount, paidAmount, note, dueDateEpochMs)
                .onSuccess {
                    _snackbarMessage.value = "IOU updated."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update IOU." }
            _isSaving.value = false
        }
    }

    fun recordDebtPayment(debt: DebtRecord, amount: Double, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.recordDebtPayment(debt, amount)
                .onSuccess {
                    val settled = (debt.paidAmount + amount) >= debt.totalAmount - 0.004
                    _snackbarMessage.value = if (settled) {
                        "${debt.personName} marked as settled!"
                    } else {
                        "Payment logged."
                    }
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to log payment." }
            _isSaving.value = false
        }
    }

    fun settleDebt(debt: DebtRecord) {
        viewModelScope.launch {
            repository.settleDebt(debt)
                .onSuccess { _snackbarMessage.value = "${debt.personName} settled in full." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to settle IOU." }
        }
    }

    fun deleteDebt(debtId: String) {
        viewModelScope.launch {
            repository.deleteDebt(debtId)
                .onSuccess { _snackbarMessage.value = "IOU removed." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to remove IOU." }
        }
    }

    fun upsertBudget(category: LedgerCategory, monthlyLimit: Double, exists: Boolean, onDone: () -> Unit = {}) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.upsertBudget(category, monthlyLimit, exists)
                .onSuccess {
                    _snackbarMessage.value = "${category.label} budget saved."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save budget." }
            _isSaving.value = false
        }
    }

    fun deleteBudget(budgetId: String) {
        viewModelScope.launch {
            repository.deleteBudget(budgetId)
                .onSuccess { _snackbarMessage.value = "Budget removed." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to remove budget." }
        }
    }

    fun addHolding(
        symbol: String,
        name: String,
        assetType: AssetType,
        quantity: Double,
        avgCost: Double,
        coinGeckoId: String? = null,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.addHolding(symbol, name, assetType, quantity, avgCost, coinGeckoId)
                .onSuccess {
                    _snackbarMessage.value = "${symbol.uppercase(Locale.US)} added to watchlist."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to save asset." }
            _isSaving.value = false
        }
    }

    fun updateHolding(
        holdingId: String,
        symbol: String,
        name: String,
        assetType: AssetType,
        quantity: Double,
        avgCost: Double,
        coinGeckoId: String? = null,
        onDone: () -> Unit = {},
    ) {
        viewModelScope.launch {
            _isSaving.value = true
            repository.updateHolding(holdingId, symbol, name, assetType, quantity, avgCost, coinGeckoId)
                .onSuccess {
                    _snackbarMessage.value = "${symbol.uppercase(Locale.US)} updated."
                    onDone()
                }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to update asset." }
            _isSaving.value = false
        }
    }

    fun deleteHolding(holdingId: String) {
        viewModelScope.launch {
            repository.deleteHolding(holdingId)
                .onSuccess { _snackbarMessage.value = "Asset removed." }
                .onFailure { _snackbarMessage.value = it.localizedMessage ?: "Failed to remove asset." }
        }
    }

    fun refreshQuotes(holdingsOverride: List<PortfolioHolding>? = null) {
        val holdings = holdingsOverride
            ?: (holdingsState.value as? UiState.Success)?.data
            ?: return
        if (holdings.isEmpty()) {
            _quotesStatus.value = QuotesStatus.Idle
            return
        }
        viewModelScope.launch {
            _quotesStatus.value = QuotesStatus.Refreshing
            try {
                val res = quoteService.fetchQuotes(holdings)
                if (res.quotes.isNotEmpty()) {
                    _liveQuotes.value = _liveQuotes.value + res.quotes
                    // Persist changed quote caches back to Firestore for instant next launch
                    holdings.forEach { h ->
                        val q = res.quotes[h.symbol.uppercase(Locale.US)] ?: return@forEach
                        val prevPrice = h.lastPrice ?: 0.0
                        val changed = prevPrice <= 0.0 || abs(q.price - prevPrice) / prevPrice > 0.0005
                        if (changed && h.id.isNotBlank()) {
                            launch {
                                repository.updateHoldingQuoteCache(h.id, q.price, q.change24hPct)
                            }
                        }
                    }
                }
                _quotesStatus.value = QuotesStatus.Updated(
                    updatedAtMs = System.currentTimeMillis(),
                    failedSymbols = res.failedSymbols,
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Quote refresh failed", e)
                _quotesStatus.value = QuotesStatus.Error(
                    e.localizedMessage ?: "Unable to reach market quote feeds."
                )
            }
        }
    }
}
