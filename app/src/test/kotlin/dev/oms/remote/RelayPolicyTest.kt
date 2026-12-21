package dev.oms.remote

import dev.oms.remote.ui.UiSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class RelayPolicyTest {
    private val key = "A".repeat(43)

    @After
    fun reset() {
        UiSettings.myRelay = ""
        UiSettings.onlyMyRelay = false
    }

    @Test
    fun normalizesHostsAndSchemes() {
        assertEquals("wss://relay.example.com", RelayPolicy.normalize("relay.example.com/"))
        assertEquals("wss://relay.example.com/x", RelayPolicy.normalize("https://relay.example.com/x/"))
        assertEquals("ws://10.0.0.2:8080", RelayPolicy.normalize("http://10.0.0.2:8080"))
        assertNull(RelayPolicy.normalize("   "))
        assertNull(RelayPolicy.normalize("ftp://relay.example.com"))
    }

    @Test
    fun shortLinksGoToYourRelayOnlyWhenOneIsSet() {
        val short = "ABCDEFGHIJ.$key"
        assertEquals(short, RelayPolicy.expandShortLink(short))
        UiSettings.myRelay = "relay.example.com"
        assertEquals("wss://relay.example.com/r/$short", RelayPolicy.expandShortLink(short))
        assertEquals("join: wss://relay.example.com/r/$short", RelayPolicy.expandShortLink("join: $short"))
        assertEquals("wss://relay.example.com/r/ABCDEFGHIJ.$key", RelayPolicy.expandShortLink("ABCDEFGHIJ#$key"))
    }

    @Test
    fun fullLinksAreLeftAlone() {
        UiSettings.myRelay = "relay.example.com"
        val full = "wss://other.relay.test/r/ABCDEFGHIJ.$key"
        assertEquals(full, RelayPolicy.expandShortLink(full))
        val browser = "https://other.relay.test/#ABCDEFGHIJ.$key"
        assertEquals(browser, RelayPolicy.expandShortLink(browser))
    }

    @Test
    fun onlyMyRelayRefusesOtherRelays() {
        assertNull(RelayPolicy.refusal("wss://other.relay.test/r/room"))
        UiSettings.onlyMyRelay = true
        UiSettings.myRelay = "Relay.Example.com"
        assertNull(RelayPolicy.refusal("wss://relay.example.com/r/room"))
        assertNotNull(RelayPolicy.refusal("wss://other.relay.test/r/room"))
        assertNotNull(RelayPolicy.refusal("wss://relay.example.com:444/r/room"))
        UiSettings.myRelay = ""
        assertNull(RelayPolicy.refusal("wss://my.omp.sh/r/room"))
        assertNotNull(RelayPolicy.refusal("wss://relay.example.com/r/room"))
    }
}
