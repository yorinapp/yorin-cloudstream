package app.yorin.server.net

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class LanAddressTest {
    private fun c(name: String, address: String, multicast: Boolean = true) =
        LanAddress.Candidate(name, InetAddress.getByName(address), multicast)

    @Test
    fun privateIpv4OnEthernetOrWifiComesFirst() {
        val ranked = listOf(
            c("en5", "fd00::20"),
            c("en0", "203.0.113.7"),
            c("bond0", "10.0.0.4"),
            c("en0", "192.168.1.20"),
            c("en1", "192.168.1.21", multicast = false),
        ).sortedBy { LanAddress.rank(it) }.map { it.address.hostAddress }
        assertEquals(listOf("192.168.1.20", "192.168.1.21", "10.0.0.4", "203.0.113.7", "fd00:0:0:0:0:0:0:20"), ranked)
    }

    @Test
    fun wildcardsAreRecognised() {
        listOf("0.0.0.0", "::", "[::]", "").forEach { assertTrue(it, LanAddress.isWildcard(it)) }
        assertFalse(LanAddress.isWildcard("127.0.0.1"))
        assertFalse(LanAddress.isWildcard("192.168.1.20"))
    }

    @Test
    fun aWildcardBindIsNeverShownAsWildcard() {
        val a = LanAddress.advertised("0.0.0.0")
        assertFalse(a.isAnyLocalAddress)
        assertEquals(LanAddress.pick() ?: InetAddress.getLoopbackAddress(), a)
        LanAddress.candidates().forEach {
            assertFalse(it.address.isLoopbackAddress)
            assertFalse(it.address.isLinkLocalAddress)
        }
    }

    @Test
    fun aSpecificBindIsKept() {
        assertEquals(InetAddress.getByName("127.0.0.1"), LanAddress.advertised("127.0.0.1"))
    }
}
