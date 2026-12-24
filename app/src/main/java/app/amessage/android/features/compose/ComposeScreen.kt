package app.amessage.android.features.compose

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.amessage.android.R
import app.amessage.android.core.common.TextUtilities
import app.amessage.android.core.design.AMessageSpacing
import app.amessage.android.core.design.AMessageTheme
import app.amessage.android.core.design.InitialsAvatar
import app.amessage.android.core.localization.BidiUtils
import app.amessage.android.data.contacts.AndroidContactsRepository
import app.amessage.android.data.repositories.MessageRepository
import app.amessage.android.data.sms.SimSubscriptionHelper
import app.amessage.android.domain.models.ContactItem
import app.amessage.android.domain.models.MessageSource
import app.amessage.android.domain.models.SimInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ComposeUiState(
    val recipient: String = "",
    val body: String = "",
    val contacts: List<ContactItem> = emptyList(),
    val availableSims: List<SimInfo> = emptyList(),
    val selectedSimId: Int = -1,
    val isSending: Boolean = false,
    val error: String? = null
)

@HiltViewModel
class ComposeViewModel @Inject constructor(
    private val repository: MessageRepository,
    private val contactsRepository: AndroidContactsRepository,
    private val simHelper: SimSubscriptionHelper
) : ViewModel() {
    private val _state = MutableStateFlow(ComposeUiState())
    val state: StateFlow<ComposeUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val draft = repository.getDraft(NEW_DRAFT_KEY)
            val contacts = contactsRepository.loadContacts().filter { it.phoneNumbers.isNotEmpty() }
            val sims = simHelper.getActiveSims()
            _state.value = _state.value.copy(
                recipient = draft?.recipientAddress.orEmpty(),
                body = draft?.body.orEmpty(),
                contacts = contacts,
                availableSims = sims,
                selectedSimId = sims.firstOrNull()?.subscriptionId ?: -1
            )
        }
    }

    fun applyInitials(recipient: String?, body: String?) {
        if (!recipient.isNullOrBlank() || !body.isNullOrBlank()) {
            _state.value = _state.value.copy(
                recipient = recipient ?: _state.value.recipient,
                body = body ?: _state.value.body
            )
        }
    }

    fun updateRecipient(v: String) {
        _state.value = _state.value.copy(recipient = v)
        persistDraft()
    }

    fun updateBody(v: String) {
        _state.value = _state.value.copy(body = v)
        persistDraft()
    }

    fun selectSim(subId: Int) {
        _state.value = _state.value.copy(selectedSimId = subId)
    }

    fun clearError() {
        _state.value = _state.value.copy(error = null)
    }

    fun send(onConversationReady: (String) -> Unit) {
        val current = _state.value
        if (current.isSending) return
        viewModelScope.launch {
            _state.value = current.copy(isSending = true, error = null)
            val result = repository.sendOutgoingSms(current.recipient, current.body, current.selectedSimId)
            repository.clearDraft(NEW_DRAFT_KEY)
            if (result.isSuccess) onConversationReady(result.getOrThrow())
            else _state.value = _state.value.copy(isSending = false, error = result.exceptionOrNull()?.message)
        }
    }

    fun schedule(delayMinutes: Long, onDone: () -> Unit) {
        val current = _state.value
        if (current.recipient.isBlank() || current.body.isBlank()) return
        repository.scheduleOutgoingSms(current.recipient, current.body, delayMinutes, current.selectedSimId)
        viewModelScope.launch { repository.clearDraft(NEW_DRAFT_KEY) }
        onDone()
    }

    private fun persistDraft() {
        val s = _state.value
        viewModelScope.launch {
            repository.saveDraft(NEW_DRAFT_KEY, s.recipient, s.body, MessageSource.SMS, s.selectedSimId)
        }
    }

    companion object {
        const val NEW_DRAFT_KEY = "compose_new_draft"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ComposeScreen(
    initialRecipient: String? = null,
    initialBody: String? = null,
    onBack: () -> Unit,
    onSentNavigate: (String) -> Unit,
    viewModel: ComposeViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var showSchedule by remember { mutableStateOf(false) }

    LaunchedEffect(initialRecipient, initialBody) {
        viewModel.applyInitials(initialRecipient, initialBody)
    }
    LaunchedEffect(state.error) {
        state.error?.let { snackbarHostState.showSnackbar(it); viewModel.clearError() }
    }

    val suggestions = remember(state.recipient, state.contacts) {
        val q = state.recipient.trim()
        if (q.isEmpty()) state.contacts.take(12)
        else state.contacts.filter { c ->
            c.displayName.contains(q, ignoreCase = true) || c.phoneNumbers.any { it.contains(q) }
        }.take(12)
    }
    val (chars, segments) = TextUtilities.estimateSmsSegments(state.body)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets.safeDrawing,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back), tint = MaterialTheme.colorScheme.onBackground)
                    }
                },
                title = { Text(stringResource(R.string.compose_title), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)) }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding).imePadding()) {
            // Minimal iMessage "To:" bar
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.compose_to_label), style = MaterialTheme.typography.bodyLarge, color = AMessageTheme.semantic.mutedText)
                Spacer(modifier = Modifier.width(8.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (state.recipient.isEmpty()) {
                        Text(stringResource(R.string.compose_recipient_hint), style = MaterialTheme.typography.bodyLarge, color = AMessageTheme.semantic.mutedText.copy(alpha = 0.6f))
                    }
                    BasicTextField(
                        value = state.recipient,
                        onValueChange = viewModel::updateRecipient,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                        cursorBrush = SolidColor(AMessageTheme.semantic.cherryAccent),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            HorizontalDivider(thickness = 0.6.dp, color = AMessageTheme.semantic.subtleBorder)

            // Contact suggestions
            LazyColumn(modifier = Modifier.weight(1f)) {
                items(suggestions, key = { it.id }) { contact ->
                    val number = contact.phoneNumbers.firstOrNull() ?: return@items
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.updateRecipient(number) }
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        InitialsAvatar(label = contact.displayName, size = 38.dp)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(BidiUtils.isolateAuto(contact.displayName), style = MaterialTheme.typography.titleSmall)
                            Text(BidiUtils.isolateLtr(number), style = MaterialTheme.typography.bodySmall, color = AMessageTheme.semantic.mutedText)
                        }
                    }
                    HorizontalDivider(modifier = Modifier.padding(start = 66.dp), thickness = 0.5.dp, color = AMessageTheme.semantic.subtleBorder)
                }
            }

            if (state.availableSims.size > 1) {
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    state.availableSims.forEach { sim ->
                        FilterChip(
                            selected = state.selectedSimId == sim.subscriptionId,
                            onClick = { viewModel.selectSim(sim.subscriptionId) },
                            label = { Text(stringResource(R.string.compose_sim_label, sim.slotIndex + 1)) }
                        )
                    }
                }
            }

            // Pill SMS composer at bottom (safely above gesture bar!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = { showSchedule = true },
                    enabled = state.recipient.isNotBlank() && state.body.isNotBlank()
                ) {
                    Icon(Icons.Outlined.Schedule, contentDescription = stringResource(R.string.action_schedule), tint = AMessageTheme.semantic.mutedText)
                }
                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        modifier = Modifier.padding(start = 14.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(modifier = Modifier.weight(1f)) {
                            if (state.body.isEmpty()) {
                                Text(stringResource(R.string.conversation_type_message), style = MaterialTheme.typography.bodyMedium, color = AMessageTheme.semantic.mutedText)
                            }
                            BasicTextField(
                                value = state.body,
                                onValueChange = viewModel::updateBody,
                                maxLines = 4,
                                textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
                                cursorBrush = SolidColor(AMessageTheme.semantic.cherryAccent),
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                            )
                        }
                        if (state.body.isNotBlank()) {
                            Text(
                                stringResource(R.string.compose_segment_info, chars, segments),
                                style = MaterialTheme.typography.labelSmall,
                                color = AMessageTheme.semantic.mutedText,
                                modifier = Modifier.padding(end = 6.dp)
                            )
                        }
                        Surface(
                            onClick = { viewModel.send(onSentNavigate) },
                            enabled = state.recipient.isNotBlank() && state.body.isNotBlank() && !state.isSending,
                            shape = CircleShape,
                            color = if (state.recipient.isNotBlank() && state.body.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Outlined.ArrowUpward, contentDescription = stringResource(R.string.action_send), modifier = Modifier.size(18.dp), tint = MaterialTheme.colorScheme.onPrimary)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSchedule) {
        AlertDialog(
            onDismissRequest = { showSchedule = false },
            title = { Text(stringResource(R.string.compose_schedule_title)) },
            text = {
                Column {
                    listOf(
                        R.string.compose_schedule_15m to 15L,
                        R.string.compose_schedule_1h to 60L,
                        R.string.compose_schedule_3h to 180L,
                        R.string.compose_schedule_tomorrow to 720L
                    ).forEach { (res, mins) ->
                        TextButton(onClick = { showSchedule = false; viewModel.schedule(mins, onBack) }, modifier = Modifier.fillMaxWidth()) {
                            Text(stringResource(res))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { showSchedule = false }) { Text(stringResource(R.string.action_cancel)) } }
        )
    }
}
