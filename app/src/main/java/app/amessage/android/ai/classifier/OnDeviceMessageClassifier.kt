package app.amessage.android.ai.classifier

import app.amessage.android.ai.language.LanguageDetector
import app.amessage.android.ai.normalization.MultilingualTextNormalizer
import app.amessage.android.ai.spam.SuspiciousLinkAnalyzer
import app.amessage.android.core.common.PhoneUtils
import app.amessage.android.core.common.TextUtilities
import app.amessage.android.domain.models.BuiltInCategories
import app.amessage.android.domain.models.DecisionSource
import app.amessage.android.domain.models.DetectedLanguage
import app.amessage.android.domain.models.FilterDecision
import app.amessage.android.domain.models.FilterStatus
import app.amessage.android.domain.models.NotificationMode

data class ClassificationContext(
    val senderAddress: String,
    val body: String,
    val isKnownContact: Boolean,
    val isRepeatedContent: Boolean,
    val senderCorrectionBias: Float = 0f
)

/**
 * Replaceable classifier interface so an on-device ML model (e.g., TFLite/LiteRT)
 * can be swapped in later without changing callers.
 */
interface MessageClassifier {
    fun classify(context: ClassificationContext): FilterDecision
}

/**
 * Transparent local-first classifier using multilingual normalization,
 * OTP/transaction/promo/scam heuristics, and local feedback bias.
 * Never claims certainty for uncertain messages.
 */
class OnDeviceMessageClassifier : MessageClassifier {

    private val promoTerms = setOf(
        // English
        "sale", "discount", "offer", "deal", "promo", "coupon", "voucher", "cashback",
        "unsubscribe", "limited time", "free shipping", "win", "winner", "prize", "lottery",
        "bonus", "jackpot", "special offer", "shop now", "buy now", "reply stop", "off today",
        // Persian (normalized)
        "تخفیف", "جشنواره", "فروش ویژه", "لغو", "لغو11", "قرعه کشی", "جایزه", "کد تخفیف",
        "پیشنهاد ویژه", "خرید اقساطی", "رایگان", "هدیه", "ارسال رایگان", "حراج", "مشتری گرامی",
        // Arabic (normalized)
        "خصم", "عرض", "عروض", "كوبون", "قسيمه", "تخفيضات", "مجانا", "جائزه", "مسابقه",
        "الغاء الاشتراك", "لفتره محدوده", "تسوق الان",
        // Turkish (folded)
        "indirim", "kampanya", "firsat", "fırsat", "kupon", "hediye", "cekilis", "çekiliş",
        "bedava", "ucretsiz", "ücretsiz", "ozel teklif", "ret", "iptal icin", "kazandiniz",
        // Finglish
        "takhfif", "jashnvare", "jayezeh", "rayegan", "haraj", "laghv"
    )

    private val transactionTerms = setOf(
        // English
        "debited", "credited", "withdrawn", "deposited", "balance", "transaction",
        "payment", "receipt", "invoice", "purchase", "transfer", "charged", "refund",
        "statement", "salary",
        // Persian
        "برداشت", "واریز", "موجودی", "تراکنش", "پرداخت", "مانده", "حساب", "خرید",
        "انتقال", "کارت", "بانک", "شبا", "مبلغ", "ریال", "تومان",
        // Arabic
        "خصم من حسابك", "ايداع", "سحب", "رصيد", "عمليه", "حواله", "دفع", "فاتوره", "بنك", "مبلغ",
        // Turkish (folded)
        "hesap", "bakiye", "islem", "odeme", "fatura", "havale", "eft", "tutar", "kart", "banka",
        // Finglish
        "variz", "bardasht", "mojoodi", "hesab", "pardakht"
    )

    private val deliveryTerms = setOf(
        "delivered", "delivery", "package", "parcel", "shipped", "shipping", "tracking",
        "courier", "out for delivery", "مرسوله", "پست", "تحویل", "سفارش", "بسته", "ارسال شد",
        "شحنه", "توصيل", "طلب", "تتبع", "kargo", "teslim", "siparis", "gonderi"
    )

