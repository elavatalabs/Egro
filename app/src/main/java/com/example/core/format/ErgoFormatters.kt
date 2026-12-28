package com.example.core.format

import java.text.NumberFormat
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class AppLocale(val languageTag: String) {
    ENGLISH("en"),
    GREEK("el");

    fun toJavaLocale(): Locale = if (this == GREEK) {
        Locale.forLanguageTag("el-GR")
    } else {
        Locale.forLanguageTag("en-GB")
    }

    companion object {
        fun fromTag(tag: String?): AppLocale =
            if (tag?.lowercase()?.startsWith("el") == true) GREEK else ENGLISH
    }
}

object ErgoFormatters {
    fun formatEurCents(cents: Int, locale: AppLocale): String {
        val formatter = NumberFormat.getCurrencyInstance(locale.toJavaLocale()).apply {
            currency = java.util.Currency.getInstance("EUR")
            maximumFractionDigits = if (cents % 100 == 0) 0 else 2
            minimumFractionDigits = if (cents % 100 == 0) 0 else 2
        }
        return formatter.format(cents / 100.0)
    }

    fun formatBudgetBand(minCents: Int, maxCents: Int, locale: AppLocale): String {
        return "${formatEurCents(minCents, locale)} – ${formatEurCents(maxCents, locale)}"
    }

    /**
     * Parses Greece-friendly DD/MM/YYYY date input into strict ISO yyyy-MM-dd for the backend.
     */
    fun parseGreekDateToIso(input: String): String? {
        val trimmed = input.trim()
        if (!Regex("""^\d{2}/\d{2}/\d{4}$""").matches(trimmed)) return null
        val parser = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("Europe/Athens")
        }
        val date = try {
            parser.parse(trimmed)
        } catch (_: ParseException) {
            null
        } ?: return null

        val isoFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Europe/Athens")
        }
        return isoFormatter.format(date)
    }

    /**
     * Formats an ISO yyyy-MM-dd date string into Greece-friendly display format (e.g. 28/12/2026).
     */
    fun formatIsoDateNumeric(isoDate: String): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("Europe/Athens")
        }
        val date = try {
            parser.parse(isoDate.take(10))
        } catch (_: ParseException) {
            null
        } ?: return isoDate
        val out = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Europe/Athens")
        }
        return out.format(date)
    }

    /**
     * Formats an ISO date or timestamp into a readable localized Greece date (e.g. 28 Δεκ 2026 / 28 Dec 2026).
     */
    fun formatDisplayDate(isoDate: String, locale: AppLocale): String {
        val parser = SimpleDateFormat("yyyy-MM-dd", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("Europe/Athens")
        }
        val date = try {
            parser.parse(isoDate.take(10))
        } catch (_: ParseException) {
            null
        } ?: return isoDate
        val out = SimpleDateFormat("d MMM yyyy", locale.toJavaLocale()).apply {
            timeZone = TimeZone.getTimeZone("Europe/Athens")
        }
        return out.format(date)
    }

    fun formatDisplayTimestamp(isoTimestamp: String, locale: AppLocale): String {
        val cleaned = isoTimestamp.take(19)
        val parser = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).apply {
            isLenient = false
            timeZone = TimeZone.getTimeZone("UTC")
        }
        val date: Date = try {
            parser.parse(cleaned)
        } catch (_: ParseException) {
            return formatDisplayDate(isoTimestamp.take(10), locale)
        } ?: return isoTimestamp
        val out = SimpleDateFormat("dd/MM/yyyy, HH:mm", locale.toJavaLocale()).apply {
            timeZone = TimeZone.getTimeZone("Europe/Athens")
        }
        return out.format(date)
    }

    fun parseEurToCents(input: String): Int? {
        val normalized = input.trim().replace(",", ".").replace("€", "").trim()
        val parsed = normalized.toDoubleOrNull() ?: return null
        if (!parsed.isFinite() || parsed <= 0.0 || parsed > 50_000.0) return null
        return Math.round(parsed * 100.0).toInt()
    }

    fun defaultUpcomingGreekDate(): String {
        val tomorrowMillis = System.currentTimeMillis() + 86_400_000L * 2
        val out = SimpleDateFormat("dd/MM/yyyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("Europe/Athens")
        }
        return out.format(Date(tomorrowMillis))
    }
}
