package app.yorin.server.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.net.InetAddress
import java.util.UUID
import javax.jmdns.JmDNS

class MdnsAdvertiserTest {
    @Test
    fun txtHasTheServerIdAndApiVersion() {
        assertEquals(mapOf("serverId" to "abc", "apiVersion" to "1"), MdnsAdvertiser.txtRecord("abc", 1))
        assertEquals("_yorin._tcp.local.", MdnsAdvertiser.SERVICE_TYPE)
    }

    @Test
    fun onlyReachableAddressesAreAdvertised() {
        assertFalse(MdnsAdvertiser.shouldAdvertise(InetAddress.getByName("127.0.0.1")))
        assertFalse(MdnsAdvertiser.shouldAdvertise(InetAddress.getByName("0.0.0.0")))
        assertTrue(MdnsAdvertiser.shouldAdvertise(InetAddress.getByName("192.168.1.20")))
    }

    /**
     * On a real LAN interface: a second mDNS responder in this process browses `_yorin._tcp` and resolves the
     * service with its port and TXT record. Skipped on machines without a multicast-capable LAN address, or where
     * the system refuses multicast to this process (macOS without Local Network access).
     */
    @Test
    fun isFoundOnTheNetworkWithItsTxtRecord() {
        // A live check on a real network: CI runners report multicast interfaces but drop the packets.
        assumeTrue("live network check, skipped on CI", System.getenv("CI") == null)
        val lan = LanAddress.candidates().firstOrNull { it.multicast }?.address
        assumeTrue("no multicast LAN address", lan != null)
        val serverId = UUID.randomUUID().toString()
        val name = "Yorin Test ${serverId.take(8)}"
        val advertiser = MdnsAdvertiser(lan!!, 4610, name, serverId, 1)
        val started = advertiser.start()
        assumeTrue("multicast unavailable: ${advertiser.error}", started || advertiser.error?.contains("multicast is not available") != true)
        assertTrue(advertiser.error, started)
        val browser = JmDNS.create(lan, "yorin-test-browser")
        try {
            val info = browser.getServiceInfo(MdnsAdvertiser.SERVICE_TYPE, name, 10_000)
            assertNotNull("service not resolved", info)
            assertEquals(4610, info.port)
            assertEquals(serverId, info.getPropertyString("serverId"))
            assertEquals("1", info.getPropertyString("apiVersion"))
            assertTrue(browser.list(MdnsAdvertiser.SERVICE_TYPE, 5_000).any { it.name == name })
        } finally {
            browser.close()
            advertiser.stop()
        }
    }
}
