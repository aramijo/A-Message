package app.amessage.android.ai.spam

import app.amessage.android.core.common.ExtractedUrl
import app.amessage.android.core.common.TextUtilities
import java.net.URI
import java.util.Locale

object SuspiciousLinkAnalyzer {
    private val SHORTENER_HOSTS = setOf(
        "bit.ly", "tinyurl.com", "t.co", "goo.gl", "ow.ly", "is.gd", "rb.gy",
        "cutt.ly", "shorturl.at", "tiny.cc", "rebrand.ly", "yun.ir", "b2n.ir"
    )

    private val SUSPICIOUS_TLDS = setOf(
        ".xyz", ".top", ".click", ".gq", ".tk", ".ml", ".cf", ".ga",
        ".buzz", ".work", ".zip", ".rest", ".monster", ".loan"
    )

    private val IP_HOST_REGEX = Regex("""^\d{1,3}(\.\d{1,3}){3}$""")

    fun analyzeUrls(text: String): List<ExtractedUrl> {
        return TextUtilities.extractUrls(text).map { rawUrl ->
            val host = extractHost(rawUrl)
            val reasons = mutableListOf<String>()

            if (rawUrl.startsWith("http://", ignoreCase = true)) {
                reasons.add("Uses unencrypted HTTP")
            }
            if (host in SHORTENER_HOSTS) {
                reasons.add("Uses a shortened link that hides the destination")
            }
            if (IP_HOST_REGEX.matches(host)) {
                reasons.add("Links directly to a numeric IP address")
            }
            if (SUSPICIOUS_TLDS.any { host.endsWith(it) }) {
                reasons.add("Uses a domain extension frequently abused for spam")
            }
            if (host.startsWith("xn--") || host.contains(".xn--")) {
                reasons.add("Contains punycode characters that may imitate another domain")
            }
            if (host.count { it == '.' } >= 4) {
                reasons.add("Contains an unusually deep subdomain chain")
            }

            ExtractedUrl(
                url = rawUrl,
                host = host,
                isSuspicious = reasons.isNotEmpty(),
                warningReasons = reasons
            )
        }
    }

    private fun extractHost(url: String): String {
        return try {
            URI(url).host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: ""
        } catch (_: Exception) {
            url.substringAfter("://")
                .substringBefore("/")
                .substringBefore("?")
                .lowercase(Locale.ROOT)
                .removePrefix("www.")
        }
    }
}

object DuplicateDetector {
    /**
     * Normalized fingerprint for detecting repeated blast/spam SMS content.
     */
    fun contentFingerprint(normalizedText: String): String {
        return normalizedText
            .replace(Regex("\\d+"), "#")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(160)
    }

    fun areNearDuplicates(aNormalized: String, bNormalized: String): Boolean {
        if (aNormalized.isBlank() || bNormalized.isBlank()) return false
        val fa = contentFingerprint(aNormalized)
        val fb = contentFingerprint(bNormalized)
        if (fa == fb) return true
        val ta = fa.split(" ").filter { it.length > 2 }.toSet()
        val tb = fb.split(" ").filter { it.length > 2 }.toSet()
        if (ta.isEmpty() || tb.isEmpty()) return false
        val overlap = ta.intersect(tb).size.toFloat() / ta.union(tb).size.toFloat()
        return overlap >= 0.85f
    }
}
