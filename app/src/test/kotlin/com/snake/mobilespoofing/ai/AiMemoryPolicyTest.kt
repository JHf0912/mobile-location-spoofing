package com.snake.mobilespoofing.ai

import com.snake.mobilespoofing.ui.chat.AiMemoryCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AiMemoryPolicyTest {

    @Test
    fun `normalize trims bounds dedupes and drops secret-like facts`() {
        val raw = listOf(
            "  用户喜欢   喝奶茶  ",
            "用户喜欢 喝奶茶",
            "",
            "用户的密码是 123456",
            "用户住在南京",
            "x".repeat(200),
        )

        val normalized = AiMemoryPolicy.normalize(raw)

        assertEquals("用户喜欢 喝奶茶", normalized[0])
        assertTrue("用户住在南京" in normalized)
        assertFalse(normalized.any { it.contains("密码") })
        assertTrue(normalized.none { it.length > AiMemoryPolicy.MAX_ENTRY_LENGTH })
        assertEquals(normalized.size, normalized.distinct().size)
    }

    @Test
    fun `merge keeps existing order ignores duplicates and keeps the newest bounded entries`() {
        val existing = listOf("用户叫小明", "用户喜欢喝奶茶")

        assertEquals(
            listOf("用户叫小明", "用户喜欢喝奶茶", "用户住在南京"),
            AiMemoryPolicy.merge(existing, listOf("用户喜欢喝奶茶", "用户住在南京")),
        )

        val many = (1..AiMemoryPolicy.MAX_ENTRIES + 5).map { "事实$it" }
        val merged = AiMemoryPolicy.merge(emptyList(), many)
        assertEquals(AiMemoryPolicy.MAX_ENTRIES, merged.size)
        assertEquals("事实6", merged.first())
        assertEquals("事实45", merged.last())
    }

    @Test
    fun `prompt block is empty without memories and lists facts otherwise`() {
        assertEquals("", AiMemoryPolicy.promptBlock(emptyList()))
        val block = AiMemoryPolicy.promptBlock(listOf("用户叫小明", "用户喜欢喝奶茶"))
        assertTrue(block.contains("用户画像"))
        assertTrue(block.contains("用户叫小明"))
        assertTrue(block.contains("用户喜欢喝奶茶"))
    }

    @Test
    fun `json codec round trips and tolerates malformed storage`() {
        val items = listOf("用户叫小明", "用户住在南京")

        assertEquals(items, AiMemoryCodec.decode(AiMemoryCodec.encode(items)))
        assertTrue(AiMemoryCodec.decode(null).isEmpty())
        assertTrue(AiMemoryCodec.decode("not json").isEmpty())
        assertEquals(
            listOf("用户叫小明"),
            AiMemoryCodec.decode("""["用户叫小明", 12, null, " "]"""),
        )
    }
}
