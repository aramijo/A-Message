package app.amessage.android.core.localization

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import java.util.Locale

enum class SupportedLanguage(
    val tag: String,
    val nativeLabel: String,
    val isRtl: Boolean
) {
    ENGLISH("en", "English", false),
    PERSIAN("fa", "فارسی", true),
    TURKISH("tr", "Türkçe", false),
    ARABIC("ar", "العربية", true);

    companion object {
        fun fromTag(tag: String?): SupportedLanguage {
            if (tag.isNullOrBlank()) return ENGLISH
            return entries.firstOrNull { it.tag.equals(tag, ignoreCase = true) } ?: ENGLISH
        }
    }
}

object LocaleManager {
    fun applyLanguage(language: SupportedLanguage) {
        val locales = LocaleListCompat.forLanguageTags(language.tag)
        AppCompatDelegate.setApplicationLocales(locales)
    }

    fun currentLanguage(): SupportedLanguage {
        val locales = AppCompatDelegate.getApplicationLocales()
        val tag = if (!locales.isEmpty) locales[0]?.language else Locale.getDefault().language
        return SupportedLanguage.fromTag(tag)
    }
}

/**
 * Wraps dynamic values (phone numbers, URLs, mixed-script sender names) in Unicode
 * First-Strong Isolate (U+2068 ... U+2069) so RTL/LTR boundaries render accurately.
 */
object BidiUtils {
    private const val FSI = "\u2068"
    private const val LRI = "\u2066"
    private const val PDI = "\u2069"

    fun isolateAuto(text: String): String = "$FSI$text$PDI"

    fun isolateLtr(text: String): String = "$LRI$text$PDI"
}
