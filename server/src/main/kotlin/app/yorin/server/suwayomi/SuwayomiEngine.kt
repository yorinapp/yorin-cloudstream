package app.yorin.server.suwayomi

import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.security.MessageDigest
import java.time.Duration
import java.util.concurrent.TimeUnit

/** The pinned, official Suwayomi-Server release the server downloads on first use. */
data class SuwayomiRelease(val version: String, val url: String, val sha256: String, val size: Long) {
    val fileName: String get() = url.substringAfterLast('/')

    companion object {
        val PINNED = SuwayomiRelease(
            version = "v2.4.2373",
            url = "https://github.com/Suwayomi/Suwayomi-Server/releases/download/v2.4.2373/Suwayomi-Server-v2.4.2373.jar",
            sha256 = "dd05d523cc785b7acf90c9feac0bc84c53d5fb3af5ab2a33653646e2076e5217",
            size = 182_957_524,
        )
    }
}

/**
 * The Mihon engine: the official, unmodified Suwayomi-Server, downloaded on first use (SHA-256 checked), run
 * headless as a child process on a free loopback port, and reached only through the proxy at `/<token>/suwayomi/`.
 * With [localJar] (`--suwayomi-jar`) that file is used instead of a download; it must still be the pinned release.
 * While downloading, [info] has `downloadedBytes` next to `downloadBytes`.
 */
