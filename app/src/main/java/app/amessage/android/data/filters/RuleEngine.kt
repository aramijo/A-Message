package app.amessage.android.data.filters

import app.amessage.android.AppConfig
import app.amessage.android.ai.classifier.ClassificationContext
import app.amessage.android.ai.classifier.MessageClassifier
import app.amessage.android.ai.classifier.OnDeviceMessageClassifier
import app.amessage.android.ai.language.LanguageDetector
import app.amessage.android.ai.normalization.MultilingualTextNormalizer
import app.amessage.android.core.common.PhoneUtils
import app.amessage.android.core.common.TextUtilities
import app.amessage.android.domain.models.BuiltInCategories
import app.amessage.android.domain.models.DecisionSource
import app.amessage.android.domain.models.FilterDecision
import app.amessage.android.domain.models.FilterRule
import app.amessage.android.domain.models.FilterStatus
import app.amessage.android.domain.models.NotificationMode
import app.amessage.android.domain.models.RuleActionType
import app.amessage.android.domain.models.RuleCombineMode
import app.amessage.android.domain.models.RuleCondition
import app.amessage.android.domain.models.RuleMatchType
import java.util.Locale
import java.util.concurrent.Executors
import java.util.concurrent.Future
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException

data class RuleEvaluationInput(
    val senderAddress: String,
    val body: String,
    val trustedAddresses: Set<String>,
    val blockedAddresses: Set<String>,
    val rules: List<FilterRule>,
    val isKnownContact: Boolean,
    val isRepeatedContent: Boolean,
    val localAiEnabled: Boolean = true,
    val senderCorrectionBias: Float = 0f
)

/**
 * Deterministic filtering engine enforcing strict priority:
 * 1. Explicit user trust / allow rule (matched strictly on sender address, never display name)
 * 2. Explicit user block rule
 * 3. User-defined rules sorted by priority ascending
 * 4. Known sender signals
 * 5. Optional on-device AI classification
 * 6. Default delivery policy
 */
