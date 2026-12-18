package com.snake.mobilespoofing.ui.chat

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.theme.AppRadius
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors
import java.io.File
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val VOICE_PROCESSING_TIMEOUT_MS = 12_000L

/**
 * The Doubao-style chat composer that replaces the old ChatInputBar.
 *
 * Row: 📷 camera | text field (TEXT mode) or hold-to-talk button (VOICE mode) | 🎤/⌨ toggle |
 * ＋ attachment sheet | send. Above it sits the pending-attachment strip (image thumbnails with
 * an ×, file chips with icon / name / size and an ×), the attachment error line and the voice
 * listening overlay. All user-visible strings come from resources.
 */
@Composable
fun ChatComposer(
    input: String,
    canSend: Boolean,
    pendingAttachments: List<ChatAttachment>,
    attachmentError: String?,
    onInputChange: (String) -> Unit,
    onSend: (String) -> Unit,
    onAddAttachment: (ChatAttachment) -> Unit,
    onRemoveAttachment: (String) -> Unit,
    onAttachmentError: (String) -> Unit,
    onClearAttachmentError: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val context = LocalContext.current
    val attachmentStore = remember(context) { AttachmentStore(context) }
    val scope = rememberCoroutineScope()

    val attachmentAddFailedText = stringResource(R.string.chat_attachment_add_failed)
    val attachmentLimitText = stringResource(R.string.chat_attachment_max_count)
    val voicePermissionDeniedText = stringResource(R.string.chat_voice_permission_denied)
    val voicePermissionGrantedText = stringResource(R.string.chat_voice_permission_granted)
    val voiceTimeoutText = stringResource(R.string.chat_voice_timeout)
    val voiceUnavailableText = stringResource(R.string.chat_voice_unavailable)

    var voiceMode by rememberSaveable { mutableStateOf(false) }
    var voiceState by remember { mutableStateOf(VoiceUiState()) }
    var voiceNotice by remember { mutableStateOf<String?>(null) }
    var showSourceSheet by remember { mutableStateOf(false) }
    var cameraUriText by rememberSaveable { mutableStateOf<String?>(null) }
    var cameraTempPath by rememberSaveable { mutableStateOf<String?>(null) }

    val currentOnSend by rememberUpdatedState(onSend)
    val currentOnInputChange by rememberUpdatedState(onInputChange)
    val currentOnAddAttachment by rememberUpdatedState(onAddAttachment)
    val currentOnAttachmentError by rememberUpdatedState(onAttachmentError)

    fun reportError(error: Throwable) {
        val message = error.message?.takeIf { it.isNotBlank() }
            ?: attachmentAddFailedText
        currentOnAttachmentError(message)
    }

    fun deleteCameraTemp() {
        cameraTempPath?.let { path -> runCatching { File(path).delete() } }
        cameraTempPath = null
        cameraUriText = null
    }

    fun importAttachment(uri: Uri, kind: ChatAttachmentKind, cleanup: (() -> Unit)? = null) {
        if (pendingAttachments.size >= ChatAttachmentPolicy.MAX_COUNT) {
            currentOnAttachmentError(attachmentLimitText)
            cleanup?.invoke()
            return
        }
        scope.launch {
            try {
                currentOnAddAttachment(attachmentStore.importUri(uri, kind))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                reportError(e)
            } finally {
                cleanup?.invoke()
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { success ->
        val uriText = cameraUriText
        val tempPath = cameraTempPath
        cameraUriText = null
        cameraTempPath = null
        if (success && uriText != null) {
            importAttachment(uriText.toUri(), ChatAttachmentKind.IMAGE) {
                tempPath?.let { path -> runCatching { File(path).delete() } }
            }
        } else {
            tempPath?.let { path -> runCatching { File(path).delete() } }
        }
    }
    val albumLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) importAttachment(uri, ChatAttachmentKind.IMAGE)
    }
    val fileLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) importAttachment(uri, ChatAttachmentKind.FILE)
    }

    val voiceController = remember(context) {
        VoiceInputController(
            context = context,
            onPartial = { text ->
                voiceState = voiceState.copy(phase = VoicePhase.LISTENING, partial = text)
            },
            onResult = { text ->
                voiceState = VoiceUiState()
                currentOnInputChange(text)
                currentOnSend(text)
            },
            onError = { code ->
                voiceState = VoiceUiState(phase = VoicePhase.ERROR, error = VoiceErrorText.message(code))
            },
        )
    }

    DisposableEffect(voiceController) {
        onDispose {
            voiceController.cancel()
            voiceController.destroy()
        }
    }

    // PROCESSING has no callback when the recognizer hangs: fall back to idle with an error after
    // 12 s. LaunchedEffect is cancelled automatically when PROCESSING ends or the composer leaves
    // the composition.
    LaunchedEffect(voiceState.phase) {
        if (voiceState.phase == VoicePhase.PROCESSING) {
            delay(VOICE_PROCESSING_TIMEOUT_MS)
            if (voiceState.phase == VoicePhase.PROCESSING) {
                voiceController.cancel()
                voiceState = VoiceUiState(phase = VoicePhase.ERROR, error = voiceTimeoutText)
            }
        }
    }

    val audioPermissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            // Never start listening from the permission callback: the user has already lifted
            // their finger by now. Stay in voice mode and ask them to hold the button again.
            if (voiceMode) {
                voiceState = VoiceUiState()
                voiceNotice = voicePermissionGrantedText
            }
        } else {
            currentOnAttachmentError(voicePermissionDeniedText)
        }
    }

    val startVoice: () -> Boolean = {
        when {
            !voiceController.available -> {
                currentOnAttachmentError(voiceUnavailableText)
                false
            }
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED -> {
                voiceNotice = null
                voiceState = VoiceUiState(phase = VoicePhase.LISTENING)
                voiceController.start()
                true
            }
            else -> {
                audioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                false
            }
        }
    }

    val toggleVoiceMode: () -> Unit = {
        if (voiceMode) {
            voiceController.cancel()
            voiceState = VoiceUiState()
            voiceNotice = null
            voiceMode = false
        } else if (!voiceController.available) {
            currentOnAttachmentError(voiceUnavailableText)
        } else {
            voiceNotice = null
            voiceMode = true
        }
    }

    val launchCamera: () -> Unit = {
        deleteCameraTemp()
        try {
            val (file, uri) = attachmentStore.createCameraTemp()
            cameraUriText = uri.toString()
            cameraTempPath = file.absolutePath
            cameraLauncher.launch(uri)
        } catch (e: Exception) {
            deleteCameraTemp()
            reportError(e)
        }
    }

    Surface(color = colors.surface, shadowElevation = 8.dp, modifier = modifier) {
        Column(Modifier.fillMaxWidth()) {
            HorizontalDivider(color = colors.hairline)

            if (pendingAttachments.isNotEmpty()) {
                AttachmentStrip(
                    attachments = pendingAttachments,
                    store = attachmentStore,
                    onRemove = onRemoveAttachment,
                )
            }
            if (attachmentError != null) {
                AttachmentErrorRow(message = attachmentError, onDismiss = onClearAttachmentError)
            }
            if (voiceState.phase == VoicePhase.LISTENING) {
                VoiceListeningCard(partial = voiceState.partial)
            } else if (voiceState.phase == VoicePhase.PROCESSING) {
                VoiceProcessingCard()
            } else if (voiceState.phase == VoicePhase.ERROR) {
                val voiceError = voiceState.error
                if (voiceError != null) {
                    Text(
                        text = voiceError,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.danger,
                    )
                }
            }

            val notice = voiceNotice
            if (notice != null) {
                Text(
                    text = notice,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.muted,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.xs, vertical = AppSpacing.xs),
                verticalAlignment = Alignment.Bottom,
            ) {
                ChatIconButton(
                    icon = ChatIcons.Camera,
                    contentDescription = stringResource(R.string.chat_attach_camera),
                    onClick = launchCamera,
                )
                if (voiceMode) {
                    VoiceHoldButton(
                        modifier = Modifier.weight(1f),
                        listening = voiceState.phase == VoicePhase.LISTENING,
                        onStart = startVoice,
                        onCancel = {
                            voiceController.cancel()
                            voiceState = VoiceUiState()
                        },
                        onStop = {
                            voiceController.stop()
                            voiceState = voiceState.copy(phase = VoicePhase.PROCESSING)
                        },
                    )
                } else {
                    OutlinedTextField(
                        value = input,
                        onValueChange = { onInputChange(it.take(ChatPrompts.MAX_INPUT_LENGTH)) },
                        modifier = Modifier.weight(1f),
                        placeholder = {
                            Text(
                                text = stringResource(R.string.chat_input_placeholder),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        },
                        textStyle = MaterialTheme.typography.bodyMedium,
                        maxLines = 4,
                        shape = RoundedCornerShape(24.dp),
                    )
                }
                ChatIconButton(
                    icon = if (voiceMode) ChatIcons.Keyboard else ChatIcons.Mic,
                    contentDescription = stringResource(
                        if (voiceMode) R.string.chat_switch_to_keyboard else R.string.chat_switch_to_voice,
                    ),
                    onClick = toggleVoiceMode,
                )
                ChatIconButton(
                    icon = Icons.Default.Add,
                    contentDescription = stringResource(R.string.chat_attach_add),
                    onClick = { showSourceSheet = true },
                )
                IconButton(onClick = { onSend(input) }, enabled = canSend) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.Send,
                        contentDescription = stringResource(R.string.chat_send),
                        tint = if (canSend) colors.primary else colors.muted,
                    )
                }
            }
        }
    }

    if (showSourceSheet) {
        AttachmentSourceSheet(
            onDismiss = { showSourceSheet = false },
            onCamera = {
                showSourceSheet = false
                launchCamera()
            },
            onAlbum = {
                showSourceSheet = false
                albumLauncher.launch(
                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                )
            },
            onFile = {
                showSourceSheet = false
                fileLauncher.launch(arrayOf("*/*"))
            },
        )
    }
}

