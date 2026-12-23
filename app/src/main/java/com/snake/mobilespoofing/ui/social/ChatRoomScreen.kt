package com.snake.mobilespoofing.ui.social

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.social.MemberDto
import com.snake.mobilespoofing.social.MessageDto
import com.snake.mobilespoofing.social.UserDto
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.MainViewModel
import com.snake.mobilespoofing.ui.chat.ChatIcons
import com.snake.mobilespoofing.ui.components.ScreenTopBar
import com.snake.mobilespoofing.ui.media.MAX_SOCIAL_MEDIA_BYTES
import com.snake.mobilespoofing.ui.media.compressPickedImage
import com.snake.mobilespoofing.ui.media.compressVideoForUpload
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.coroutines.cancellation.CancellationException

/**
 * One social chat room.
 *
 * On enter: `listMessages(token, cid, after = 0, limit = 200)`. While this screen (and its
 * composer) is composed a 5 s poll fetches `after = lastId, limit = 50`; new messages are appended
 * deduplicated by id. A bubble is right-aligned when `senderId == AuthUser.id`.
 *
 * Interaction borrows TUIKit's idiom without the SDK: long-press a bubble for 复制 / 引用 / 翻译,
 * day separators + "以下为未读" divider, same-sender grouping (one header per run), a scroll-to-bottom
 * affordance, and (for a group) a 群信息 sheet listing roles + 退出群聊.
 */
