package app.amessage.android.features.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.Label
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.PhoneDisabled
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material.icons.outlined.TextFields
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.amessage.android.AppConfig
import app.amessage.android.R
import app.amessage.android.core.design.AMessageTheme
import app.amessage.android.core.design.EditorialCard
import app.amessage.android.core.design.SectionHeader
import app.amessage.android.core.design.TintedIconBadge
import app.amessage.android.core.localization.LocaleManager
import app.amessage.android.core.localization.SupportedLanguage
import app.amessage.android.core.permissions.SmsRoleHelper
import app.amessage.android.core.preferences.ThemeMode
import app.amessage.android.core.preferences.UserPreferencesRepository
import app.amessage.android.core.preferences.UserPreferencesState
import app.amessage.android.core.security.BiometricLockManager
import app.amessage.android.data.repositories.MessageRepository
import app.amessage.android.domain.models.BlockedPattern
import app.amessage.android.domain.models.BlockedPatternKind
import app.amessage.android.domain.models.TagItem
import app.amessage.android.features.creator.BuyMeACoffeeDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val prefs: UserPreferencesState = UserPreferencesState(),
    val isDefaultSmsApp: Boolean = false,
    val blockedKeywords: List<BlockedPattern> = emptyList(),
    val blockedPrefixes: List<BlockedPattern> = emptyList(),
    val blockedNumbers: List<BlockedPattern> = emptyList(),
    val tags: List<TagItem> = emptyList(),
    val canUseBiometric: Boolean = false,
    val snackbarEvent: String? = null
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesRepository: UserPreferencesRepository,
    private val messageRepository: MessageRepository
) : ViewModel() {
    private val isDefault = MutableStateFlow(SmsRoleHelper.isDefaultSmsApp(context))
    private val snackbar = MutableStateFlow<String?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesRepository.preferences,
        isDefault,
        messageRepository.observeBlockedPatterns(),
        messageRepository.observeTags(),
        snackbar
    ) { prefs, def, patterns, tags, msg ->
        SettingsUiState(
            prefs = prefs,
            isDefaultSmsApp = def,
            blockedKeywords = patterns.filter { it.kind == BlockedPatternKind.KEYWORD },
            blockedPrefixes = patterns.filter { it.kind == BlockedPatternKind.PREFIX },
            blockedNumbers = patterns.filter { it.kind == BlockedPatternKind.NUMBER },
            tags = tags,
            canUseBiometric = BiometricLockManager.canAuthenticate(context),
            snackbarEvent = msg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())

    fun refreshRoleStatus() { isDefault.value = SmsRoleHelper.isDefaultSmsApp(context) }

    fun setTheme(mode: ThemeMode) = viewModelScope.launch { preferencesRepository.setThemeMode(mode) }

    fun setLanguage(lang: SupportedLanguage) = viewModelScope.launch {
        preferencesRepository.setLanguage(lang)
        LocaleManager.applyLanguage(lang)
    }

    fun setWhitelistOnly(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.setWhitelistOnlyNotifications(enabled)
    }

    fun setAllowOtp(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.setAllowOtpNotifications(enabled)
    }

    fun setHidePreviews(hide: Boolean) = viewModelScope.launch {
        preferencesRepository.setHideNotificationPreviews(hide)
    }

    fun setAutoAttention(enabled: Boolean) = viewModelScope.launch {
        preferencesRepository.setAutoMoveLowAttention(enabled)
    }

    fun setAttentionThreshold(value: Int) = viewModelScope.launch {
        preferencesRepository.setAttentionThreshold(value)
    }

    fun addPattern(raw: String, kind: BlockedPatternKind) = viewModelScope.launch {
        val moved = messageRepository.addBlockedPattern(raw, kind)
        snackbar.value = context.getString(R.string.banner_rescan_result, moved)
    }

    fun removePattern(id: String) = viewModelScope.launch {
        messageRepository.deleteBlockedPattern(id)
    }

    fun addTag(name: String) = viewModelScope.launch {
        messageRepository.createTag(name)
    }

    fun deleteTag(id: String) = viewModelScope.launch {
        messageRepository.deleteTag(id)
    }

    fun rescanExisting() = viewModelScope.launch {
        val moved = messageRepository.rescanAndFilterAllMessages()
        snackbar.value = context.getString(R.string.banner_rescan_result, moved)
    }

    fun syncSms() = viewModelScope.launch {
        val synced = messageRepository.syncFromDeviceTelephony()
        val moved = messageRepository.rescanAndFilterAllMessages()
        snackbar.value = "${context.getString(R.string.banner_sync_success, synced)} · ${context.getString(R.string.banner_rescan_result, moved)}"
    }

    fun setAppLockEnabled(enabled: Boolean) = viewModelScope.launch {
        if (enabled && !BiometricLockManager.canAuthenticate(context)) {
            snackbar.value = context.getString(R.string.settings_app_lock_unavailable)
            return@launch
        }
        preferencesRepository.setAppLockEnabled(enabled)
    }

    fun exportAllSms() = viewModelScope.launch {
        val file = messageRepository.exportSelectedMessagesToCache(emptySet())
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/json"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching {
            context.startActivity(Intent.createChooser(shareIntent, context.getString(R.string.action_export)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    fun clearSnackbar() { snackbar.value = null }
}

private enum class FilterSheetType {
    KEYWORDS,
    PREFIXES,
    NUMBERS,
    TAGS,
    ATTENTION,
    THEME,
    LANGUAGE
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenAboutCreator: () -> Unit,
    onOpenAboutApp: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showSupportDialog by remember { mutableStateOf(false) }
    var activeSheet by remember { mutableStateOf<FilterSheetType?>(null) }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshRoleStatus()
    }

    LaunchedEffect(Unit) { viewModel.refreshRoleStatus() }
    LaunchedEffect(state.snackbarEvent) {
        state.snackbarEvent?.let { snackbarHostState.showSnackbar(it); viewModel.clearSnackbar() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                },
                title = {
                    Text(
                        stringResource(R.string.settings_title),
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                    )
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Notifications (Whitelist Only)
            item { SectionHeader(stringResource(R.string.settings_group_notifications)) }
            item {
                EditorialCard {
                    Column {
                        IconSwitchRow(
                            icon = Icons.Outlined.NotificationsActive,
                            badgeBg = Color(0xFFF3DDE3),
                            badgeTint = Color(0xFF7A1833),
                            title = stringResource(R.string.settings_whitelist_only),
                            subtitle = stringResource(R.string.settings_whitelist_only_desc),
                            checked = state.prefs.whitelistOnlyNotifications,
                            onCheckedChange = viewModel::setWhitelistOnly
                        )
                        RowDivider()
                        IconSwitchRow(
                            icon = Icons.Outlined.Key,
                            badgeBg = Color(0xFFF3E8D9),
                            badgeTint = Color(0xFF8C5A14),
                            title = stringResource(R.string.settings_allow_otp),
                            checked = state.prefs.allowOtpNotifications,
                            onCheckedChange = viewModel::setAllowOtp
                        )
                        RowDivider()
                        IconSwitchRow(
                            icon = Icons.Outlined.VisibilityOff,
                            badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                            badgeTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = stringResource(R.string.settings_hide_previews),
                            subtitle = stringResource(R.string.settings_hide_previews_desc),
                            checked = state.prefs.hideNotificationPreviews,
                            onCheckedChange = viewModel::setHidePreviews
                        )
                    }
                }
            }

            // Spam Blocking → Shitty ones (Clean drill-down rows!)
            item {
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeader(stringResource(R.string.settings_group_filters))
            }
            item {
                EditorialCard {
                    Column {
                        ModernNavRow(
                            icon = Icons.Outlined.TextFields,
                            badgeBg = Color(0xFFFCE8E6),
                            badgeTint = Color(0xFFB42318),
                            title = stringResource(R.string.settings_blocked_keywords),
                            trailingValue = "${state.blockedKeywords.size}",
                            onClick = { activeSheet = FilterSheetType.KEYWORDS }
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.Dialpad,
                            badgeBg = Color(0xFFF3E8D9),
                            badgeTint = Color(0xFF8C5A14),
                            title = stringResource(R.string.settings_blocked_prefixes),
                            trailingValue = "${state.blockedPrefixes.size}",
                            onClick = { activeSheet = FilterSheetType.PREFIXES }
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.PhoneDisabled,
                            badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                            badgeTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = stringResource(R.string.settings_blocked_numbers),
                            trailingValue = "${state.blockedNumbers.size}",
                            onClick = { activeSheet = FilterSheetType.NUMBERS }
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.Tune,
                            badgeBg = Color(0xFFEAE3EC),
                            badgeTint = Color(0xFF5C385E),
                            title = stringResource(R.string.settings_auto_attention),
                            trailingValue = if (state.prefs.autoMoveLowAttention) "${state.prefs.attentionThreshold}" else "Off",
                            onClick = { activeSheet = FilterSheetType.ATTENTION }
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.AutoFixHigh,
                            badgeBg = MaterialTheme.colorScheme.primaryContainer,
                            badgeTint = MaterialTheme.colorScheme.primary,
                            title = stringResource(R.string.action_rescan),
                            onClick = viewModel::rescanExisting
                        )
                    }
                }
            }

            // Personalization (Tags, Theme, Language)
            item {
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeader(stringResource(R.string.settings_group_appearance))
            }
            item {
                EditorialCard {
                    Column {
                        ModernNavRow(
                            icon = Icons.Outlined.Label,
                            badgeBg = Color(0xFFE2ECE6),
                            badgeTint = Color(0xFF285842),
                            title = stringResource(R.string.settings_group_tags),
                            trailingValue = "${state.tags.size}",
                            onClick = { activeSheet = FilterSheetType.TAGS }
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.Palette,
                            badgeBg = Color(0xFFF3DDE3),
                            badgeTint = Color(0xFF7A1833),
                            title = stringResource(R.string.settings_theme),
                            trailingValue = stringResource(
                                when (state.prefs.themeMode) {
                                    ThemeMode.SYSTEM -> R.string.settings_theme_system
                                    ThemeMode.LIGHT -> R.string.settings_theme_light
                                    ThemeMode.DARK -> R.string.settings_theme_dark
                                }
                            ),
                            onClick = { activeSheet = FilterSheetType.THEME }
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.Language,
                            badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                            badgeTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = stringResource(R.string.settings_language),
                            trailingValue = state.prefs.language.nativeLabel,
                            onClick = { activeSheet = FilterSheetType.LANGUAGE }
                        )
                    }
                }
            }

            // SMS & Privacy
            item {
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeader(stringResource(R.string.settings_group_sms))
            }
            item {
                EditorialCard {
                    Column {
                        ModernNavRow(
                            icon = Icons.Outlined.Sms,
                            badgeBg = Color(0xFFE2ECE6),
                            badgeTint = Color(0xFF285842),
                            title = stringResource(R.string.settings_default_sms),
                            trailingValue = stringResource(
                                if (state.isDefaultSmsApp) R.string.settings_default_sms_active
                                else R.string.settings_default_sms_inactive
                            ),
                            onClick = { SmsRoleHelper.createRequestDefaultSmsIntent(context)?.let { roleLauncher.launch(it) } }
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.Sync,
                            badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                            badgeTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = stringResource(R.string.settings_sync_now),
                            onClick = viewModel::syncSms
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.Security,
                            badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                            badgeTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = stringResource(R.string.settings_encryption),
                            subtitle = state.prefs.encryptionStatus,
                            onClick = {}
                        )
                        RowDivider()
                        IconSwitchRow(
                            icon = Icons.Outlined.Lock,
                            badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                            badgeTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = stringResource(R.string.settings_app_lock),
                            subtitle = if (!state.canUseBiometric) stringResource(R.string.settings_app_lock_unavailable) else null,
                            checked = state.prefs.appLockEnabled,
                            onCheckedChange = viewModel::setAppLockEnabled
                        )
                    }
                }
            }

            // About & Support
            item {
                Spacer(modifier = Modifier.height(6.dp))
                SectionHeader(stringResource(R.string.settings_group_about))
            }
            item {
                EditorialCard {
                    Column {
                        ModernNavRow(
                            icon = Icons.Outlined.PersonOutline,
                            badgeBg = Color(0xFFF3DDE3),
                            badgeTint = Color(0xFF7A1833),
                            title = stringResource(R.string.settings_about_creator),
                            trailingValue = AppConfig.CREATOR_DISPLAY_NAME,
                            onClick = onOpenAboutCreator
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.Coffee,
                            badgeBg = Color(0xFFF3E8D9),
                            badgeTint = Color(0xFF8C5A14),
                            title = stringResource(R.string.settings_buy_coffee),
                            onClick = { showSupportDialog = true }
                        )
                        RowDivider()
                        ModernNavRow(
                            icon = Icons.Outlined.Info,
                            badgeBg = MaterialTheme.colorScheme.surfaceContainer,
                            badgeTint = MaterialTheme.colorScheme.onSurfaceVariant,
                            title = stringResource(R.string.settings_about_app),
                            trailingValue = "v${AppConfig.VERSION_NAME}",
                            onClick = onOpenAboutApp
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(28.dp)) }
        }
    }

    if (showSupportDialog) {
        BuyMeACoffeeDialog(onDismiss = { showSupportDialog = false })
    }

    activeSheet?.let { sheet ->
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { activeSheet = null },
            sheetState = sheetState,
            containerColor = AMessageTheme.semantic.elevatedSurface,
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .imePadding()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (sheet) {
                    FilterSheetType.KEYWORDS -> PatternEditorSheet(
                        title = stringResource(R.string.settings_blocked_keywords),
                        hint = stringResource(R.string.settings_add_keyword_hint),
                        items = state.blockedKeywords.map { it.id to it.pattern },
                        onAdd = { viewModel.addPattern(it, BlockedPatternKind.KEYWORD) },
                        onRemove = viewModel::removePattern
                    )
                    FilterSheetType.PREFIXES -> PatternEditorSheet(
                        title = stringResource(R.string.settings_blocked_prefixes),
                        hint = stringResource(R.string.settings_add_prefix_hint),
                        items = state.blockedPrefixes.map { it.id to "${it.pattern}*" },
                        onAdd = { viewModel.addPattern(it, BlockedPatternKind.PREFIX) },
                        onRemove = viewModel::removePattern
                    )
                    FilterSheetType.NUMBERS -> PatternEditorSheet(
                        title = stringResource(R.string.settings_blocked_numbers),
                        hint = stringResource(R.string.settings_add_number_hint),
                        items = state.blockedNumbers.map { it.id to it.pattern },
                        onAdd = { viewModel.addPattern(it, BlockedPatternKind.NUMBER) },
                        onRemove = viewModel::removePattern
                    )
                    FilterSheetType.TAGS -> PatternEditorSheet(
                        title = stringResource(R.string.settings_group_tags),
                        hint = stringResource(R.string.settings_add_tag_hint),
                        items = state.tags.map { it.id to "#${it.name}" },
                        onAdd = viewModel::addTag,
                        onRemove = viewModel::deleteTag
                    )
                    FilterSheetType.ATTENTION -> {
                        Text(
                            stringResource(R.string.settings_auto_attention),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                stringResource(R.string.settings_auto_attention_desc),
                                style = MaterialTheme.typography.bodyMedium,
                                color = AMessageTheme.semantic.mutedText,
                                modifier = Modifier.weight(1f)
                            )
                            Switch(checked = state.prefs.autoMoveLowAttention, onCheckedChange = viewModel::setAutoAttention)
                        }
                        if (state.prefs.autoMoveLowAttention) {
                            Text(
                                stringResource(R.string.settings_attention_threshold, state.prefs.attentionThreshold),
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Slider(
                                value = state.prefs.attentionThreshold.toFloat(),
                                onValueChange = { viewModel.setAttentionThreshold(it.toInt()) },
                                valueRange = 10f..80f
                            )
                        }
                        Button(
                            onClick = { viewModel.rescanExisting(); activeSheet = null },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            Text(stringResource(R.string.action_rescan))
                        }
                    }
                    FilterSheetType.THEME -> {
                        Text(
                            stringResource(R.string.settings_theme),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        ThemeMode.entries.forEach { mode ->
                            val selected = state.prefs.themeMode == mode
                            val label = stringResource(
                                when (mode) {
                                    ThemeMode.SYSTEM -> R.string.settings_theme_system
                                    ThemeMode.LIGHT -> R.string.settings_theme_light
                                    ThemeMode.DARK -> R.string.settings_theme_dark
                                }
                            )
                            Surface(
                                onClick = { viewModel.setTheme(mode); activeSheet = null },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    label,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                    FilterSheetType.LANGUAGE -> {
                        Text(
                            stringResource(R.string.settings_language),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        SupportedLanguage.entries.forEach { lang ->
                            val selected = state.prefs.language == lang
                            Surface(
                                onClick = { viewModel.setLanguage(lang); activeSheet = null },
                                shape = RoundedCornerShape(16.dp),
                                color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    lang.nativeLabel,
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal),
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PatternEditorSheet(
    title: String,
    hint: String,
    items: List<Pair<String, String>>,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    var input by remember { mutableStateOf("") }
    Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = input,
            onValueChange = { input = it },
            placeholder = { Text(hint) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                unfocusedBorderColor = Color.Transparent,
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer
            ),
            modifier = Modifier.weight(1f)
        )
        Surface(
            onClick = {
                if (input.isNotBlank()) {
                    onAdd(input.trim())
                    input = ""
                }
            },
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(48.dp)
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(Icons.Outlined.Add, contentDescription = null, tint = Color.White)
            }
        }
    }
    FlowRow(
        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        items.forEach { (id, label) ->
            Surface(
                onClick = { onRemove(id) },
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge)
                    Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp), tint = AMessageTheme.semantic.mutedText)
                }
            }
        }
    }
}

@Composable
private fun RowDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp, end = 18.dp),
        thickness = 0.5.dp,
        color = AMessageTheme.semantic.subtleBorder
    )
}

@Composable
private fun ModernNavRow(
    icon: ImageVector,
    badgeBg: Color,
    badgeTint: Color,
    title: String,
    subtitle: String? = null,
    trailingValue: String? = null,
    onClick: () -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val actualBg = if (isDark) badgeTint.copy(alpha = 0.22f) else badgeBg
    val actualTint = if (isDark) badgeTint.copy(alpha = 0.95f) else badgeTint
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TintedIconBadge(icon = icon, containerColor = actualBg, iconTint = actualTint, size = 36.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AMessageTheme.semantic.mutedText)
            }
        }
        if (!trailingValue.isNullOrBlank()) {
            Text(
                trailingValue,
                style = MaterialTheme.typography.bodySmall,
                color = AMessageTheme.semantic.mutedText,
                modifier = Modifier.padding(end = 4.dp)
            )
        }
        Icon(
            Icons.AutoMirrored.Outlined.KeyboardArrowRight,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = AMessageTheme.semantic.mutedText.copy(alpha = 0.55f)
        )
    }
}

@Composable
private fun IconSwitchRow(
    icon: ImageVector,
    badgeBg: Color,
    badgeTint: Color,
    title: String,
    subtitle: String? = null,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val isDark = MaterialTheme.colorScheme.background.red < 0.2f
    val actualBg = if (isDark) badgeTint.copy(alpha = 0.22f) else badgeBg
    val actualTint = if (isDark) badgeTint.copy(alpha = 0.95f) else badgeTint
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        TintedIconBadge(icon = icon, containerColor = actualBg, iconTint = actualTint, size = 36.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium))
            if (!subtitle.isNullOrBlank()) {
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AMessageTheme.semantic.mutedText)
            }
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
