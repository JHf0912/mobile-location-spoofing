package com.snake.mobilespoofing.ui.media

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.File
import kotlin.coroutines.resume
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

/** The server's per-file limit for `POST /api/media` (5 MB). */
internal const val MAX_SOCIAL_MEDIA_BYTES = 5 * 1024 * 1024

/**
 * One H.264/AAC transcode attempt: cap the encoded video height at [maxHeight] and ask the
 * encoder for [videoBitrate] bit/s. Tried in order until the MP4 fits [MAX_SOCIAL_MEDIA_BYTES].
 *
 * The first attempt is 720p / 2.5 Mbps. The later ones drop the resolution and the bitrate
 * together, which is what actually shrinks a long clip below the 5 MB ceiling.
 */
data class VideoCompressionAttempt(
    val maxHeight: Int,
    val videoBitrate: Int,
)

internal val VIDEO_COMPRESSION_ATTEMPTS: List<VideoCompressionAttempt> = listOf(
    VideoCompressionAttempt(maxHeight = 720, videoBitrate = 2_500_000),
    VideoCompressionAttempt(maxHeight = 540, videoBitrate = 1_600_000),
    VideoCompressionAttempt(maxHeight = 480, videoBitrate = 1_000_000),
    VideoCompressionAttempt(maxHeight = 360, videoBitrate = 600_000),
)

/** A locally compressed video, ready for `POST /api/media` (always ≤ [MAX_SOCIAL_MEDIA_BYTES]). */
data class CompressedVideo(
    val bytes: ByteArray,
    val attempt: VideoCompressionAttempt,
)

/** Thrown when no compression attempt could get the clip under the 5 MB upload limit. */
class VideoCompressionException(message: String) : Exception(message)

/**
 * Rounds [value] down to an even number. H.264 encoders reject odd widths/heights; a Presentation
 * height is also forced even here so the aspect-ratio-preserving width rounds to an even value.
 */
internal fun evenDimension(value: Int): Int = value.coerceAtLeast(2) and -2

/**
 * The height to scale the encoded video to for [attempt], or null when the source already fits
 * (never upscale). A missing source height is treated as "unknown / large", so the cap still
 * applies rather than handing the encoder the untouched original.
 */
internal fun scaleHeightFor(sourceHeight: Int?, attempt: VideoCompressionAttempt): Int? =
    if ((sourceHeight ?: Int.MAX_VALUE) <= attempt.maxHeight) null else evenDimension(attempt.maxHeight)

/** True when an encoded file can be uploaded as-is: non-empty and ≤ the server's 5 MB cap. */
internal fun isUploadableVideoSize(bytes: Long): Boolean = bytes in 1..MAX_SOCIAL_MEDIA_BYTES.toLong()

/**
 * Compresses a gallery video for a chat message.
 *
 * Every attempt runs through `androidx.media3.transformer` on this device (H.264 video + AAC
 * audio); the picked original is never uploaded. The output must fit [MAX_SOCIAL_MEDIA_BYTES].
 * A failed transcode at one rung does not end the ladder: the next (smaller) attempt is tried
 * before giving up. When every attempt failed or the last output is still too large this throws,
 * and the caller reports the failure instead of sending the file.
 */
suspend fun compressVideoForUpload(context: Context, uri: Uri): CompressedVideo {
    val sourceHeight = readVideoHeight(context, uri)
    var lastSizeAttempt: VideoCompressionAttempt? = null
    var lastSize = 0L
    for (attempt in VIDEO_COMPRESSION_ATTEMPTS) {
        val output = transcode(context, uri, attempt, sourceHeight)
        if (output == null) {
            // Encoder refused this size / the pass failed: fall through to the next, smaller rung
            // instead of aborting the whole compression.
            continue
        }
        // The temp MP4 is deleted in every outcome: too large, empty, read failure, cancellation
        // or a successful return (the bytes have been copied into memory by then).
        try {
            val size = withContext(Dispatchers.IO) { output.length() }
            if (size <= 0L) {
                // An empty output is a failed pass, not an oversized one: try the next rung.
                continue
            }
            if (isUploadableVideoSize(size)) {
                val bytes = withContext(Dispatchers.IO) { output.readBytes() }
                return CompressedVideo(bytes = bytes, attempt = attempt)
            }
            lastSize = size
            lastSizeAttempt = attempt
        } finally {
            deleteTempOutput(output)
        }
    }
    if (lastSizeAttempt == null) {
        // Every attempt returned null (and transcode() has already deleted its temp output).
        throw VideoCompressionException("视频转码失败，请换一个视频试试")
    }
    throw VideoCompressionException(
        "视频压缩后仍超过 5MB（${lastSize / 1024}KB，最后一次降至 " +
            "${lastSizeAttempt.maxHeight}p），请先裁剪或换一个更短的视频",
    )
}

