package com.snake.mobilespoofing.ui.chat

import android.speech.SpeechRecognizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test

class VoiceErrorTextTest {

    @Test
    fun `no match and speech timeout ask the user to speak again`() {
        assertEquals("没听清，请再说一次", VoiceErrorText.message(SpeechRecognizer.ERROR_NO_MATCH))
        assertEquals("没听清，请再说一次", VoiceErrorText.message(SpeechRecognizer.ERROR_SPEECH_TIMEOUT))
    }

    @Test
    fun `network error says the voice service failed`() {
        assertEquals("语音服务网络异常", VoiceErrorText.message(SpeechRecognizer.ERROR_NETWORK))
    }

    @Test
    fun `other errors fall back to a generic message`() {
        assertNotNull(VoiceErrorText.message(SpeechRecognizer.ERROR_CLIENT))
        assertEquals("语音识别失败，请重试", VoiceErrorText.message(SpeechRecognizer.ERROR_CLIENT))
        assertEquals("语音识别失败，请重试", VoiceErrorText.message(12345))
    }
}
