package app.yorin.server

import kotlin.system.exitProcess

fun main(args: Array<String>) {
    val began = System.nanoTime()
    if ("--help" in args || "-h" in args) {
        println(ServerConfig.USAGE)
        return
    }
    val config = try {
        ServerConfig.parse(args)
    } catch (e: IllegalArgumentException) {
        System.err.println(e.message)
        System.err.println(ServerConfig.USAGE)
        exitProcess(2)
    }
    val server = try {
        YorinServer(config).start()
    } catch (e: java.io.IOException) {
        System.err.println("Yorin Server could not listen on ${config.host}:${config.port}: ${e.message}")
        exitProcess(1)
    }
    Runtime.getRuntime().addShutdownHook(Thread { server.stop() })
    config.parentPid?.let { ParentWatch.start(it) { exitProcess(0) } }
    val ms = (System.nanoTime() - began) / 1_000_000
    val pairing = server.pairing()
    println("Yorin Server ${YorinServer.VERSION} listening on ${pairing.url}/ (ready in $ms ms)")
    if (server.advertisedAddress.isLoopbackAddress) {
        println("This computer only. Share on the network with --host 0.0.0.0.")
    } else if (config.mdns) {
        println("Advertising on the network as \"${config.name}\" (Bonjour _yorin._tcp).")
    }
    println("Pair a Yorin app with: ${pairing.payload}")
    println("Token and server id: ${config.dataDir.resolve("server.json")}")
    Thread.currentThread().join()
}
