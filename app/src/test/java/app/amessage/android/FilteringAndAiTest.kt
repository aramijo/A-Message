package app.amessage.android

import app.amessage.android.ai.classifier.ClassificationContext
import app.amessage.android.ai.classifier.CloudAiGateway
import app.amessage.android.ai.classifier.OnDeviceMessageClassifier
import app.amessage.android.ai.language.LanguageDetector
import app.amessage.android.ai.normalization.MultilingualTextNormalizer
import app.amessage.android.ai.spam.DuplicateDetector
import app.amessage.android.ai.spam.SuspiciousLinkAnalyzer
import app.amessage.android.core.common.PhoneUtils
import app.amessage.android.core.common.TextUtilities
import app.amessage.android.core.notifications.NotificationPolicyEngine
import app.amessage.android.data.email.EmailOperationResult
import app.amessage.android.data.email.GmailApiProvider
import app.amessage.android.data.email.MicrosoftGraphProvider
import app.amessage.android.data.filters.RuleEngine
import app.amessage.android.data.filters.RuleEvaluationInput
import app.amessage.android.domain.models.BuiltInCategories
import app.amessage.android.domain.models.DecisionSource
import app.amessage.android.domain.models.DetectedLanguage
import app.amessage.android.domain.models.FilterDecision
import app.amessage.android.domain.models.FilterRule
import app.amessage.android.domain.models.FilterStatus
import app.amessage.android.domain.models.NotificationMode
import app.amessage.android.domain.models.NotificationProfile
import app.amessage.android.domain.models.RuleActionType
import app.amessage.android.domain.models.RuleCombineMode
import app.amessage.android.domain.models.RuleCondition
import app.amessage.android.domain.models.RuleMatchType
import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.test.runTest
import org.junit.Test

class FilteringAndAiTest {
    private val ruleEngine = RuleEngine()
    private val classifier = OnDeviceMessageClassifier()

    @Test
    fun trustedSenderOverridesSpamWordsAndBlockRules() {
        val blockRule = FilterRule(
            id = "r1",
            name = "Block promo",
            enabled = true,
            priority = 1,
            combineMode = RuleCombineMode.OR,
            conditions = listOf(RuleCondition(RuleMatchType.KEYWORD, "discount")),
            action = RuleActionType.MOVE_TO_QUARANTINE
        )
        val decision = ruleEngine.evaluate(
            RuleEvaluationInput(
                senderAddress = "+1 (555) 123-4567",
                body = "Huge discount offer! Buy now!",
                trustedAddresses = setOf("+15551234567"),
                blockedAddresses = setOf("+15551234567"),
                rules = listOf(blockRule),
                isKnownContact = false,
                isRepeatedContent = true
            )
        )
        assertThat(decision.decisionSource).isEqualTo(DecisionSource.TRUSTED_SENDER)
        assertThat(decision.filterStatus).isEqualTo(FilterStatus.NORMAL)
        assertThat(decision.notificationMode).isEqualTo(NotificationMode.ALWAYS_NOTIFY)
    }

    @Test
    fun blockedSenderMovesToQuarantineNeverDeleted() {
        val decision = ruleEngine.evaluate(
            RuleEvaluationInput(
                senderAddress = "+15559990000",
                body = "Hey are you free?",
                trustedAddresses = emptySet(),
                blockedAddresses = setOf("5559990000"),
                rules = emptyList(),
                isKnownContact = true,
                isRepeatedContent = false
            )
        )
        assertThat(decision.decisionSource).isEqualTo(DecisionSource.BLOCKED_SENDER)
        assertThat(decision.filterStatus).isEqualTo(FilterStatus.QUARANTINE)
        assertThat(decision.notificationMode).isEqualTo(NotificationMode.NEVER_NOTIFY)
    }

    @Test
    fun rulePriorityLowerNumberRunsFirst() {
        val lowPriority = FilterRule(
            id = "r_low",
            name = "Promo",
            enabled = true,
            priority = 20,
            combineMode = RuleCombineMode.OR,
            conditions = listOf(RuleCondition(RuleMatchType.KEYWORD, "invoice")),
            action = RuleActionType.MOVE_TO_PROMOTIONS
        )
        val highPriority = FilterRule(
            id = "r_high",
            name = "Work invoice",
            enabled = true,
            priority = 5,
            combineMode = RuleCombineMode.AND,
            conditions = listOf(
                RuleCondition(RuleMatchType.SENDER_PREFIX, "+90"),
                RuleCondition(RuleMatchType.KEYWORD, "invoice")
            ),
            action = RuleActionType.NOTIFY,
            targetCategoryId = BuiltInCategories.WORK
        )
        val decision = ruleEngine.evaluate(
            RuleEvaluationInput(
                senderAddress = "+905551234567",
                body = "Monthly invoice attached",
                trustedAddresses = emptySet(),
                blockedAddresses = emptySet(),
                rules = listOf(lowPriority, highPriority),
                isKnownContact = false,
                isRepeatedContent = false
            )
        )
        assertThat(decision.matchedRuleId).isEqualTo("r_high")
        assertThat(decision.filterStatus).isEqualTo(FilterStatus.IMPORTANT)
        assertThat(decision.categoryId).isEqualTo(BuiltInCategories.WORK)
    }