@Composable
fun ChatRoomScreen(
    uiState: MainUiState,
    onInputChange: (String) -> Unit,
    onSend: () -> Unit,
    onSendImage: (ByteArray) -> Unit,
    onSendVoice: (ByteArray) -> Unit,
    onSendVideo: (ByteArray) -> Unit,
    onPoll: () -> Unit,
    onLoadOlder: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    onAddMember: (String) -> Unit,
    onMemberQueryChange: (String) -> Unit,
    onSearchMembers: () -> Unit,
    onClearActionMessage: () -> Unit,
    onReplyTo: (MessageDto?) -> Unit,
    onTranslate: (MessageDto) -> Unit,
    onRetrySend: () -> Unit,
    onOpenMembers: () -> Unit,
    onCloseMembers: () -> Unit,
    onReloadMembers: () -> Unit,
    onLeaveGroup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val social = uiState.social
    val currentUserId = uiState.account.user?.id
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showAddMember by rememberSaveable { mutableStateOf(false) }
    var compressingVideo by remember { mutableStateOf(false) }
    var recording by remember { mutableStateOf(false) }
    var recordingSeconds by remember { mutableStateOf(0) }

    val voiceRecorder = remember(context) { VoiceRecorder(context) }
    DisposableEffect(voiceRecorder) {
        onDispose { voiceRecorder.release() }
    }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    // Never upload the original: long edge ≤ 1600px, WebP, final size ≤ 5 MB.
                    compressPickedImage(
                        context,
                        uri,
                        maxSide = 1600,
                        maxBytes = MAX_SOCIAL_MEDIA_BYTES,
                        initialQuality = 85,
                    )
                }
                if (bytes != null) {
                    onSendImage(bytes)
                } else {
                    Toast.makeText(context, "图片读取失败，请换一张试试", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val videoPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            scope.launch {
                compressingVideo = true
                try {
                    // Always transcode locally (H.264/AAC, ≤720p) and refuse anything still > 5 MB.
                    val compressed = withContext(Dispatchers.Default) { compressVideoForUpload(context, uri) }
                    onSendVideo(compressed.bytes)
                } catch (e: CancellationException) {
                    // Leaving the screen cancels this scope: propagate the cancellation, never
                    // surface it as a "视频压缩失败" toast.
                    throw e
                } catch (e: Exception) {
                    Toast.makeText(
                        context,
                        "视频压缩失败：${e.message ?: "请换一个视频试试"}",
                        Toast.LENGTH_LONG,
                    ).show()
                } finally {
                    compressingVideo = false
                }
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            if (voiceRecorder.start()) {
                recordingSeconds = 0
                recording = true
            } else {
                Toast.makeText(context, R.string.social_voice_start_failed, Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(context, R.string.chat_voice_permission_denied, Toast.LENGTH_SHORT).show()
        }
    }

    val startRecording: () -> Unit = {
        if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
            PackageManager.PERMISSION_GRANTED
        ) {
            if (voiceRecorder.start()) {
                recordingSeconds = 0
                recording = true
            } else {
                Toast.makeText(context, R.string.social_voice_start_failed, Toast.LENGTH_SHORT).show()
            }
        } else {
            audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    val cancelRecording: () -> Unit = {
        voiceRecorder.cancel()
        recording = false
        recordingSeconds = 0
    }

    val stopAndSendRecording: () -> Unit = {
        val finished = voiceRecorder.stop()
        recording = false
        recordingSeconds = 0
        if (finished == null) {
            Toast.makeText(context, R.string.social_voice_empty, Toast.LENGTH_SHORT).show()
        } else {
            scope.launch {
                val bytes = withContext(Dispatchers.IO) {
                    runCatching { finished.file.readBytes() }.getOrNull()
                }
                withContext(Dispatchers.IO) { runCatching { finished.file.delete() } }
                if (bytes == null || bytes.isEmpty()) {
                    Toast.makeText(context, R.string.social_voice_empty, Toast.LENGTH_SHORT).show()
                } else if (bytes.size > MAX_SOCIAL_MEDIA_BYTES) {
                    Toast.makeText(context, R.string.social_voice_empty, Toast.LENGTH_SHORT).show()
                } else {
                    onSendVoice(bytes)
                }
            }
        }
    }

    // MediaRecorder's own MAX_DURATION_MS info callback is what stops and sends a 60 s recording
    // (see the SideEffect below); this ticker only keeps the elapsed-seconds label up to date.
    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        while (recording) {
            delay(1_000)
            recordingSeconds = (recordingSeconds + 1).coerceAtMost(VoiceRecorder.MAX_DURATION_MS / 1_000)
        }
    }

    // The recorder calls this when the platform reaches its 60 s MAX_DURATION_MS limit and stops
    // the recording: collect (stop) and send it exactly once. Keep the latest lambda so the
    // callback always acts on the current screen state.
    SideEffect { voiceRecorder.onMaxDurationReached = stopAndSendRecording }

    LaunchedEffect(social.activeConversationId) {
        if (social.activeConversationId == null) return@LaunchedEffect
        while (true) {
            delay(5_000)
            onPoll()
        }
    }

    val onCopy: (MessageDto) -> Unit = { message ->
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("message", message.content))
    }

    // The live conversation row is authoritative for the title: after a remark refresh it already
    // carries the new display name, while activeConversationName only holds what it was on open.
    val roomTitle = remember(social.activeConversationId, social.conversations, social.activeConversationName) {
        social.conversations.firstOrNull { it.id == social.activeConversationId }?.displayName
            ?: social.activeConversationName
    }

    Column(
        modifier.fillMaxSize()
            .background(colors.background)
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)),
    ) {
        ScreenTopBar(
            title = roomTitle.ifBlank { stringResource(R.string.social_room_title_fallback) },
            onBack = onBack,
            actions = {
                if (social.isGroup) {
                    TextButton(onClick = onOpenMembers) {
                        Text(stringResource(R.string.social_room_members), style = MaterialTheme.typography.labelMedium)
                    }
                    TextButton(onClick = {
                        onReloadMembers()
                        onMemberQueryChange("")
                        showAddMember = true
                    }) {
                        Text(stringResource(R.string.social_room_add_member), style = MaterialTheme.typography.labelMedium)
                    }
                }
            },
        )

        social.actionMessage?.let { message ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink,
                )
                TextButton(onClick = onClearActionMessage) {
                    Text(stringResource(R.string.social_action_dismiss), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                social.messagesLoading && social.messages.isEmpty() -> CenteredLoading(
                    text = stringResource(R.string.social_room_loading),
                )
                social.messagesError != null && social.messages.isEmpty() -> ErrorWithRetry(
                    message = stringResource(R.string.social_room_load_failed, social.messagesError),
                    onRetry = onRetry,
                )
                social.messages.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.social_room_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                }
                else -> MessageList(
                    messages = social.messages,
                    currentUserId = currentUserId,
                    unreadAtOpen = social.unreadAtOpen,
                    loadingOlder = social.messagesLoadingOlder,
                    hasMore = social.messagesHasMore,
                    onLoadOlder = onLoadOlder,
                    translations = social.translations,
                    translatingId = social.translatingId,
                    onCopy = onCopy,
                    onQuote = { onReplyTo(it) },
                    onTranslate = onTranslate,
                )
            }
        }

        if (social.messagesError != null && social.messages.isNotEmpty()) {
            Text(
                text = stringResource(R.string.social_room_load_failed, social.messagesError),
                modifier = Modifier.padding(horizontal = AppSpacing.xl, vertical = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = colors.danger,
            )
        }

        HorizontalDivider(color = colors.hairline)

        // Quote preview for the pending reply.
        social.replyTo?.let { reply ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = AppSpacing.md, end = AppSpacing.sm, top = AppSpacing.xs),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(
                        R.string.social_reply_preview,
                        reply.displayName,
                        messagePreview(reply),
                    ),
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                TextButton(onClick = { onReplyTo(null) }) {
                    Text(stringResource(R.string.social_reply_cancel), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        // Failed-send banner: tap to retry.
        social.sendFailedText?.let {
            Text(
                text = stringResource(R.string.social_send_failed),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onRetrySend() }
                    .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                style = MaterialTheme.typography.bodySmall,
                color = colors.danger,
            )
        }

        if (recording) {
            RecordingBar(
                seconds = recordingSeconds,
                onCancel = cancelRecording,
                onSend = stopAndSendRecording,
            )
        } else {
            if (compressingVideo) {
                Text(
                    text = stringResource(R.string.social_video_compressing),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xs),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(
                    start = AppSpacing.xs,
                    end = AppSpacing.sm,
                    top = AppSpacing.xs,
                    bottom = AppSpacing.xs,
                ),
                verticalAlignment = Alignment.Bottom,
            ) {
                IconButton(
                    onClick = { imagePicker.launch("image/*") },
                    enabled = !social.sending && !compressingVideo,
                ) {
                    Icon(
                        imageVector = ChatIcons.Image,
                        contentDescription = "发送图片",
                        tint = if (social.sending || compressingVideo) colors.muted else colors.ink,
                    )
                }
                IconButton(
                    onClick = { videoPicker.launch("video/*") },
                    enabled = !social.sending && !compressingVideo,
                ) {
                    Icon(
                        imageVector = ChatIcons.VideoCam,
                        contentDescription = stringResource(R.string.social_send_video),
                        tint = if (social.sending || compressingVideo) colors.muted else colors.ink,
                    )
                }
                IconButton(
                    onClick = startRecording,
                    enabled = !social.sending && !compressingVideo,
                ) {
                    Icon(
                        imageVector = ChatIcons.Mic,
                        contentDescription = stringResource(R.string.social_voice_send),
                        tint = if (social.sending || compressingVideo) colors.muted else colors.ink,
                    )
                }
                OutlinedTextField(
                    value = social.input,
                    onValueChange = { onInputChange(it.take(MainViewModel.SOCIAL_MAX_INPUT)) },
                    modifier = Modifier.weight(1f),
                    placeholder = { Text(stringResource(R.string.social_room_input_placeholder)) },
                    maxLines = 4,
                    shape = RoundedCornerShape(AppRadius.control),
                    supportingText = {
                        Text("${social.input.length}/${MainViewModel.SOCIAL_MAX_INPUT}")
                    },
                )
                IconButton(
                    onClick = onSend,
                    enabled = social.input.isNotBlank() && !social.sending && !compressingVideo,
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.social_room_send),
                        tint = if (social.input.isNotBlank() && !social.sending && !compressingVideo) {
                            colors.primary
                        } else {
                            colors.muted
                        },
                    )
                }
            }
        }
    }

    if (showAddMember) {
        AddMemberDialog(
            members = social.members,
            userQuery = social.userQuery,
            userResults = social.userResults,
            userResultsQuery = social.userResultsQuery,
            searching = social.searching,
            searchError = social.searchError,
            onQueryChange = onMemberQueryChange,
            onSearch = onSearchMembers,
            onDismiss = { showAddMember = false },
            onAddMember = onAddMember,
        )
    }

    if (social.showMembers) {
        MembersDialog(
            members = social.members,
            loading = social.membersLoading,
            error = social.membersError,
            canLeave = social.isGroup,
            onRetry = onReloadMembers,
            onDismiss = onCloseMembers,
            onLeave = onLeaveGroup,
        )
    }
}

