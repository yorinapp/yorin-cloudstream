package app.yorin.server.net

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface

/**
 * The address other devices on the home network reach this computer at: for a wildcard bind (`0.0.0.0`) the best
 * LAN address of an interface that is up, not loopback, not a tunnel and not virtual (IPv4 private addresses on
 * Ethernet or Wi-Fi first); for a bind to one address, that address.
 */
object LanAddress {
    private val WILDCARDS = setOf("", "0.0.0.0", "::", "[::]", "0:0:0:0:0:0:0:0")

    /** Interface name prefixes of tunnels, VPNs, bridges and virtual machines, never offered to other devices. */
    private val SKIPPED = listOf(
        "utun", "tun", "tap", "awdl", "llw", "bridge", "docker", "br-", "veth", "vboxnet", "vmnet", "virbr",
        "zt", "tailscale", "wg", "anpi", "ap", "gif", "stf", "p2p",
    )

    fun isWildcard(host: String): Boolean = host in WILDCARDS

    /** One address per usable interface, in [rank] order. */
    fun candidates(): List<Candidate> = runCatching {
        NetworkInterface.getNetworkInterfaces().toList()
            .filter { runCatching { it.isUp && !it.isLoopback && !it.isVirtual && !it.isPointToPoint }.getOrDefault(false) }
            .filter { i -> SKIPPED.none { i.name.lowercase().startsWith(it) } }
            .flatMap { i -> i.inetAddresses.toList().map { Candidate(i.name, it, runCatching { i.supportsMulticast() }.getOrDefault(false)) } }
            .filter { !it.address.isLoopbackAddress && !it.address.isLinkLocalAddress && !it.address.isAnyLocalAddress }
    }.getOrDefault(emptyList()).sortedBy { rank(it) }

    data class Candidate(val interfaceName: String, val address: InetAddress, val multicast: Boolean)

    /** Lower is better: IPv4 private on en/eth/wlan, other IPv4 private, other IPv4, then IPv6. */
    fun rank(c: Candidate): Int {
        val v4 = c.address is Inet4Address
        val private = c.address.isSiteLocalAddress
        val physical = listOf("en", "eth", "wlan", "wl").any { c.interfaceName.lowercase().startsWith(it) }
        return when {
            v4 && private && physical -> 0
            v4 && private -> 1
            v4 -> 2
            else -> 3
        } * 2 + if (c.multicast) 0 else 1
    }

    /** The LAN address to show and advertise, or null when there is none (no network). */
    fun pick(): InetAddress? = candidates().firstOrNull()?.address

    /**
     * The address clients use for a server bound to [bindHost]: the bind address itself, or for a wildcard the
     * picked LAN address (loopback when there is no network).
     */
    fun advertised(bindHost: String): InetAddress =
        if (isWildcard(bindHost)) pick() ?: InetAddress.getLoopbackAddress() else InetAddress.getByName(bindHost.removeSurrounding("[", "]"))

    /** `http://<address>:<port>`, IPv6 in brackets, no zone. */
    fun origin(address: InetAddress, port: Int): String {
        val host = address.hostAddress.substringBefore('%')
        return if (':' in host) "http://[$host]:$port" else "http://$host:$port"
    }
}
