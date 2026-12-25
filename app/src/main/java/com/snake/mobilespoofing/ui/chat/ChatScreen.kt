package com.snake.mobilespoofing.ui.chat

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ai.ScenarioDraft
import com.snake.mobilespoofing.core.data.ChatConversationEntity
import com.snake.mobilespoofing.core.data.ChatMessageEntity
import com.snake.mobilespoofing.ui.MainUiState
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import java.util.Locale

/**
 * The Doubao-style AI chat tab (first bottom tab).
 *
 * Top: title + 新对话 / 历史对话 / 场景生成 (the old AiAssistantScreen form). Body: welcome empty
 * state with quick prompt chips, or the message list with USER/ASSISTANT bubbles. A
 * SCENARIO_DRAFT message renders as a card whose actions load the draft into the main screen or
 * save it as a scenario. Bottom: input field (MAX_INPUT_LENGTH) + send button.
 */
@Composable
fun ChatScreen(
    uiState: MainUiState,
    onInputChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onRetry: () -> Unit,
    onNewConversation: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onDeleteConversation: (Long) -> Unit,
    onOpenScenarioAssistant: () -> Unit,
    onApplyDraft: (ScenarioDraft) -> Unit,
    onSaveDraft: (ScenarioDraft) -> Unit,
    onAddAttachment: (ChatAttachment) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onAttachmentError: (String) -> Unit,
    onClearAttachmentError: () -> Unit,
    onClearMemory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val chat = uiState.chat
    var showHistory by rememberSaveable { mutableStateOf(false) }
    var showMemory by rememberSaveable { mutableStateOf(false) }

    Scaffold(
        // The IME inset is handled by AppTabShell (the shell pads for the keyboard and hides the
        // bottom tabs); padding here as well would push the composer one nav-bar height too high.
        modifier = modifier.fillMaxSize(),
        containerColor = colors.background,
        topBar = {
            ChatTopBar(
                onNewConversation = onNewConversation,
                onOpenHistory = { showHistory = true },
                onOpenMemory = { showMemory = true },
                onOpenScenarioAssistant = onOpenScenarioAssistant,
            )
        },
        bottomBar = {
            ChatComposer(
                input = chat.input,
                canSend = chat.canSend,
                pendingAttachments = chat.pendingAttachments,
                attachmentError = chat.attachmentError,
                onInputChange = onInputChange,
                onSend = onSend,
                onAddAttachment = onAddAttachment,
                onRemoveAttachment = onRemoveAttachment,
                onAttachmentError = onAttachmentError,
                onClearAttachmentError = onClearAttachmentError,
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            if (chat.messages.isEmpty() && !chat.sending && chat.error == null) {
                ChatWelcome(onQuickPrompt = onSend)
            } else {
                ChatMessageList(
                    messages = chat.messages,
                    sending = chat.sending,
                    error = chat.error,
                    onRetry = onRetry,
                    onApplyDraft = onApplyDraft,
                    onSaveDraft = onSaveDraft,
                )
            }
        }
    }

    if (showHistory) {
        ConversationHistoryDialog(
            conversations = chat.conversations,
            activeConversationId = chat.activeConversationId,
            onDismiss = { showHistory = false },
            onNewConversation = {
                showHistory = false
                onNewConversation()
            },
            onSelectConversation = { id ->
                showHistory = false
                onSelectConversation(id)
            },
            onDeleteConversation = onDeleteConversation,
        )
    }

    if (showMemory) {
        AiMemoryDialog(
            memories = chat.memories,
            onDismiss = { showMemory = false },
            onClear = {
                onClearMemory()
                showMemory = false
            },
        )
    }
}

@Composable
private fun ChatTopBar(
    onNewConversation: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenMemory: () -> Unit,
    onOpenScenarioAssistant: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    Column(Modifier.fillMaxWidth().background(colors.background).statusBarsPadding()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(
                start = AppSpacing.xl,
                end = AppSpacing.sm,
                top = AppSpacing.sm,
                bottom = AppSpacing.xs,
            ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.chat_title),
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
            ChatTopAction(R.string.chat_new, onNewConversation)
            ChatTopAction(R.string.chat_history, onOpenHistory)
            ChatTopAction(R.string.chat_memory, onOpenMemory)
            ChatTopAction(R.string.chat_scenario_generator, onOpenScenarioAssistant)
        }
        HorizontalDivider(color = colors.hairline)
    }
}

