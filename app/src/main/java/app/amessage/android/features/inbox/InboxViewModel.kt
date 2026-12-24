package app.amessage.android.features.inbox

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.amessage.android.core.permissions.SmsRoleHelper
import app.amessage.android.data.repositories.MessageRepository
import app.amessage.android.domain.models.BuiltInCategories
import app.amessage.android.domain.models.Conversation
import app.amessage.android.domain.models.TagItem
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class MinimalInboxFilter {
    ALL,
    UNREAD,
    PINNED,
    WHITELIST,
    OTP
}

data class InboxUiState(
    val conversations: List<Conversation> = emptyList(),
    val unreadTotal: Int = 0,
    val shittyCount: Int = 0,
    val searchQuery: String = "",
    val selectedFilter: MinimalInboxFilter = MinimalInboxFilter.ALL,
    val selectedTag: String? = null,
    val tags: List<TagItem> = emptyList(),
    val isDefaultSmsApp: Boolean = false,
    val isSyncing: Boolean = false,
    val statusMessage: String? = null,
    val simLabels: Map<Int, String> = emptyMap()
)

@HiltViewModel
class InboxViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: MessageRepository,
    private val simHelper: app.amessage.android.data.sms.SimSubscriptionHelper
) : ViewModel() {
    private val selectedFilter = MutableStateFlow(MinimalInboxFilter.ALL)
    private val selectedTag = MutableStateFlow<String?>(null)
    private val searchQuery = MutableStateFlow("")
    private val isDefaultSmsApp = MutableStateFlow(SmsRoleHelper.isDefaultSmsApp(context))
    private val isSyncing = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val simLabels = MutableStateFlow<Map<Int, String>>(emptyMap())

    init {
        refreshSims()
    }

    fun refreshSims() {
        val sims = simHelper.getActiveSims()
        simLabels.value = sims.associate { it.subscriptionId to "SIM ${it.slotIndex + 1}" }
    }

    private val filterInputs = combine(selectedFilter, selectedTag, searchQuery) { f, t, q ->
        Triple(f, t, q)
    }

    val uiState: StateFlow<InboxUiState> = combine(
        repository.observeInboxConversations(),
        repository.observeShittyCount(),
        repository.observeTotalUnread(),
        repository.observeTags(),
        combine(filterInputs, isDefaultSmsApp, isSyncing, combine(statusMessage, simLabels) { m, s -> m to s }) { fi, isDef, sync, pair ->
            Quad(fi, isDef, sync, pair)
        }
    ) { inbox, shittyCount, unread, tags, quad ->
        val (filter, tag, query) = quad.first
        val q = query.trim()
        val filtered = inbox.filter { conv ->
            val matchesQuery = q.isEmpty() ||
                conv.displayName.contains(q, ignoreCase = true) ||
                conv.peerAddress.contains(q, ignoreCase = true) ||
                conv.lastMessagePreview.contains(q, ignoreCase = true)
            val matchesFilter = when {
                tag != null -> conv.categoryId.equals(tag, ignoreCase = true) ||
                    conv.lastMessagePreview.contains(tag, ignoreCase = true)
                filter == MinimalInboxFilter.ALL -> true
                filter == MinimalInboxFilter.UNREAD -> conv.unreadCount > 0
                filter == MinimalInboxFilter.PINNED -> conv.isPinned
                filter == MinimalInboxFilter.WHITELIST -> conv.isWhitelisted || conv.isTrusted
                filter == MinimalInboxFilter.OTP -> conv.categoryId == BuiltInCategories.OTP
                else -> true
            }
            matchesQuery && matchesFilter
        }
        InboxUiState(
            conversations = filtered,
            unreadTotal = unread,
            shittyCount = shittyCount,
            searchQuery = query,
            selectedFilter = filter,
            selectedTag = tag,
            tags = tags,
            isDefaultSmsApp = quad.second,
            isSyncing = quad.third,
            statusMessage = quad.fourth.first,
            simLabels = quad.fourth.second
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), InboxUiState())

    fun refreshDefaultSmsStatus() {
        isDefaultSmsApp.value = SmsRoleHelper.isDefaultSmsApp(context)
    }

    fun updateSearch(q: String) {
        searchQuery.value = q
    }

    fun selectFilter(filter: MinimalInboxFilter) {
        selectedTag.value = null
        selectedFilter.value = filter
    }

    fun selectTag(tagName: String) {
        selectedTag.value = if (selectedTag.value == tagName) null else tagName
    }

    fun syncAndFilter() {
        if (isSyncing.value) return
        viewModelScope.launch {
            isSyncing.value = true
            try {
                val synced = repository.syncFromDeviceTelephony()
                val moved = repository.rescanAndFilterAllMessages()
                statusMessage.value = "SYNC:$synced:$moved"
            } finally {
                isSyncing.value = false
            }
        }
    }

    fun clearStatusMessage() {
        statusMessage.value = null
    }

    fun togglePin(conv: Conversation) = viewModelScope.launch {
        repository.togglePinConversation(conv.id, !conv.isPinned)
    }

    fun toggleWhitelist(conv: Conversation) = viewModelScope.launch {
        repository.toggleWhitelistConversation(conv.id, !conv.isWhitelisted)
    }

    fun moveToShitty(conv: Conversation) = viewModelScope.launch {
        repository.moveConversationToShitty(conv.id, "Moved to Shitty ones by you")
    }

    fun markReadToggle(conv: Conversation) = viewModelScope.launch {
        if (conv.unreadCount > 0) repository.markConversationRead(conv.id)
        else repository.markConversationUnread(conv.id)
    }

    fun deleteToTrash(conv: Conversation) = viewModelScope.launch {
        repository.moveConversationToTrash(conv.id)
    }

    private data class Quad<A, B, C, D>(val first: A, val second: B, val third: C, val fourth: D)
}
