package app.amessage.android.features.shitty

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.AutoFixHigh
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.amessage.android.R
import app.amessage.android.core.common.DateFormatUtils
import app.amessage.android.core.design.AMessageSpacing
import app.amessage.android.core.design.AMessageTheme
import app.amessage.android.core.design.InitialsAvatar
import app.amessage.android.core.design.SubtleTagPill
import app.amessage.android.core.localization.BidiUtils
import app.amessage.android.data.repositories.MessageRepository
import app.amessage.android.domain.models.Conversation
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ShittyOnesUiState(
    val conversations: List<Conversation> = emptyList(),
    val statusMessage: String? = null
)

@HiltViewModel
class ShittyOnesViewModel @Inject constructor(
    private val repository: MessageRepository
) : ViewModel() {
    private val statusMsg = MutableStateFlow<String?>(null)

    val uiState: StateFlow<ShittyOnesUiState> = combine(
        repository.observeShittyConversations(),
        statusMsg
    ) { list, msg ->
        ShittyOnesUiState(list, msg)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), ShittyOnesUiState())

    fun rescan() = viewModelScope.launch {
        val moved = repository.rescanAndFilterAllMessages()
        statusMsg.value = "RESCAN:$moved"
    }

    fun restore(conv: Conversation) = viewModelScope.launch {
        repository.restoreConversationFromShitty(conv.id)
    }

    fun whitelist(conv: Conversation) = viewModelScope.launch {
        repository.toggleWhitelistConversation(conv.id, true)
    }

    fun delete(conv: Conversation) = viewModelScope.launch {
        repository.moveConversationToTrash(conv.id)
    }

    fun clearStatus() {
        statusMsg.value = null
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShittyOnesScreen(
    onBack: () -> Unit,
    onOpenConversation: (String) -> Unit,
    viewModel: ShittyOnesViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.statusMessage) {
        val raw = state.statusMessage ?: return@LaunchedEffect
        if (raw.startsWith("RESCAN:")) {
            val count = raw.removePrefix("RESCAN:").toIntOrNull() ?: 0
            snackbarHostState.showSnackbar(context.getString(R.string.banner_rescan_result, count))
        }
        viewModel.clearStatus()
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
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = stringResource(R.string.action_back))
                    }
                },
                title = {
                    Column {
                        Text(
                            stringResource(R.string.shitty_ones_title),
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            stringResource(R.string.shitty_ones_count, state.conversations.size),
                            style = MaterialTheme.typography.labelSmall,
                            color = AMessageTheme.semantic.mutedText
                        )
                    }
                },
                actions = {
                    TextButton(onClick = viewModel::rescan) {
                        Icon(Icons.Outlined.AutoFixHigh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_rescan))
                    }
                }
            )
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            Surface(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AMessageSpacing.lg, vertical = 6.dp),
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.colorScheme.surfaceContainer
            ) {
                Text(
                    text = stringResource(R.string.shitty_ones_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = AMessageTheme.semantic.mutedText,
                    modifier = Modifier.padding(14.dp)
                )
            }

            if (state.conversations.isEmpty()) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.shitty_ones_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AMessageTheme.semantic.mutedText
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(state.conversations, key = { it.id }) { conv ->
                        Surface(
                            onClick = { onOpenConversation(conv.id) },
                            color = MaterialTheme.colorScheme.background
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = AMessageSpacing.lg, vertical = 12.dp)
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    InitialsAvatar(label = conv.displayName, size = 42.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Text(
                                                text = BidiUtils.isolateAuto(conv.displayName),
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = DateFormatUtils.formatConversationTime(conv.lastMessageTimestamp),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = AMessageTheme.semantic.mutedText
                                            )
                                        }
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = BidiUtils.isolateAuto(conv.lastMessagePreview),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = AMessageTheme.semantic.mutedText,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    val reasonLabel = conv.lastDecisionReason?.takeIf { it.isNotBlank() }
                                        ?: "Attention: ${conv.attentionScore.toInt()}"
                                    SubtleTagPill(label = reasonLabel, modifier = Modifier.weight(1f, fill = false))
                                    Row {
                                        IconButton(onClick = { viewModel.restore(conv) }, modifier = Modifier.size(36.dp)) {
                                            Icon(Icons.Outlined.Restore, contentDescription = stringResource(R.string.action_restore), modifier = Modifier.size(18.dp), tint = AMessageTheme.semantic.cherryAccent)
                                        }
                                        IconButton(onClick = { viewModel.whitelist(conv) }, modifier = Modifier.size(36.dp)) {
                                            Icon(Icons.Outlined.VerifiedUser, contentDescription = stringResource(R.string.action_trust), modifier = Modifier.size(18.dp), tint = AMessageTheme.semantic.success)
                                        }
                                        IconButton(onClick = { viewModel.delete(conv) }, modifier = Modifier.size(36.dp)) {
                                            Icon(Icons.Outlined.DeleteOutline, contentDescription = stringResource(R.string.action_delete), modifier = Modifier.size(18.dp), tint = AMessageTheme.semantic.mutedText)
                                        }
                                    }
                                }
                            }
                        }
                        HorizontalDivider(
                            modifier = Modifier.padding(horizontal = 16.dp),
                            thickness = 0.6.dp,
                            color = AMessageTheme.semantic.subtleBorder
                        )
                    }
                }
            }
        }
    }
}