@Composable
private fun CenteredLoading(text: String) {
    val colors = MaterialTheme.appColors
    Column(
        modifier = Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(color = colors.accentCyan)
        Text(text = text, style = MaterialTheme.typography.bodySmall, color = colors.muted)
    }
}

@Composable
private fun MessageList(
    messages: List<MessageDto>,
    currentUserId: Long?,
    unreadAtOpen: Int,
    loadingOlder: Boolean,
    hasMore: Boolean,
    onLoadOlder: () -> Unit,
    translations: Map<Long, String>,
    translatingId: Long?,
    onCopy: (MessageDto) -> Unit,
    onQuote: (MessageDto) -> Unit,
    onTranslate: (MessageDto) -> Unit,
) {
    val colors = MaterialTheme.appColors
    val scope = rememberCoroutineScope()
    val rows = remember(messages, unreadAtOpen) { buildChatRows(messages, unreadAtOpen) }
    // Start at the newest row on the very first composition: the old default index 0 followed by
    // an effect-driven scrollToItem painted one frame at the top and read as a flash when entering
    // a room. MessageList is only composed after the initial page is loaded, so rows is non-empty.
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = rows.lastIndex.coerceAtLeast(0))
    // When the IME opens the viewport shrinks; keep the newest row pinned to the bottom instead of
    // letting it slide under the composer (that slide-back reads as the "jump" users reported).
    val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0

    // Jump straight to the newest row without an animation: an animated scroll on every append
    // reads as a "bounce", and when the IME animates in it makes the whole transcript twitch.
    val newestId = messages.lastOrNull()?.id
    LaunchedEffect(newestId) {
        if (rows.isNotEmpty()) listState.scrollToItem(rows.lastIndex)
    }
    LaunchedEffect(imeVisible) {
        if (imeVisible && rows.isNotEmpty()) listState.scrollToItem(rows.lastIndex)
    }

    val atBottom by remember(listState) {
        derivedStateOf {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            info.totalItemsCount == 0 || lastVisible >= info.totalItemsCount - 1
        }
    }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = AppSpacing.xl, vertical = AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
        ) {
            if (hasMore) {
                item(key = "load-older") {
                    LaunchedEffect(messages.firstOrNull()?.id) { onLoadOlder() }
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        if (loadingOlder) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        } else {
                            TextButton(onClick = onLoadOlder) {
                                Text(stringResource(R.string.social_load_older), style = MaterialTheme.typography.labelMedium)
                            }
                        }
                    }
                }
            }
            itemsIndexed(
                rows,
                key = { index, row ->
                    when (row) {
                        is ChatRow.Message -> "m-${row.message.id}"
                        else -> "r-$index"
                    }
                },
            ) { _, row ->
                when (row) {
                    is ChatRow.Day -> DaySeparator(row)
                    ChatRow.Unread -> UnreadDivider()
                    is ChatRow.Message -> MessageBubble(
                        message = row.message,
                        isMine = row.message.senderId == currentUserId,
                        showHeader = row.showHeader,
                        translation = translations[row.message.id],
                        translating = translatingId == row.message.id,
                        onCopy = { onCopy(row.message) },
                        onQuote = { onQuote(row.message) },
                        onTranslate = { onTranslate(row.message) },
                    )
                }
            }
        }

        if (!atBottom) {
            Surface(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(AppSpacing.md)
                    .clickable(onClickLabel = stringResource(R.string.social_scroll_to_bottom)) {
                        scope.launch {
                            if (rows.isNotEmpty()) listState.animateScrollToItem(rows.lastIndex)
                        }
                    },
                shape = CircleShape,
                color = colors.surface,
                border = BorderStroke(1.dp, colors.hairline),
                shadowElevation = 2.dp,
            ) {
                Text(
                    text = "↓",
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = colors.muted,
                )
            }
        }
    }
}