/** Removes one temporary output even while the calling coroutine is cancelling. */
private suspend fun deleteTempOutput(file: File) {
    withContext(NonCancellable + Dispatchers.IO) { runCatching { file.delete() } }
}

/**
 * The encoded height of the picked video, or null when it cannot be read. Used only to avoid
 * *upscaling* a small clip on the first attempt; not needed for correctness.
 */
private fun readVideoHeight(context: Context, uri: Uri): Int? {
    val retriever = MediaMetadataRetriever()
    return try {
        retriever.setDataSource(context, uri)
        retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull()
    } catch (_: Exception) {
        null
    } finally {
        runCatching { retriever.release() }
    }
}

/**
 * Runs one Media3 Transformer pass on the main looper (the Transformer must be created and started
 * on a thread with a Looper) and suspends until it completes. Returns null on any transcode error.
 *
 * The temporary output is owned by this function: it is deleted in a `finally` block on every
 * failure and on cancellation, and only handed to the caller (as a non-null [File]) when the
 * transcode actually completed. Cancellation is rethrown, never folded into a "failed" result.
 */
@OptIn(UnstableApi::class)
private suspend fun transcode(
    context: Context,
    uri: Uri,
    attempt: VideoCompressionAttempt,
    sourceHeight: Int?,
): File? {
    val output = withContext(Dispatchers.IO) {
        File(context.cacheDir, "chat_video_${System.currentTimeMillis()}_${attempt.maxHeight}.mp4").apply {
            if (exists()) delete()
        }
    }
    var completed = false
    try {
        completed = withContext(Dispatchers.Main.immediate) {
            try {
                suspendCancellableCoroutine { continuation ->
                    val presentationHeight = scaleHeightFor(sourceHeight, attempt)
                    val videoEffects = if (presentationHeight != null) {
                        // Round the unset (width) side to an even value: a 9:16 source scaled to an
                        // odd width makes the H.264 encoder fail on some devices.
                        listOf(
                            Presentation.createForHeight(presentationHeight)
                                .copyWithUnsetSideRoundedTo(2),
                        )
                    } else {
                        emptyList()
                    }
                    val transformer = try {
                        Transformer.Builder(context)
                            .setVideoMimeType(MimeTypes.VIDEO_H264)
                            .setAudioMimeType(MimeTypes.AUDIO_AAC)
                            .setEncoderFactory(
                                DefaultEncoderFactory.Builder(context)
                                    .setRequestedVideoEncoderSettings(
                                        VideoEncoderSettings.Builder()
                                            .setBitrate(attempt.videoBitrate)
                                            .build(),
                                    )
                                    .setEnableFallback(true)
                                    .build(),
                            )
                            .addListener(
                                object : Transformer.Listener {
                                    override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                                        if (continuation.isActive) continuation.resume(true)
                                    }

                                    override fun onError(
                                        composition: Composition,
                                        exportResult: ExportResult,
                                        exportException: ExportException,
                                    ) {
                                        if (continuation.isActive) continuation.resume(false)
                                    }
                                },
                            )
                            .build()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resume(false)
                        return@suspendCancellableCoroutine
                    }
                    continuation.invokeOnCancellation { runCatching { transformer.cancel() } }
                    val item = EditedMediaItem.Builder(MediaItem.fromUri(uri))
                        .setEffects(Effects(emptyList(), videoEffects))
                        .build()
                    val composition = Composition.Builder(EditedMediaItemSequence.Builder(item).build()).build()
                    try {
                        transformer.start(composition, output.absolutePath)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (continuation.isActive) continuation.resume(false)
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                false
            }
        }
    } finally {
        if (!completed) {
            // Failure, an early return or cancellation: never leave a partial chat_video_*.mp4
            // behind. NonCancellable so the delete still runs while the coroutine is cancelling.
            deleteTempOutput(output)
        }
    }
    return if (completed) output else null
}
