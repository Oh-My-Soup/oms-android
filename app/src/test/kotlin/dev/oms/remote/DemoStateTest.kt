package dev.oms.remote

import dev.oms.remote.protocol.api.TranscriptItem
import dev.oms.remote.ui.buildDemoUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The demo shows what the phone makes of host text: notices, short errors and mapped icons. */
class DemoStateTest {
    private val state = buildDemoUiState(nowMs = 0)

    @Test
    fun titleIconIsAnEmojiNotAPrivateUseGlyph() {
        assertEquals("📡 RELAY: Fix relay keepalive", state.header?.title)
    }

    @Test
    fun injectedTextShowsAsNotices() {
        val notices = state.items.filterIsInstance<TranscriptItem.Custom>()
        assertEquals(listOf("Background job completed", "System reminder"), notices.map { it.label })
        assertTrue(notices.all { !it.summary.isNullOrBlank() && it.text.isNotBlank() })
    }

    @Test
    fun errorsReadAsTheirMessageWithTheRawTextBehindATap() {
        val failed = state.items.filterIsInstance<TranscriptItem.Assistant>().single { it.stopReason == "error" }
        assertEquals("Insufficient balance", failed.errorMessage)
        assertTrue(failed.errorDetail.orEmpty().contains("request_id"))
        assertEquals("retry 1/3: Overloaded", state.toasts.single().text)
    }
}