    @Test
    fun wildcardNumberPatternMatchesProperly() {
        val rule = FilterRule(
            id = "r_wild",
            name = "Short code",
            enabled = true,
            priority = 1,
            combineMode = RuleCombineMode.OR,
            conditions = listOf(RuleCondition(RuleMatchType.NUMBER_PATTERN, "500*")),
            action = RuleActionType.DELIVER_SILENTLY
        )
        val matched = ruleEngine.evaluate(
            RuleEvaluationInput("5001234", "Hello", emptySet(), emptySet(), listOf(rule), false, false)
        )
        val unmatched = ruleEngine.evaluate(
            RuleEvaluationInput("6001234", "Hello", emptySet(), emptySet(), listOf(rule), false, false)
        )
        assertThat(matched.matchedRuleId).isEqualTo("r_wild")
        assertThat(unmatched.matchedRuleId).isNull()
    }

    @Test
    fun regexSafetyRejectsNestedQuantifiersAndLongPatterns() {
        assertThat(ruleEngine.isRegexPatternSafe("(a+)+$")).isFalse()
        assertThat(ruleEngine.isRegexPatternSafe("([a-zA-Z]+)*")).isFalse()
        assertThat(ruleEngine.isRegexPatternSafe("a".repeat(250))).isFalse()
        assertThat(ruleEngine.isRegexPatternSafe("""\b\d{4,6}\b""")).isTrue()
        assertThat(ruleEngine.safeRegexMatch("(a+)+$", "aaaaaaaaaaaaaaaaaaaaaa!")).isFalse()
        assertThat(ruleEngine.safeRegexMatch("""order\s+#\d+""", "Your order #4821 shipped")).isTrue()
    }

    @Test
    fun persianNormalizationHandlesYehKafZwnjAndDigits() {
        val input = "كـد تأييد شما: ۴۸۹۱۲۰ — تخفيف ويژه\u200Cي امروز"
        val result = MultilingualTextNormalizer.normalize(input)
        assertThat(result.normalized).contains("کد")
        assertThat(result.normalized).contains("489120")
        assertThat(result.normalized).contains("ویژه ی")
        assertThat(result.hasArabicChars || result.hasPersianChars).isTrue()
    }

    @Test
    fun arabicNormalizationRemovesDiacriticsAndUnifiesVariants() {
        val input = "رَمْزُ التَّحَقُّقِ: ٩٨٧٦٥٤ إِلى حِسَابِك"
        val result = MultilingualTextNormalizer.normalize(input)
        assertThat(result.normalized).contains("987654")
        assertThat(result.normalized).contains("الی")
        assertThat(result.normalized).contains("حسابک")
    }

    @Test
    fun turkishNormalizationHandlesDottedAndDotlessI() {
        val lower = MultilingualTextNormalizer.normalizeTurkishLower("İSTANBUL IŞIK")
        assertThat(lower).isEqualTo("istanbul ışık")
        val folded = MultilingualTextNormalizer.foldTurkishForMatching("ŞİFRE DOĞRULAMA")
        assertThat(folded).isEqualTo("sifre dogrulama")
    }

    @Test
    fun languageDetectorCoversFourLanguagesFinglishAndMixed() {
        assertThat(LanguageDetector.detect("Your verification code is 123456").language).isEqualTo(DetectedLanguage.ENGLISH)
        assertThat(LanguageDetector.detect("سلام کد تایید شما برای ورود ۴۸۱۹۲۳ است").language).isEqualTo(DetectedLanguage.PERSIAN)
        assertThat(LanguageDetector.detect("مرحبا تم إرسال رمز التحقق إلى حسابك").language).isEqualTo(DetectedLanguage.ARABIC)
        assertThat(LanguageDetector.detect("Siparişiniz kargoya verildi, teşekkür ederiz").language).isEqualTo(DetectedLanguage.TURKISH)
        assertThat(LanguageDetector.detect("Salam khobi? Farda mibinamet mersi azizam").language).isEqualTo(DetectedLanguage.FINGLISH)
        assertThat(LanguageDetector.detect("کد OTP شما for login is 1234").isMixedScript).isTrue()
    }

