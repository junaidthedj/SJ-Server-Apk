package com.sjserver.app

import android.content.Context
import android.net.wifi.WifiManager
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class DiscoveredServer(
    val ip: String,
    val port: Int,
    val url: String,
    val latencyMs: Long
)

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
            Socket().use { sock -> sock.connect(InetSocketAddress(host, port), timeoutMs) }
            true to (System.currentTimeMillis() - t0)
        } catch (_: Exception) {
            false to -1L
        }
    }

    // Fast single-port scan across same Wi-Fi subnet
    fun scanSubnetForPort(context: Context, port: Int, onDone: (List<String>) -> Unit) {
        Thread {
            val found = mutableListOf<String>()
            val prefix = getSubnetPrefix(context)
            if (prefix != null) {
                val pool = Executors.newFixedThreadPool(64)
                for (last in 1..254) {
                    val ip = prefix + last
                    pool.execute {
                        try {
                            Socket().use { s -> s.connect(InetSocketAddress(ip, port), 240) }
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

    // Multi-Port Wi-Fi Server Discovery (Finds ALL active servers across multiple ports on same Wi-Fi!)
    fun scanWifiAllServers(
        context: Context,
        ports: IntArray,
        cancelFlag: AtomicBoolean,
        onFound: (DiscoveredServer) -> Unit,
        onProgress: (done: Int, total: Int) -> Unit,
        onFinished: (List<DiscoveredServer>) -> Unit
    ) {
        Thread {
            val results = mutableListOf<DiscoveredServer>()
            val prefix = getSubnetPrefix(context)
            if (prefix == null) {
                onFinished(results)
                return@Thread
            }
            val totalTasks = 254 * ports.size
            val doneCount = AtomicInteger(0)
            val pool = Executors.newFixedThreadPool(96)

            for (port in ports) {
                for (last in 1..254) {
                    val ip = prefix + last
                    pool.execute {
                        if (!cancelFlag.get()) {
                            try {
                                val t0 = System.currentTimeMillis()
                                Socket().use { s -> s.connect(InetSocketAddress(ip, port), 180) }
                                val ms = System.currentTimeMillis() - t0
                                val item = DiscoveredServer(ip, port, "http://$ip:$port", ms)
                                synchronized(results) { results.add(item) }
                                onFound(item)
                            } catch (_: Exception) { }
                        }
                        val d = doneCount.incrementAndGet()
                        if (d % 40 == 0 || d == totalTasks) onProgress(d, totalTasks)
                    }
                }
            }
            pool.shutdown()
            try { pool.awaitTermination(20, TimeUnit.SECONDS) } catch (_: Exception) { }
            onFinished(results.sortedWith(compareBy({ it.ip }, { it.port })))
        }.start()
    }

    // Full Port Range Scanner (1 to 65535 on any PC IP — live discovery + cancel!)
    fun scanAllPortsOnHost(
        hostIp: String,
        startPort: Int,
        endPort: Int,
        cancelFlag: AtomicBoolean,
        onFound: (DiscoveredServer) -> Unit,
        onProgress: (done: Int, total: Int) -> Unit,
        onFinished: (List<DiscoveredServer>) -> Unit
    ) {
        Thread {
            val sPort = startPort.coerceIn(1, 65535)
            val ePort = endPort.coerceIn(sPort, 65535)
            val total = (ePort - sPort) + 1
            val done = AtomicInteger(0)
            val results = mutableListOf<DiscoveredServer>()
            val pool = Executors.newFixedThreadPool(140)

            for (p in sPort..ePort) {
                pool.execute {
                    if (!cancelFlag.get()) {
                        try {
                            val t0 = System.currentTimeMillis()
                            Socket().use { s -> s.connect(InetSocketAddress(hostIp, p), 140) }
                            val ms = System.currentTimeMillis() - t0
                            val item = DiscoveredServer(hostIp, p, "http://$hostIp:$p", ms)
                            synchronized(results) { results.add(item) }
                            onFound(item)
                        } catch (_: Exception) { }
                    }
                    val d = done.incrementAndGet()
                    if (d % 250 == 0 || d == total) onProgress(d, total)
                }
            }
            pool.shutdown()
            try { pool.awaitTermination(5, TimeUnit.MINUTES) } catch (_: Exception) { }
            onFinished(results.sortedBy { it.port })
        }.start()
    }
}