@Composable
private fun ChatIconButton(icon: ImageVector, contentDescription: String, onClick: () -> Unit) {
    val colors = MaterialTheme.appColors
    IconButton(onClick = onClick) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = colors.ink)
    }
}

@Composable
private fun AttachmentStrip(
    attachments: List<ChatAttachment>,
    store: AttachmentStore,
    onRemove: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        attachments.forEach { attachment ->
            when (attachment.kind) {
                ChatAttachmentKind.IMAGE -> AttachmentImageTile(attachment, store, onRemove)
                ChatAttachmentKind.FILE -> AttachmentFileChip(attachment, onRemove)
            }
        }
    }
}

@Composable
private fun AttachmentImageTile(
    attachment: ChatAttachment,
    store: AttachmentStore,
    onRemove: (String) -> Unit,
) {
    val colors = MaterialTheme.appColors
    Box(Modifier.size(64.dp)) {
        val thumbnail by produceState<ImageBitmap?>(initialValue = null, key1 = attachment.path) {
            value = store.thumbnail(attachment)
        }
        val image = thumbnail
        if (image != null) {
            Image(
                bitmap = image,
                contentDescription = attachment.displayName,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize().clip(RoundedCornerShape(12.dp)),
            )
        } else {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(colors.surfaceMuted),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = ChatIcons.Image, contentDescription = null, tint = colors.muted)
            }
        }
        Box(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(20.dp)
                .clip(CircleShape)
                .background(colors.ink)
                .clickable { onRemove(attachment.id) },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.chat_attachment_remove),
                tint = colors.surface,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

