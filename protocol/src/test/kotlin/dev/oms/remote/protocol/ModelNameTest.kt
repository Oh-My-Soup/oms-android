package dev.oms.remote.protocol

import dev.oms.remote.protocol.api.ModelName
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ModelNameTest {
    @Test
    fun claudeIdsReadAsFamilyAndVersion() {
        assertEquals("Sonnet 4.5", ModelName.short("anthropic/claude-sonnet-4-5"))
        assertEquals("Opus 4.5", ModelName.short("claude-opus-4-5-20251101"))
        assertEquals("Opus 4", ModelName.short("claude-opus-4"))
        assertEquals("Haiku 4.5", ModelName.short("Claude Haiku 4.5"))
    }

    @Test
    fun otherIdsOnlyLoseTheirProvider() {
        assertEquals("gpt-5.1", ModelName.short("openai/gpt-5.1"))
        assertEquals("deepseek-chat", ModelName.short("deepseek-chat"))
        assertEquals("claude-3-5-sonnet-20241022", ModelName.short("claude-3-5-sonnet-20241022"))
        assertEquals("claude-x", ModelName.short("anthropic/claude-x"))
    }

    @Test
    fun blankIsNull() {
        assertNull(ModelName.short(null))
        assertNull(ModelName.short("  "))
    }
}
