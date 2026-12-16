package app.yorin.server

import java.io.File

/**
 * Command line: `--port 4610 --host 127.0.0.1 --data <dir> --engines cloudstream,mihon,suwayomi --name <name>
 * --reset-token --no-mdns --suwayomi-jar <jar> --parent-pid <pid>`.
 *
 * `--parent-pid` (or the env `YORIN_SERVER_PARENT_PID`) makes the server exit when that process is gone, so a
 * desktop app that is killed hard doesn't leave it running.
 *
 * `--suwayomi-jar` uses a Suwayomi-Server jar that is already there (the Docker image's, or one downloaded before)
 * instead of downloading it; it must still be the pinned release (SHA-256 checked).
 */
data class ServerConfig(
    val host: String = "127.0.0.1",
    val port: Int = DEFAULT_PORT,
    val dataDir: File = File(System.getProperty("user.home"), ".yorin-server"),
    val engines: Set<String> = setOf(CLOUDSTREAM, MIHON),
    val resetToken: Boolean = false,
    val name: String = "Yorin Server",
    /** Bonjour `_yorin._tcp` when bound to a LAN address (or every address); `--no-mdns` turns it off. */
    val mdns: Boolean = true,
    val suwayomiJar: File? = null,
    val parentPid: Long? = null,
) {
    companion object {
        const val USAGE = "usage: yorin-server [--port 4610] [--host 127.0.0.1|0.0.0.0|<address>] [--data DIR] " +
            "[--engines cloudstream,mihon,suwayomi] [--name NAME] [--reset-token] [--no-mdns] [--suwayomi-jar JAR] [--parent-pid PID]"

        const val DEFAULT_PORT = 4610
        const val CLOUDSTREAM = "cloudstream"
        const val SUWAYOMI = "suwayomi"
        /** The Mihon extension host (extension-host/), at `/<token>/mihon/call`. */
        const val MIHON = "mihon"

        const val PARENT_PID_ENV = "YORIN_SERVER_PARENT_PID"

        fun parse(args: Array<String>, env: Map<String, String> = System.getenv()): ServerConfig {
            var config = ServerConfig(parentPid = env[PARENT_PID_ENV]?.toLongOrNull()?.takeIf { it > 0 })
            var i = 0
            fun value(): String = args.getOrNull(++i) ?: throw IllegalArgumentException("${args[i - 1]} needs a value")
            while (i < args.size) {
                config = when (val arg = args[i]) {
                    "--host" -> config.copy(host = value())
                    "--port" -> config.copy(port = value().toIntOrNull()?.takeIf { it in 0..65535 } ?: throw IllegalArgumentException("--port needs a port number"))
                    "--data" -> config.copy(dataDir = File(value()))
                    "--engines" -> config.copy(engines = value().split(',').map { it.trim() }.filter { it.isNotEmpty() }.toSet())
                    "--name" -> config.copy(name = value())
                    "--reset-token" -> config.copy(resetToken = true)
                    "--no-mdns" -> config.copy(mdns = false)
                    "--suwayomi-jar" -> config.copy(suwayomiJar = File(value()))
                    "--parent-pid" -> config.copy(parentPid = value().toLongOrNull()?.takeIf { it > 0 } ?: throw IllegalArgumentException("--parent-pid needs a process id"))
                    else -> throw IllegalArgumentException("unknown argument $arg")
                }
                i++
            }
            return config
        }
    }
}
