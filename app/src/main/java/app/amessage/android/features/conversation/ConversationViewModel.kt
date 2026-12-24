package app.amessage.android.features.conversation

import android.content.Context
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.amessage.android.core.preferences.UserPreferencesRepository
import app.amessage.android.data.repositories.MessageRepository
import app.amessage.android.data.sms.SimSubscriptionHelper
import app.amessage.android.domain.models.Conversation
import app.amessage.android.domain.models.Message
import app.amessage.android.domain.models.MessageSource
import app.amessage.android.domain.models.SimInfo
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ConversationUiState(
    val conversation: Conversation? = null,
    val messages: List<Message> = emptyList(),
    val searchQuery: String = "",
    val draftText: String = "",
    val availableSims: List<SimInfo> = emptyList(),
    val selectedSimId: Int = -1,
    val sendError: String? = null,
    val statusNotice: String? = null,
    val isSending: Boolean = false
)

@HiltViewModel
class ConversationViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    @ApplicationContext private val context: Context,
    private val repository: MessageRepository,
    private val simHelper: SimSubscriptionHelper,
    private val preferencesRepository: UserPreferencesRepository
) : ViewModel() {
    val conversationId: String = checkNotNull(savedStateHandle["conversationId"])

    private val searchQuery = MutableStateFlow("")
    private val draftText = MutableStateFlow("")
    private val selectedSimId = MutableStateFlow(-1)
    private val sendError = MutableStateFlow<String?>(null)
    private val statusNotice = MutableStateFlow<String?>(null)
    private val isSending = MutableStateFlow(false)
    private val sims = MutableStateFlow<List<SimInfo>>(emptyList())

    val uiState: StateFlow<ConversationUiState> = combine(
        repository.observeConversation(conversationId),
        repository.observeMessages(conversationId),
        searchQuery,
        draftText,
        combine(sims, selectedSimId, sendError, combine(isSending, statusNotice) { a, b -> a to b }) { s, id, err, pair ->
            Quad(s, id, err, pair)
        }
    ) { conv, msgs, q, draft, quad ->
        val filtered = if (q.isBlank()) msgs else msgs.filter { it.body.contains(q, ignoreCase = true) }
        ConversationUiState(
            conversation = conv,
            messages = filtered,
            searchQuery = q,
            draftText = draft,
            availableSims = quad.first,
            selectedSimId = quad.second,
            sendError = quad.third,
            isSending = quad.fourth.first,
            statusNotice = quad.fourth.second
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ConversationUiState())

    init {
        viewModelScope.launch {
            repository.markConversationRead(conversationId)
            repository.getDraft(conversationId)?.let { draftText.value = it.body }
            val prefs = preferencesRepository.preferences.first()
            selectedSimId.value = prefs.defaultSimSubscriptionId
            sims.value = simHelper.getActiveSims()
        }
    }

    fun updateSearch(query: String) {
        searchQuery.value = query
    }

    fun updateDraft(text: String) {
        draftText.value = text
        viewModelScope.launch {
            val peer = uiState.value.conversation?.peerAddress.orEmpty()
            repository.saveDraft(conversationId, peer, text, MessageSource.SMS, selectedSimId.value)
        }
    }

    fun selectSim(simId: Int) {
        selectedSimId.value = simId
    }

    fun clearNotices() {
        sendError.value = null
        statusNotice.value = null
    }

    fun sendMessage(overrideBody: String? = null) {
        val text = (overrideBody ?: draftText.value).trim()
        val recipient = uiState.value.conversation?.peerAddress.orEmpty()
        if (text.isEmpty() || recipient.isEmpty() || isSending.value) return
        viewModelScope.launch {
            isSending.value = true
            try {
                val res = repository.sendOutgoingSms(recipient, text, selectedSimId.value)
                if (overrideBody == null) draftText.value = ""
                if (res.isFailure) {
                    sendError.value = res.exceptionOrNull()?.message
                }
            } finally {
                isSending.value = false
            }
        }
    }

    fun scheduleMessage(delayMinutes: Long) {
        val text = draftText.value.trim()
        val recipient = uiState.value.conversation?.peerAddress.orEmpty()
        if (text.isEmpty() || recipient.isEmpty()) return
        repository.scheduleOutgoingSms(recipient, text, delayMinutes, selectedSimId.value)
        draftText.value = ""
        viewModelScope.launch { repository.clearDraft(conversationId) }
        statusNotice.value = "SCHEDULED"
    }

    fun reactToMessage(msg: Message, emoji: String) = viewModelScope.launch {
        val next = if (msg.localReaction == emoji) null else emoji
        repository.setLocalReaction(msg.id, next)
    }

    fun toggleWhitelist() = viewModelScope.launch {
        val conv = uiState.value.conversation ?: return@launch
        repository.toggleWhitelistConversation(conv.id, !conv.isWhitelisted)
    }

    fun togglePin() = viewModelScope.launch {
        val conv = uiState.value.conversation ?: return@launch
        repository.togglePinConversation(conv.id, !conv.isPinned)
    }

    fun moveToShitty(onDone: () -> Unit) = viewModelScope.launch {
        repository.moveConversationToShitty(conversationId, "Moved by you")
        onDone()
    }

    fun trashMessage(msg: Message) = viewModelScope.launch {
        repository.moveMessageToTrash(msg.id)
    }

    fun blockPeer(onDone: () -> Unit) = viewModelScope.launch {
        val peer = uiState.value.conversation ?: return@launch
        repository.addBlockedSender(peer.peerAddress, "Blocked from conversation")
        onDone()
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
