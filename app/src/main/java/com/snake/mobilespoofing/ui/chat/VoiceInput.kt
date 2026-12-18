package com.snake.mobilespoofing.ui.chat

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

/** The visual phase of the hold-to-talk voice input. */
enum class VoicePhase { IDLE, LISTENING, PROCESSING, ERROR }

/** State the composer renders for the voice overlay. */
data class VoiceUiState(
    val phase: VoicePhase = VoicePhase.IDLE,
    val partial: String = "",
    val error: String? = null,
)

/**
 * Maps a [SpeechRecognizer] error code to the message shown to the user. Pure so the JVM unit
 * test can exercise it without an Android runtime.
 */
object VoiceErrorText {
    fun message(code: Int): String? = when (code) {
        SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "没听清，请再说一次"
        SpeechRecognizer.ERROR_NETWORK -> "语音服务网络异常"
        else -> "语音识别失败，请重试"
    }
}

/**
 * Thin wrapper around [SpeechRecognizer] for the composer's hold-to-talk button.
 *
 * Compose calls [start], [stop], [cancel] and [destroy] from the main thread — SpeechRecognizer
 * requires that. Callbacks are delivered on the main thread by the platform.
 */
class VoiceInputController(
    context: Context,
    private val onPartial: (String) -> Unit,
    private val onResult: (String) -> Unit,
    private val onError: (Int) -> Unit,
) {
    private val appContext: Context = context.applicationContext

    val available: Boolean = runCatching { SpeechRecognizer.isRecognitionAvailable(appContext) }.getOrDefault(false)

    private var recognizer: SpeechRecognizer? = null

    fun start() {
        if (!available) return
        val input = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "zh-CN")
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
        }
        runCatching { ensureRecognizer().startListening(input) }
            .onFailure { onError(SpeechRecognizer.ERROR_CLIENT) }
    }

    /** Ask the recognizer to finish: [onResult] (or [onError]) will fire. */
    fun stop() {
        runCatching { recognizer?.stopListening() }
    }

    /** Abort the current recognition without a result. */
    fun cancel() {
        runCatching { recognizer?.cancel() }
    }

    fun destroy() {
        runCatching { recognizer?.destroy() }
        recognizer = null
    }

    private fun ensureRecognizer(): SpeechRecognizer {
        recognizer?.let { return it }
        val created = SpeechRecognizer.createSpeechRecognizer(appContext)
        created.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onEvent(eventType: Int, params: Bundle?) = Unit

            override fun onError(error: Int) {
                this@VoiceInputController.onError(error)
            }

            override fun onResults(results: Bundle?) {
                val text = bestResult(results)
                if (text.isBlank()) {
                    this@VoiceInputController.onError(SpeechRecognizer.ERROR_NO_MATCH)
                } else {
                    this@VoiceInputController.onResult(text)
                }
            }

            override fun onPartialResults(partialResults: Bundle?) {
                val text = bestResult(partialResults)
                if (text.isNotBlank()) this@VoiceInputController.onPartial(text)
            }
        })
        recognizer = created
        return created
    }

    private fun bestResult(bundle: Bundle?): String =
        bundle?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
}
