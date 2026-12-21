package dev.oms.remote.protocol

import dev.oms.remote.protocol.api.HostText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HostTextTest {
    @Test
    fun presetGlyphsBecomeTheUnicodePresetGlyph() {
        // status.success, status.warning, cmd.memory (a plane-15 code point), lang.docker
        assertEquals("✔ done", HostText.glyphs("\uF00C done"))
        assertEquals("⚠ low balance", HostText.glyphs("\uF12A low balance"))
        assertEquals("🧠 memory", HostText.glyphs("\uDB80\uDF5B memory"))
        assertEquals("🐳 DOCKER: Build images", HostText.glyphs("\uE7B0 DOCKER: Build images"))
        // thinking.high is "<glyph> high" in both presets: only the glyph changes.
        assertEquals("◒ high", HostText.glyphs("\uDB82\uDEA3 high"))
    }

    @Test
    fun titleCardIconsBecomeAnEmojiOfTheSamePicture() {
        assertEquals("🐛 HYPR: Fix crash", HostText.glyphs("\uDB80\uDCE4 HYPR: Fix crash")) // md-bug
        assertEquals("🛡️ SHELL: Diagnose AV block", HostText.glyphs("\uDB83\uDECC SHELL: Diagnose AV block")) // md-shield_alert
        assertEquals("🧪 TEST: Flaky suite", HostText.glyphs("\uDB81\uDE68 TEST: Flaky suite")) // md-test_tube
        assertEquals("🌲 TREE: Walk dirs", HostText.glyphs("\uDB81\uDE45 TREE: Walk dirs")) // md-file_tree
    }

    @Test
    fun otherPrivateUseCharactersAreRemovedWithTheirSpace() {
        // md-chevron_double_left and a BMP code point no preset or keyword knows
        assertEquals("CODE: Title", HostText.glyphs("\uDB80\uDD3D CODE: Title"))
        assertEquals("a b", HostText.glyphs("a \uF8FF b"))
        assertEquals("line\nnext", HostText.glyphs("line \uF8FF\n\uF8FF next"))
        assertEquals("end", HostText.glyphs("end \uF8FF"))
    }

    @Test
    fun plainTextIsReturnedAsIs() {
        val text = "No icons here: ✓ ✗ 🍜 → …"
        assertTrue(text === HostText.glyphs(text), "text without icons is not copied")
        assertEquals("😀 ok", HostText.glyphs("😀 ok"))
    }

    @Test
    fun jsonErrorBodiesGiveTheirMessage() {
        assertEquals(
            "Insufficient balance",
            HostText.errorSummary("""402 {"error":{"message":"Insufficient balance","type":"insufficient_balance","request_id":"req-9f2"}}"""),
        )
        assertEquals("Too Many Requests", HostText.errorSummary("""429 {"status":429,"title":"Too Many Requests"}"""))
        assertEquals(
            "Overloaded",
            HostText.errorSummary("""529 {"type":"error","error":{"type":"overloaded_error","message":"Overloaded"},"request_id":"req_011CWqmz8x7"}"""),
        )
        assertEquals(
            "The model 'z-ai/glm-5.3' is no longer available",
            HostText.errorSummary("""410 {"type":"about:blank","title":"Gone","status":410,"detail":"The model 'z-ai/glm-5.3' is no longer available"}"""),
        )
        assertEquals(
            "Upstream request failed.",
            HostText.errorSummary("""502 {"type":"about:blank","title":"Bad Gateway","status":502,"detail":"Upstream request failed."}  (type=about:blank)"""),
        )
        assertEquals(
            "Resource has been exhausted (e.g. check quota).",
            HostText.errorSummary("""[{"error":{"code":429,"message":"Resource has been exhausted (e.g. check quota).","status":"RESOURCE_EXHAUSTED"}}]"""),
        )
    }

    @Test
    fun requestIdsTypeTagsAndStatusCodesAreDropped() {
        assertEquals(
            "Insufficient Balance",
            HostText.errorSummary(
                "402 Insufficient Balance (request_id: 87597092-2271-496b-bcbf-58687aaca7df) " +
                    "(type=insufficient_balance_error param=insufficient_balance_error)",
            ),
        )
        assertEquals(
            "Router policy class \"default\" queue max_wait_ms limit reached",
            HostText.errorSummary("503 router policy class \"default\" queue max_wait_ms limit reached (current=15000, limit=15000) (type=Overloaded)"),
        )
        assertEquals(
            "Upstream error from Nvidia: Service temporarily overloaded",
            HostText.errorSummary("Upstream error from Nvidia: Service temporarily overloaded (server_error)"),
        )
        assertEquals("Rate limited", HostText.errorSummary("Rate limited. Request ID: 7f3a-22"))
    }

    @Test
    fun errorTypePrefixesAndWrappersAreHandled() {
        assertEquals("The API is temporarily overloaded, retrying", HostText.errorSummary("overloaded_error: the API is temporarily overloaded, retrying"))
        assertEquals(
            "Retry budget exhausted after 10 retries: Too Many Requests",
            HostText.errorSummary("""Retry budget exhausted after 10 retries: 429 {"status":429,"title":"Too Many Requests"}"""),
        )
        assertEquals(
            "No internet connection: couldn't reach api.example.com. Check your network or proxy and try again.",
            HostText.errorSummary("No internet connection: couldn't reach api.example.com (getaddrinfo EAI_AGAIN). Check your network or proxy and try again."),
        )
        assertEquals("Socket closed unexpectedly", HostText.errorSummary("ECONNRESET: Socket closed unexpectedly"))
        assertEquals(
            "Couldn't reach api.example.com. Check the URL, your network, or proxy.",
            HostText.errorSummary("Couldn't reach api.example.com (getaddrinfo ENOTFOUND). Check the URL, your network, or proxy."),
        )
        assertEquals(
            "Cloud Code Assist API error: Individual quota reached.",
            HostText.errorSummary("Cloud Code Assist API error (429): {\n  \"error\": {\n    \"code\": 429,\n    \"message\": \"Individual quota reached.\"\n  }\n}"),
        )
        assertEquals(
            "Rate limit exceeded: free-models-per-day",
            HostText.errorSummary("429 Rate limit exceeded: free-models-per-day retry-after-ms=36514600"),
        )
        assertEquals(
            "Router policy queue limit reached",
            HostText.errorSummary("503 router policy queue limit reached (current=15001, limit=15000)\nrouter policy queue limit reached (current=15001, limit=15000) (type=Overloaded)"),
        )
    }

    @Test
    fun plainMessagesStayAsTheyAre() {
        assertEquals("Interrupted by user", HostText.errorSummary("Interrupted by user"))
        assertEquals("Request was aborted", HostText.errorSummary("  Request was aborted \n"))
        assertEquals("OpenAI completions stream timed out (retrying)", HostText.errorSummary("OpenAI completions stream timed out (retrying)"))
        assertEquals("Line one line two", HostText.errorSummary("Line one\nline two"))
        assertEquals("", HostText.errorSummary("   "))
    }
}
