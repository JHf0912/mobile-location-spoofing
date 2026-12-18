package com.snake.mobilespoofing.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shell hides the bottom tabs while the software keyboard is up (`isImeVisible`), which is what
 * keeps the chat composer flush against the keyboard instead of one nav-bar height above it.
 */
class AppShellImeTest {

    @Test
    fun `ime is not visible when its bottom inset is zero`() {
        assertFalse(isImeVisible(0))
    }

    @Test
    fun `ime is visible when its bottom inset is positive`() {
        assertTrue(isImeVisible(1))
        assertTrue(isImeVisible(720))
    }
}