    private val travelTerms = setOf(
        "flight", "boarding", "booking", "reservation", "itinerary", "gate", "hotel",
        "پرواز", "بلیط", "رزرو", "هتل", "رحله", "حجز", "فندق", "ucus", "bilet", "rezervasyon"
    )

    private val scamTerms = setOf(
        "claim your prize", "urgent action", "account suspended", "verify immediately",
        "click here", "guaranteed return", "crypto giveaway", "double your money",
        "حساب شما مسدود", "برنده شده اید", "کلیک کنید", "ارز دیجیتال", "فوری اقدام",
        "تم ايقاف حسابك", "اربح", "اضغط هنا", "hesabiniz askiya", "hemen tikla", "kazandiniz"
    )

    override fun classify(context: ClassificationContext): FilterDecision {
        val normalized = MultilingualTextNormalizer.normalize(context.body)
        val langResult = LanguageDetector.detect(context.body)
        val foldedTurkish = MultilingualTextNormalizer.foldTurkishForMatching(normalized.normalized)
        val searchText = "${normalized.normalized} $foldedTurkish"

        val otpCode = TextUtilities.extractOtpCode(context.body)
        val urls = SuspiciousLinkAnalyzer.analyzeUrls(context.body)
        val suspiciousUrls = urls.filter { it.isSuspicious }
        val isShortCode = PhoneUtils.isShortCode(context.senderAddress)

        // 1. OTP codes are high-utility transactional messages
        if (otpCode != null && suspiciousUrls.isEmpty()) {
            return FilterDecision(
                filterStatus = FilterStatus.IMPORTANT,
                categoryId = BuiltInCategories.OTP,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.LOCAL_AI,
                reason = "Detected one-time verification code pattern (${langResult.language.name.lowercase()})",
                confidence = 0.90f,
                detectedLanguage = langResult.language,
                suggestedTags = listOf("OTP", "Security")
            )
        }

        // 2. Scam / phishing signals (never delete permanently — Quarantine only)
        val scamHits = scamTerms.count { searchText.contains(it) }
        var spamScore = 0f
        val reasons = mutableListOf<String>()

        if (scamHits > 0) {
            spamScore += 0.50f
            reasons.add("Contains urgent/suspicious wording")
        }
        if (suspiciousUrls.isNotEmpty()) {
            spamScore += 0.35f
            reasons.add(suspiciousUrls.first().warningReasons.first())
        }
        if (context.isRepeatedContent && !context.isKnownContact) {
            spamScore += 0.35f
            reasons.add("Matches repeated message content from an unknown sender")
        }

        // 3. Transaction / banking signals
        val txHits = transactionTerms.count { searchText.contains(it) }
        if (txHits >= 1 && spamScore < 0.55f) {
            val category = if (searchText.contains("bank") || searchText.contains("بانک") ||
                searchText.contains("بنك") || searchText.contains("banka") ||
                searchText.contains("کارت") || searchText.contains("موجودی") || searchText.contains("balance")
            ) BuiltInCategories.BANKING else BuiltInCategories.FINANCIAL
            return FilterDecision(
                filterStatus = FilterStatus.IMPORTANT,
                categoryId = category,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = suspiciousUrls.isNotEmpty(),
                decisionSource = DecisionSource.LOCAL_AI,
                reason = "Detected banking or transaction keywords ($txHits match(es))",
                confidence = (0.62f + txHits * 0.1f).coerceAtMost(0.92f),
                detectedLanguage = langResult.language,
                suggestedTags = listOf("Transaction")
            )
        }

        // 4. Delivery & travel signals
        val deliveryHits = deliveryTerms.count { searchText.contains(it) }
        if (deliveryHits >= 1 && suspiciousUrls.isEmpty()) {
            return FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = BuiltInCategories.DELIVERY,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.LOCAL_AI,
                reason = "Detected shipping or delivery update keywords",
                confidence = (0.58f + deliveryHits * 0.1f).coerceAtMost(0.88f),
                detectedLanguage = langResult.language,
                suggestedTags = listOf("Delivery")
            )
        }
        val travelHits = travelTerms.count { searchText.contains(it) }
        if (travelHits >= 1 && suspiciousUrls.isEmpty()) {
            return FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = BuiltInCategories.TRAVEL,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.LOCAL_AI,
                reason = "Detected travel or reservation keywords",
                confidence = (0.58f + travelHits * 0.1f).coerceAtMost(0.88f),
                detectedLanguage = langResult.language,
                suggestedTags = listOf("Travel")
            )
        }

        // 5. Promotional signals
        val promoHits = promoTerms.count { searchText.contains(it) }
        if (promoHits > 0) {
            spamScore += (promoHits * 0.22f).coerceAtMost(0.55f)
            reasons.add("Contains $promoHits promotional term(s)")
        }
        if (isShortCode && !context.isKnownContact) {
            spamScore += 0.12f
        }
        // Apply local user correction bias (negative moves away from spam, positive toward)
        spamScore = (spamScore + context.senderCorrectionBias).coerceIn(0f, 1f)

        // Known contacts are never silently quarantined solely for marketing words
        if (context.isKnownContact && scamHits == 0) {
            return FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = BuiltInCategories.PERSONAL,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.KNOWN_CONTACT,
                reason = "Sender is in your contacts",
                confidence = 0.85f,
                detectedLanguage = langResult.language
            )
        }

        return when {
            spamScore >= 0.72f -> FilterDecision(
                filterStatus = FilterStatus.QUARANTINE,
                categoryId = BuiltInCategories.UNKNOWN,
                notificationMode = NotificationMode.NEVER_NOTIFY,
                isSuspicious = true,
                decisionSource = DecisionSource.LOCAL_AI,
                reason = reasons.joinToString("; ").ifBlank { "High spam/suspicion score" },
                confidence = spamScore.coerceAtMost(0.95f),
                detectedLanguage = langResult.language,
                suggestedTags = listOf("Suspicious")
            )
            promoHits >= 2 || (promoHits >= 1 && spamScore >= 0.34f) -> FilterDecision(
                filterStatus = FilterStatus.PROMOTIONS,
                categoryId = BuiltInCategories.PROMOTIONS,
                notificationMode = NotificationMode.SILENT,
                isSuspicious = suspiciousUrls.isNotEmpty(),
                decisionSource = DecisionSource.LOCAL_AI,
                reason = reasons.joinToString("; ").ifBlank { "Promotional content detected" },
                confidence = (0.55f + promoHits * 0.1f).coerceAtMost(0.88f),
                detectedLanguage = langResult.language,
                suggestedTags = listOf("Promo")
            )
            isShortCode -> FilterDecision(
                filterStatus = FilterStatus.LOW_PRIORITY,
                categoryId = BuiltInCategories.UNKNOWN,
                notificationMode = NotificationMode.SILENT,
                isSuspicious = false,
                decisionSource = DecisionSource.LOCAL_AI,
                reason = "Unrecognized short code sender",
                confidence = 0.50f,
                detectedLanguage = langResult.language
            )
            else -> FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = BuiltInCategories.UNKNOWN,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.DEFAULT_POLICY,
                reason = "No strong rule or spam signal matched; delivered normally",
                confidence = 0.50f,
                detectedLanguage = langResult.language
            )
        }
    }
}

/**
 * Explicit boundary for optional cloud AI.
 * Strictly disabled by default and requires persisted explicit user consent.
 * No API key is bundled and no message content leaves the device without consent.
 */
object CloudAiGateway {
    data class CloudAiStatus(
        val isAvailable: Boolean,
        val isConsented: Boolean,
        val reason: String
    )

    fun status(consented: Boolean, enabled: Boolean): CloudAiStatus {
        return CloudAiStatus(
            isAvailable = false,
            isConsented = consented && enabled,
            reason = if (!consented || !enabled) {
                "Cloud AI is turned off. All processing stays on your device."
            } else {
                "No cloud AI endpoint is configured in this build. Local processing remains active."
            }
        )
    }
}