@Composable
private fun AiMemoryDialog(
    memories: List<String>,
    onDismiss: () -> Unit,
    onClear: () -> Unit,
) {
    val colors = MaterialTheme.appColors
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(AppRadius.card), color = colors.surface) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.chat_memory_title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                    )
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(R.string.chat_close))
                    }
                }
                Text(
                    text = stringResource(R.string.chat_memory_subtitle),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
                if (memories.isEmpty()) {
                    Text(
                        text = stringResource(R.string.chat_memory_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        items(memories) { memory ->
                            Text(
                                text = "· $memory",
                                style = MaterialTheme.typography.bodyMedium,
                                color = colors.ink,
                            )
                        }
                    }
                    TextButton(onClick = onClear) {
                        Text(
                            text = stringResource(R.string.chat_memory_clear),
                            color = colors.danger,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChatTopAction(labelRes: Int, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp),
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.appColors.ink,
            maxLines = 1,
        )
    }
}

@Composable
private fun ChatWelcome(onQuickPrompt: (String) -> Unit) {
    val colors = MaterialTheme.appColors
    val chips = listOf(
        stringResource(R.string.chat_chip_route),
        stringResource(R.string.chat_chip_not_working),
        stringResource(R.string.chat_chip_setup),
        stringResource(R.string.chat_chip_weather),
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.xxl),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.lg),
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(colors.cyanSoft, RoundedCornerShape(AppRadius.control)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.chat_welcome_badge),
                style = MaterialTheme.typography.titleLarge,
                color = colors.ink,
            )
        }
        Text(
            text = stringResource(R.string.chat_welcome_title),
            style = MaterialTheme.typography.headlineSmall,
            color = colors.ink,
        )
        Text(
            text = stringResource(R.string.chat_welcome_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = colors.muted,
        )
        Spacer(Modifier.height(AppSpacing.sm))
        Text(
            text = stringResource(R.string.chat_quick_prompts),
            style = MaterialTheme.typography.labelMedium,
            color = colors.muted,
        )
        chips.forEach { prompt ->
            OutlinedButton(
                onClick = { onQuickPrompt(prompt) },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(AppRadius.control),
                contentPadding = PaddingValues(horizontal = AppSpacing.lg, vertical = AppSpacing.md),
            ) {
                Text(
                    text = prompt,
                    modifier = Modifier.fillMaxWidth(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.ink,
                    textAlign = TextAlign.Start,
                )
            }
        }
    }
}

@Composable
private fun ChatMessageList(
    messages: List<ChatMessageEntity>,
    sending: Boolean,
    error: String?,
    onRetry: () -> Unit,
    onApplyDraft: (ScenarioDraft) -> Unit,
    onSaveDraft: (ScenarioDraft) -> Unit,
) {
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, sending, error) {
        val lastIndex = messages.size + (if (sending) 1 else 0) + (if (error != null) 1 else 0) - 1
        if (lastIndex >= 0) listState.animateScrollToItem(lastIndex)
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = AppSpacing.xl, vertical = AppSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        items(messages, key = { it.id }) { message ->
            ChatMessageRow(message, onApplyDraft, onSaveDraft)
        }
        if (sending) {
            item(key = "chat-loading") { ChatLoadingBubble() }
        }
        if (error != null) {
            item(key = "chat-error") { ChatErrorBubble(error, onRetry) }
        }
    }
}

