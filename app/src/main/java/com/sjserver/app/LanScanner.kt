package com.sjserver.app

import android.content.Context
import android.net.wifi.WifiManager
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

object LanScanner {

    fun pingUrl(urlStr: String, timeoutMs: Int = 1100): Pair<Boolean, Long> {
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

    fun scanSubnetForPort(context: Context, port: Int, onDone: (List<String>) -> Unit) {
        Thread {
            val found = mutableListOf<String>()
            try {
                val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
                val ipInt = wm.connectionInfo.ipAddress
                if (ipInt != 0) {
                    val b1 = ipInt and 0xff
                    val b2 = (ipInt shr 8) and 0xff
                    val b3 = (ipInt shr 16) and 0xff
                    val prefix = "$b1.$b2.$b3."

                    val pool = Executors.newFixedThreadPool(48)
                    for (last in 1..254) {
                        val ip = prefix + last
                        pool.execute {
                            try {
                                Socket().use { s ->
                                    s.connect(InetSocketAddress(ip, port), 260)
                                }
                                synchronized(found) {
                                    found.add("http://$ip:$port")
                                }
                            } catch (_: Exception) { }
                        }
                    }
                    pool.shutdown()
                    pool.awaitTermination(5, TimeUnit.SECONDS)
                }
            } catch (_: Exception) { }
            onDone(found)
        }.start()
    }
}
