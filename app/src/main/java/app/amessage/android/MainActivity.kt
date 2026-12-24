package app.amessage.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.amessage.android.core.design.AMessageSpacing
import app.amessage.android.core.design.AMessageTheme
import app.amessage.android.core.localization.LocaleManager
import app.amessage.android.core.preferences.ThemeMode
import app.amessage.android.core.preferences.UserPreferencesRepository
import app.amessage.android.core.preferences.UserPreferencesState
import app.amessage.android.core.security.BiometricLockManager
import app.amessage.android.data.repositories.MessageRepository
import app.amessage.android.features.onboarding.OnboardingScreen
import app.amessage.android.navigation.AMessageNavHost
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    @Inject lateinit var preferencesRepository: UserPreferencesRepository
    @Inject lateinit var messageRepository: MessageRepository

    private var deepLinkConversationId = mutableStateOf<String?>(null)
    private var deepLinkRecipient = mutableStateOf<String?>(null)
    private var deepLinkBody = mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        parseIntent(intent)

        setContent {
            val prefs by preferencesRepository.preferences.collectAsStateWithLifecycle(initialValue = null)
            val scope = rememberCoroutineScope()
            var isUnlocked by remember { mutableStateOf(false) }

            val currentPrefs = prefs ?: UserPreferencesState()
            val darkTheme = when (currentPrefs.themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }

            // Guarantee crisp dark icons in Light Mode and white icons in Dark Mode on ALL Android devices
            val view = androidx.compose.ui.platform.LocalView.current
            if (!view.isInEditMode) {
                androidx.compose.runtime.SideEffect {
                    val window = this@MainActivity.window
                    val barStyle = if (darkTheme) {
                        androidx.activity.SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        androidx.activity.SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                    enableEdgeToEdge(statusBarStyle = barStyle, navigationBarStyle = barStyle)
                    val controller = androidx.core.view.WindowCompat.getInsetsController(window, view)
                    controller.isAppearanceLightStatusBars = !darkTheme
                    controller.isAppearanceLightNavigationBars = !darkTheme
                }
            }

            AMessageTheme(darkTheme = darkTheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (prefs == null) {
                        // Brief blank surface while DataStore emits initial state
                    } else if (currentPrefs.appLockEnabled && !isUnlocked && BiometricLockManager.canAuthenticate(this)) {
                        val lockTitle = stringResource(R.string.lock_title)
                        val lockSubtitle = stringResource(R.string.lock_subtitle)
                        LaunchedEffect(Unit) {
                            BiometricLockManager.promptUnlock(
                                activity = this@MainActivity,
                                title = lockTitle,
                                subtitle = lockSubtitle,
                                onSuccess = { isUnlocked = true },
                                onError = { }
                            )
                        }
                        Column(
                            modifier = Modifier.fillMaxSize().padding(AMessageSpacing.xxl),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(Icons.Outlined.Lock, contentDescription = null, tint = AMessageTheme.semantic.cherryAccent, modifier = Modifier.size(48.dp))
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(lockTitle, style = MaterialTheme.typography.headlineMedium)
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(lockSubtitle, style = MaterialTheme.typography.bodyMedium, color = AMessageTheme.semantic.mutedText)
                            Spacer(modifier = Modifier.height(24.dp))
                            Button(
                                onClick = {
                                    BiometricLockManager.promptUnlock(
                                        activity = this@MainActivity,
                                        title = lockTitle,
                                        subtitle = lockSubtitle,
                                        onSuccess = { isUnlocked = true },
                                        onError = { }
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(AMessageSpacing.minTouch)
                            ) {
                                Text(stringResource(R.string.lock_action))
                            }
                        }
                    } else if (!currentPrefs.onboardingCompleted) {
                        OnboardingScreen(
                            selectedLanguage = currentPrefs.language,
                            selectedTheme = currentPrefs.themeMode,
                            onSelectLanguage = { lang ->
                                scope.launch {
                                    preferencesRepository.setLanguage(lang)
                                    LocaleManager.applyLanguage(lang)
                                }
                            },
                            onSelectTheme = { mode ->
                                scope.launch { preferencesRepository.setThemeMode(mode) }
                            },
                            onAddTrustedSender = { addr ->
                                scope.launch { messageRepository.addTrustedSender(addr, addr) }
                            },
                            onComplete = {
                                scope.launch { preferencesRepository.setOnboardingCompleted(true) }
                            }
                        )
                    } else {
                        AMessageNavHost(
                            deepLinkConversationId = deepLinkConversationId.value,
                            deepLinkRecipient = deepLinkRecipient.value,
                            deepLinkBody = deepLinkBody.value,
                            onDeepLinkConsumed = {
                                deepLinkConversationId.value = null
                                deepLinkRecipient.value = null
                                deepLinkBody.value = null
                            }
                        )
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        parseIntent(intent)
    }

    private fun parseIntent(intent: Intent?) {
        if (intent == null) return
        intent.getStringExtra(EXTRA_CONVERSATION_ID)?.let {
            deepLinkConversationId.value = it
            return
        }
        val data = intent.data
        if (data != null && data.scheme in setOf("sms", "smsto", "mms", "mmsto")) {
            val recipient = data.schemeSpecificPart?.substringBefore("?").orEmpty()
            val body = intent.getStringExtra("sms_body")
                ?: intent.getStringExtra(Intent.EXTRA_TEXT)
                ?: data.getQueryParameter("body")
            deepLinkRecipient.value = recipient
            deepLinkBody.value = body
        }
    }

    companion object {
        const val EXTRA_CONVERSATION_ID = "extra_conversation_id"
    }
}
