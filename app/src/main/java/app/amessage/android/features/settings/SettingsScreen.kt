package app.amessage.android.features.settings

import android.content.Context
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Coffee
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.PersonOutline
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import app.amessage.android.core.design.AMessageSpacing
import app.amessage.android.core.design.AMessageTheme
import app.amessage.android.core.design.EditorialCard
import app.amessage.android.core.design.SectionHeader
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

    var kwInput by remember { mutableStateOf("") }
    var pfxInput by remember { mutableStateOf("") }
    var numInput by remember { mutableStateOf("") }
    var tagInput by remember { mutableStateOf("") }

    val roleLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        viewModel.refreshRoleStatus()
    }

    LaunchedEffect(Unit) { viewModel.refreshRoleStatus() }
    LaunchedEffect(state.snackbarEvent) {
        state.snackbarEvent?.let { snackbarHostState.showSnackbar(it); viewModel.clearSnackbar() }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = AMessageTheme.semantic.cherryAccent)
                    }
                },
                title = { Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(horizontal = AMessageSpacing.lg, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // 1. Notifications — Whitelist Only!
            item { SectionHeader(stringResource(R.string.settings_group_notifications), modifier = Modifier.padding(horizontal = 0.dp)) }
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CompactSwitchRow(
                            title = stringResource(R.string.settings_whitelist_only),
                            subtitle = stringResource(R.string.settings_whitelist_only_desc),
                            checked = state.prefs.whitelistOnlyNotifications,
                            onCheckedChange = viewModel::setWhitelistOnly
                        )
                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder)
                        CompactSwitchRow(
                            title = stringResource(R.string.settings_allow_otp),
                            checked = state.prefs.allowOtpNotifications,
                            onCheckedChange = viewModel::setAllowOtp
                        )
                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder)
                        CompactSwitchRow(
                            title = stringResource(R.string.settings_hide_previews),
                            subtitle = stringResource(R.string.settings_hide_previews_desc),
                            checked = state.prefs.hideNotificationPreviews,
                            onCheckedChange = viewModel::setHidePreviews
                        )
                    }
                }
            }

            // 2. Block Filters → Shitty ones!
            item { SectionHeader(stringResource(R.string.settings_group_filters), modifier = Modifier.padding(horizontal = 0.dp)) }
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // Keywords
                        Text(stringResource(R.string.settings_blocked_keywords), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = kwInput,
                                onValueChange = { kwInput = it },
                                placeholder = { Text(stringResource(R.string.settings_add_keyword_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = {
                                    if (kwInput.isNotBlank()) {
                                        viewModel.addPattern(kwInput, BlockedPatternKind.KEYWORD)
                                        kwInput = ""
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(12.dp))
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.blockedKeywords.forEach { item ->
                                InputChip(
                                    selected = false,
                                    onClick = { viewModel.removePattern(item.id) },
                                    label = { Text(item.pattern) },
                                    trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                )
                            }
                        }

                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder)

                        // Prefixes
                        Text(stringResource(R.string.settings_blocked_prefixes), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = pfxInput,
                                onValueChange = { pfxInput = it },
                                placeholder = { Text(stringResource(R.string.settings_add_prefix_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = {
                                    if (pfxInput.isNotBlank()) {
                                        viewModel.addPattern(pfxInput, BlockedPatternKind.PREFIX)
                                        pfxInput = ""
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(12.dp))
                            }
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            state.blockedPrefixes.forEach { item ->
                                InputChip(
                                    selected = false,
                                    onClick = { viewModel.removePattern(item.id) },
                                    label = { Text("${item.pattern}*") },
                                    trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                )
                            }
                        }

                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder)

                        // Specific blocked numbers
                        Text(stringResource(R.string.settings_blocked_numbers), style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = numInput,
                                onValueChange = { numInput = it },
                                placeholder = { Text(stringResource(R.string.settings_add_number_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = {
                                    if (numInput.isNotBlank()) {
                                        viewModel.addPattern(numInput, BlockedPatternKind.NUMBER)
                                        numInput = ""
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(12.dp))
                            }
                        }
                        if (state.blockedNumbers.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                state.blockedNumbers.forEach { item ->
                                    InputChip(
                                        selected = false,
                                        onClick = { viewModel.removePattern(item.id) },
                                        label = { Text(item.pattern) },
                                        trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )
                                }
                            }
                        }

                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder)

                        // Attention Score threshold
                        CompactSwitchRow(
                            title = stringResource(R.string.settings_auto_attention),
                            subtitle = stringResource(R.string.settings_auto_attention_desc),
                            checked = state.prefs.autoMoveLowAttention,
                            onCheckedChange = viewModel::setAutoAttention
                        )
                        if (state.prefs.autoMoveLowAttention) {
                            Text(
                                stringResource(R.string.settings_attention_threshold, state.prefs.attentionThreshold),
                                style = MaterialTheme.typography.bodySmall,
                                color = AMessageTheme.semantic.cherryAccent
                            )
                            Slider(
                                value = state.prefs.attentionThreshold.toFloat(),
                                onValueChange = { viewModel.setAttentionThreshold(it.toInt()) },
                                valueRange = 10f..80f
                            )
                        }

                        Button(
                            onClick = viewModel::rescanExisting,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(stringResource(R.string.action_rescan))
                        }
                    }
                }
            }

            // 3. Tags
            item { SectionHeader(stringResource(R.string.settings_group_tags), modifier = Modifier.padding(horizontal = 0.dp)) }
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = tagInput,
                                onValueChange = { tagInput = it },
                                placeholder = { Text(stringResource(R.string.settings_add_tag_hint)) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Surface(
                                onClick = {
                                    if (tagInput.isNotBlank()) {
                                        viewModel.addTag(tagInput)
                                        tagInput = ""
                                    }
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            ) {
                                Icon(Icons.Outlined.Add, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimary, modifier = Modifier.padding(12.dp))
                            }
                        }
                        if (state.tags.isNotEmpty()) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                state.tags.forEach { tag ->
                                    InputChip(
                                        selected = false,
                                        onClick = { viewModel.deleteTag(tag.id) },
                                        label = { Text("#${tag.name}") },
                                        trailingIcon = { Icon(Icons.Outlined.Close, contentDescription = null, modifier = Modifier.size(14.dp)) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 4. Appearance & Language
            item { SectionHeader(stringResource(R.string.settings_group_appearance), modifier = Modifier.padding(horizontal = 0.dp)) }
            item {
                EditorialCard {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(R.string.settings_theme), style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ThemeMode.entries.forEach { mode ->
                                val res = when (mode) {
                                    ThemeMode.SYSTEM -> R.string.settings_theme_system
                                    ThemeMode.LIGHT -> R.string.settings_theme_light
                                    ThemeMode.DARK -> R.string.settings_theme_dark
                                }
                                FilterChip(selected = state.prefs.themeMode == mode, onClick = { viewModel.setTheme(mode) }, label = { Text(stringResource(res)) })
                            }
                        }
                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder)
                        Text(stringResource(R.string.settings_language), style = MaterialTheme.typography.titleSmall)
                        Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SupportedLanguage.entries.forEach { lang ->
                                FilterChip(selected = state.prefs.language == lang, onClick = { viewModel.setLanguage(lang) }, label = { Text(lang.nativeLabel) })
                            }
                        }
                    }
                }
            }

            // 5. SMS & Privacy
            item { SectionHeader(stringResource(R.string.settings_group_sms), modifier = Modifier.padding(horizontal = 0.dp)) }
            item {
                EditorialCard {
                    Column {
                        RowItem(
                            icon = Icons.Outlined.Sms,
                            title = stringResource(R.string.settings_default_sms),
                            subtitle = stringResource(if (state.isDefaultSmsApp) R.string.settings_default_sms_active else R.string.settings_default_sms_inactive),
                            onClick = { SmsRoleHelper.createRequestDefaultSmsIntent(context)?.let { roleLauncher.launch(it) } }
                        )
                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder, modifier = Modifier.padding(start = 52.dp))
                        RowItem(icon = Icons.Outlined.Sync, title = stringResource(R.string.settings_sync_now), onClick = viewModel::syncSms)
                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder, modifier = Modifier.padding(start = 52.dp))
                        RowItem(icon = Icons.Outlined.Security, title = stringResource(R.string.settings_encryption), subtitle = state.prefs.encryptionStatus, onClick = {})
                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder, modifier = Modifier.padding(start = 52.dp))
                        Column(modifier = Modifier.padding(16.dp)) {
                            CompactSwitchRow(
                                title = stringResource(R.string.settings_app_lock),
                                subtitle = if (!state.canUseBiometric) stringResource(R.string.settings_app_lock_unavailable) else null,
                                checked = state.prefs.appLockEnabled,
                                onCheckedChange = viewModel::setAppLockEnabled
                            )
                        }
                    }
                }
            }

            // 6. About & Creator (Aram + Buy me a coffee)
            item { SectionHeader(stringResource(R.string.settings_group_about), modifier = Modifier.padding(horizontal = 0.dp)) }
            item {
                EditorialCard {
                    Column {
                        RowItem(
                            icon = Icons.Outlined.PersonOutline,
                            title = stringResource(R.string.settings_about_creator),
                            subtitle = stringResource(R.string.creator_attributed, AppConfig.CREATOR_DISPLAY_NAME),
                            onClick = onOpenAboutCreator
                        )
                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder, modifier = Modifier.padding(start = 52.dp))
                        RowItem(
                            icon = Icons.Outlined.Coffee,
                            title = stringResource(R.string.settings_buy_coffee),
                            subtitle = stringResource(R.string.settings_buy_coffee_subtitle),
                            onClick = { showSupportDialog = true }
                        )
                        HorizontalDivider(color = AMessageTheme.semantic.subtleBorder, modifier = Modifier.padding(start = 52.dp))
                        RowItem(
                            icon = Icons.Outlined.Info,
                            title = stringResource(R.string.settings_about_app),
                            subtitle = stringResource(R.string.about_version, AppConfig.VERSION_NAME, AppConfig.VERSION_CODE),
                            onClick = onOpenAboutApp
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(24.dp)) }
        }
    }

    if (showSupportDialog) {
        BuyMeACoffeeDialog(onDismiss = { showSupportDialog = false })
    }
}

@Composable
private fun RowItem(icon: ImageVector, title: String, subtitle: String? = null, onClick: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = AMessageTheme.semantic.cherryAccent, modifier = Modifier.size(22.dp))
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AMessageTheme.semantic.mutedText)
        }
        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = AMessageTheme.semantic.mutedText)
    }
}

@Composable
private fun CompactSwitchRow(title: String, subtitle: String? = null, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Medium))
            if (!subtitle.isNullOrBlank()) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = AMessageTheme.semantic.mutedText)
        }
        Spacer(modifier = Modifier.width(10.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