class SuwayomiEngine(
    private val dir: File,
    private val release: SuwayomiRelease = SuwayomiRelease.PINNED,
    private val localJar: File? = null,
    private val javaBin: String = File(System.getProperty("java.home"), "bin/java").path,
    private val download: (url: String, dest: File) -> Unit = ::httpDownload,
    private val readyTimeoutMs: Long = 180_000,
) {
    enum class Status { OFF, DOWNLOADING, STARTING, RUNNING, FAILED }

    @Volatile var status: Status = Status.OFF
        private set
    @Volatile var error: String? = null
        private set
    @Volatile private var port: Int = 0
    @Volatile private var process: Process? = null
    @Volatile var startedInMs: Long? = null
        private set

    val logFile: File get() = File(dir, "suwayomi.log")

    /** Where the proxy sends requests, or null while Suwayomi isn't running. */
    fun upstream(): URI? = if (status == Status.RUNNING) URI("http://127.0.0.1:$port") else null

    /** Downloads (if needed) and starts Suwayomi on a background thread. */
    fun startAsync(): Thread = Thread({ start() }, "suwayomi-start").apply { isDaemon = true; start() }

    fun start() {
        val began = System.nanoTime()
        try {
            val jar = ensureJar()
            status = Status.STARTING
            launch(jar)
            waitUntilReady()
            startedInMs = (System.nanoTime() - began) / 1_000_000
            status = Status.RUNNING
        } catch (e: Exception) {
            fail(e.message ?: e.javaClass.simpleName)
        }
    }

    private fun fail(message: String) {
        error = message
        status = Status.FAILED
        process?.destroy()
    }

    private val partFile: File get() = File(dir, release.fileName + ".part")

    @Volatile private var downloading = false

    /** Bytes of the download so far while it runs, else null. */
    val downloadedBytes: Long?
        get() = if (downloading) partFile.length() else null

    /**
     * The verified jar, downloading it when it is missing. A file whose checksum doesn't match is never kept. With
     * [localJar], that jar, checked the same way and never downloaded.
     */
    fun ensureJar(): File {
        if (localJar != null) {
            if (!localJar.isFile) throw IOException("Suwayomi jar ${localJar.path} not found")
            val actual = sha256(localJar)
            if (actual != release.sha256) {
                throw IOException("${localJar.path} is not Suwayomi-Server ${release.version} (expected ${release.sha256}, got $actual)")
            }
            return localJar
        }
        val jar = File(dir, release.fileName)
        if (jar.isFile && sha256(jar) == release.sha256) return jar
        status = Status.DOWNLOADING
        dir.mkdirs()
        val part = partFile
        part.delete()
        try {
            downloading = true
            download(release.url, part)
        } catch (e: Exception) {
            // A cut connection leaves a partial file behind; never keep it.
            part.delete()
            throw e
        } finally {
            downloading = false
        }
        val actual = sha256(part)
        if (actual != release.sha256) {
            part.delete()
            throw IOException("Suwayomi download failed its checksum (expected ${release.sha256}, got $actual)")
        }
        jar.delete()
        if (!part.renameTo(jar)) throw IOException("cannot write ${jar.path}")
        return jar
    }

    /** The command line: headless, loopback only, no browser, no tray, no web UI, no Chromium download. */
    fun command(jar: File, port: Int): List<String> = listOf(
        javaBin,
        "-Dsuwayomi.tachidesk.config.server.rootDir=${File(dir, "root").absolutePath}",
        "-Dsuwayomi.tachidesk.config.server.ip=127.0.0.1",
        "-Dsuwayomi.tachidesk.config.server.port=$port",
        "-Dsuwayomi.tachidesk.config.server.initialOpenInBrowserEnabled=false",
        "-Dsuwayomi.tachidesk.config.server.systemTrayEnabled=false",
        "-Dsuwayomi.tachidesk.config.server.webUIEnabled=false",
        "-Dsuwayomi.tachidesk.config.server.kcefEnabled=false",
        "-Dsuwayomi.tachidesk.config.server.authMode=NONE",
        "-Djava.awt.headless=true",
        "-jar", jar.absolutePath,
    )

    private fun launch(jar: File) {
        port = freePort()
        logFile.parentFile.mkdirs()
        val builder = ProcessBuilder(command(jar, port))
            .directory(dir)
            .redirectErrorStream(true)
            .redirectOutput(ProcessBuilder.Redirect.to(logFile))
        process = builder.start()
    }

    private fun waitUntilReady() {
        val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(2)).build()
        val deadline = System.currentTimeMillis() + readyTimeoutMs
        val probe = HttpRequest.newBuilder(URI("http://127.0.0.1:$port/api/graphql"))
            .timeout(Duration.ofSeconds(5))
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString("""{"query":"{ aboutServer { version } }"}"""))
            .build()
        while (System.currentTimeMillis() < deadline) {
            val p = process ?: throw IOException("Suwayomi did not start")
            if (!p.isAlive) throw IOException("Suwayomi exited with code ${p.exitValue()}")
            try {
                val response = client.send(probe, HttpResponse.BodyHandlers.discarding())
                if (response.statusCode() == 200) return
            } catch (_: IOException) {
                // Not listening yet.
            }
            Thread.sleep(250)
        }
        throw IOException("Suwayomi did not answer within ${readyTimeoutMs / 1000} s")
    }

    fun stop() {
        val p = process ?: return
        p.destroy()
        if (!p.waitFor(10, TimeUnit.SECONDS)) p.destroyForcibly()
        process = null
        status = Status.OFF
    }

    /** The process id, for measurements. */
    fun pid(): Long? = process?.pid()

    /** The last [n] lines of Suwayomi's output, for the "failed" status. */
    fun lastLogLines(n: Int = 20): List<String> =
        if (logFile.isFile) logFile.readLines().takeLast(n) else emptyList()

    fun info(): Map<String, Any?> = buildMap {
        put("id", "suwayomi")
        put("status", status.name.lowercase())
        put("version", release.version)
        put("downloadBytes", release.size)
        downloadedBytes?.let { put("downloadedBytes", it) }
        error?.let { put("error", it) }
    }

    companion object {
        fun sha256(file: File): String = file.inputStream().use { sha256(it) }

        fun sha256(input: InputStream): String {
            val digest = MessageDigest.getInstance("SHA-256")
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

        fun freePort(): Int = ServerSocket(0, 0, InetAddress.getLoopbackAddress()).use { it.localPort }

        fun httpDownload(url: String, dest: File) {
            val client = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(30)).build()
            val request = HttpRequest.newBuilder(URI(url)).header("User-Agent", "YorinServer").GET().build()
            val response = client.send(request, HttpResponse.BodyHandlers.ofFile(dest.toPath()))
            if (response.statusCode() != 200) {
                dest.delete()
                throw IOException("HTTP ${response.statusCode()} for $url")
            }
        }
    }
}
