package com.sjserver.app

import android.content.Context
import android.net.wifi.WifiManager
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class DiscoveredEndpoint(
    val ip: String,
    val port: Int,
    val pingMs: Long
) {
    val url: String get() = "http://$ip:$port"
}

object LanScanner {

    fun getLocalWifiIp(context: Context): String {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ipInt = wm.connectionInfo.ipAddress
            if (ipInt == 0) "Not Connected to Wi-Fi"
            else "${ipInt and 0xff}.${(ipInt shr 8) and 0xff}.${(ipInt shr 16) and 0xff}.${(ipInt shr 24) and 0xff}"
        } catch (_: Exception) { "Unavailable" }
    }

    fun getSubnetPrefix(context: Context): String? {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val ipInt = wm.connectionInfo.ipAddress
            if (ipInt == 0) null
            else "${ipInt and 0xff}.${(ipInt shr 8) and 0xff}.${(ipInt shr 16) and 0xff}."
        } catch (_: Exception) { null }
    }

    fun pingUrl(urlStr: String, timeoutMs: Int = 900): Pair<Boolean, Long> {
        return try {
            val host = ServerStorage.extractHost(urlStr)
            val port = ServerStorage.extractPort(urlStr, if (urlStr.startsWith("https://", true)) 443 else 80)
            val t0 = System.currentTimeMillis()
            Socket().use { sock ->
                sock.connect(InetSocketAddress(host, port), timeoutMs)
            }
            true to (System.currentTimeMillis() - t0)
        } catch (_: Exception) {
            false to -1L
        }
    }

    fun scanSubnetForPort(context: Context, port: Int, onDone: (List<String>) -> Unit) {
        Thread {
            val found = mutableListOf<String>()
            val prefix = getSubnetPrefix(context)
            if (prefix != null) {
                val pool = Executors.newFixedThreadPool(60)
                for (last in 1..254) {
                    val ip = prefix + last
                    pool.execute {
                        try {
                            Socket().use { s -> s.connect(InetSocketAddress(ip, port), 230) }
                            synchronized(found) { found.add("http://$ip:$port") }
                        } catch (_: Exception) { }
                    }
                }
                pool.shutdown()
                try { pool.awaitTermination(5, TimeUnit.SECONDS) } catch (_: Exception) { }
            }
            onDone(found)
        }.start()
    }

    /**
     * Multi-Port Same Wi-Fi Active Server Discovery:
     * Scans all 254 IPs across all given ports concurrently and streams hits live!
     */
    fun discoverActiveServersOnWifi(
        context: Context,
        ports: IntArray,
        cancelFlag: AtomicBoolean,
        onProgress: (Int, Int) -> Unit,
        onFound: (DiscoveredEndpoint) -> Unit,
        onComplete: (List<DiscoveredEndpoint>) -> Unit
    ) {
        Thread {
            val results = mutableListOf<DiscoveredEndpoint>()
            val prefix = getSubnetPrefix(context)
            if (prefix == null) {
                onComplete(results)
                return@Thread
            }
            val total = 254 * ports.size
            val done = AtomicInteger(0)
            val pool = Executors.newFixedThreadPool(80)

            for (port in ports) {
                for (last in 1..254) {
                    val ip = prefix + last
                    pool.execute {
                        if (cancelFlag.get()) return@execute
                        try {
                            val t0 = System.currentTimeMillis()
                            Socket().use { s -> s.connect(InetSocketAddress(ip, port), 180) }
                            val ep = DiscoveredEndpoint(ip, port, System.currentTimeMillis() - t0)
                            synchronized(results) { results.add(ep) }
                            onFound(ep)
                        } catch (_: Exception) { }
                        val c = done.incrementAndGet()
                        if (c % 25 == 0 || c == total) onProgress(c, total)
                    }
                }
            }
            pool.shutdown()
            try { pool.awaitTermination(25, TimeUnit.SECONDS) } catch (_: Exception) { }
            onComplete(results)
        }.start()
    }

    /**
     * Full Port Scanner (1 to 65535) on any target IP!
     * Uses 140 high-speed threads with fast LAN timeout so every open port appears live.
     */
    fun scanAllPortsOnHost(
        hostIp: String,
        startPort: Int = 1,
        endPort: Int = 65535,
        cancelFlag: AtomicBoolean,
        onProgress: (Int, Int) -> Unit,
        onPortOpen: (DiscoveredEndpoint) -> Unit,
        onComplete: (List<DiscoveredEndpoint>) -> Unit
    ) {
        Thread {
            val found = mutableListOf<DiscoveredEndpoint>()
            val sPort = startPort.coerceIn(1, 65535)
            val ePort = endPort.coerceIn(sPort, 65535)
            val total = (ePort - sPort) + 1
            val scanned = AtomicInteger(0)
            val pool = Executors.newFixedThreadPool(140)

            // Batch in chunks of 1000 to keep memory super low on mobile
            var cur = sPort
            while (cur <= ePort && !cancelFlag.get()) {
                val batchEnd = (cur + 999).coerceAtMost(ePort)
                val latchCount = AtomicInteger(batchEnd - cur + 1)
                for (p in cur..batchEnd) {
                    val portNum = p
                    pool.execute {
                        try {
                            if (!cancelFlag.get()) {
                                val t0 = System.currentTimeMillis()
                                Socket().use { s -> s.connect(InetSocketAddress(hostIp, portNum), 75) }
                                val ep = DiscoveredEndpoint(hostIp, portNum, System.currentTimeMillis() - t0)
                                synchronized(found) { found.add(ep) }
                                onPortOpen(ep)
                            }
                        } catch (_: Exception) { }
                        finally {
                            val d = scanned.incrementAndGet()
                            if (d % 250 == 0 || d == total) onProgress(d, total)
                            latchCount.decrementAndGet()
                        }
                    }
                }
                while (latchCount.get() > 0 && !cancelFlag.get()) {
                    try { Thread.sleep(25) } catch (_: Exception) { break }
                }
                cur = batchEnd + 1
            }

            pool.shutdownNow()
            onComplete(found)
        }.start()
    }
}
