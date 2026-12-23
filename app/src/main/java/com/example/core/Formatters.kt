package com.example.core

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Currency
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object Formatters {
    fun currency(amount: Double, currencyCode: String = "USD", showSign: Boolean = false): String {
        val formatter = NumberFormat.getCurrencyInstance(Locale.US).apply {
            try {
                currency = Currency.getInstance(currencyCode)
            } catch (_: Exception) {
                currency = Currency.getInstance("USD")
            }
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val formatted = formatter.format(abs(amount))
        return when {
            amount < -0.004 -> "-$formatted"
            showSign && amount > 0.004 -> "+$formatted"
            else -> formatted
        }
    }

    fun compactCurrency(amount: Double, currencyCode: String = "USD"): String {
        val sym = try {
            Currency.getInstance(currencyCode).symbol
        } catch (_: Exception) {
            "$"
        }
        val absVal = abs(amount)
        val sign = if (amount < -0.004) "-" else ""
        return when {
            absVal >= 1_000_000 -> String.format(Locale.US, "%s%s%.2fM", sign, sym, absVal / 1_000_000.0)
            absVal >= 10_000 -> String.format(Locale.US, "%s%s%.1fK", sign, sym, absVal / 1_000.0)
            else -> currency(amount, currencyCode)
        }
    }

    fun price(amount: Double): String {
        return when {
            amount == 0.0 -> "$0.00"
            abs(amount) < 0.01 -> String.format(Locale.US, "$%.6f", amount)
            abs(amount) < 1.0 -> String.format(Locale.US, "$%.4f", amount)
            else -> currency(amount)
        }
    }

    fun percent(value: Double, showSign: Boolean = true): String {
        val sign = if (showSign && value > 0.0) "+" else ""
        return String.format(Locale.US, "%s%.2f%%", sign, value)
    }

    fun quantity(value: Double): String {
        return if (value % 1.0 == 0.0) {
            String.format(Locale.US, "%.0f", value)
        } else if (abs(value) < 1.0) {
            String.format(Locale.US, "%.4f", value).trimEnd('0').trimEnd('.')
        } else {
            String.format(Locale.US, "%.3f", value).trimEnd('0').trimEnd('.')
        }
    }

    fun dateShort(epochMs: Long): String {
        val sdf = SimpleDateFormat("MMM d", Locale.US)
        return sdf.format(Date(epochMs))
    }

    fun dateFull(epochMs: Long): String {
        val sdf = SimpleDateFormat("MMM d, yyyy", Locale.US)
        return sdf.format(Date(epochMs))
    }

    fun dateGroupHeader(epochMs: Long): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = epochMs }
        return when {
            sameDay(now, target) -> "Today"
            sameDay(now.apply { add(Calendar.DAY_OF_YEAR, -1) }, target) -> "Yesterday"
            else -> SimpleDateFormat("EEE, MMM d", Locale.US).format(Date(epochMs))
        }
    }

    fun timeAgo(epochMs: Long): String {
        val deltaSec = ((System.currentTimeMillis() - epochMs) / 1000L).coerceAtLeast(0L)
        return when {
            deltaSec < 60 -> "Just now"
            deltaSec < 3600 -> "${deltaSec / 60}m ago"
            deltaSec < 86400 -> "${deltaSec / 3600}h ago"
            else -> dateShort(epochMs)
        }
    }

    fun monthLabel(epochMs: Long = System.currentTimeMillis()): String {
        return SimpleDateFormat("MMMM yyyy", Locale.US).format(Date(epochMs))
    }

    fun startOfCurrentMonthMs(): Long {
        return Calendar.getInstance().apply {
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun dayOfMonth(): Int = Calendar.getInstance().get(Calendar.DAY_OF_MONTH)

    fun daysInCurrentMonth(): Int = Calendar.getInstance().getActualMaximum(Calendar.DAY_OF_MONTH)

    fun isSameMonth(epochMs: Long, refMs: Long = System.currentTimeMillis()): Boolean {
        val a = Calendar.getInstance().apply { timeInMillis = epochMs }
        val b = Calendar.getInstance().apply { timeInMillis = refMs }
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.MONTH) == b.get(Calendar.MONTH)
    }

    private fun sameDay(a: Calendar, b: Calendar): Boolean {
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) &&
            a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR)
    }
}
