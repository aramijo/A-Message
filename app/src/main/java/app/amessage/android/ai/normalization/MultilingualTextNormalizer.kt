package app.amessage.android.ai.normalization

import java.text.Normalizer
import java.util.Locale

data class NormalizedTextResult(
    val original: String,
    val normalized: String,
    val latinDigits: String,
    val tokens: List<String>,
    val hasPersianChars: Boolean,
    val hasArabicChars: Boolean,
    val hasTurkishChars: Boolean,
    val hasLatinChars: Boolean
)

/**
 * Multilingual text normalizer handling:
 * - Unicode NFKC normalization
 * - Persian Yeh (ی/ي/ى/ئ) and Kaf (ک/ك) unification
 * - Arabic Alef variants (أ/إ/آ/ٱ -> ا), Teh Marbuta (ة -> ه), Waw Hamza, and diacritics/tashkeel removal
 * - Persian ZWNJ (half-space U+200C) normalization
 * - Persian (۰-۹) and Arabic-Indic (٠-٩) numerals to Latin digits (0-9)
 * - Turkish dotted/dotless I (İ -> i, I -> ı in Turkish context, plus lowercase folded matching)
 * - Tatweel (ـ) and invisible bidi control stripping
 */
object MultilingualTextNormalizer {
    private val ARABIC_DIACRITICS = Regex("[\\u0610-\\u061A\\u064B-\\u065F\\u0670\\u06D6-\\u06ED\\u0640]")
    private val INVISIBLE_CONTROLS = Regex("[\\u200B\\u200D\\u200E\\u200F\\u202A-\\u202E\\u2066-\\u2069\\uFEFF]")
    private val ZWNJ = '\u200C'
    private val WHITESPACE_RE = Regex("\\s+")
    private val TOKEN_SPLIT_RE = Regex("[^\\p{L}\\p{N}]+")

    private val TURKISH_LOCALE = Locale.forLanguageTag("tr-TR")
    private val TURKISH_SPECIFIC_CHARS = setOf('ğ', 'Ğ', 'ş', 'Ş', 'ı', 'İ', 'ç', 'Ç', 'ö', 'Ö', 'ü', 'Ü')
    private val PERSIAN_SPECIFIC_CHARS = setOf('پ', 'چ', 'ژ', 'گ', 'ک', 'ی')
    private val ARABIC_SPECIFIC_CHARS = setOf('ة', 'ث', 'ذ', 'ظ', 'ض', 'ص', 'ط', 'ق', 'ع', 'غ', 'أ', 'إ', 'آ', 'ؤ', 'ئ', 'ى', 'ك', 'ي')

    fun normalize(input: String, assumeTurkish: Boolean = false): NormalizedTextResult {
        val nfkc = Normalizer.normalize(input, Normalizer.Form.NFKC)
        val hasPersian = nfkc.any { it in PERSIAN_SPECIFIC_CHARS }
        val hasArabic = nfkc.any { it in ARABIC_SPECIFIC_CHARS }
        val hasTurkish = nfkc.any { it in TURKISH_SPECIFIC_CHARS }
        val hasLatin = nfkc.any { it in 'a'..'z' || it in 'A'..'Z' }

        val withoutControls = nfkc
            .replace(INVISIBLE_CONTROLS, "")
            .replace(ARABIC_DIACRITICS, "")
            .replace(ZWNJ, ' ')

        val lowered = if (assumeTurkish || hasTurkish) {
            normalizeTurkishLower(withoutControls)
        } else {
            withoutControls.lowercase(Locale.ROOT)
        }

        val unifiedChars = StringBuilder(lowered.length)
        for (ch in lowered) {
            when (ch) {
                // Persian & Arabic Yeh variants
                'ي', 'ى', 'ئ', 'ے' -> unifiedChars.append('ی')
                // Persian & Arabic Kaf variants
                'ك', 'ڪ' -> unifiedChars.append('ک')
                // Alef variants
                'أ', 'إ', 'آ', 'ٱ' -> unifiedChars.append('ا')
                // Waw hamza
                'ؤ' -> unifiedChars.append('و')
                // Teh Marbuta -> Heh for search/match folding
                'ة', 'ۀ' -> unifiedChars.append('ه')
                // Persian digits -> Latin
                in '۰'..'۹' -> unifiedChars.append(('0' + (ch - '۰')))
                // Arabic-Indic digits -> Latin
                in '٠'..'٩' -> unifiedChars.append(('0' + (ch - '٠')))
                else -> unifiedChars.append(ch)
            }
        }

        val collapsed = unifiedChars.toString()
            .replace(WHITESPACE_RE, " ")
            .trim()

        val latinDigitsOnly = convertDigitsOnly(nfkc)
        val tokens = collapsed.split(TOKEN_SPLIT_RE).filter { it.isNotBlank() }

        return NormalizedTextResult(
            original = input,
            normalized = collapsed,
            latinDigits = latinDigitsOnly,
            tokens = tokens,
            hasPersianChars = hasPersian,
            hasArabicChars = hasArabic,
            hasTurkishChars = hasTurkish,
            hasLatinChars = hasLatin
        )
    }

    /**
     * Normalizes Turkish dotted/dotless I safely (e.g., İ -> i, I -> ı in Turkish context).
     */
    fun normalizeTurkishLower(input: String): String {
        return input.lowercase(TURKISH_LOCALE)
            .replace("i\u0307", "i")
    }

    /**
     * Folds Turkish diacritics to ASCII equivalents for forgiving keyword/spam matching
     * (e.g., "doğrulama" -> "dogrulama", "şifre" -> "sifre", "ı" -> "i").
     */
    fun foldTurkishForMatching(input: String): String {
        return normalizeTurkishLower(input)
            .replace('ı', 'i')
            .replace('ğ', 'g')
            .replace('ş', 's')
            .replace('ç', 'c')
            .replace('ö', 'o')
            .replace('ü', 'u')
    }

    fun convertDigitsOnly(input: String): String {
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
}
