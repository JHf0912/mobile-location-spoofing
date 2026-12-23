package com.snake.mobilespoofing.ui.social

import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import java.io.File

/** A finished recording: the m4a/AAC file plus how long it ran. */
data class VoiceRecording(
    val file: File,
    val durationMs: Long,
)

/**
 * Records a short voice message to a temporary m4a (AAC) file with [MediaRecorder].
 *
 * Nothing is sent from here: the caller stops the recorder, uploads [VoiceRecording.file] to
 * `/api/media` with `kind=voice`, then deletes the file. The microphone permission is requested by
 * the UI before [start] is called.
 */
class VoiceRecorder(private val context: Context) {

    private var recorder: MediaRecorder? = null
    private var outputFile: File? = null
    private var startedAtElapsed = 0L
    private var maxDurationReached = false

    /**
     * Invoked on the recorder's thread when the platform reaches [MAX_DURATION_MS] and stops the
     * recording asynchronously. The UI should call [stop] to collect (and send) the file, never
     * [cancel]. Set this before calling [start].
     */
    var onMaxDurationReached: (() -> Unit)? = null

    val isRecording: Boolean get() = recorder != null

    /** Starts recording. Returns false when the device could not open the microphone. */
    fun start(): Boolean {
        if (recorder != null) return true
        val dir = File(context.cacheDir, VOICE_DIR).apply { mkdirs() }
        val file = File(dir, "voice_${System.currentTimeMillis()}.m4a")
        val mediaRecorder = try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                MediaRecorder(context)
            } else {
                @Suppress("DEPRECATION")
                MediaRecorder()
            }
        } catch (_: Exception) {
            return false
        }
        return try {
            maxDurationReached = false
            mediaRecorder.setAudioSource(MediaRecorder.AudioSource.MIC)
            mediaRecorder.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            mediaRecorder.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            mediaRecorder.setAudioEncodingBitRate(64_000)
            mediaRecorder.setAudioSamplingRate(44_100)
            mediaRecorder.setOutputFile(file.absolutePath)
            // A forgotten recording must not grow forever: the platform stops it at 60 s and tells
            // us through the info callback so the UI can send it automatically.
            mediaRecorder.setMaxDuration(MAX_DURATION_MS)
            mediaRecorder.setOnInfoListener { _, what, _ ->
                if (what == MediaRecorder.MEDIA_RECORDER_INFO_MAX_DURATION_REACHED) {
                    maxDurationReached = true
                    onMaxDurationReached?.invoke()
                }
            }
            mediaRecorder.prepare()
            mediaRecorder.start()
            recorder = mediaRecorder
            outputFile = file
            startedAtElapsed = SystemClock.elapsedRealtime()
            true
        } catch (_: Exception) {
            runCatching { mediaRecorder.release() }
            runCatching { file.delete() }
            recorder = null
            outputFile = null
            maxDurationReached = false
            false
        }
    }

    /** Stops and returns the recording, or null when nothing usable was captured. */
    fun stop(): VoiceRecording? {
        val mediaRecorder = recorder ?: return null
        val file = outputFile
        val durationMs = (SystemClock.elapsedRealtime() - startedAtElapsed).coerceAtLeast(0L)
        val reachedMaxDuration = maxDurationReached
        recorder = null
        outputFile = null
        maxDurationReached = false
        val stopped = try {
            mediaRecorder.stop()
            true
        } catch (_: Exception) {
            // A recording shorter than the encoder's first GOP throws on stop(); discard it.
            // At MAX_DURATION_MS the platform stops the recorder asynchronously: stop() may throw
            // ("stop failed") even though the finalized MP4 is valid. release() below waits for
            // the writer, so keep the file in that case instead of discarding the whole recording.
            reachedMaxDuration
        } finally {
            runCatching { mediaRecorder.release() }
        }
        if (!stopped || file == null || !file.exists() || file.length() == 0L) {
            file?.let { runCatching { it.delete() } }
            return null
        }
        return VoiceRecording(file = file, durationMs = durationMs)
    }

    /** Abandons the current recording and deletes its temp file. */
    fun cancel() {
        val mediaRecorder = recorder
        val file = outputFile
        recorder = null
        outputFile = null
        maxDurationReached = false
        if (mediaRecorder != null) {
            runCatching { mediaRecorder.stop() }
            runCatching { mediaRecorder.release() }
        }
        file?.let { runCatching { it.delete() } }
    }

    /** Releases the recorder if the screen goes away mid-recording. */
    fun release() = cancel()

    companion object {
        /** Hard cap for one voice message; mirrors the UI's 60 s countdown. */
        const val MAX_DURATION_MS: Int = 60_000
        private const val VOICE_DIR = "chat_voice"
    }
}
