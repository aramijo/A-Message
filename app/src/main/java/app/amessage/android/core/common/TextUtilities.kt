package app.amessage.android.core.common

import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

data class ExtractedUrl(
    val url: String,
    val host: String,
    val isSuspicious: Boolean,
    val warningReasons: List<String>
)

data class ReminderCandidate(
    val suggestedTimeMillis: Long,
    val snippet: String
)

object TextUtilities {
    private val URL_REGEX = Regex(
        """(https?://[^\s<>"'\)\]]+|www\.[^\s<>"'\)\]]+)""",
        RegexOption.IGNORE_CASE
    )

    private val OTP_KEYWORD_REGEX = Regex(
        """(otp|code|verification|verify|passcode|pin|one[- ]time|2fa|security\s*code|کد\s*تایید|کد\s*ورود|کد\s*امنیتی|کد\s*یکبار|رمز\s*پویا|رمز\s*یکبار|رمز\s*دوم|رمز\s*عبور|رمز\s*ورود|رمز\s*التحقق|كود|التحقق|doğrulama|tek\s*kullanımlık|kodunuz|şifre|onay\s*kodu)""",
        RegexOption.IGNORE_CASE
    )

    private val OTP_CONTEXTUAL_REGEX = Regex(
        """(?:code|otp|pin|passcode|کد\s*تایید|کد\s*ورود|کد\s*امنیتی|کد|كود|رمز\s*پویا|رمز\s*یکبار\s*مصرف|رمز\s*دوم|رمز|kodunuz|kod|şifre)\s*(?:is|شما|شماره|:|=|-|\s){0,12}?(\d{4,8})(?!\d)""",
        RegexOption.IGNORE_CASE
    )

    private val YEAR_PREFIX_REGEX = Regex("""(?:سال|year)\s*\d{4}""", RegexOption.IGNORE_CASE)
    private val OTP_CODE_REGEX = Regex("""(?<!\d)(\d{4,8})(?!\d)""")

    fun extractUrls(text: String): List<String> {
        return URL_REGEX.findAll(text)
            .map { match ->
                var url = match.value.trimEnd('.', ',', ';', ':', '!', '?')
                if (url.startsWith("www.", ignoreCase = true)) {
                    url = "https://$url"
                }
                url
            }
            .distinct()
            .toList()
    }

    fun extractOtpCode(text: String): String? {
        val latin = PhoneUtils.convertDigitsToLatin(text)
        if (!OTP_KEYWORD_REGEX.containsMatchIn(latin)) return null

        // First try strict contextual match (e.g., "CODE: 9363", "کد ورود: 482910")
        val contextualMatch = OTP_CONTEXTUAL_REGEX.find(latin)?.groupValues?.getOrNull(1)
        if (contextualMatch != null) {
            return contextualMatch
        }

        // Fallback: skip Persian/Gregorian years like "سال 1406" or "year 2026"
        val cleaned = YEAR_PREFIX_REGEX.replace(latin, " ")
        // If message is clearly a registration/tracking notice without verification intent, skip fallback
        val looksLikeTracking = cleaned.contains("کد پیگیری") || cleaned.contains("شماره پرونده") ||
            cleaned.contains("کد رشته") || cleaned.contains("tracking", ignoreCase = true)
        if (looksLikeTracking) return null

        return OTP_CODE_REGEX.find(cleaned)?.groupValues?.getOrNull(1)
    }

    /**
     * Heuristic extraction for explicit date/time phrases such as "tomorrow", "today HH:mm",
     * or HH:mm / DD/MM timestamps.
     */
    fun extractReminderCandidate(text: String, nowMillis: Long = System.currentTimeMillis()): ReminderCandidate? {
        val latin = PhoneUtils.convertDigitsToLatin(text).lowercase(Locale.ROOT)
        val cal = Calendar.getInstance().apply { timeInMillis = nowMillis }

        val timeMatch = Regex("""\b([01]?\d|2[0-3]):([0-5]\d)\b""").find(latin)
        val mentionsTomorrow = latin.contains("tomorrow") || latin.contains("فردا") || latin.contains("غدا") || latin.contains("yarın")
        val mentionsToday = latin.contains("today") || latin.contains("امروز") || latin.contains("اليوم") || latin.contains("bugün")

        if (!mentionsTomorrow && !mentionsToday && timeMatch == null) return null

        if (mentionsTomorrow) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            cal.set(Calendar.HOUR_OF_DAY, 9)
            cal.set(Calendar.MINUTE, 0)
        }
        if (timeMatch != null) {
            val hour = timeMatch.groupValues[1].toIntOrNull() ?: 9
            val minute = timeMatch.groupValues[2].toIntOrNull() ?: 0
            cal.set(Calendar.HOUR_OF_DAY, hour)
            cal.set(Calendar.MINUTE, minute)
            if (cal.timeInMillis <= nowMillis && !mentionsTomorrow) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
        }
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)

        if (cal.timeInMillis <= nowMillis) return null
        return ReminderCandidate(
            suggestedTimeMillis = cal.timeInMillis,
            snippet = text.take(80)
        )
    }

    /**
     * Computes SMS segment estimate (GSM-7 vs UCS-2/Unicode).
     */
    fun estimateSmsSegments(body: String): Pair<Int, Int> {
        if (body.isEmpty()) return 0 to 1
        val isUnicode = body.any { it.code > 127 && it !in GSM7_EXTENDED }
        return if (isUnicode) {
            val limit = if (body.length <= 70) 70 else 67
            val segments = ((body.length + limit - 1) / limit).coerceAtLeast(1)
            body.length to segments
        } else {
            val limit = if (body.length <= 160) 160 else 153
            val segments = ((body.length + limit - 1) / limit).coerceAtLeast(1)
            body.length to segments
        }
    }

    private val GSM7_EXTENDED = setOf('€', '^', '{', '}', '\\', '[', '~', ']', '|', '£', '¥', 'è', 'é', 'ù', 'ì', 'ò', 'Ç', 'Ø', 'ø', 'Å', 'å', 'Ä', 'Ö', 'Ñ', 'Ü', '§', 'ä', 'ö', 'ñ', 'ü', 'à')
}

object DateFormatUtils {
    fun formatConversationTime(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply { timeInMillis = timestamp }
        return when {
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) == target.get(Calendar.DAY_OF_YEAR) -> {
                DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(timestamp))
            }
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) &&
                now.get(Calendar.DAY_OF_YEAR) - target.get(Calendar.DAY_OF_YEAR) == 1 -> {
                SimpleDateFormat("EEE", locale).format(Date(timestamp))
            }
            now.get(Calendar.YEAR) == target.get(Calendar.YEAR) -> {
                SimpleDateFormat("MMM d", locale).format(Date(timestamp))
            }
            else -> {
                DateFormat.getDateInstance(DateFormat.SHORT, locale).format(Date(timestamp))
            }
        }
    }

    fun formatMessageTime(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        return DateFormat.getTimeInstance(DateFormat.SHORT, locale).format(Date(timestamp))
    }

    fun formatDayHeader(timestamp: Long, locale: Locale = Locale.getDefault()): String {
        return DateFormat.getDateInstance(DateFormat.MEDIUM, locale).format(Date(timestamp))
    }

    fun isSameDay(a: Long, b: Long): Boolean {
        val ca = Calendar.getInstance().apply { timeInMillis = a }
        val cb = Calendar.getInstance().apply { timeInMillis = b }
        return ca.get(Calendar.YEAR) == cb.get(Calendar.YEAR) &&
            ca.get(Calendar.DAY_OF_YEAR) == cb.get(Calendar.DAY_OF_YEAR)
    }
}
