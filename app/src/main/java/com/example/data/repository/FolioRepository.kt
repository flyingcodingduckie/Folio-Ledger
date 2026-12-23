package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.core.OperationType
import com.example.core.handleFirestoreError
import com.example.data.model.AssetType
import com.example.data.model.CategoryBudget
import com.example.data.model.DebtDirection
import com.example.data.model.DebtRecord
import com.example.data.model.DebtStatus
import com.example.data.model.EntrySource
import com.example.data.model.EntryType
import com.example.data.model.LedgerCategory
import com.example.data.model.LedgerTransaction
import com.example.data.model.PortfolioHolding
import com.example.data.model.UserPreferences
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Locale

class FolioRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth,
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before accessing Firestore.")
    }

    private fun <T> observeUserCollection(
        userId: String,
        collectionName: String,
        mapper: (DocumentSnapshot) -> T?,
    ): Flow<List<T>> = flow {
        val path = "users/$userId/$collectionName"
        emitAll(
            db.collection("users").document(userId).collection(collectionName)
                .snapshots()
                .map { snapshot -> snapshot.documents.mapNotNull(mapper) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observePreferences(userId: String): Flow<UserPreferences?> = flow {
        val path = "users/$userId/settings/preferences"
        emitAll(
            db.collection("users").document(userId).collection("settings").document("preferences")
                .snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            UserPreferences::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == userId) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeTransactions(userId: String): Flow<List<LedgerTransaction>> =
        observeUserCollection(userId, "transactions") { doc ->
            doc.toObject(
                LedgerTransaction::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        }.map { list -> list.sortedByDescending { it.dateEpochMs } }

    fun observeDebts(userId: String): Flow<List<DebtRecord>> =
        observeUserCollection(userId, "debts") { doc ->
            doc.toObject(
                DebtRecord::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        }.map { list ->
            list.sortedWith(
                compareBy<DebtRecord> { it.parsedStatus == DebtStatus.SETTLED }
                    .thenBy { it.dueDateEpochMs ?: Long.MAX_VALUE }
                    .thenByDescending { it.totalAmount - it.paidAmount }
            )
        }

    fun observeBudgets(userId: String): Flow<List<CategoryBudget>> =
        observeUserCollection(userId, "budgets") { doc ->
            doc.toObject(
                CategoryBudget::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        }.map { list -> list.sortedBy { it.parsedCategory.label } }

    fun observeHoldings(userId: String): Flow<List<PortfolioHolding>> =
        observeUserCollection(userId, "holdings") { doc ->
            doc.toObject(
                PortfolioHolding::class.java,
                DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
            )
        }.map { list -> list.sortedBy { it.symbol } }

    suspend fun savePreferences(
        currency: String = "USD",
        monthlyIncome: Double,
        fixedMonthlyBills: Double,
        savingsGoal: Double,
        darkTheme: Boolean,
        exists: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val path = "users/$uid/settings/preferences"
        return try {
            require(uid == requireUserId())
            val safeCurrency = currency.trim().uppercase(Locale.US).take(8).ifBlank { "USD" }
            val safeIncome = monthlyIncome.coerceIn(0.0, 10_000_000.0)
            val safeBills = fixedMonthlyBills.coerceIn(0.0, 10_000_000.0)
            val safeGoal = savingsGoal.coerceIn(0.0, 100_000_000.0)
            val docRef = db.collection("users").document(uid)
                .collection("settings").document("preferences")

            if (exists) {
                docRef.update(
                    mapOf(
                        "currency" to safeCurrency,
                        "monthlyIncome" to safeIncome,
                        "fixedMonthlyBills" to safeBills,
                        "savingsGoal" to safeGoal,
                        "darkTheme" to darkTheme,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "currency" to safeCurrency,
                        "monthlyIncome" to safeIncome,
                        "fixedMonthlyBills" to safeBills,
                        "savingsGoal" to safeGoal,
                        "darkTheme" to darkTheme,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (exists) OperationType.UPDATE else OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun addTransaction(
        merchant: String,
        amount: Double,
        entryType: EntryType,
        category: LedgerCategory,
        dateEpochMs: Long,
        source: EntrySource,
        note: String? = null,
        taxAmount: Double? = null,
        lineItems: List<String> = emptyList(),
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        var docPath = "users/$uid/transactions"
        return try {
            require(merchant.isNotBlank()) { "Merchant name is required." }
            require(amount >= 0.01 && amount <= 10_000_000.0) { "Amount must be between 0.01 and 10,000,000." }
            val docRef = db.collection("users").document(uid).collection("transactions").document()
            docPath = docRef.path
            val safeItems = lineItems.map { it.trim().take(120) }.filter { it.isNotBlank() }.take(30)
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "merchant" to merchant.trim().take(120),
                "amount" to amount,
                "entryType" to entryType.name,
                "category" to category.name,
                "dateEpochMs" to dateEpochMs.coerceIn(0L, 4_102_444_800_000L),
                "source" to source.name,
                "note" to note?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                "taxAmount" to taxAmount?.takeIf { it >= 0.0 && it <= 1_000_000.0 },
                "lineItems" to safeItems.takeIf { it.isNotEmpty() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateTransaction(
        transactionId: String,
        merchant: String,
        amount: Double,
        entryType: EntryType,
        category: LedgerCategory,
        dateEpochMs: Long,
        source: EntrySource,
        note: String? = null,
        taxAmount: Double? = null,
        lineItems: List<String> = emptyList(),
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/transactions/$transactionId"
        return try {
            require(transactionId.isNotBlank()) { "Transaction ID missing." }
            require(merchant.isNotBlank()) { "Merchant name is required." }
            require(amount >= 0.01 && amount <= 10_000_000.0) { "Amount must be between 0.01 and 10,000,000." }
            val safeItems = lineItems.map { it.trim().take(120) }.filter { it.isNotBlank() }.take(30)
            val updates = mutableMapOf<String, Any?>(
                "merchant" to merchant.trim().take(120),
                "amount" to amount,
                "entryType" to entryType.name,
                "category" to category.name,
                "dateEpochMs" to dateEpochMs.coerceIn(0L, 4_102_444_800_000L),
                "source" to source.name,
                "note" to (note?.trim()?.take(500) ?: ""),
                "taxAmount" to (taxAmount?.coerceIn(0.0, 1_000_000.0)),
                "lineItems" to safeItems,
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>
            db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteTransaction(transactionId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/transactions/$transactionId"
        return try {
            require(transactionId.isNotBlank())
            db.collection("users").document(uid)
                .collection("transactions").document(transactionId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addDebt(
        personName: String,
        direction: DebtDirection,
        totalAmount: Double,
        paidAmount: Double = 0.0,
        note: String? = null,
        dueDateEpochMs: Long? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        var docPath = "users/$uid/debts"
        return try {
            require(personName.isNotBlank()) { "Person name is required." }
            require(totalAmount >= 0.01 && totalAmount <= 10_000_000.0) { "Amount must be greater than zero." }
            val safePaid = paidAmount.coerceIn(0.0, totalAmount)
            val status = if (safePaid >= totalAmount - 0.004) DebtStatus.SETTLED else DebtStatus.OPEN
            val docRef = db.collection("users").document(uid).collection("debts").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "personName" to personName.trim().take(100),
                "direction" to direction.name,
                "totalAmount" to totalAmount,
                "paidAmount" to safePaid,
                "status" to status.name,
                "note" to note?.trim()?.take(500)?.takeIf { it.isNotBlank() },
                "dueDateEpochMs" to dueDateEpochMs?.coerceIn(0L, 4_102_444_800_000L),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun recordDebtPayment(
        debt: DebtRecord,
        paymentAmount: Double,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/debts/${debt.id}"
        return try {
            require(debt.id.isNotBlank())
            require(debt.parsedStatus == DebtStatus.OPEN) { "This debt is already settled." }
            require(paymentAmount > 0.0) { "Payment must be greater than zero." }
            val newPaid = (debt.paidAmount + paymentAmount).coerceAtMost(debt.totalAmount)
            val newStatus = if (newPaid >= debt.totalAmount - 0.004) DebtStatus.SETTLED else DebtStatus.OPEN
            db.collection("users").document(uid)
                .collection("debts").document(debt.id)
                .update(
                    mapOf(
                        "paidAmount" to newPaid,
                        "status" to newStatus.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun settleDebt(debt: DebtRecord): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/debts/${debt.id}"
        return try {
            require(debt.id.isNotBlank())
            require(debt.parsedStatus == DebtStatus.OPEN) { "Already settled." }
            db.collection("users").document(uid)
                .collection("debts").document(debt.id)
                .update(
                    mapOf(
                        "paidAmount" to debt.totalAmount,
                        "status" to DebtStatus.SETTLED.name,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateDebt(
        debtId: String,
        personName: String,
        direction: DebtDirection,
        totalAmount: Double,
        paidAmount: Double,
        note: String? = null,
        dueDateEpochMs: Long? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/debts/$debtId"
        return try {
            require(debtId.isNotBlank())
            require(personName.isNotBlank()) { "Person name is required." }
            require(totalAmount >= 0.01 && totalAmount <= 10_000_000.0)
            val safePaid = paidAmount.coerceIn(0.0, totalAmount)
            val status = if (safePaid >= totalAmount - 0.004) DebtStatus.SETTLED else DebtStatus.OPEN
            val updates = mutableMapOf<String, Any?>(
                "personName" to personName.trim().take(100),
                "direction" to direction.name,
                "totalAmount" to totalAmount,
                "paidAmount" to safePaid,
                "status" to status.name,
                "note" to (note?.trim()?.take(500) ?: ""),
                "dueDateEpochMs" to dueDateEpochMs?.coerceIn(0L, 4_102_444_800_000L),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>
            db.collection("users").document(uid)
                .collection("debts").document(debtId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteDebt(debtId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/debts/$debtId"
        return try {
            require(debtId.isNotBlank())
            db.collection("users").document(uid).collection("debts").document(debtId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun upsertBudget(
        category: LedgerCategory,
        monthlyLimit: Double,
        exists: Boolean,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val budgetId = category.name
        val docPath = "users/$uid/budgets/$budgetId"
        return try {
            require(monthlyLimit >= 1.0 && monthlyLimit <= 10_000_000.0) { "Monthly limit must be at least $1." }
            val docRef = db.collection("users").document(uid).collection("budgets").document(budgetId)
            if (exists) {
                docRef.update(
                    mapOf(
                        "category" to category.name,
                        "monthlyLimit" to monthlyLimit,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "category" to category.name,
                        "monthlyLimit" to monthlyLimit,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, if (exists) OperationType.UPDATE else OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteBudget(budgetId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/budgets/$budgetId"
        return try {
            require(budgetId.isNotBlank())
            db.collection("users").document(uid).collection("budgets").document(budgetId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }

    suspend fun addHolding(
        symbol: String,
        name: String,
        assetType: AssetType,
        quantity: Double,
        avgCost: Double,
        coinGeckoId: String? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        var docPath = "users/$uid/holdings"
        return try {
            val cleanSym = symbol.trim().uppercase(Locale.US).take(20)
            require(cleanSym.isNotBlank()) { "Ticker symbol is required." }
            require(quantity >= 0.00000001 && quantity <= 1_000_000_000.0) { "Quantity must be positive." }
            require(avgCost >= 0.0 && avgCost <= 100_000_000.0) { "Average cost cannot be negative." }
            val docRef = db.collection("users").document(uid).collection("holdings").document()
            docPath = docRef.path
            val payload = mutableMapOf<String, Any?>(
                "userId" to uid,
                "symbol" to cleanSym,
                "name" to name.trim().ifBlank { cleanSym }.take(100),
                "assetType" to assetType.name,
                "quantity" to quantity,
                "avgCost" to avgCost,
                "coinGeckoId" to coinGeckoId?.trim()?.lowercase(Locale.US)?.take(80)?.takeIf { it.isNotBlank() },
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>
            docRef.set(payload).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateHolding(
        holdingId: String,
        symbol: String,
        name: String,
        assetType: AssetType,
        quantity: Double,
        avgCost: Double,
        coinGeckoId: String? = null,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/holdings/$holdingId"
        return try {
            require(holdingId.isNotBlank())
            val cleanSym = symbol.trim().uppercase(Locale.US).take(20)
            require(cleanSym.isNotBlank())
            require(quantity >= 0.00000001 && quantity <= 1_000_000_000.0)
            require(avgCost >= 0.0 && avgCost <= 100_000_000.0)
            val updates = mutableMapOf<String, Any?>(
                "symbol" to cleanSym,
                "name" to name.trim().ifBlank { cleanSym }.take(100),
                "assetType" to assetType.name,
                "quantity" to quantity,
                "avgCost" to avgCost,
                "coinGeckoId" to coinGeckoId?.trim()?.lowercase(Locale.US)?.take(80)?.takeIf { it.isNotBlank() },
                "updatedAt" to FieldValue.serverTimestamp(),
            ).filterValues { it != null } as Map<String, Any>
            db.collection("users").document(uid)
                .collection("holdings").document(holdingId)
                .update(updates)
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun updateHoldingQuoteCache(
        holdingId: String,
        lastPrice: Double,
        lastChangePct: Double,
    ): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/holdings/$holdingId"
        return try {
            if (holdingId.isBlank() || lastPrice < 0.0 || lastPrice > 100_000_000.0) {
                return Result.success(Unit)
            }
            val safePct = lastChangePct.coerceIn(-100.0, 10_000.0)
            db.collection("users").document(uid)
                .collection("holdings").document(holdingId)
                .update(
                    mapOf(
                        "lastPrice" to lastPrice,
                        "lastChangePct" to safePct,
                        "updatedAt" to FieldValue.serverTimestamp(),
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, docPath)
            Result.failure(e)
        }
    }

    suspend fun deleteHolding(holdingId: String): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.failure(IllegalStateException("Not signed in"))
        val docPath = "users/$uid/holdings/$holdingId"
        return try {
            require(holdingId.isNotBlank())
            db.collection("users").document(uid).collection("holdings").document(holdingId).delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, docPath)
            Result.failure(e)
        }
    }
}