    @Test
    fun otpDetectionWorksAcrossScripts() {
        assertThat(TextUtilities.extractOtpCode("Your OTP code is 482910")).isEqualTo("482910")
        assertThat(TextUtilities.extractOtpCode("کد تایید ورود شما: ۵۷۱۹۲۳")).isEqualTo("571923")
        assertThat(TextUtilities.extractOtpCode("Doğrulama kodunuz: 7741")).isEqualTo("7741")
        assertThat(TextUtilities.extractOtpCode("رمز التحقق الخاص بك ٩٠١٢٣٤")).isEqualTo("901234")
    }

    @Test
    fun classifierDetectsOtpPromoScamAndProtectsKnownContacts() {
        val otp = classifier.classify(ClassificationContext("BANK", "Your verification code is 991122", false, false))
        assertThat(otp.categoryId).isEqualTo(BuiltInCategories.OTP)
        assertThat(otp.filterStatus).isEqualTo(FilterStatus.IMPORTANT)

        val scam = classifier.classify(
            ClassificationContext("UNKNOWN", "Urgent action! Claim your prize now http://bit.ly/win123", false, true)
        )
        assertThat(scam.filterStatus).isEqualTo(FilterStatus.QUARANTINE)
        assertThat(scam.isSuspicious).isTrue()

        val contactPromo = classifier.classify(
            ClassificationContext("+15550001111", "Huge discount sale at the mall today!", true, false)
        )
        assertThat(contactPromo.filterStatus).isEqualTo(FilterStatus.NORMAL)
    }

    @Test
    fun suspiciousLinkAndDuplicateDetectorsWork() {
        val urls = SuspiciousLinkAnalyzer.analyzeUrls("Visit http://bit.ly/abc and https://example.com")
        assertThat(urls).hasSize(2)
        assertThat(urls.first { it.host == "bit.ly" }.isSuspicious).isTrue()
        assertThat(urls.first { it.host == "example.com" }.isSuspicious).isFalse()

        val dup = DuplicateDetector.areNearDuplicates(
            "takhfif vizhe 50 darsad emrooz",
            "takhfif vizhe 60 darsad emrooz"
        )
        assertThat(dup).isTrue()
    }

    @Test
    fun notificationPolicyEngineRespectsQuarantineProfilesAndOtp() {
        val sleepProfile = NotificationProfile(
            id = "sleep", name = "Sleep", description = "",
            allowTrustedOnly = true, allowOtpThrough = true, allowPromotions = false,
            defaultMode = NotificationMode.NEVER_NOTIFY, isBuiltIn = true
        )
        val quarantineDecision = FilterDecision(
            FilterStatus.QUARANTINE, BuiltInCategories.UNKNOWN, NotificationMode.NEVER_NOTIFY,
            true, DecisionSource.LOCAL_AI, null, "spam", 0.9f
        )
        assertThat(NotificationPolicyEngine.evaluate(quarantineDecision, false, null, sleepProfile, whitelistOnly = true, allowOtpThrough = true).shouldNotify).isFalse()
        assertThat(NotificationPolicyEngine.evaluate(quarantineDecision, true, null, sleepProfile, whitelistOnly = true, allowOtpThrough = true).shouldNotify).isFalse()

        val otpDecision = FilterDecision(
            FilterStatus.IMPORTANT, BuiltInCategories.OTP, NotificationMode.ALWAYS_NOTIFY,
            false, DecisionSource.LOCAL_AI, null, "otp", 0.9f
        )
        assertThat(NotificationPolicyEngine.evaluate(otpDecision, false, null, sleepProfile, whitelistOnly = true, allowOtpThrough = true).shouldNotify).isTrue()
        assertThat(NotificationPolicyEngine.evaluate(otpDecision, false, null, sleepProfile, whitelistOnly = true, allowOtpThrough = false).shouldNotify).isFalse()

        val normalDecision = FilterDecision(
            FilterStatus.NORMAL, BuiltInCategories.PERSONAL, NotificationMode.ALWAYS_NOTIFY,
            false, DecisionSource.DEFAULT_POLICY, null, "normal", 0.5f
        )
        assertThat(NotificationPolicyEngine.evaluate(normalDecision, false, null, sleepProfile, whitelistOnly = true, allowOtpThrough = true).shouldNotify).isFalse()
        assertThat(NotificationPolicyEngine.evaluate(normalDecision, true, null, sleepProfile, whitelistOnly = true, allowOtpThrough = true).shouldNotify).isTrue()
    }

