package app.yorin.server.net

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import javax.jmdns.JmDNS
import javax.jmdns.ServiceInfo

/**
 * Bonjour / mDNS: advertises `_yorin._tcp` on [address] (a LAN address, never loopback) with the server id and API
 * version in the TXT record, so Yorin apps on the network find the server. Started in the background (JmDNS probes
 * for about a second), stopped with the server.
 */
class MdnsAdvertiser(
    private val address: InetAddress,
    private val port: Int,
    private val name: String,
    private val serverId: String,
    private val apiVersion: Int,
) {
    @Volatile private var jmdns: JmDNS? = null
    @Volatile var error: String? = null
        private set

    val txt: Map<String, String> get() = txtRecord(serverId, apiVersion)

    /**
     * Registers the service; returns false (with [error]) when multicast isn't available on [address] (JmDNS
     * itself would fail silently, so one mDNS query for `_yorin._tcp` is sent first to find out).
     */
    @Synchronized
    fun start(): Boolean {
        if (jmdns != null) return true
        return try {
            probe(address)
            val instance = JmDNS.create(address, "yorin-server")
            instance.registerService(ServiceInfo.create(SERVICE_TYPE, name, port, 0, 0, txt))
            jmdns = instance
            true
        } catch (e: Exception) {
            error = e.message ?: e.javaClass.simpleName
            System.err.println("Bonjour (_yorin._tcp) is off: $error")
            false
        }
    }

    fun startAsync(): Thread = Thread({ start() }, "mdns").apply { isDaemon = true; start() }

    @Synchronized
    fun stop() {
        val instance = jmdns ?: return
        jmdns = null
        runCatching {
            instance.unregisterAllServices()
            instance.close()
        }
    }

    companion object {
        const val SERVICE_TYPE = "_yorin._tcp.local."

        fun txtRecord(serverId: String, apiVersion: Int): Map<String, String> =
            mapOf("serverId" to serverId, "apiVersion" to apiVersion.toString())

        /**
         * Sends one mDNS question (PTR `_yorin._tcp.local`) from [address]; throws when the system refuses multicast
         * there (on macOS, an app without Local Network access gets "No route to host").
         */
        fun probe(address: InetAddress) {
            val group = InetAddress.getByName(if (address is Inet4Address) "224.0.0.251" else "ff02::fb")
            val query = ByteArrayOutputStream().apply {
                write(ByteArray(12).also { it[5] = 1 }) // id 0, flags 0, one question
                SERVICE_TYPE.trimEnd('.').split('.').forEach { label -> write(label.length); write(label.toByteArray()) }
                write(byteArrayOf(0, 0, 12, 0, 1)) // end of name, type PTR, class IN
            }.toByteArray()
            try {
                DatagramSocket(InetSocketAddress(address, 0)).use { it.send(DatagramPacket(query, query.size, group, 5353)) }
            } catch (e: IOException) {
                throw IOException("multicast is not available on ${address.hostAddress} (${e.message}); on macOS, allow Local Network access", e)
            }
        }

        /** Advertised only for an address other devices can reach. */
        fun shouldAdvertise(address: InetAddress): Boolean = !address.isLoopbackAddress && !address.isAnyLocalAddress
    }
}
