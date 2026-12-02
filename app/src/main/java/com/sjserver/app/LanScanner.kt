package com.sjserver.app

import android.content.Context
import android.net.wifi.WifiManager
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

data class DiscoveredServer(
    val ip: String,
    val port: Int,
    val url: String,
    val title: String,
    val pingMs: Long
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

    fun pingUrl(urlStr: String, timeoutMs: Int = 950): Pair<Boolean, Long> {
        return try {
            val cleaned = urlStr.replace("http://", "", true).replace("https://", "", true).substringBefore("/")
            val host = cleaned.substringBefore(":")
            val port = if (cleaned.contains(":")) {
                cleaned.substringAfter(":").toIntOrNull() ?: AppConfig.AUTO_SCAN_PORT
            } else {
                if (urlStr.startsWith("https://", true)) 443 else 80
            }
            val t0 = System.currentTimeMillis()
            Socket().use { sock ->
                sock.connect(InetSocketAddress(host, port), timeoutMs)
            }
            true to (System.currentTimeMillis() - t0)
        } catch (_: Exception) {
            false to -1L
        }
    }

    private fun probeHttpTitle(ip: String, port: Int): String {
        return try {
            val conn = (URL("http://$ip:$port/").openConnection() as HttpURLConnection).apply {
                connectTimeout = 450
                readTimeout = 450
                requestMethod = "GET"
            }
            val code = conn.responseCode
            val stream = if (code in 200..399) conn.inputStream else conn.errorStream
            val text = if (stream != null) {
                val buf = CharArray(1200)
                val r = BufferedReader(InputStreamReader(stream)).read(buf)
                if (r > 0) String(buf, 0, r) else ""
            } else ""
            conn.disconnect()
            val m = Regex("<title[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)).find(text)
            val title = m?.groupValues?.getOrNull(1)?.replace(Regex("\\s+"), " ")?.trim()
            if (!title.isNullOrEmpty()) title else "Active Server (HTTP $code)"
        } catch (_: Exception) {
            "Active TCP Server"
        }
    }

    fun scanSubnetForPort(context: Context, port: Int, onDone: (List<String>) -> Unit) {
        scanMultiPortServers(context, listOf(port)) { list ->
            onDone(list.map { it.url })
        }
    }

    /**
     * Scans ALL IPs (1..254) on the SAME Wi-Fi across MULTIPLE ports in parallel!
     * Returns every active server with its IP, Port, HTTP Title & Ping ms.
     */
    fun scanMultiPortServers(
        context: Context,
        ports: List<Int>,
        onDone: (List<DiscoveredServer>) -> Unit
    ) {
        Thread {
            val found = mutableListOf<DiscoveredServer>()
            val prefix = getSubnetPrefix(context)
            if (prefix != null && ports.isNotEmpty()) {
                val pool = Executors.newFixedThreadPool(72)
                for (last in 1..254) {
                    val ip = prefix + last
                    for (port in ports) {
                        pool.execute {
                            try {
                                val t0 = System.currentTimeMillis()
                                Socket().use { s ->
                                    s.connect(InetSocketAddress(ip, port), 240)
                                }
                                val ms = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                                val title = probeHttpTitle(ip, port)
                                synchronized(found) {
                                    found.add(DiscoveredServer(ip, port, "http://$ip:$port", title, ms))
                                }
                            } catch (_: Exception) { }
                        }
                    }
                }
                pool.shutdown()
                try {
                    pool.awaitTermination(8, TimeUnit.SECONDS)
                } catch (_: Exception) { }
            }
            found.sortWith(compareBy<DiscoveredServer> { it.port != AppConfig.AUTO_SCAN_PORT }.thenBy { it.ip }.thenBy { it.port })
            onDone(found)
        }.start()
    }

    /**
     * Sends Start / Restart / Stop / Status command to PC's SJ_Remote_Starter.ps1 (default port 7621).
     */
    fun sendRemoteStarterCommand(
        hostIp: String,
        starterPort: Int,
        action: String,
        pin: String,
        onResult: (Boolean, String) -> Unit
    ) {
        Thread {
            try {
                val url = URL("http://$hostIp:$starterPort/$action?pin=$pin")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    connectTimeout = 2500
                    readTimeout = 4000
                    doOutput = true
                }
                conn.outputStream.use { it.write(ByteArray(0)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader()?.use { it.readText() }?.trim() ?: ""
                conn.disconnect()
                onResult(code in 200..299, body.ifEmpty { "HTTP $code" })
            } catch (e: Exception) {
                onResult(false, e.message ?: "PC Remote Starter not reachable")
            }
        }.start()
    }
}