@Composable
private fun DaySeparator(row: ChatRow.Day) {
    val colors = MaterialTheme.appColors
    val label = when (row.bucket) {
        SocialDayBucket.TODAY -> stringResource(R.string.social_day_today)
        SocialDayBucket.YESTERDAY -> stringResource(R.string.social_day_yesterday)
        SocialDayBucket.EARLIER -> row.dateLabel
    }
    Text(
        text = label,
        modifier = Modifier.fillMaxWidth(),
        style = MaterialTheme.typography.labelSmall,
        color = colors.muted,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun UnreadDivider() {
    val colors = MaterialTheme.appColors
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.hairline)
        Text(
            text = stringResource(R.string.social_unread_divider),
            modifier = Modifier.padding(horizontal = AppSpacing.sm),
            style = MaterialTheme.typography.labelSmall,
            color = colors.danger,
        )
        HorizontalDivider(modifier = Modifier.weight(1f), color = colors.hairline)
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubble(
    message: MessageDto,
    isMine: Boolean,
    showHeader: Boolean,
    translation: String?,
    translating: Boolean,
    onCopy: () -> Unit,
    onQuote: () -> Unit,
    onTranslate: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    if (message.kind == "system") {
        Text(
            text = message.content,
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.labelSmall,
            color = colors.muted,
            textAlign = TextAlign.Center,
        )
        return
    }

    var menuOpen by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (isMine) Alignment.End else Alignment.Start,
    ) {
        if (showHeader) {
            Text(
                text = listOf(message.displayName, formatSocialTime(message.createdAt))
                    .filter { it.isNotBlank() }
                    .joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
        Box {
            Surface(
                modifier = Modifier
                    .widthIn(max = 300.dp)
                    .combinedClickable(
                        onClick = {},
                        onLongClick = { menuOpen = true },
                    ),
                shape = RoundedCornerShape(18.dp),
                color = when {
                    message.kind == "image" || message.kind == "video" -> colors.surface
                    isMine -> colors.primary
                    else -> colors.surface
                },
                border = if (isMine || message.kind == "image" || message.kind == "video") {
                    null
                } else {
                    BorderStroke(1.dp, colors.hairline)
                },
            ) {
                when (message.kind) {
                    "image" -> RemoteChatImage(url = message.content, modifier = Modifier.padding(3.dp))
                    "voice" -> VoiceMessageBubble(url = message.content, isMine = isMine)
                    "video" -> VideoMessageCard(url = message.content, modifier = Modifier.padding(3.dp))
                    else -> Text(
                        text = message.content,
                        modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (isMine) colors.onPrimary else colors.ink,
                    )
                }
            }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                if (message.kind == "text") {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.social_msg_copy)) },
                        onClick = {
                            menuOpen = false
                            onCopy()
                        },
                    )
                }
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.social_msg_quote)) },
                    onClick = {
                        menuOpen = false
                        onQuote()
                    },
                )
                if (message.kind == "text") {
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.social_msg_translate)) },
                        onClick = {
                            menuOpen = false
                            onTranslate()
                        },
                    )
                }
            }
        }
        when {
            translating -> Text(
                text = stringResource(R.string.social_msg_translating),
                modifier = Modifier.padding(top = 2.dp),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
            translation != null -> Text(
                text = stringResource(R.string.social_translation_label, translation),
                modifier = Modifier.widthIn(max = 300.dp).padding(top = 2.dp),
                style = MaterialTheme.typography.bodySmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun MembersDialog(
    members: List<MemberDto>,
    loading: Boolean,
    error: String?,
    canLeave: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit,
    onLeave: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    var confirmLeave by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_members_title)) },
        text = {
            Column(Modifier.heightIn(max = 360.dp)) {
                when {
                    loading -> CircularProgressIndicator(strokeWidth = 2.dp)
                    error != null -> {
                        Text(
                            text = stringResource(R.string.social_members_load_failed, error),
                            style = MaterialTheme.typography.bodySmall,
                            color = colors.danger,
                        )
                        TextButton(onClick = onRetry) { Text(stringResource(R.string.social_retry)) }
                    }
                    members.isEmpty() -> Text(
                        text = stringResource(R.string.social_members_empty),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                    else -> members.forEach { member ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SocialAvatar(name = member.displayName, url = member.avatarUrl, size = 32.dp)
                            Spacer(Modifier.width(AppSpacing.sm))
                            Text(
                                text = member.displayName,
                                modifier = Modifier.weight(1f),
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = memberRoleLabel(member.role),
                                style = MaterialTheme.typography.labelSmall,
                                color = colors.muted,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (canLeave) {
                TextButton(onClick = { confirmLeave = true }) {
                    Text(stringResource(R.string.social_leave_group), color = colors.danger)
                }
            } else {
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.social_confirm)) }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.social_cancel)) }
        },
    )

    if (confirmLeave) {
        AlertDialog(
            onDismissRequest = { confirmLeave = false },
            title = { Text(stringResource(R.string.social_leave_confirm_title)) },
            text = { Text(stringResource(R.string.social_leave_confirm_message)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeave = false
                    onLeave()
                }) {
                    Text(stringResource(R.string.social_leave_group), color = colors.danger)
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmLeave = false }) { Text(stringResource(R.string.social_cancel)) }
            },
        )
    }
}

