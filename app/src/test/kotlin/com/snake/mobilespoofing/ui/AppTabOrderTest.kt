package com.snake.mobilespoofing.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class AppTabOrderTest {

    @Test
    fun `bottom tabs are AI then LOCATION then CHAT then ME`() {
        assertEquals(listOf("AI", "LOCATION", "CHAT", "ME"), AppTab.entries.map { it.name })
        assertEquals(AppTab.AI, AppTab.entries.first())
    }

    @Test
    fun `secondary screens include the new social and admin destinations`() {
        val names = AppScreen.entries.map { it.name }
        assertEquals(true, names.containsAll(listOf("CHAT_ROOM", "FRIENDS", "ADMIN")))
        assertEquals(false, names.contains("PROFILE_EDIT"))
        assertEquals(false, names.contains("CHANGE_PASSWORD"))
    }
}