@Composable
private fun AttachmentFileChip(attachment: ChatAttachment, onRemove: (String) -> Unit) {
    val colors = MaterialTheme.appColors
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = colors.surfaceMuted,
        border = BorderStroke(1.dp, colors.hairline),
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 48.dp)
                .padding(start = AppSpacing.sm, end = AppSpacing.xs, top = AppSpacing.xs, bottom = AppSpacing.xs),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            Icon(
                imageVector = ChatIcons.AttachFile,
                contentDescription = null,
                tint = colors.muted,
                modifier = Modifier.size(20.dp),
            )
            Column(Modifier.widthIn(max = 150.dp)) {
                Text(
                    text = attachment.displayName,
                    style = MaterialTheme.typography.labelMedium,
                    color = colors.ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatAttachmentSize(attachment.sizeBytes),
                    style = MaterialTheme.typography.labelSmall,
                    color = colors.muted,
                    maxLines = 1,
                )
            }
            IconButton(onClick = { onRemove(attachment.id) }, modifier = Modifier.size(28.dp)) {
                Icon(
                    imageVector = Icons.Default.Close,
                    contentDescription = stringResource(R.string.chat_attachment_remove),
                    tint = colors.muted,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

@Composable
private fun AttachmentErrorRow(message: String, onDismiss: () -> Unit) {
    val colors = MaterialTheme.appColors
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = message,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodySmall,
            color = colors.danger,
        )
        IconButton(onClick = onDismiss, modifier = Modifier.size(28.dp)) {
            Icon(
                imageVector = Icons.Default.Close,
                contentDescription = stringResource(R.string.chat_close),
                tint = colors.muted,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun VoiceListeningCard(partial: String) {
    val colors = MaterialTheme.appColors
    Surface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        shape = RoundedCornerShape(AppRadius.control),
        color = colors.ink,
    ) {
        Column(
            modifier = Modifier.padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(AppSpacing.xs),
        ) {
            Text(
                text = stringResource(R.string.chat_voice_listening),
                style = MaterialTheme.typography.labelMedium,
                color = colors.onPrimary,
            )
            if (partial.isNotBlank()) {
                Text(
                    text = partial,
                    style = MaterialTheme.typography.bodyMedium,
                    color = colors.onPrimary,
                )
            }
        }
    }
}

@Composable
private fun VoiceProcessingCard() {
    val colors = MaterialTheme.appColors
    Text(
        text = stringResource(R.string.chat_voice_processing),
        modifier = Modifier.fillMaxWidth().padding(horizontal = AppSpacing.md, vertical = AppSpacing.xs),
        style = MaterialTheme.typography.labelMedium,
        color = colors.muted,
    )
}

/**
 * Wide "按住 说话" button. Pointer down starts recognition; dragging up more than 80dp marks the
 * gesture cancelled (release calls onCancel) — a plain release calls onStop and lets the
 * recognizer deliver its result.
 */
@Composable
private fun VoiceHoldButton(
    listening: Boolean,
    onStart: () -> Boolean,
    onCancel: () -> Unit,
    onStop: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val currentOnStart by rememberUpdatedState(onStart)
    val currentOnCancel by rememberUpdatedState(onCancel)
    val currentOnStop by rememberUpdatedState(onStop)

    Surface(
        modifier = modifier
            .heightIn(min = 44.dp)
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    if (!currentOnStart()) return@awaitEachGesture
                    val startY = down.position.y
                    val cancelThreshold = 80.dp.toPx()
                    var cancelled = false
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) break
                        if (startY - change.position.y > cancelThreshold) cancelled = true
                        change.consume()
                    }
                    if (cancelled) currentOnCancel() else currentOnStop()
                }
            },
        shape = RoundedCornerShape(AppRadius.control),
        color = if (listening) colors.accentCyan else colors.surfaceMuted,
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(if (listening) R.string.chat_voice_release else R.string.chat_voice_hold),
                style = MaterialTheme.typography.titleSmall,
                color = colors.ink,
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AttachmentSourceSheet(
    onDismiss: () -> Unit,
    onCamera: () -> Unit,
    onAlbum: () -> Unit,
    onFile: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().padding(bottom = AppSpacing.xl)) {
            Text(
                text = stringResource(R.string.chat_attach_sheet_title),
                modifier = Modifier.padding(horizontal = AppSpacing.xl, vertical = AppSpacing.sm),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.appColors.ink,
            )
            SourceSheetRow(
                icon = ChatIcons.Camera,
                label = stringResource(R.string.chat_attach_camera),
                onClick = onCamera,
            )
            SourceSheetRow(
                icon = ChatIcons.Image,
                label = stringResource(R.string.chat_attach_album),
                onClick = onAlbum,
            )
            SourceSheetRow(
                icon = ChatIcons.AttachFile,
                label = stringResource(R.string.chat_attach_file),
                onClick = onFile,
            )
        }
    }
}

@Composable
private fun SourceSheetRow(icon: ImageVector, label: String, onClick: () -> Unit) {
    val colors = MaterialTheme.appColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = AppSpacing.xl, vertical = AppSpacing.md),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.md),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = colors.ink, modifier = Modifier.size(24.dp))
        Text(text = label, style = MaterialTheme.typography.bodyLarge, color = colors.ink)
    }
}
