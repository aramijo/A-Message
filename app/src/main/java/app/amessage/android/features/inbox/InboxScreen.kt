package app.amessage.android.features.inbox

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.MarkEmailRead
import androidx.compose.material.icons.outlined.MarkEmailUnread
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Sms
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.FloatingActionButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.amessage.android.R
import app.amessage.android.core.common.DateFormatUtils
import app.amessage.android.core.design.AMessageSpacing
import app.amessage.android.core.design.AMessageTheme
import app.amessage.android.core.design.InitialsAvatar
import app.amessage.android.core.permissions.SmsRoleHelper
import app.amessage.android.domain.models.Conversation

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InboxScreen(
    onOpenConversation: (String) -> Unit,
    onOpenCompose: () -> Unit,
    onOpenShittyOnes: () -> Unit,
    onOpenSettings: () -> Unit,
    viewModel: InboxViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var showSearch by remember { mutableStateOf(false) }

    val roleLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        viewModel.refreshDefaultSmsStatus()
        viewModel.refreshSims()
    }

    LaunchedEffect(Unit) {
        viewModel.refreshDefaultSmsStatus()
        viewModel.refreshSims()
    }

    LaunchedEffect(state.statusMessage) {
        val raw = state.statusMessage ?: return@LaunchedEffect
        if (raw.startsWith("SYNC:")) {
            val parts = raw.split(":")
            val synced = parts.getOrNull(1)?.toIntOrNull() ?: 0
            val moved = parts.getOrNull(2)?.toIntOrNull() ?: 0
            snackbarHostState.showSnackbar(
                "${context.getString(R.string.banner_sync_success, synced)} · ${context.getString(R.string.banner_rescan_result, moved)}"
            )
        }
        viewModel.clearStatusMessage()
    }

    // Smooth One UI collapsing header calculation driven by scroll offset
    val collapseProgress by remember {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset / 280f).coerceIn(0f, 1f)
        }
    }
    val expandedAlpha by animateFloatAsState(
        targetValue = (1f - collapseProgress * 1.4f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 400f),
        label = "expandedAlpha"
    )
    val collapsedAlpha by animateFloatAsState(
        targetValue = ((collapseProgress - 0.55f) / 0.45f).coerceIn(0f, 1f),
        animationSpec = spring(stiffness = 400f),
        label = "collapsedAlpha"
    )
    val topBarSpacer by animateDpAsState(
        targetValue = if (collapseProgress > 0.7f) 0.dp else 4.dp,
        label = "topBarSpacer"
    )

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            SnackbarHost(
                hostState = snackbarHostState,
                modifier = Modifier.navigationBarsPadding()
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = onOpenCompose,
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                shape = RoundedCornerShape(20.dp),
                elevation = FloatingActionButtonDefaults.elevation(defaultElevation = 3.dp),
                modifier = Modifier
                    .navigationBarsPadding()
                    .padding(bottom = 8.dp, end = 4.dp)
                    .size(58.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Edit,
                    contentDescription = stringResource(R.string.action_compose),
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    ) { _ ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout))
        ) {
            // Compact sticky One UI action toolbar (safely below camera cutout!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = stringResource(R.string.messages_title),
                    style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .alpha(collapsedAlpha)
                )
                if (state.unreadTotal > 0 && collapsedAlpha > 0.2f) {
                    Spacer(modifier = Modifier.width(6.dp))
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.alpha(collapsedAlpha)
                    ) {
                        Text(
                            text = state.unreadTotal.toString(),
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                IconButton(onClick = { showSearch = !showSearch }) {
                    Icon(
                        imageVector = Icons.Outlined.Search,
                        contentDescription = stringResource(R.string.action_search),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(onClick = onOpenShittyOnes) {
                    Box {
                        Icon(
                            imageVector = Icons.Outlined.DeleteOutline,
                            contentDescription = stringResource(R.string.shitty_ones_title),
                            tint = MaterialTheme.colorScheme.onBackground
                        )
                        if (state.shittyCount > 0) {
                            Box(
                                modifier = Modifier
                                    .align(Alignment.TopEnd)
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                        }
                    }
                }
                IconButton(onClick = viewModel::syncAndFilter) {
                    Icon(
                        imageVector = Icons.Outlined.Sync,
                        contentDescription = stringResource(R.string.action_sync),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        imageVector = Icons.Outlined.Settings,
                        contentDescription = stringResource(R.string.settings_title),
                        tint = MaterialTheme.colorScheme.onBackground
                    )
                }
            }

            // Expandable inline search bar
            AnimatedVisibility(
                visible = showSearch,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut()
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    shape = RoundedCornerShape(24.dp),
                    color = AMessageTheme.semantic.elevatedSurface
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Search,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = AMessageTheme.semantic.mutedText
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(modifier = Modifier.weight(1f)) {
                            if (state.searchQuery.isEmpty()) {
                                Text(
                                    text = stringResource(R.string.search_hint),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AMessageTheme.semantic.mutedText
                                )
                            }
                            BasicTextField(
                                value = state.searchQuery,
                                onValueChange = viewModel::updateSearch,
                                singleLine = true,
                                textStyle = MaterialTheme.typography.bodyMedium.copy(
                                    color = MaterialTheme.colorScheme.onBackground,
                                    textDirection = TextDirection.ContentOrLtr
                                ),
                                cursorBrush = SolidColor(AMessageTheme.semantic.cherryAccent),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        if (state.searchQuery.isNotEmpty()) {
                            Icon(
                                imageVector = Icons.Outlined.Close,
                                contentDescription = null,
                                modifier = Modifier
                                    .size(18.dp)
                                    .clickable { viewModel.updateSearch("") },
                                tint = AMessageTheme.semantic.mutedText
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(topBarSpacer))

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 110.dp)
            ) {
                // Signature Samsung One UI expanded viewing-area header (collapses on scroll down!)
                item(key = "oneui_header") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 28.dp, bottom = 26.dp, start = 24.dp, end = 24.dp)
                            .alpha(expandedAlpha),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stringResource(R.string.messages_title),
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontSize = 34.sp,
                                fontWeight = FontWeight.Normal,
                                letterSpacing = (-0.5).sp
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (state.unreadTotal > 0) {
                                stringResource(R.string.inbox_unread_summary, state.unreadTotal)
                            } else {
                                stringResource(R.string.filter_all)
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (state.unreadTotal > 0) AMessageTheme.semantic.cherryAccent else AMessageTheme.semantic.mutedText,
                            textAlign = TextAlign.Center
                        )
                    }
                }

                // Compact filter chips + quick Shitty ones pill
                item(key = "filter_row") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        MinimalInboxFilter.entries.forEach { f ->
                            val labelRes = when (f) {
                                MinimalInboxFilter.ALL -> R.string.filter_all
                                MinimalInboxFilter.UNREAD -> R.string.filter_unread
                                MinimalInboxFilter.PINNED -> R.string.filter_pinned
                                MinimalInboxFilter.WHITELIST -> R.string.filter_whitelist
                                MinimalInboxFilter.OTP -> R.string.filter_otp
                            }
                            OneUiFilterPill(
                                label = stringResource(labelRes),
                                selected = state.selectedTag == null && state.selectedFilter == f,
                                onClick = { viewModel.selectFilter(f) }
                            )
                        }
                        state.tags.forEach { tag ->
                            OneUiFilterPill(
                                label = "#${tag.name}",
                                selected = state.selectedTag == tag.name,
                                onClick = { viewModel.selectTag(tag.name) }
                            )
                        }
                    }
                }

                // Prompt only when not default SMS role
                if (!state.isDefaultSmsApp) {
                    item(key = "role_banner") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            shape = RoundedCornerShape(22.dp),
                            color = MaterialTheme.colorScheme.primaryContainer
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Outlined.Sms,
                                    contentDescription = null,
                                    modifier = Modifier.size(20.dp),
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = stringResource(R.string.banner_default_sms_title),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.weight(1f)
                                )
                                TextButton(onClick = {
                                    SmsRoleHelper.createRequestDefaultSmsIntent(context)?.let { roleLauncher.launch(it) }
                                }) {
                                    Text(stringResource(R.string.action_grant_role))
                                }
                            }
                        }
                    }
                }

                // Rounded One UI grouped list container
                if (state.conversations.isEmpty()) {
                    item(key = "empty") {
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            shape = RoundedCornerShape(26.dp),
                            color = AMessageTheme.semantic.elevatedSurface
                        ) {
                            Column(
                                modifier = Modifier.padding(vertical = 56.dp, horizontal = 24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = stringResource(R.string.inbox_empty_title),
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = stringResource(R.string.inbox_empty_desc),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = AMessageTheme.semantic.mutedText,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }
                    }
                } else {
                    itemsIndexed(state.conversations, key = { _, c -> c.id }) { index, conv ->
                        val isFirst = index == 0
                        val isLast = index == state.conversations.lastIndex
                        val cardShape = RoundedCornerShape(
                            topStart = if (isFirst) 26.dp else 0.dp,
                            topEnd = if (isFirst) 26.dp else 0.dp,
                            bottomStart = if (isLast) 26.dp else 0.dp,
                            bottomEnd = if (isLast) 26.dp else 0.dp
                        )
                        val simLabel = state.simLabels[conv.simSubscriptionId]

                        Box(
                            modifier = Modifier
                                .padding(horizontal = 10.dp)
                                .clip(cardShape)
                                .background(AMessageTheme.semantic.elevatedSurface)
                        ) {
                            Column {
                                OneUiConversationRow(
                                    conversation = conv,
                                    simLabel = simLabel,
                                    onClick = { onOpenConversation(conv.id) },
                                    onPin = { viewModel.togglePin(conv) },
                                    onWhitelist = { viewModel.toggleWhitelist(conv) },
                                    onMoveShitty = { viewModel.moveToShitty(conv) },
                                    onMarkReadToggle = { viewModel.markReadToggle(conv) },
                                    onDelete = { viewModel.deleteToTrash(conv) }
                                )
                                if (!isLast) {
                                    HorizontalDivider(
                                        modifier = Modifier.padding(start = 80.dp, end = 18.dp),
                                        thickness = 0.6.dp,
                                        color = AMessageTheme.semantic.subtleBorder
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

@Composable
private fun OneUiFilterPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(20.dp),
        color = if (selected) MaterialTheme.colorScheme.primary else AMessageTheme.semantic.elevatedSurface
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium.copy(
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
            ),
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 15.dp, vertical = 8.dp),
            maxLines = 1
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
private fun OneUiConversationRow(
    conversation: Conversation,
    simLabel: String?,
    onClick: () -> Unit,
    onPin: () -> Unit,
    onWhitelist: () -> Unit,
    onMoveShitty: () -> Unit,
    onMarkReadToggle: () -> Unit,
    onDelete: () -> Unit
) {
    var showMenu by remember { mutableStateOf(false) }

    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            when (value) {
                SwipeToDismissBoxValue.StartToEnd -> {
                    onPin()
                    false
                }
                SwipeToDismissBoxValue.EndToStart -> {
                    onMoveShitty()
                    false
                }
                SwipeToDismissBoxValue.Settled -> false
            }
        }
    )

    SwipeToDismissBox(
        state = dismissState,
        backgroundContent = {
            val dir = dismissState.dismissDirection
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        when (dir) {
                            SwipeToDismissBoxValue.StartToEnd -> MaterialTheme.colorScheme.primaryContainer
                            SwipeToDismissBoxValue.EndToStart -> MaterialTheme.colorScheme.surfaceContainerHighest
                            else -> AMessageTheme.semantic.elevatedSurface
                        }
                    )
                    .padding(horizontal = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = if (dir == SwipeToDismissBoxValue.StartToEnd) Arrangement.Start else Arrangement.End
            ) {
                if (dir == SwipeToDismissBoxValue.StartToEnd) {
                    Icon(Icons.Outlined.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                } else if (dir == SwipeToDismissBoxValue.EndToStart) {
                    Text(
                        stringResource(R.string.shitty_ones_title),
                        style = MaterialTheme.typography.labelLarge,
                        color = AMessageTheme.semantic.mutedText
                    )
                }
            }
        }
    ) {
        Box {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AMessageTheme.semantic.elevatedSurface)
                    .combinedClickable(
                        onClick = onClick,
                        onLongClick = { showMenu = true }
                    )
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                InitialsAvatar(
                    label = conversation.displayName,
                    size = 50.dp,
                    accent = conversation.isWhitelisted || conversation.unreadCount > 0
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = conversation.displayName,
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = if (conversation.unreadCount > 0) FontWeight.Bold else FontWeight.SemiBold,
                                textDirection = TextDirection.ContentOrLtr
                            ),
                            color = MaterialTheme.colorScheme.onBackground,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (conversation.isPinned) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Outlined.PushPin,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = AMessageTheme.semantic.cherryAccent
                            )
                        }
                        if (conversation.isWhitelisted) {
                            Spacer(modifier = Modifier.width(4.dp))
                            Icon(
                                Icons.Outlined.NotificationsActive,
                                contentDescription = null,
                                modifier = Modifier.size(13.dp),
                                tint = AMessageTheme.semantic.cherryAccent
                            )
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = DateFormatUtils.formatConversationTime(conversation.lastMessageTimestamp),
                            style = MaterialTheme.typography.labelSmall,
                            color = if (conversation.unreadCount > 0) AMessageTheme.semantic.cherryAccent else AMessageTheme.semantic.mutedText
                        )
                    }
                    Spacer(modifier = Modifier.height(3.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = conversation.lastMessagePreview,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                textDirection = TextDirection.ContentOrLtr
                            ),
                            color = if (conversation.unreadCount > 0) MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f) else AMessageTheme.semantic.mutedText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (simLabel != null) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceContainer
                            ) {
                                Text(
                                    text = simLabel,
                                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.sp),
                                    color = AMessageTheme.semantic.mutedText,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp)
                                )
                            }
                        }
                        if (conversation.unreadCount > 0) {
                            Spacer(modifier = Modifier.width(6.dp))
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.primary
                            ) {
                                Text(
                                    text = if (conversation.unreadCount > 99) "99+" else conversation.unreadCount.toString(),
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }

            DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
                DropdownMenuItem(
                    text = { Text(stringResource(if (conversation.isPinned) R.string.action_unpin else R.string.action_pin)) },
                    leadingIcon = { Icon(Icons.Outlined.PushPin, contentDescription = null) },
                    onClick = { showMenu = false; onPin() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(if (conversation.isWhitelisted) R.string.action_whitelist_off else R.string.action_trust)) },
                    leadingIcon = {
                        Icon(
                            if (conversation.isWhitelisted) Icons.Outlined.NotificationsOff else Icons.Outlined.NotificationsActive,
                            contentDescription = null
                        )
                    },
                    onClick = { showMenu = false; onWhitelist() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(if (conversation.unreadCount > 0) R.string.action_mark_read else R.string.action_mark_unread)) },
                    leadingIcon = {
                        Icon(
                            if (conversation.unreadCount > 0) Icons.Outlined.MarkEmailRead else Icons.Outlined.MarkEmailUnread,
                            contentDescription = null
                        )
                    },
                    onClick = { showMenu = false; onMarkReadToggle() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_move_shitty)) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null) },
                    onClick = { showMenu = false; onMoveShitty() }
                )
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.action_delete), color = AMessageTheme.semantic.danger) },
                    leadingIcon = { Icon(Icons.Outlined.DeleteOutline, contentDescription = null, tint = AMessageTheme.semantic.danger) },
                    onClick = { showMenu = false; onDelete() }
                )
            }
        }
    }
}
