package app.amessage.android.features.conversation

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.browser.customtabs.CustomTabsIntent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.ArrowUpward
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.SimCard
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.amessage.android.R
import app.amessage.android.ai.spam.SuspiciousLinkAnalyzer
import app.amessage.android.core.common.DateFormatUtils
import app.amessage.android.core.common.TextUtilities
import app.amessage.android.core.design.AMessageTheme
import app.amessage.android.core.design.InitialsAvatar
import app.amessage.android.domain.models.DeliveryStatus
import app.amessage.android.domain.models.Message
import app.amessage.android.domain.models.MessageDirection
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ConversationScreen(
    onBack: () -> Unit,
    onForwardText: (String) -> Unit,
    viewModel: ConversationViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val listState = rememberLazyListState()

    var showSearch by remember { mutableStateOf(false) }
    var showOverflow by remember { mutableStateOf(false) }
    var showExtrasDrawer by remember { mutableStateOf(false) }
    var showScheduleDialog by remember { mutableStateOf(false) }
    var explainMessage by remember { mutableStateOf<Message?>(null) }
    var warningUrl by remember { mutableStateOf<Pair<String, String>?>(null) }

    val simLabelMap = remember(state.availableSims) {
        state.availableSims.associate { it.subscriptionId to "SIM ${it.slotIndex + 1}" }
    }

    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            listState.animateScrollToItem(state.messages.lastIndex)
        }
    }

    LaunchedEffect(state.sendError, state.statusNotice) {
        state.sendError?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearNotices()
        }
        if (state.statusNotice == "SCHEDULED") {
            snackbarHostState.showSnackbar(context.getString(R.string.compose_scheduled_ok))
            viewModel.clearNotices()
        }
    }

    val emojis = listOf("❤️", "👍", "😂", "😊", "🙏", "🔥", "🎉", "✅", "😍", "😮", "🤝", "☕")
    val stickers = listOf(
        "👋 Salam!" to "👋 سلام!",
        "❤️ Love you" to "❤️",
        "🎉 Congrats!" to "🎉 تبریک!",
        "🙏 Thanks!" to "🙏 مرسی!",
        "☕ Coffee?" to "☕ قهوه؟",
        "🚗 On my way" to "🚗 تو راهم",
        "👌 Got it" to "👌 حله",
        "🌙 Good night" to "🌙 شب بخیر"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding().imePadding()
            )
        }
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
        ) {
            // Clean One UI top header — completely safe below camera cutout & status bar!
            Surface(
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(60.dp)
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = onBack) {
                        Icon(
                            Icons.AutoMirrored.Outlined.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                    }
                    state.conversation?.let { conv ->
                        InitialsAvatar(label = conv.displayName, size = 38.dp, accent = conv.isWhitelisted)
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = conv.displayName,
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontWeight = FontWeight.SemiBold,
                                    textDirection = TextDirection.ContentOrLtr
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            val peerSub = buildString {
                                append(conv.peerAddress)
                                simLabelMap[conv.simSubscriptionId]?.let { append(" · $it") }
                            }
                            Text(
                                text = peerSub,
                                style = MaterialTheme.typography.labelSmall,
                                color = AMessageTheme.semantic.mutedText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(onClick = viewModel::toggleWhitelist) {
                            Icon(
                                imageVector = if (conv.isWhitelisted) Icons.Outlined.NotificationsActive else Icons.Outlined.NotificationsOff,
                                contentDescription = stringResource(
                                    if (conv.isWhitelisted) R.string.action_whitelist_on else R.string.action_whitelist_off
                                ),
                                tint = if (conv.isWhitelisted) AMessageTheme.semantic.cherryAccent else AMessageTheme.semantic.mutedText
                            )
                        }
                    }
                    Box {
                        IconButton(onClick = { showOverflow = true }) {
                            Icon(Icons.Outlined.MoreVert, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                        }
                        DropdownMenu(expanded = showOverflow, onDismissRequest = { showOverflow = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_search)) },
                                leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                                onClick = { showOverflow = false; showSearch = !showSearch }
                            )
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (state.conversation?.isPinned == true) R.string.action_unpin else R.string.action_pin
                                        )
                                    )
                                },
                                leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                                onClick = { showOverflow = false; viewModel.togglePin() }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_move_shitty)) },
                                leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                                onClick = { showOverflow = false; viewModel.moveToShitty(onBack) }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.action_block_sender), color = AMessageTheme.semantic.danger) },
                                leadingIcon = { Icon(Icons.Outlined.Block, contentDescription = null, tint = AMessageTheme.semantic.danger) },
                                onClick = { showOverflow = false; viewModel.blockPeer(onBack) }
                            )
                        }
                    }
                }
            }
            HorizontalDivider(thickness = 0.6.dp, color = AMessageTheme.semantic.subtleBorder)

            if (showSearch) {
                OutlinedTextField(
                    value = state.searchQuery,
                    onValueChange = viewModel::updateSearch,
                    placeholder = { Text(stringResource(R.string.conversation_search_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            // Messages list
            if (state.messages.isEmpty()) {
                Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.conversation_no_messages),
                        style = MaterialTheme.typography.bodyMedium,
                        color = AMessageTheme.semantic.mutedText
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(state.messages, key = { _, m -> m.id }) { index, msg ->
                        val showDate = index == 0 ||
                            !DateFormatUtils.isSameDay(state.messages[index - 1].timestamp, msg.timestamp)
                        if (showDate) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                                ) {
                                    Text(
                                        text = DateFormatUtils.formatDayHeader(msg.timestamp),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = AMessageTheme.semantic.mutedText,
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                                    )
                                }
                            }
                        }

                        OneUiMessageBubble(
                            message = msg,
                            simLabel = simLabelMap[msg.simSubscriptionId],
                            onReact = { emoji -> viewModel.reactToMessage(msg, emoji) },
                            onCopy = {
                                copyToClipboard(context, msg.body)
                                scope.launch { snackbarHostState.showSnackbar(context.getString(R.string.action_copy)) }
                            },
                            onCopyOtp = { otp ->
                                copyToClipboard(context, otp)
                                scope.launch { snackbarHostState.showSnackbar("${context.getString(R.string.otp_copied)}: $otp") }
                            },
                            onForward = { onForwardText(msg.body) },
                            onExplain = { explainMessage = msg },
                            onMoveShitty = { viewModel.moveToShitty(onBack) },
                            onDelete = { viewModel.trashMessage(msg) },
                            onLinkClick = { url, suspicious, reason ->
                                if (suspicious) warningUrl = url to reason else openExternalUrl(context, url)
                            }
                        )
                    }
                }
            }

            // Bottom area properly lifted above system navigation bar & keyboard!
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(MaterialTheme.colorScheme.background)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                if (showExtrasDrawer) {
                    Surface(
                        color = AMessageTheme.semantic.elevatedSurface,
                        shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                emojis.forEach { emoji ->
                                    Text(
                                        text = emoji,
                                        fontSize = 24.sp,
                                        modifier = Modifier.clickable { viewModel.updateDraft(state.draftText + emoji) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                stickers.forEach { (label, sendText) ->
                                    Surface(
                                        onClick = {
                                            viewModel.sendMessage(overrideBody = sendText)
                                            showExtrasDrawer = false
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainer
                                    ) {
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelMedium,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                        )
                                    }
                                }
                                if (state.draftText.isNotBlank()) {
                                    Surface(
                                        onClick = {
                                            showExtrasDrawer = false
                                            showScheduleDialog = true
                                        },
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.primaryContainer
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Icon(Icons.Outlined.Schedule, contentDescription = null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                                            Spacer(modifier = Modifier.width(4.dp))
                                            Text(
                                                stringResource(R.string.action_schedule),
                                                style = MaterialTheme.typography.labelMedium,
                                                color = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                // Composer pill
                Column(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp)) {
                    if (state.availableSims.size > 1) {
                        Row(
                            modifier = Modifier.padding(start = 48.dp, bottom = 6.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            state.availableSims.forEach { sim ->
                                val selected = state.selectedSimId == sim.subscriptionId
                                Surface(
                                    onClick = { viewModel.selectSim(sim.subscriptionId) },
                                    shape = RoundedCornerShape(12.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primary else AMessageTheme.semantic.elevatedSurface
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            Icons.Outlined.SimCard,
                                            contentDescription = null,
                                            modifier = Modifier.size(12.dp),
                                            tint = if (selected) MaterialTheme.colorScheme.onPrimary else AMessageTheme.semantic.mutedText
                                        )
                                        Text(
                                            stringResource(R.string.compose_sim_label, sim.slotIndex + 1),
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Medium),
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary else AMessageTheme.semantic.mutedText
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { showExtrasDrawer = !showExtrasDrawer },
                            shape = CircleShape,
                            color = AMessageTheme.semantic.elevatedSurface,
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    Icons.Outlined.Add,
                                    contentDescription = stringResource(R.string.compose_emojis_title),
                                    modifier = Modifier.size(22.dp),
                                    tint = MaterialTheme.colorScheme.onBackground
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(24.dp),
                            color = AMessageTheme.semantic.elevatedSurface,
                            modifier = Modifier.weight(1f)
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 16.dp, end = 6.dp, top = 7.dp, bottom = 7.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.weight(1f)) {
                                    if (state.draftText.isEmpty()) {
                                        Text(
                                            stringResource(R.string.conversation_type_message),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = AMessageTheme.semantic.mutedText
                                        )
                                    }
                                    BasicTextField(
                                        value = state.draftText,
                                        onValueChange = viewModel::updateDraft,
                                        maxLines = 5,
                                        textStyle = MaterialTheme.typography.bodyLarge.copy(
                                            color = MaterialTheme.colorScheme.onBackground,
                                            textDirection = TextDirection.ContentOrLtr
                                        ),
                                        cursorBrush = SolidColor(AMessageTheme.semantic.cherryAccent),
                                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)
                                    )
                                }
                                if (state.draftText.isNotBlank()) {
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        onClick = { viewModel.sendMessage() },
                                        enabled = !state.isSending,
                                        shape = CircleShape,
                                        color = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Outlined.ArrowUpward,
                                                contentDescription = stringResource(R.string.action_send),
                                                modifier = Modifier.size(18.dp),
                                                tint = MaterialTheme.colorScheme.onPrimary
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScheduleDialog) {
        AlertDialog(
            onDismissRequest = { showScheduleDialog = false },
            title = { Text(stringResource(R.string.compose_schedule_title)) },
            text = {
                Column {
                    listOf(
                        R.string.compose_schedule_15m to 15L,
                        R.string.compose_schedule_1h to 60L,
                        R.string.compose_schedule_3h to 180L,
                        R.string.compose_schedule_tomorrow to 720L
                    ).forEach { (res, mins) ->
                        TextButton(
                            onClick = {
                                viewModel.scheduleMessage(mins)
                                showScheduleDialog = false
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(stringResource(res))
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showScheduleDialog = false }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }

    explainMessage?.let { msg ->
        AlertDialog(
            onDismissRequest = { explainMessage = null },
            title = { Text(stringResource(R.string.decision_explanation_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(msg.decisionReason.ifBlank { "-" }, style = MaterialTheme.typography.bodyMedium)
                    Text("${stringResource(R.string.decision_language_label)}: ${msg.detectedLanguage.name}", style = MaterialTheme.typography.bodySmall, color = AMessageTheme.semantic.mutedText)
                }
            },
            confirmButton = {
                TextButton(onClick = { explainMessage = null }) { Text(stringResource(R.string.action_close)) }
            }
        )
    }

    warningUrl?.let { (url, reason) ->
        AlertDialog(
            onDismissRequest = { warningUrl = null },
            icon = { Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = AMessageTheme.semantic.warning) },
            title = { Text(stringResource(R.string.suspicious_link_title)) },
            text = { Text(stringResource(R.string.suspicious_link_body, reason)) },
            confirmButton = {
                TextButton(onClick = { warningUrl = null; openExternalUrl(context, url) }) {
                    Text(stringResource(R.string.action_open_link), color = AMessageTheme.semantic.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { warningUrl = null }) { Text(stringResource(R.string.action_cancel)) }
            }
        )
    }
}

@Composable
private fun OneUiMessageBubble(
    message: Message,
    simLabel: String?,
    onReact: (String) -> Unit,
    onCopy: () -> Unit,
    onCopyOtp: (String) -> Unit,
    onForward: () -> Unit,
    onExplain: () -> Unit,
    onMoveShitty: () -> Unit,
    onDelete: () -> Unit,
    onLinkClick: (String, Boolean, String) -> Unit
) {
    val isOutgoing = message.direction == MessageDirection.OUTGOING
    var showMenu by remember { mutableStateOf(false) }
    val reactions = listOf("❤️", "👍", "😂", "😮", "🙏", "‼️")

    val otpCode = remember(message.body) { if (!isOutgoing) TextUtilities.extractOtpCode(message.body) else null }
    val urls = remember(message.body) { SuspiciousLinkAnalyzer.analyzeUrls(message.body) }

    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isOutgoing) 20.dp else 6.dp,
        bottomEnd = if (isOutgoing) 6.dp else 20.dp
    )

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isOutgoing) Alignment.End else Alignment.Start
    ) {
        Box {
            Surface(
                shape = bubbleShape,
                color = if (isOutgoing) AMessageTheme.semantic.outgoingBubble else AMessageTheme.semantic.elevatedSurface,
                onClick = { showMenu = true },
                modifier = Modifier.widthIn(max = 296.dp)
            ) {
                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyLarge.copy(
                        textDirection = TextDirection.ContentOrLtr,
                        lineHeight = 23.sp
                    ),
                    color = if (isOutgoing) AMessageTheme.semantic.onOutgoingBubble else MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
                )
            }

            if (message.localReaction != null) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                    modifier = Modifier
                        .align(if (isOutgoing) Alignment.TopStart else Alignment.TopEnd)
                        .offset(x = if (isOutgoing) (-6).dp else 6.dp, y = (-8).dp)
                ) {
                    Text(
                        text = message.localReaction,
                        fontSize = 13.sp,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                    )
                }
            }

            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    reactions.forEach { emoji ->
                        Text(
                            text = emoji,
                            fontSize = 20.sp,
                            modifier = Modifier.clickable {
                                showMenu = false
                                onReact(emoji)
                            }
                        )
                    }
                }
                HorizontalDivider()
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_copy)) },
                    leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                    onClick = { showMenu = false; onCopy() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_forward)) },
                    onClick = { showMenu = false; onForward() }
                )
                if (!isOutgoing) {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_why)) },
                        leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                        onClick = { showMenu = false; onExplain() }
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_move_shitty)) },
                        onClick = { showMenu = false; onMoveShitty() }
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), color = AMessageTheme.semantic.danger) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = AMessageTheme.semantic.danger) },
                    onClick = { showMenu = false; onDelete() }
                )
            }
        }

        // Timestamp + SIM 1 / SIM 2 indicator + Delivery status
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Text(
                text = DateFormatUtils.formatMessageTime(message.timestamp),
                style = MaterialTheme.typography.labelSmall,
                color = AMessageTheme.semantic.mutedText
            )
            if (simLabel != null) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh
                ) {
                    Text(
                        text = simLabel,
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                        color = AMessageTheme.semantic.mutedText,
                        modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                    )
                }
            }
            if (isOutgoing && message.deliveryStatus != DeliveryStatus.NONE) {
                val statusText = when (message.deliveryStatus) {
                    DeliveryStatus.PENDING -> stringResource(R.string.status_pending)
                    DeliveryStatus.SENT -> stringResource(R.string.status_sent)
                    DeliveryStatus.DELIVERED -> stringResource(R.string.status_delivered)
                    DeliveryStatus.FAILED -> stringResource(R.string.status_failed)
                    DeliveryStatus.NONE -> ""
                }
                Text(
                    text = "· $statusText",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (message.deliveryStatus == DeliveryStatus.FAILED) AMessageTheme.semantic.danger
                    else AMessageTheme.semantic.mutedText
                )
            }
        }

        if (otpCode != null || urls.isNotEmpty()) {
            Row(modifier = Modifier.padding(top = 2.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (otpCode != null) {
                    Surface(
                        onClick = { onCopyOtp(otpCode) },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                Icons.Outlined.ContentCopy,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                            Text(
                                "${stringResource(R.string.action_copy_otp)}: $otpCode",
                                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                }
                urls.firstOrNull()?.let { extracted ->
                    AssistChip(
                        onClick = { onLinkClick(extracted.url, extracted.isSuspicious, extracted.warningReasons.joinToString("; ")) },
                        leadingIcon = {
                            Icon(
                                if (extracted.isSuspicious) Icons.Outlined.WarningAmber else Icons.Outlined.Link,
                                contentDescription = null,
                                tint = if (extracted.isSuspicious) AMessageTheme.semantic.warning else AMessageTheme.semantic.cherryAccent,
                                modifier = Modifier.size(15.dp)
                            )
                        },
                        label = { Text(extracted.host.ifBlank { stringResource(R.string.action_open_link) }) }
                    )
                }
            }
        }
    }
}

private fun copyToClipboard(context: Context, text: String) {
    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
    cm.setPrimaryClip(ClipData.newPlainText("message", text))
}

private fun openExternalUrl(context: Context, url: String) {
    runCatching {
        CustomTabsIntent.Builder().build().launchUrl(context, Uri.parse(url))
    }.onFailure {
        runCatching {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}