@Composable
private fun ChatMessageRow(
    message: ChatMessageEntity,
    onApplyDraft: (ScenarioDraft) -> Unit,
    onSaveDraft: (ScenarioDraft) -> Unit,
) {
    if (message.role == ChatRole.USER) {
        val attachments = remember(message.attachmentsJson) {
            ChatAttachmentCodec.decode(message.attachmentsJson)
        }
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.End,
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            if (attachments.isNotEmpty()) {
                ChatMessageAttachments(attachments)
            }
            if (message.content.isNotBlank()) {
                ChatTextBubble(text = message.content, isUser = true)
            }
        }
    } else if (message.kind == ChatMessageKind.SCENARIO_DRAFT) {
        val draft = remember(message.content) { ChatDraftCodec.decode(message.content) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            if (draft != null) {
                ChatDraftCard(draft = draft, onApply = onApplyDraft, onSave = onSaveDraft)
            } else {
                ChatTextBubble(text = stringResource(R.string.chat_draft_invalid), isUser = false)
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Start) {
            ChatTextBubble(text = message.content, isUser = false)
        }
    }
}

/** The attachments of a USER message: image thumbnails and file chips. */
@Composable
private fun ChatMessageAttachments(attachments: List<ChatAttachment>) {
    val context = LocalContext.current
    val store = remember(context) { AttachmentStore(context) }
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
    ) {
        attachments.forEach { attachment ->
            when (attachment.kind) {
                ChatAttachmentKind.IMAGE -> ChatMessageImage(attachment, store)
                ChatAttachmentKind.FILE -> ChatMessageFileChip(attachment)
            }
        }
    }
}

@Composable
private fun ChatMessageImage(attachment: ChatAttachment, store: AttachmentStore) {
    val colors = MaterialTheme.appColors
    val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = attachment.path) {
        value = store.thumbnail(attachment)
    }
    val image = thumbnail
    if (image != null) {
        Image(
            bitmap = image,
            contentDescription = attachment.displayName,
            contentScale = ContentScale.Crop,
            modifier = Modifier.size(120.dp).clip(RoundedCornerShape(14.dp)),
        )
    } else {
        Box(
            modifier = Modifier
                .size(120.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(colors.surfaceMuted),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ChatIcons.Image,
                contentDescription = attachment.displayName,
                tint = colors.muted,
            )
        }
    }
}

@Composable
private fun ChatMessageFileChip(attachment: ChatAttachment) {
    val colors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surface,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            Icon(
                imageVector = ChatIcons.AttachFile,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = attachment.displayName,
                modifier = Modifier.widthIn(max = 220.dp),
                style = MaterialTheme.typography.labelMedium,
                color = colors.ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = formatAttachmentSize(attachment.sizeBytes),
                style = MaterialTheme.typography.labelSmall,
                color = colors.muted,
            )
        }
    }
}

@Composable
private fun ChatTextBubble(text: String, isUser: Boolean) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.widthIn(max = 300.dp),
        shape = RoundedCornerShape(18.dp),
        color = if (isUser) colors.primary else colors.surface,
        border = if (isUser) null else BorderStroke(1.dp, colors.hairline),
    ) {
        Text(
            text = text,
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            style = MaterialTheme.typography.bodyMedium,
            color = if (isUser) colors.onPrimary else colors.ink,
        )
    }
}

@Composable
private fun ChatLoadingBubble() {
    val colors = MaterialTheme.appColors
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = colors.accentCyan,
        )
        Text(
            text = stringResource(R.string.chat_loading),
            style = MaterialTheme.typography.bodySmall,
            color = colors.muted,
        )
    }
}