    @Test
    fun blockedPersianKeywordAndPrefixRouteSilentlyToShittyOnes() {
        val kwRule = FilterRule(
            id = "kw1", name = "Blocked keyword: لغو11", enabled = true, priority = 1,
            combineMode = RuleCombineMode.OR,
            conditions = listOf(RuleCondition(RuleMatchType.KEYWORD, "لغو11")),
            action = RuleActionType.MOVE_TO_QUARANTINE
        )
        val pfxRule = FilterRule(
            id = "pfx1", name = "Blocked prefix: 3000", enabled = true, priority = 2,
            combineMode = RuleCombineMode.OR,
            conditions = listOf(RuleCondition(RuleMatchType.SENDER_PREFIX, "3000")),
            action = RuleActionType.MOVE_TO_QUARANTINE
        )

        val kwMatch = ruleEngine.evaluate(
            RuleEvaluationInput("+989120001111", "فروش ویژه امروز لغو۱۱", emptySet(), emptySet(), listOf(kwRule, pfxRule), false, false)
        )
        assertThat(kwMatch.filterStatus).isEqualTo(FilterStatus.QUARANTINE)
        assertThat(kwMatch.notificationMode).isEqualTo(NotificationMode.NEVER_NOTIFY)

        val pfxMatch = ruleEngine.evaluate(
            RuleEvaluationInput("3000123456", "سلام پیام اطلاع رسانی", emptySet(), emptySet(), listOf(kwRule, pfxRule), false, false)
        )
        assertThat(pfxMatch.filterStatus).isEqualTo(FilterStatus.QUARANTINE)

        // Real OTP from a 3000 prefix MUST bypass prefix blocking!
        val otpFromBlockedPrefix = ruleEngine.evaluate(
            RuleEvaluationInput("+9830001266", "ثبت نام آزمون\nCODE: 9363", emptySet(), emptySet(), listOf(kwRule, pfxRule), false, false)
        )
        assertThat(otpFromBlockedPrefix.filterStatus).isEqualTo(FilterStatus.IMPORTANT)
        assertThat(otpFromBlockedPrefix.categoryId).isEqualTo(BuiltInCategories.OTP)

        // Persian year/tracking notice MUST NOT extract 1406 as an OTP!
        val trackingNotice = "ثبت نام آزمون کارشناسی ارشد سال 1406\nشماره پرونده : 6006774\nکد پیگیری : 8650900637579484\nکد رشته امتحانی : 1110"
        assertThat(TextUtilities.extractOtpCode(trackingNotice)).isNull()
        assertThat(TextUtilities.extractOtpCode("سازمان سنجش\nCODE: 9363")).isEqualTo("9363")
    }

    @Test
    fun phoneUtilsAndSmsSegmentEstimator() {
        assertThat(PhoneUtils.addressesMatch("+1 (555) 123-4567", "5551234567")).isTrue()
        assertThat(PhoneUtils.addressesMatch("5001", "5002")).isFalse()
        assertThat(PhoneUtils.initialsFor("Aram")).isEqualTo("AR")
        assertThat(TextUtilities.estimateSmsSegments("Hello").second).isEqualTo(1)
        assertThat(TextUtilities.estimateSmsSegments("a".repeat(200)).second).isEqualTo(2)
        assertThat(TextUtilities.estimateSmsSegments("سلام دنیا").second).isEqualTo(1)
        assertThat(TextUtilities.estimateSmsSegments("س".repeat(80)).second).isEqualTo(2)
    }

    @Test
    fun appConfigAndExternalBoundariesAreTruthful() = runTest {
        assertThat(AppConfig.CREATOR_DISPLAY_NAME).isEqualTo("Aram")
        assertThat(AppConfig.isSupportUrlConfigured).isTrue()
        assertThat(AppConfig.SUPPORT_URL).isEqualTo("https://www.coffeebede.com/aramijo")
        assertThat(AppConfig.CREATOR_SOCIAL_URLS["GitHub"]).isEqualTo("https://github.com/aramijo")
        assertThat(AppConfig.isValidExternalHttpsUrl("http://insecure.example")).isFalse()
        assertThat(AppConfig.isValidExternalHttpsUrl("https://example.com")).isTrue()

        assertThat(CloudAiGateway.status(consented = false, enabled = false).isAvailable).isFalse()
        assertThat(GmailApiProvider().fetchInbox("acc1")).isInstanceOf(EmailOperationResult.ConfigurationRequired::class.java)
        assertThat(MicrosoftGraphProvider().fetchInbox("acc1")).isInstanceOf(EmailOperationResult.ConfigurationRequired::class.java)
    }
}