class RuleEngine(
    private val classifier: MessageClassifier = OnDeviceMessageClassifier()
) {
    private val regexExecutor = Executors.newSingleThreadExecutor()

    fun evaluate(input: RuleEvaluationInput): FilterDecision {
        val normalizedSender = PhoneUtils.normalizeAddress(input.senderAddress)

        // 1. Explicit Trusted Sender (address-verified, never display name)
        val isTrusted = input.trustedAddresses.any { PhoneUtils.addressesMatch(it, normalizedSender) }
        if (isTrusted) {
            val lang = LanguageDetector.detect(input.body).language
            return FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = BuiltInCategories.PERSONAL,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.TRUSTED_SENDER,
                reason = "Trusted sender address allowed by your list",
                confidence = 1.0f,
                detectedLanguage = lang
            )
        }

        // 2. Explicit Blocked Sender (Quarantined, never silently deleted)
        val isBlocked = input.blockedAddresses.any { PhoneUtils.addressesMatch(it, normalizedSender) }
        if (isBlocked) {
            val lang = LanguageDetector.detect(input.body).language
            return FilterDecision(
                filterStatus = FilterStatus.QUARANTINE,
                categoryId = BuiltInCategories.UNKNOWN,
                notificationMode = NotificationMode.NEVER_NOTIFY,
                isSuspicious = true,
                decisionSource = DecisionSource.BLOCKED_SENDER,
                reason = "Sender address is on your blocked list",
                confidence = 1.0f,
                detectedLanguage = lang
            )
        }

        // 2.5. CRITICAL: OTP / verification codes must NEVER be swallowed by promo prefixes (1000/2000/3000/5000/9000) or spam keywords!
        val otpCode = TextUtilities.extractOtpCode(input.body)
        if (otpCode != null) {
            val lang = LanguageDetector.detect(input.body).language
            return FilterDecision(
                filterStatus = FilterStatus.IMPORTANT,
                categoryId = BuiltInCategories.OTP,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.LOCAL_AI,
                reason = "Verification code protected from spam filters",
                confidence = 0.95f,
                detectedLanguage = lang,
                suggestedTags = listOf("OTP")
            )
        }

        // 3. Deterministic user-defined rules by ascending priority
        val orderedRules = input.rules
            .filter { it.enabled && it.conditions.isNotEmpty() }
            .sortedWith(compareBy({ it.priority }, { it.createdAt }))

        val normalizedBody = MultilingualTextNormalizer.normalize(input.body)
        val detectedLang = LanguageDetector.detect(input.body).language
        val hasLinks = TextUtilities.extractUrls(input.body).isNotEmpty()

        for (rule in orderedRules) {
            val matched = when (rule.combineMode) {
                RuleCombineMode.AND -> rule.conditions.all {
                    matchesCondition(it, normalizedSender, input.body, normalizedBody.normalized, hasLinks, detectedLang.name, input.isKnownContact, input.isRepeatedContent)
                }
                RuleCombineMode.OR -> rule.conditions.any {
                    matchesCondition(it, normalizedSender, input.body, normalizedBody.normalized, hasLinks, detectedLang.name, input.isKnownContact, input.isRepeatedContent)
                }
            }
            if (matched) {
                return decisionFromRule(rule, detectedLang)
            }
        }

        // 4 & 5. Local AI classification (if enabled)
        if (input.localAiEnabled) {
            return classifier.classify(
                ClassificationContext(
                    senderAddress = input.senderAddress,
                    body = input.body,
                    isKnownContact = input.isKnownContact,
                    isRepeatedContent = input.isRepeatedContent,
                    senderCorrectionBias = input.senderCorrectionBias
                )
            )
        }

        // 6. Default delivery policy
        return if (input.isKnownContact) {
            FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = BuiltInCategories.PERSONAL,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.KNOWN_CONTACT,
                reason = "Sender is in your contacts (AI filtering disabled)",
                confidence = 0.8f,
                detectedLanguage = detectedLang
            )
        } else {
            FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = BuiltInCategories.UNKNOWN,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.DEFAULT_POLICY,
                reason = "Delivered normally by default policy",
                confidence = 0.5f,
                detectedLanguage = detectedLang
            )
        }
    }

    private fun decisionFromRule(
        rule: FilterRule,
        detectedLang: app.amessage.android.domain.models.DetectedLanguage
    ): FilterDecision {
        val cat = rule.targetCategoryId ?: when (rule.action) {
            RuleActionType.MOVE_TO_PROMOTIONS -> BuiltInCategories.PROMOTIONS
            RuleActionType.ALLOW_TRUSTED -> BuiltInCategories.PERSONAL
            else -> BuiltInCategories.UNKNOWN
        }
        return when (rule.action) {
            RuleActionType.ALLOW_TRUSTED -> FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = cat,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.USER_RULE,
                matchedRuleId = rule.id,
                reason = "Matched rule \"${rule.name}\": allow sender",
                confidence = 1f,
                detectedLanguage = detectedLang
            )
            RuleActionType.NOTIFY -> FilterDecision(
                filterStatus = FilterStatus.IMPORTANT,
                categoryId = cat,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.USER_RULE,
                matchedRuleId = rule.id,
                reason = "Matched rule \"${rule.name}\": prioritize and notify",
                confidence = 1f,
                detectedLanguage = detectedLang
            )
            RuleActionType.DELIVER_SILENTLY -> FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = cat,
                notificationMode = NotificationMode.SILENT,
                isSuspicious = false,
                decisionSource = DecisionSource.USER_RULE,
                matchedRuleId = rule.id,
                reason = "Matched rule \"${rule.name}\": deliver silently",
                confidence = 1f,
                detectedLanguage = detectedLang
            )
            RuleActionType.CATEGORIZE -> FilterDecision(
                filterStatus = FilterStatus.NORMAL,
                categoryId = cat,
                notificationMode = NotificationMode.ALWAYS_NOTIFY,
                isSuspicious = false,
                decisionSource = DecisionSource.USER_RULE,
                matchedRuleId = rule.id,
                reason = "Matched rule \"${rule.name}\": categorized as $cat",
                confidence = 1f,
                detectedLanguage = detectedLang
            )
            RuleActionType.MOVE_TO_PROMOTIONS -> FilterDecision(
                filterStatus = FilterStatus.PROMOTIONS,
                categoryId = BuiltInCategories.PROMOTIONS,
                notificationMode = NotificationMode.SILENT,
                isSuspicious = false,
                decisionSource = DecisionSource.USER_RULE,
                matchedRuleId = rule.id,
                reason = "Matched rule \"${rule.name}\": moved to Promotions",
                confidence = 1f,
                detectedLanguage = detectedLang
            )
            RuleActionType.MOVE_TO_LOW_PRIORITY -> FilterDecision(
                filterStatus = FilterStatus.LOW_PRIORITY,
                categoryId = cat,
                notificationMode = NotificationMode.SILENT,
                isSuspicious = false,
                decisionSource = DecisionSource.USER_RULE,
                matchedRuleId = rule.id,
                reason = "Matched rule \"${rule.name}\": moved to Low Priority",
                confidence = 1f,
                detectedLanguage = detectedLang
            )
            RuleActionType.MOVE_TO_QUARANTINE -> FilterDecision(
                filterStatus = FilterStatus.QUARANTINE,
                categoryId = cat,
                notificationMode = NotificationMode.NEVER_NOTIFY,
                isSuspicious = true,
                decisionSource = DecisionSource.USER_RULE,
                matchedRuleId = rule.id,
                reason = "Matched rule \"${rule.name}\": moved to Quarantine",
                confidence = 1f,
                detectedLanguage = detectedLang
            )
            RuleActionType.MARK_SUSPICIOUS -> FilterDecision(
                filterStatus = FilterStatus.QUARANTINE,
                categoryId = BuiltInCategories.UNKNOWN,
                notificationMode = NotificationMode.NEVER_NOTIFY,
                isSuspicious = true,
                decisionSource = DecisionSource.USER_RULE,
                matchedRuleId = rule.id,
                reason = "Matched rule \"${rule.name}\": marked suspicious",
                confidence = 1f,
                detectedLanguage = detectedLang
            )
        }
    }

    private fun matchesCondition(
        condition: RuleCondition,
        normalizedSender: String,
        rawBody: String,
        normalizedBody: String,
        hasLinks: Boolean,
        detectedLanguageName: String,
        isKnownContact: Boolean,
        isRepeatedContent: Boolean
    ): Boolean {
        return when (condition.matchType) {
            RuleMatchType.EXACT_SENDER -> PhoneUtils.addressesMatch(normalizedSender, condition.value)
            RuleMatchType.SENDER_PREFIX -> {
                val prefix = PhoneUtils.normalizeAddress(condition.value)
                prefix.isNotEmpty() && (
                    normalizedSender.startsWith(prefix) ||
                        normalizedSender.removePrefix("+").startsWith(prefix.removePrefix("+"))
                    )
            }
            RuleMatchType.NUMBER_PATTERN -> {
                val cleanedWildcard = PhoneUtils.convertDigitsToLatin(condition.value.trim())
                    .replace(Regex("[^0-9+*?]"), "")
                val wildcardPattern = "^" + cleanedWildcard
                    .replace("+", "\\+")
                    .replace("*", ".*")
                    .replace("?", ".") + "$"
                safeRegexMatch(wildcardPattern, normalizedSender, ignoreCase = true)
            }
            RuleMatchType.KEYWORD -> {
                val normTarget = MultilingualTextNormalizer.normalize(condition.value).normalized
                if (normTarget.isEmpty()) return false
                if (condition.caseSensitive) rawBody.contains(condition.value)
                else normalizedBody.contains(normTarget) ||
                    MultilingualTextNormalizer.foldTurkishForMatching(normalizedBody)
                        .contains(MultilingualTextNormalizer.foldTurkishForMatching(normTarget))
            }
            RuleMatchType.PHRASE -> {
                val normTarget = MultilingualTextNormalizer.normalize(condition.value).normalized
                if (normTarget.isEmpty()) return false
                if (condition.caseSensitive) rawBody.contains(condition.value)
                else normalizedBody.contains(normTarget)
            }
            RuleMatchType.REGEX -> {
                if (!isRegexPatternSafe(condition.value)) return false
                safeRegexMatch(condition.value, rawBody.take(2000), ignoreCase = !condition.caseSensitive)
            }
            RuleMatchType.HAS_LINK -> hasLinks
            RuleMatchType.REPEATED_CONTENT -> isRepeatedContent
            RuleMatchType.LANGUAGE -> detectedLanguageName.equals(condition.value.trim(), ignoreCase = true)
            RuleMatchType.UNKNOWN_SENDER -> !isKnownContact
        }
    }

    /**
     * Evaluates regex safely with length limit, basic catastrophic backtracking rejection,
     * and a strict timeout so malicious or faulty user regexes cannot freeze the app.
     */
    fun isRegexPatternSafe(pattern: String): Boolean {
        if (pattern.isBlank() || pattern.length > AppConfig.MAX_REGEX_PATTERN_LENGTH) return false
        // Reject obvious nested quantifiers like (a+)+, (a*)*, (a+)*
        val nestedQuantifier = Regex("""\([^)]*[+*][^)]*\)[+*]""")
        if (nestedQuantifier.containsMatchIn(pattern)) return false
        return runCatching { Regex(pattern) }.isSuccess
    }

    fun safeRegexMatch(
        pattern: String,
        target: String,
        ignoreCase: Boolean = true,
        timeoutMs: Long = AppConfig.REGEX_TIMEOUT_MS
    ): Boolean {
        if (!isRegexPatternSafe(pattern)) return false
        val options = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
        val compiled = runCatching { Regex(pattern, options) }.getOrNull() ?: return false
        val future: Future<Boolean> = regexExecutor.submit<Boolean> {
            compiled.containsMatchIn(target)
        }
        return try {
            future.get(timeoutMs, TimeUnit.MILLISECONDS)
        } catch (_: TimeoutException) {
            future.cancel(true)
            false
        } catch (_: Exception) {
            false
        }
    }
}