@Composable
private fun ChatErrorBubble(message: String, onRetry: () -> Unit) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.dangerSoft,
    ) {
        Column(Modifier.fillMaxWidth().padding(AppSpacing.md)) {
            Text(text = message, style = MaterialTheme.typography.bodyMedium, color = colors.danger)
            TextButton(
                onClick = onRetry,
                contentPadding = PaddingValues(horizontal = AppSpacing.sm, vertical = 0.dp),
            ) {
                Text(text = stringResource(R.string.chat_retry), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
private fun ChatDraftCard(
    draft: ScenarioDraft,
    onApply: (ScenarioDraft) -> Unit,
    onSave: (ScenarioDraft) -> Unit,
) {
    val colors = MaterialTheme.appColors
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(AppRadius.card),
        colors = CardDefaults.cardColors(containerColor = colors.surface),
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        ) {
            Text(text = draft.name, style = MaterialTheme.typography.titleMedium, color = colors.ink)
            Text(
                text = if (draft.mode == "ROUTE") {
                    stringResource(R.string.ai_mode_route)
                } else {
                    stringResource(R.string.ai_mode_static)
                },
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )
            Text(
                text = stringResource(R.string.ai_waypoints_count, draft.waypoints.size),
                style = MaterialTheme.typography.labelMedium,
                color = colors.muted,
            )
            draft.waypoints.take(3).forEachIndexed { index, point ->
                Text(
                    text = "${index + 1}. ${formatChatCoordinate(point.latitude)}, " +
                        formatChatCoordinate(point.longitude),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.ink,
                )
            }
            if (draft.waypoints.size > 3) {
                Text(
                    text = stringResource(R.string.ai_waypoints_more, draft.waypoints.size - 3),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }
            Text(
                text = stringResource(
                    R.string.ai_speed_end_summary,
                    chatSpeedLabel(draft.speedName),
                    chatEndBehaviorLabel(draft.endBehaviorName),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = colors.ink,
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Button(
                    onClick = { onApply(draft) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(AppRadius.control),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = colors.primary,
                        contentColor = colors.onPrimary,
                    ),
                ) {
                    Text(text = stringResource(R.string.ai_action_apply), style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = { onSave(draft) },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(AppRadius.control),
                ) {
                    Text(text = stringResource(R.string.ai_action_save), style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun ConversationHistoryDialog(
    conversations: List<ChatConversationEntity>,
    activeConversationId: Long?,
    onDismiss: () -> Unit,
    onNewConversation: () -> Unit,
    onSelectConversation: (Long) -> Unit,
    onDeleteConversation: (Long) -> Unit,
) {
    val colors = MaterialTheme.appColors
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(AppRadius.card), color = colors.surface) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(AppSpacing.lg),
                verticalArrangement = Arrangement.spacedBy(AppSpacing.sm),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(R.string.chat_history_title),
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium,
                        color = colors.ink,
                    )
                    TextButton(onClick = onDismiss) {
                        Text(text = stringResource(R.string.chat_close))
                    }
                }
                OutlinedButton(onClick = onNewConversation, modifier = Modifier.fillMaxWidth()) {
                    Text(text = stringResource(R.string.chat_new), style = MaterialTheme.typography.labelLarge)
                }
                if (conversations.isEmpty()) {
                    Text(
                        text = stringResource(R.string.chat_history_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = colors.muted,
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.heightIn(max = 360.dp),
                        verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
                    ) {
                        items(conversations, key = { it.id }) { conversation ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { onSelectConversation(conversation.id) }
                                    .padding(horizontal = AppSpacing.sm, vertical = AppSpacing.xs),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = conversation.title.ifBlank {
                                        stringResource(R.string.chat_untitled)
                                    },
                                    modifier = Modifier.weight(1f),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (conversation.id == activeConversationId) {
                                        colors.accentCyan
                                    } else {
                                        colors.ink
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                IconButton(onClick = { onDeleteConversation(conversation.id) }) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = stringResource(R.string.chat_delete),
                                        tint = colors.muted,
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

private fun formatChatCoordinate(value: Double): String = String.format(Locale.US, "%.5f", value)

@Composable
private fun chatSpeedLabel(name: String?): String = when (name) {
    "WALKING" -> stringResource(R.string.ai_speed_walking)
    "RUNNING" -> stringResource(R.string.ai_speed_running)
    "CYCLING" -> stringResource(R.string.ai_speed_cycling)
    "DRIVING" -> stringResource(R.string.ai_speed_driving)
    null -> stringResource(R.string.ai_value_none)
    else -> name
}

@Composable
private fun chatEndBehaviorLabel(name: String?): String = when (name) {
    "STOP" -> stringResource(R.string.ai_end_stop)
    "LOOP" -> stringResource(R.string.ai_end_loop)
    "PING_PONG" -> stringResource(R.string.ai_end_ping_pong)
    null -> stringResource(R.string.ai_value_none)
    else -> name
}
