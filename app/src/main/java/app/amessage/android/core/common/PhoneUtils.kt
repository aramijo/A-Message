package app.amessage.android.core.common

import java.util.Locale

object PhoneUtils {
    private val NON_DIAL_CHARS = Regex("[^0-9+]")
    private val LEADING_PLUS_RE = Regex("^\\+")

    /**
     * Normalizes a phone number for comparison and grouping without losing short codes
     * or alphanumeric sender IDs (e.g., banking/OTP senders).
     */
    fun normalizeAddress(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val hasLetter = trimmed.any { it.isLetter() }
        if (hasLetter) {
            return trimmed.uppercase(Locale.ROOT).replace(Regex("\\s+"), " ")
        }
        val cleaned = convertDigitsToLatin(trimmed).replace(NON_DIAL_CHARS, "")
        return if (cleaned.startsWith("+")) {
            "+" + cleaned.drop(1).replace("+", "")
        } else {
            cleaned.replace("+", "")
        }
    }

    /**
     * Compares two addresses conservatively so distinct short codes or suffixes are not
     * erroneously merged. Uses exact match or normalized trailing 10 digits only for full numbers.
     */
    fun addressesMatch(a: String, b: String): Boolean {
        val na = normalizeAddress(a)
        val nb = normalizeAddress(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        val da = na.replace(LEADING_PLUS_RE, "")
        val db = nb.replace(LEADING_PLUS_RE, "")
        if (da.all { it.isDigit() } && db.all { it.isDigit() } && da.length >= 10 && db.length >= 10) {
            return da.takeLast(10) == db.takeLast(10)
        }
        return false
    }

    fun isPhoneNumberLike(raw: String): Boolean {
        val normalized = normalizeAddress(raw)
        if (normalized.isEmpty()) return false
        val digits = normalized.replace("+", "")
        return digits.length in 3..18 && digits.all { it.isDigit() }
    }

    fun isShortCode(raw: String): Boolean {
        val normalized = normalizeAddress(raw).replace("+", "")
        return normalized.length in 3..8 && normalized.all { it.isDigit() }
    }

    fun convertDigitsToLatin(input: String): String {
        val sb = StringBuilder(input.length)
        for (ch in input) {
            when (ch) {
                in '۰'..'۹' -> sb.append(('0' + (ch - '۰')))
                in '٠'..'٩' -> sb.append(('0' + (ch - '٠')))
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun initialsFor(nameOrAddress: String): String {
        val cleaned = nameOrAddress.trim()
        if (cleaned.isEmpty()) return "?"
        if (cleaned.all { it.isDigit() || it == '+' || it == ' ' || it == '-' }) {
            val digits = cleaned.filter { it.isDigit() }
            return if (digits.isNotEmpty()) digits.takeLast(1) else "#"
        }
        val parts = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts[0].first().uppercaseChar()}${parts[1].first().uppercaseChar()}"
            else -> parts[0].take(2).uppercase(Locale.getDefault())
        }
    }

    /** Masks middle digits for privacy-safe logs or debug views. */
    fun redactForLog(raw: String): String {
        if (raw.length <= 4) return "****"
        return "${raw.take(2)}***${raw.takeLast(2)}"
    }
}
