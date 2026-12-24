package app.amessage.android.ai.language

import app.amessage.android.ai.normalization.MultilingualTextNormalizer
import app.amessage.android.domain.models.DetectedLanguage

data class LanguageDetectionResult(
    val language: DetectedLanguage,
    val confidence: Float,
    val isMixedScript: Boolean
)

/**
 * Lightweight, deterministic on-device language detector covering English,
 * Persian, Turkish, Arabic, Finglish (romanized Persian), and mixed-script texts.
 */
object LanguageDetector {
    private val FINGLISH_MARKERS = setOf(
        "salam", "khobi", "khoobi", "chetori", "mersi", "mamnoon", "mamnun",
        "ramz", "vorood", "vorud", "takhfif", "kharid", "hesab", "variz",
        "pardakht", "bardasht", "pool", "ersal", "laghv", "taeed", "kod",
        "farda", "emrooz", "emruz", "bacheha", "khoone", "khune", "biya",
        "bia", "bebin", "chera", "digeh", "dige", "hast", "nist", "shod",
        "konid", "bedid", "mikhay", "mikham", "dost", "doost", "azizam"
    )

    private val PERSIAN_MARKERS = setOf(
        "است", "هست", "نیست", "می", "شود", "کنید", "شما", "برای", "این", "آن",
        "تخفیف", "لغو", "کد", "تایید", "ورود", "بانک", "حساب", "واریز", "برداشت",
        "خرید", "سفارش", "ارسال", "سلام", "خوبی", "فردا", "امروز", "رمز"
    )

    private val ARABIC_MARKERS = setOf(
        "في", "من", "على", "الى", "إلى", "هذا", "هذه", "تم", "يرجى", "الرمز",
        "التحقق", "خصم", "عرض", "حساب", "بنك", "طلب", "توصيل", "مرحبا", "شكرا",
        "الغي", "إلغاء", "رقم", "كلمة", "الدخول", "اليوم", "غدا"
    )

    private val TURKISH_MARKERS = setOf(
        "ve", "bir", "icin", "için", "ile", "bu", "sizin", "siparis", "sipariş",
        "kargo", "indirim", "kampanya", "kod", "dogrulama", "doğrulama", "sifre",
        "şifre", "giris", "giriş", "hesap", "banka", "merhaba", "tesekkur",
        "teşekkür", "iptal", "onay", "tl", "yarin", "yarın", "bugun", "bugün"
    )

    private val ENGLISH_MARKERS = setOf(
        "the", "and", "your", "for", "with", "from", "code", "verify", "otp",
        "account", "order", "delivery", "offer", "sale", "discount", "free",
        "hello", "hi", "thanks", "tomorrow", "today", "bank", "payment", "stop"
    )

    fun detect(rawText: String): LanguageDetectionResult {
        if (rawText.isBlank()) {
            return LanguageDetectionResult(DetectedLanguage.UNKNOWN, 0f, false)
        }
        val norm = MultilingualTextNormalizer.normalize(rawText)
        val tokens = norm.tokens
        val arabicScriptCount = rawText.count { ch ->
            ch in '\u0600'..'\u06FF' || ch in '\u0750'..'\u077F' || ch in '\uFB50'..'\uFDFF'
        }
        val latinCount = rawText.count { ch ->
            ch in 'a'..'z' || ch in 'A'..'Z' || ch in setOf('ğ', 'Ğ', 'ş', 'Ş', 'ı', 'İ', 'ç', 'Ç', 'ö', 'Ö', 'ü', 'Ü')
        }
        val totalLetters = (arabicScriptCount + latinCount).coerceAtLeast(1)
        val isMixed = arabicScriptCount >= 2 && latinCount >= 2 &&
            arabicScriptCount.toFloat() / totalLetters in 0.15f..0.85f

        val persianScore = tokens.count { it in PERSIAN_MARKERS } * 2 +
            if (norm.hasPersianChars) 3 else 0
        val arabicScore = tokens.count { it in ARABIC_MARKERS } * 2 +
            rawText.count { it in setOf('ة', 'ث', 'ذ', 'ظ', 'ض', 'ص', 'ط', 'أ', 'إ', 'ى', 'ك', 'ي') }
        val turkishFoldedTokens = tokens.map { MultilingualTextNormalizer.foldTurkishForMatching(it) }
        val turkishScore = turkishFoldedTokens.count { it in TURKISH_MARKERS } * 2 +
            if (norm.hasTurkishChars) 4 else 0
        val finglishScore = tokens.count { it in FINGLISH_MARKERS } * 2
        val englishScore = tokens.count { it in ENGLISH_MARKERS } * 2

        val scores = listOf(
            DetectedLanguage.PERSIAN to persianScore,
            DetectedLanguage.ARABIC to arabicScore,
            DetectedLanguage.TURKISH to turkishScore,
            DetectedLanguage.FINGLISH to finglishScore,
            DetectedLanguage.ENGLISH to englishScore
        ).sortedByDescending { it.second }

        val top = scores.first()
        val second = scores[1]

        if (isMixed && top.second > 0) {
            return LanguageDetectionResult(
                language = DetectedLanguage.MIXED,
                confidence = 0.65f,
                isMixedScript = true
            )
        }

        if (top.second == 0) {
            return when {
                arabicScriptCount > latinCount -> LanguageDetectionResult(DetectedLanguage.PERSIAN, 0.4f, isMixed)
                latinCount > 0 -> LanguageDetectionResult(DetectedLanguage.ENGLISH, 0.35f, isMixed)
                else -> LanguageDetectionResult(DetectedLanguage.UNKNOWN, 0.2f, false)
            }
        }

        val confidence = ((top.second.toFloat() / (top.second + second.second + 1).toFloat())
            .coerceIn(0.45f, 0.96f))

        return LanguageDetectionResult(
            language = top.first,
            confidence = confidence,
            isMixedScript = isMixed
        )
    }
}
