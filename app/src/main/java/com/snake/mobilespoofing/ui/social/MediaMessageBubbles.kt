package com.snake.mobilespoofing.ui.social

import android.media.AudioAttributes
import android.media.MediaPlayer
import android.net.Uri
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import com.snake.mobilespoofing.R
import com.snake.mobilespoofing.ui.chat.ChatIcons
import com.snake.mobilespoofing.ui.theme.AppSpacing
import com.snake.mobilespoofing.ui.theme.appColors

/**
 * Owns the [MediaPlayer] of one voice bubble from the moment it is created.
 *
 * Deliberately plain (not Compose state): the player must be reachable for release while
 * `prepareAsync()` is still in flight — before any `onPrepared` callback — so that leaving the
 * screen or hitting an error always releases it instead of leaking a native decoder.
 */
private class VoicePlayerHolder {
    var player: MediaPlayer? = null
    var disposed: Boolean = false

    fun release() {
        val current = player
        player = null
        if (current != null) runCatching { current.release() }
    }
}

/**
 * A voice message bubble: tap to play / pause the remote m4a with [MediaPlayer]; the duration is
 * shown once the player has prepared the stream.
 */
@Composable
fun VoiceMessageBubble(
    url: String,
    isMine: Boolean,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    val fullUrl = remember(url) { absoluteAvatarUrl(url) }
    // Keyed on the url: if this slot is reused for another message, the old holder is disposed
    // (releasing its player) and a fresh one is created.
    val holder = remember(url) { VoicePlayerHolder() }
    var playing by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var durationMs by remember { mutableStateOf(0L) }
    var failed by remember { mutableStateOf(false) }

    DisposableEffect(holder) {
        onDispose {
            holder.disposed = true
            holder.release()
        }
    }

    val toggle: () -> Unit = {
        val current = holder.player
        when {
            failed || fullUrl == null || loading -> Unit
            current == null -> {
                // Switching to a fresh player must never leave the previous one alive.
                holder.release()
                loading = true
                val mediaPlayer = MediaPlayer()
                // Put it in the holder *before* prepareAsync(): an error or a screen exit during
                // preparation must still be able to release it.
                holder.player = mediaPlayer
                try {
                    mediaPlayer.setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_MEDIA)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                            .build(),
                    )
                    mediaPlayer.setDataSource(fullUrl)
                    mediaPlayer.setOnPreparedListener { prepared ->
                        // The bubble may have left composition (or the player been replaced) while
                        // this was preparing: never start a player nobody owns any more.
                        if (holder.disposed || holder.player !== prepared) {
                            if (holder.player === prepared) holder.player = null
                            runCatching { prepared.release() }
                            return@setOnPreparedListener
                        }
                        loading = false
                        durationMs = prepared.duration.coerceAtLeast(0).toLong()
                        prepared.start()
                        playing = true
                    }
                    mediaPlayer.setOnCompletionListener {
                        playing = false
                        runCatching { it.seekTo(0) }
                    }
                    mediaPlayer.setOnErrorListener { failedPlayer, _, _ ->
                        if (holder.player === failedPlayer) holder.player = null
                        loading = false
                        playing = false
                        failed = true
                        runCatching { failedPlayer.release() }
                        true
                    }
                    mediaPlayer.prepareAsync()
                } catch (_: Exception) {
                    loading = false
                    failed = true
                    if (holder.player === mediaPlayer) holder.player = null
                    runCatching { mediaPlayer.release() }
                }
            }
            current.isPlaying -> {
                current.pause()
                playing = false
            }
            else -> {
                current.start()
                playing = true
            }
        }
    }

    Row(
        modifier = modifier
            .clickable(onClickLabel = stringResource(R.string.social_voice_play), onClick = toggle)
            .padding(horizontal = AppSpacing.md, vertical = AppSpacing.sm),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(AppSpacing.sm),
    ) {
        Icon(
            imageVector = if (playing) ChatIcons.Pause else ChatIcons.PlayArrow,
            contentDescription = stringResource(
                if (playing) R.string.social_voice_pause else R.string.social_voice_play,
            ),
            tint = if (isMine) colors.onPrimary else colors.ink,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = when {
                failed -> stringResource(R.string.social_voice_failed)
                durationMs > 0 -> formatVoiceDuration(durationMs)
                else -> stringResource(R.string.social_voice_label)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (isMine) colors.onPrimary else colors.ink,
        )
    }
}

/** A video message: a dark card with a play badge; tapping opens a player dialog. */
@Composable
fun VideoMessageCard(
    url: String,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.appColors
    var playing by remember { mutableStateOf(false) }
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = colors.ink,
    ) {
        Box(
            modifier = Modifier
                .size(width = 220.dp, height = 140.dp)
                .clickable(onClickLabel = stringResource(R.string.social_video_play)) { playing = true },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = ChatIcons.PlayArrow,
                contentDescription = stringResource(R.string.social_video_play),
                tint = colors.onPrimary,
                modifier = Modifier.size(48.dp),
            )
            Text(
                text = stringResource(R.string.social_video_label),
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(AppSpacing.sm),
                style = MaterialTheme.typography.labelSmall,
                color = colors.onPrimary,
            )
        }
    }
    if (playing) {
        VideoPlayerDialog(url = url, onDismiss = { playing = false })
    }
}

/** Full-screen-ish [VideoView] dialog for one chat video URL. */
@Composable
fun VideoPlayerDialog(url: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val fullUrl = remember(url) { absoluteAvatarUrl(url) }
    var videoView by remember { mutableStateOf<VideoView?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            runCatching { videoView?.stopPlayback() }
            videoView = null
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(16.dp), color = Color.Black) {
            AndroidView(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(16f / 9f),
                factory = { ctx ->
                    VideoView(ctx).apply {
                        videoView = this
                        setVideoURI(Uri.parse(fullUrl))
                        setOnPreparedListener { mediaPlayer ->
                            mediaPlayer.isLooping = false
                            setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                            start()
                        }
                        setOnCompletionListener { stopPlayback() }
                    }
                },
            )
        }
    }
}