@Composable
private fun memberRoleLabel(role: String): String = when (role) {
    "owner" -> stringResource(R.string.social_role_owner)
    "admin" -> stringResource(R.string.social_role_admin)
    else -> stringResource(R.string.social_role_member)
}

/** In-call recording bar: a red dot, elapsed seconds, 取消 and 发送. */
@Composable
private fun RecordingBar(seconds: Int, onCancel: () -> Unit, onSend: () -> Unit) {
    val colors = MaterialTheme.appColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(colors.danger))
        Spacer(Modifier.width(AppSpacing.sm))
        Text(
            text = stringResource(R.string.social_voice_recording, seconds),
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.ink,
        )
        TextButton(onClick = onCancel) {
            Text(stringResource(R.string.social_voice_cancel), color = colors.muted)
        }
        TextButton(onClick = onSend) {
            Text(stringResource(R.string.social_voice_send))
        }
    }
}

/**
 * 添加群成员: an incremental `/api/users/search` picker. Results show avatar + nickname +
 * user_code; users who are already members are filtered out. An explicit "按昵称添加" row keeps
 * the original exact-nickname flow for anyone the search cannot find (e.g. an old server).
 */
@Composable
private fun AddMemberDialog(
    members: List<MemberDto>,
    userQuery: String,
    userResults: List<UserDto>,
    userResultsQuery: String,
    searching: Boolean,
    searchError: String?,
    onQueryChange: (String) -> Unit,
    onSearch: () -> Unit,
    onAddMember: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    val existingIds = remember(members) { members.mapTo(HashSet()) { it.id } }
    val memberNicknames = remember(members) { members.mapTo(HashSet()) { it.nickname } }
    val trimmedQuery = userQuery.trim()
    // Only results fetched for the text currently in the box may be shown (and tapped). While a
    // search is running, or a just-edited query has no matching answer yet, the list stays empty
    // and the dialog shows its loading row instead of the previous query's users.
    val resultsMatchQuery = areSearchResultsCurrent(userResultsQuery, userQuery)
    val showResults = !searching && resultsMatchQuery
    val results = remember(userResults, existingIds, memberNicknames, showResults) {
        if (!showResults) {
            emptyList()
        } else {
            userResults.filter { it.id !in existingIds && it.nickname !in memberNicknames }
        }
    }

    // Incremental search: 350 ms after the last keystroke. searchSocialUsers() reads the query the
    // room already pushed into state, so this debounce is the only trigger needed.
    LaunchedEffect(userQuery) {
        if (userQuery.isBlank()) return@LaunchedEffect
        delay(350)
        onSearch()
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.social_room_add_member)) },
        text = {
            Column(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
                OutlinedTextField(
                    value = userQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    label = { Text(stringResource(R.string.social_member_search_hint)) },
                )
                when {
                    searching || (trimmedQuery.isNotEmpty() && !resultsMatchQuery && searchError == null) -> Row(
                        modifier = Modifier.fillMaxWidth().padding(AppSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(AppSpacing.sm))
                        Text("搜索中…", style = MaterialTheme.typography.labelSmall, color = colors.muted)
                    }
                    searchError != null -> Text(
                        text = searchError,
                        modifier = Modifier.padding(vertical = AppSpacing.xs),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                    showResults && results.isEmpty() -> Text(
                        text = stringResource(R.string.social_member_search_empty),
                        modifier = Modifier.padding(vertical = AppSpacing.xs),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.muted,
                    )
                }
                if (showResults) {
                    // Spell out which query these rows answer, so a stale-looking list is easy to
                    // spot if the user mistypes.
                    Text(
                        text = stringResource(R.string.social_member_search_results_for, userResultsQuery),
                        modifier = Modifier.padding(vertical = AppSpacing.xs),
                        style = MaterialTheme.typography.labelSmall,
                        color = colors.muted,
                    )
                    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
                        results.forEach { user ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(role = androidx.compose.ui.semantics.Role.Button) {
                                    onAddMember(user.nickname)
                                }
                                .padding(vertical = AppSpacing.xs),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            SocialAvatar(name = user.displayName, url = user.avatarUrl, size = 36.dp)
                            Spacer(Modifier.width(AppSpacing.sm))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = user.displayName,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = colors.ink,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = if (user.userCode.isNotBlank()) "ID：${user.userCode}" else "#${user.id}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = colors.muted,
                                )
                            }
                            Text(
                                text = stringResource(R.string.social_member_search_add),
                                style = MaterialTheme.typography.labelMedium,
                                color = colors.primary,
                            )
                            }
                        }
                    }
                }
                if (userQuery.isNotBlank()) {
                    TextButton(onClick = { onAddMember(userQuery.trim()) }) {
                        Text(
                            text = stringResource(
                                R.string.social_member_add_by_nickname,
                                userQuery.trim(),
                            ),
                            style = MaterialTheme.typography.labelMedium,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.social_confirm)) }
        },
    )
}
