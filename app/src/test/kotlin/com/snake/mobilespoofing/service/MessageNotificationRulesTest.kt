package com.snake.mobilespoofing.service

import org.junit.Assert.assertEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure JVM tests for the per-account unread baseline and foreground suppression rules. */
class MessageNotificationRulesTest {

    @Test
    fun `no baseline never notifies`() {
        assertFalse(MessageNotificationRules.shouldNotify(-1, 0))
        assertFalse(MessageNotificationRules.shouldNotify(-1, 5))
        assertTrue(MessageNotificationRules.shouldNotify(0, 1))
    }

    @Test
    fun `only a growing total notifies`() {
        assertTrue(MessageNotificationRules.shouldNotify(2, 3))
        assertFalse(MessageNotificationRules.shouldNotify(3, 3))
        assertFalse(MessageNotificationRules.shouldNotify(3, 2))
        assertFalse(MessageNotificationRules.shouldNotify(0, 0))
    }

    @Test
    fun `an app in the foreground advances without posting`() {
        assertFalse(MessageNotificationRules.shouldPostNotification(2, 3, appInForeground = true))
        assertTrue(MessageNotificationRules.shouldPostNotification(2, 3, appInForeground = false))
        assertFalse(MessageNotificationRules.shouldPostNotification(-1, 3, appInForeground = false))
        assertFalse(MessageNotificationRules.shouldPostNotification(3, 2, appInForeground = false))
        assertFalse(MessageNotificationRules.shouldPostNotification(3, 3, appInForeground = false))
    }

    @Test
    fun `baselines are keyed per account token and never contain the raw token`() {
        val first = MessageNotificationRules.lastUnreadKey("token-a")
        val second = MessageNotificationRules.lastUnreadKey("token-b")

        assertNotEquals(first, second)
        assertEquals(first, MessageNotificationRules.lastUnreadKey("token-a"))
        assertTrue(first.startsWith("last_unread_"))
        assertFalse(first.contains("token-a"))
        assertTrue(first.removePrefix("last_unread_").matches(Regex("[0-9a-f]{16}")))
    }

    @Test
    fun `account ids are sixteen lowercase hex chars and distinguish similar tokens`() {
        val id = MessageNotificationRules.accountId("token-a")

        assertEquals(16, id.length)
        assertTrue(id.all { it in "0123456789abcdef" })
        assertNotEquals(id, MessageNotificationRules.accountId("token-a "))
        assertNotEquals(
            MessageNotificationRules.accountId("x"),
            MessageNotificationRules.accountId("y"),
        )
    }

    @Test
    fun `account id is the sha-256 prefix of the utf8 token`() {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
            .digest("你好-token".toByteArray(Charsets.UTF_8))
        val expected = digest.take(8).joinToString("") { "%02x".format(it) }

        assertEquals(expected, MessageNotificationRules.accountId("你好-token"))
    }
}
