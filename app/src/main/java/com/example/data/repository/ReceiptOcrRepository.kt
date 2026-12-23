package com.example.data.repository

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.util.Log
import com.example.data.model.EntryType
import com.example.data.model.LedgerCategory
import com.example.data.model.ReceiptScanResult
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.max

private const val TAG = "ReceiptOcrRepo"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_SERVER_ERROR_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded",
)

class ReceiptOcrRepository {
    private val receiptSchema = Schema.obj(
        properties = mapOf(
            "merchant" to Schema.string(description = "Store, restaurant, vendor, or payer name"),
            "totalAmount" to Schema.double(description = "Grand total amount as a positive decimal number"),
            "dateIso" to Schema.string(description = "Receipt date in YYYY-MM-DD format if visible, else empty string"),
            "entryType" to Schema.enumeration(
                values = listOf("EXPENSE", "INCOME"),
                description = "EXPENSE for purchases/bills, INCOME for paystubs/refunds/deposits"
            ),
            "category" to Schema.enumeration(
                values = LedgerCategory.entries.map { it.name },
                description = "Best matching expense or income category"
            ),
            "taxAmount" to Schema.double(description = "Tax amount if listed on receipt, else 0", nullable = true),
            "lineItems" to Schema.array(
                items = Schema.string(),
                description = "Up to 12 concise line items formatted like 'Item name - \$price'"
            ),
            "note" to Schema.string(description = "Brief summary or payment method note", nullable = true),
        ),
        optionalProperties = listOf("taxAmount", "note", "dateIso"),
    )

    private fun buildConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = receiptSchema
        maxOutputTokens = 4096
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-4-hydrogen",
            generationConfig = buildConfig(ThinkingLevel.LOW),
        )
    }

    private val fallbackModel by lazy {
        Firebase.ai.generativeModel(
            modelName = "gemini-3.5-flash-lite",
            generationConfig = buildConfig(ThinkingLevel.MINIMAL),
        )
    }

    private fun isTransientAiFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val message = e.message.orEmpty().lowercase(Locale.US)
            if ("app check" in message || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(message) ||
                TRANSIENT_SERVER_ERROR_PHRASES.any { phrase -> phrase in message }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        block: suspend (GenerativeModel) -> T,
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primaryModel) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary OCR model timed out; falling back to gemini-3.5-flash-lite", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientAiFailure(e)) throw e
            Log.w(TAG, "Primary OCR model hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallbackModel) }
    }

    suspend fun scanReceipt(context: Context, imageUri: Uri): Result<ReceiptScanResult> {
        return try {
            val bitmap = withContext(Dispatchers.IO) { decodeScaledBitmap(context, imageUri, 1440) }
                ?: return Result.failure(IllegalArgumentException("Could not load selected image."))

            val prompt = content {
                image(bitmap)
                text(
                    "Perform accurate OCR on this receipt or financial document. " +
                        "Extract the merchant/vendor name, grand total amount, date (YYYY-MM-DD), " +
                        "tax amount if present, whether it is an EXPENSE or INCOME, the best matching " +
                        "category, and concise line items. If a total is not clearly visible, use the " +
                        "largest clear subtotal or amount due. Return strictly structured JSON."
                )
            }

            val jsonString = runWithFallback { model ->
                val buffer = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        buffer.append(delta)
                    }
                }
                buffer.toString()
            }

            if (jsonString.isBlank()) {
                return Result.failure(IllegalStateException("AI returned an empty response for this image."))
            }

            val parsed = parseReceiptJson(jsonString)
            Result.success(parsed)
        } catch (e: TimeoutCancellationException) {
            Log.e(TAG, "Receipt OCR timed out after failover", e)
            Result.failure(IllegalStateException("Receipt scan timed out. Please try again with a clearer photo."))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Receipt OCR failed", e)
            Result.failure(e)
        }
    }

    private fun parseReceiptJson(jsonString: String): ReceiptScanResult {
        val json = JSONObject(jsonString)
        val merchant = json.optString("merchant").trim().ifBlank { "Scanned Receipt" }.take(120)
        val total = json.optDouble("totalAmount", 0.0).let {
            if (it.isNaN() || it <= 0.0) 0.0 else it
        }
        val dateIso = json.optString("dateIso").trim()
        val parsedDateMs = parseIsoDate(dateIso) ?: System.currentTimeMillis()
        val entryType = EntryType.fromRaw(json.optString("entryType"))
        val category = LedgerCategory.fromRaw(json.optString("category"))
        val taxAmount = if (json.has("taxAmount") && !json.isNull("taxAmount")) {
            json.optDouble("taxAmount", Double.NaN).takeIf { !it.isNaN() && it > 0.0 }
        } else null
        val note = if (json.has("note") && !json.isNull("note")) {
            json.optString("note").trim().take(500).takeIf { it.isNotBlank() }
        } else null
        val lineItems = mutableListOf<String>()
        val itemsArr = json.optJSONArray("lineItems")
        if (itemsArr != null) {
            for (i in 0 until itemsArr.length().coerceAtMost(30)) {
                val item = itemsArr.optString(i).trim().take(120)
                if (item.isNotBlank()) lineItems.add(item)
            }
        }
        return ReceiptScanResult(
            merchant = merchant,
            totalAmount = total,
            dateEpochMs = parsedDateMs,
            category = category,
            entryType = entryType,
            taxAmount = taxAmount,
            lineItems = lineItems,
            note = note,
        )
    }

    private fun parseIsoDate(raw: String): Long? {
        if (raw.isBlank()) return null
        return try {
            val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply { isLenient = false }
            sdf.parse(raw)?.time
        } catch (_: Exception) {
            null
        }
    }

    private fun decodeScaledBitmap(context: Context, uri: Uri, maxDim: Int): Bitmap? {
        val rawBitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val w = info.size.width
                val h = info.size.height
                val largest = max(w, h)
                if (largest > maxDim) {
                    val scale = maxDim.toFloat() / largest.toFloat()
                    decoder.setTargetSize((w * scale).toInt().coerceAtLeast(1), (h * scale).toInt().coerceAtLeast(1))
                }
            }
        } else {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                BitmapFactory.decodeStream(stream)
            }
        } ?: return null

        val largest = max(rawBitmap.width, rawBitmap.height)
        return if (largest > maxDim) {
            val scale = maxDim.toFloat() / largest.toFloat()
            Bitmap.createScaledBitmap(
                rawBitmap,
                (rawBitmap.width * scale).toInt().coerceAtLeast(1),
                (rawBitmap.height * scale).toInt().coerceAtLeast(1),
                true
            )
        } else rawBitmap
    }
}
