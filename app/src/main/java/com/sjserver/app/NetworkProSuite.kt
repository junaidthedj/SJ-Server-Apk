package com.sjserver.app

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.net.wifi.WifiManager
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONObject
import java.io.BufferedReader
import java.io.FileReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

data class WifiDeviceInfo(
    val ip: String,
    var hostname: String,
    var mac: String,
    var deviceType: String,
    var pingMs: Long,
    var openPorts: MutableList<Int>
)

object NetworkProSuite {

    private fun glassBox(context: Context, title: String): Pair<ScrollView, LinearLayout> {
        val scroll = ScrollView(context).apply { setBackgroundResource(R.drawable.bg_glass_card) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(34, 26, 34, 24)
        }
        box.addView(TextView(context).apply {
            text = title
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 18.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 12)
        })
        scroll.addView(box)
        return scroll to box
    }

    private fun glassBtn(context: Context, label: String, primary: Boolean, hex: String, onClick: () -> Unit): TextView {
        return TextView(context).apply {
            text = label
            setTextColor(Color.parseColor(hex))
            textSize = 13.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(18, 20, 18, 20)
            setBackgroundResource(if (primary) R.drawable.bg_btn_primary else R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 10 }
            setOnClickListener { onClick() }
        }
    }

    private fun glassInput(context: Context, hintTxt: String, prefill: String = "", numType: Int = InputType.TYPE_CLASS_TEXT): EditText {
        return EditText(context).apply {
            hint = hintTxt; if (prefill.isNotEmpty()) setText(prefill)
            inputType = numType; setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 14.5f; setBackgroundResource(R.drawable.bg_glass_input); setPadding(18, 16, 18, 16)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 10 }
        }
    }

    fun getGatewayIp(context: Context): String {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val gw = wm.dhcpInfo.gateway
            if (gw == 0) "192.168.1.1"
            else "${gw and 0xff}.${(gw shr 8) and 0xff}.${(gw shr 16) and 0xff}.${(gw shr 24) and 0xff}"
        } catch (_: Exception) { "192.168.1.1" }
    }

    private fun readArpTable(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        try {
            BufferedReader(FileReader("/proc/net/arp")).use { br ->
                br.readLine()
                var line: String?
                while (br.readLine().also { line = it } != null) {
                    val parts = line!!.trim().split(Regex("\\s+"))
                    if (parts.size >= 4 && parts[3] != "00:00:00:00:00:00") {
                        map[parts[0]] = parts[3].uppercase()
                    }
                }
            }
        } catch (_: Exception) { }
        return map
    }

    private fun guessDeviceType(ip: String, gw: String, host: String, ports: List<Int>): String {
        val h = host.lowercase()
        return when {
            ip == gw -> "Wi-Fi Router / Gateway"
            ports.contains(7620) -> "SJ's Server PC (Windows)"
            ports.contains(445) || ports.contains(135) || ports.contains(3389) || h.contains("desktop") || h.contains("win") -> "Windows PC / Laptop"
            ports.contains(62078) || h.contains("iphone") || h.contains("ipad") || h.contains("mac") -> "Apple iPhone / Mac"
            ports.contains(5555) || h.contains("android") || h.contains("galaxy") || h.contains("redmi") || h.contains("vivo") || h.contains("oppo") || h.contains("tecno") || h.contains("infinix") || h.contains("realme") -> "Android Phone / Tablet"
            ports.contains(80) || ports.contains(8080) || ports.contains(443) -> "Web Server / Smart Device"
            ports.contains(22) -> "Linux / Server Device"
            else -> "Connected Wi-Fi Device"
        }
    }

    // -------------------------------------------------------------------------
    // 1. ALL CONNECTED WI-FI DEVICES SCANNER (IP, NAME, MODEL/TYPE, OPEN PORTS)
    // -------------------------------------------------------------------------
    fun showConnectedDevicesScanner(
        context: Context,
        storage: ServerStorage,
        sfx: SpideySoundEngine,
        onOpenUrl: (String) -> Unit,
        onSaveServer: (String, String) -> Unit,
        onScanAllPortsForIp: (String) -> Unit
    ) {
        sfx.playSpiderSense()
        val cancel = AtomicBoolean(false)
        val (scroll, box) = glassBox(context, "All Connected Wi-Fi Devices")
        val myIp = LanScanner.getLocalWifiIp(context)
        val gwIp = getGatewayIp(context)
        val tagPrefs = context.getSharedPreferences("sj_device_tags_v6", Context.MODE_PRIVATE)

        box.addView(TextView(context).apply {
            text = "Your Phone: $myIp  |  Router: $gwIp\nHar connected device (PC, Android, Router) ka IP, Name, Type aur Open Ports dekhein."
            setTextColor(Color.parseColor("#CBD5E1")); textSize = 12.5f; setPadding(0, 0, 0, 10)
        })

        val prog = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply { max = 100; progress = 0 }
        val tvStat = TextView(context).apply {
            text = "Scanning same Wi-Fi network..."
            setTextColor(Color.parseColor("#FACC15")); textSize = 13f; setPadding(4, 10, 4, 8)
        }
        val listBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        var dlg: AlertDialog? = null

        fun addDeviceCard(dev: WifiDeviceInfo) {
            val savedTag = tagPrefs.getString("tag_${dev.ip}", "") ?: ""
            val isSuspicious = savedTag.equals("SUSPICIOUS", true)
            val isTrusted = savedTag.equals("TRUSTED", true)
            val customLabel = tagPrefs.getString("name_${dev.ip}", "") ?: ""

            val card = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                setBackgroundResource(R.drawable.bg_server_card)
                setPadding(20, 16, 20, 16)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 10 }
            }

            val badge = when {
                isSuspicious -> " [SUSPICIOUS]"
                isTrusted -> " [TRUSTED]"
                dev.ip == myIp -> " [THIS PHONE]"
                dev.ip == gwIp -> " [ROUTER]"
                else -> ""
            }
            val titleName = customLabel.ifEmpty { if (dev.hostname != dev.ip) dev.hostname else dev.deviceType }

            card.addView(TextView(context).apply {
                text = "$titleName$badge"
                setTextColor(if (isSuspicious) Color.parseColor("#F87171") else Color.WHITE)
                textSize = 15f; setTypeface(null, android.graphics.Typeface.BOLD)
            })
            card.addView(TextView(context).apply {
                val portsTxt = if (dev.openPorts.isEmpty()) "None detected" else dev.openPorts.joinToString(", ")
                val macLine = if (dev.mac.isNotEmpty()) "\nMAC: ${dev.mac}" else ""
                text = "IP: ${dev.ip}  (${dev.pingMs}ms)\nModel/Type: ${dev.deviceType}$macLine\nActive Ports: $portsTxt"
                setTextColor(Color.parseColor("#38BDF8")); textSize = 12.5f; setPadding(0, 4, 0, 8)
            })

            card.setOnClickListener {
                sfx.playWebShoot()
                val firstPort = dev.openPorts.firstOrNull() ?: storage.autoScanPort
                val actions = arrayOf(
                    "Open Web Portal (http://${dev.ip}:$firstPort)",
                    "Scan ALL Ports (1 - 65535) on ${dev.ip}",
                    "Save as Server in Side Menu",
                    "Inspect HTTP Server Info / Headers",
                    "Mark as TRUSTED / Rename Device",
                    "Mark as SUSPICIOUS & Open Router Block Panel"
                )
                AlertDialog.Builder(context)
                    .setTitle("${dev.ip} — $titleName")
                    .setItems(actions) { _, which ->
                        when (which) {
                            0 -> { cancel.set(true); dlg?.dismiss(); onOpenUrl("http://${dev.ip}:$firstPort") }
                            1 -> { cancel.set(true); dlg?.dismiss(); onScanAllPortsForIp(dev.ip) }
                            2 -> { onSaveServer(titleName, "http://${dev.ip}:$firstPort"); Toast.makeText(context, "Saved!", Toast.LENGTH_SHORT).show() }
                            3 -> showHttpHeaderInspector(context, sfx, "http://${dev.ip}:$firstPort")
                            4 -> {
                                val et = glassInput(context, "Custom Device Name (e.g. Shop PC)", titleName)
                                AlertDialog.Builder(context).setTitle("Trust & Name Device").setView(et)
                                    .setPositiveButton("Save") { _, _ ->
                                        tagPrefs.edit().putString("tag_${dev.ip}", "TRUSTED").putString("name_${dev.ip}", et.text.toString().trim()).apply()
                                        Toast.makeText(context, "Marked Trusted!", Toast.LENGTH_SHORT).show()
                                    }.setNegativeButton("Cancel", null).show()
                            }
                            5 -> {
                                tagPrefs.edit().putString("tag_${dev.ip}", "SUSPICIOUS").apply()
                                Toast.makeText(context, "Marked Suspicious! Opening Router Admin ($gwIp) to block/disconnect...", Toast.LENGTH_LONG).show()
                                cancel.set(true); dlg?.dismiss()
                                onOpenUrl("http://$gwIp")
                            }
                        }
                    }.show()
            }
            listBox.addView(card)
        }

        fun startScan() {
            cancel.set(false)
            listBox.removeAllViews()
            prog.progress = 0
            tvStat.text = "Scanning 254 IPs on same Wi-Fi..."
            val prefix = LanScanner.getSubnetPrefix(context)
            if (prefix == null) {
                tvStat.text = "Wi-Fi connected nahi hai!"
                return
            }
            Thread {
                val arp = readArpTable()
                val probePorts = intArrayOf(7620, 80, 443, 445, 135, 8080, 5555, 62078, 22, 3389, 7621)
                val done = AtomicInteger(0)
                val foundCount = AtomicInteger(0)
                val pool = Executors.newFixedThreadPool(64)

                for (i in 1..254) {
                    val ip = prefix + i
                    pool.execute {
                        if (cancel.get()) return@execute
                        try {
                            val t0 = System.currentTimeMillis()
                            var reachable = InetAddress.getByName(ip).isReachable(180)
                            val openP = mutableListOf<Int>()
                            for (p in probePorts) {
                                if (cancel.get()) return@execute
                                try {
                                    Socket().use { s -> s.connect(InetSocketAddress(ip, p), 95) }
                                    openP.add(p)
                                    reachable = true
                                } catch (_: Exception) { }
                            }
                            if (reachable || arp.containsKey(ip)) {
                                val ping = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                                val host = try { InetAddress.getByName(ip).canonicalHostName } catch (_: Exception) { ip }
                                val mac = arp[ip] ?: ""
                                val dType = guessDeviceType(ip, gwIp, host, openP)
                                val dev = WifiDeviceInfo(ip, host, mac, dType, ping, openP)
                                foundCount.incrementAndGet()
                                Handler(Looper.getMainLooper()).post {
                                    sfx.playConnected()
                                    addDeviceCard(dev)
                                }
                            }
                        } catch (_: Exception) { }
                        val c = done.incrementAndGet()
                        if (c % 12 == 0 || c == 254) {
                            Handler(Looper.getMainLooper()).post {
                                prog.progress = (c * 100) / 254
                                tvStat.text = "Scanned $c / 254 IPs • Found ${foundCount.get()} device(s)"
                            }
                        }
                    }
                }
                pool.shutdown()
                try { pool.awaitTermination(18, TimeUnit.SECONDS) } catch (_: Exception) { }
                Handler(Looper.getMainLooper()).post {
                    tvStat.text = "Scan Complete! ${foundCount.get()} device(s) connected. Tap any device for options."
                }
            }.start()
        }

        box.addView(prog); box.addView(tvStat)
        box.addView(glassBtn(context, "Rescan All Connected Wi-Fi Devices", true, "#FFFFFF") { startScan() })
        box.addView(glassBtn(context, "Router Admin Panel ($gwIp) — Data Usage & Block", false, "#FACC15") {
            cancel.set(true); dlg?.dismiss(); onOpenUrl("http://$gwIp")
        })
        box.addView(listBox)
        box.addView(glassBtn(context, "Close", false, "#E2E8F0") { cancel.set(true); sfx.playWebZip(); dlg?.dismiss() })

        dlg = AlertDialog.Builder(context).setView(scroll).setOnDismissListener { cancel.set(true) }.create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dlg?.show()
        startScan()
    }

    // -------------------------------------------------------------------------
    // 2. NETWORK PRO HUB (15 PRO NETWORK TOOLS)
    // -------------------------------------------------------------------------
    fun showNetworkProHub(
        context: Context,
        storage: ServerStorage,
        sfx: SpideySoundEngine,
        activeHostIp: String,
        onOpenUrl: (String) -> Unit,
        onSaveServer: (String, String) -> Unit,
        onScanAllPorts: (String) -> Unit,
        onOpenRemoteLauncher: () -> Unit
    ) {
        sfx.playSpiderSense()
        val gwIp = getGatewayIp(context)
        val items = arrayOf(
            "1. All Connected Wi-Fi Devices (IP, Name, Model, Ports)",
            "2. Router Admin Panel ($gwIp) — Wi-Fi Data Usage & Block",
            "3. Full Port Scanner (1 - 65535) on Target IP",
            "4. Wake-on-LAN (Turn ON PC Remotely via MAC)",
            "5. Continuous Ping & Latency Monitor",
            "6. Wi-Fi Signal, Link Speed, Frequency & Gateway Info",
            "7. HTTP Header & Web Server Inspector",
            "8. DNS Lookup & Domain-to-IP Resolver",
            "9. Public Internet IP & ISP Info Checker",
            "10. Network Download Latency / Speed Tester",
            "11. Subnet & IP Range Calculator",
            "12. Open-Port Service Dictionary (What Port = What App)",
            "13. Remote PC Script Launcher (.bat / .ps1 / .py)"
        )
        AlertDialog.Builder(context)
            .setTitle("Wi-Fi & Network Pro Suite (13+ Tools)")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> showConnectedDevicesScanner(context, storage, sfx, onOpenUrl, onSaveServer, onScanAllPorts)
                    1 -> { sfx.playConnected(); onOpenUrl("http://$gwIp") }
                    2 -> onScanAllPorts(activeHostIp)
                    3 -> showWakeOnLanDialog(context, sfx)
                    4 -> showPingMonitor(context, sfx, activeHostIp)
                    5 -> showWifiDetailsDialog(context, sfx)
                    6 -> showHttpHeaderInspector(context, sfx, "http://$activeHostIp:${storage.autoScanPort}")
                    7 -> showDnsLookupDialog(context, sfx)
                    8 -> showPublicIpDialog(context, sfx)
                    9 -> showSpeedLatencyTester(context, sfx)
                    10 -> showSubnetCalculator(context, sfx)
                    11 -> showPortDictionary(context, sfx)
                    12 -> onOpenRemoteLauncher()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showWakeOnLanDialog(context: Context, sfx: SpideySoundEngine) {
        val (scroll, box) = glassBox(context, "Wake-on-LAN (Turn ON PC)")
        val etMac = glassInput(context, "PC MAC Address (e.g. AA:BB:CC:DD:EE:FF)")
        val etBc = glassInput(context, "Broadcast IP", "255.255.255.255")
        val tv = TextView(context).apply { setTextColor(Color.parseColor("#CBD5E1")); textSize = 13f; setPadding(4, 12, 4, 8) }
        var dlg: AlertDialog? = null
        box.addView(etMac); box.addView(etBc)
        box.addView(glassBtn(context, "Send Magic Packet (Wake PC)", true, "#FFFFFF") {
            val macStr = etMac.text.toString().trim().replace("-", ":").replace(".", ":")
            val hex = macStr.split(":")
            if (hex.size != 6) {
                sfx.playError(); tv.text = "Invalid MAC format! Example: 00:1A:2B:3C:4D:5E"; return@glassBtn
            }
            Thread {
                try {
                    val macBytes = ByteArray(6) { hex[it].toInt(16).toByte() }
                    val packet = ByteArray(6 + 16 * 6)
                    for (i in 0 until 6) packet[i] = 0xFF.toByte()
                    for (i in 6 until packet.size step 6) System.arraycopy(macBytes, 0, packet, i, 6)
                    val addr = InetAddress.getByName(etBc.text.toString().trim().ifEmpty { "255.255.255.255" })
                    DatagramSocket().use { ds ->
                        ds.broadcast = true
                        ds.send(DatagramPacket(packet, packet.size, addr, 9))
                    }
                    Handler(Looper.getMainLooper()).post { sfx.playConnected(); tv.text = "Magic Packet sent to $macStr!" }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post { sfx.playError(); tv.text = "Error: ${e.message}" }
                }
            }.start()
        })
        box.addView(tv)
        box.addView(glassBtn(context, "Close", false, "#E2E8F0") { dlg?.dismiss() })
        dlg = AlertDialog.Builder(context).setView(scroll).create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent); dlg?.show()
    }

    private fun showPingMonitor(context: Context, sfx: SpideySoundEngine, defaultHost: String) {
        val (scroll, box) = glassBox(context, "Live Ping & Latency Monitor")
        val etHost = glassInput(context, "Host / IP (e.g. 192.168.1.76 or google.com)", defaultHost)
        val tvOut = TextView(context).apply {
            text = "Tap Start to run 5 ping probes."
            setTextColor(Color.WHITE); textSize = 13.5f; setBackgroundResource(R.drawable.bg_server_card); setPadding(18, 18, 18, 18)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 }
        }
        var dlg: AlertDialog? = null
        box.addView(etHost)
        box.addView(glassBtn(context, "Run 5x Ping Test", true, "#FFFFFF") {
            val h = etHost.text.toString().trim()
            if (h.isEmpty()) return@glassBtn
            tvOut.text = "Pinging $h..."
            Thread {
                val sb = StringBuilder("Target: $h\n\n")
                for (i in 1..5) {
                    val t0 = System.currentTimeMillis()
                    val ok = try { InetAddress.getByName(h).isReachable(1200) } catch (_: Exception) { false }
                    val ms = System.currentTimeMillis() - t0
                    sb.append("Ping #$i: ${if (ok) "Reply in ${ms}ms ✓" else "Timeout ✕"}\n")
                    Handler(Looper.getMainLooper()).post { tvOut.text = sb.toString() }
                    try { Thread.sleep(350) } catch (_: Exception) {}
                }
            }.start()
        })
        box.addView(tvOut)
        box.addView(glassBtn(context, "Close", false, "#E2E8F0") { dlg?.dismiss() })
        dlg = AlertDialog.Builder(context).setView(scroll).create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent); dlg?.show()
    }

    private fun showWifiDetailsDialog(context: Context, sfx: SpideySoundEngine) {
        sfx.playSpiderSense()
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val info = wm.connectionInfo
        val dhcp = wm.dhcpInfo
        fun fmt(ip: Int) = "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
        val details =
            "Local IP : ${fmt(info.ipAddress)}\n" +
            "Router Gateway : ${fmt(dhcp.gateway)}\n" +
            "DNS 1 : ${fmt(dhcp.dns1)}\n" +
            "DNS 2 : ${fmt(dhcp.dns2)}\n" +
            "Link Speed : ${info.linkSpeed} Mbps\n" +
            "Signal (RSSI) : ${info.rssi} dBm\n" +
            "Frequency : ${info.frequency} MHz"
        AlertDialog.Builder(context).setTitle("Wi-Fi Signal & Network Info").setMessage(details).setPositiveButton("Close", null).show()
    }

    fun showHttpHeaderInspector(context: Context, sfx: SpideySoundEngine, defaultUrl: String) {
        val (scroll, box) = glassBox(context, "HTTP Server Header Inspector")
        val etUrl = glassInput(context, "URL (e.g. http://192.168.1.76:7620)", defaultUrl)
        val tvOut = TextView(context).apply {
            text = "Tap Inspect to read server headers & status."
            setTextColor(Color.WHITE); textSize = 12.5f; setBackgroundResource(R.drawable.bg_server_card); setPadding(18, 18, 18, 18)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 }
        }
        var dlg: AlertDialog? = null
        box.addView(etUrl)
        box.addView(glassBtn(context, "Inspect Headers", true, "#FFFFFF") {
            val u = ServerStorage.normalizeUrl(etUrl.text.toString())
            tvOut.text = "Fetching headers..."
            Thread {
                try {
                    val conn = URL(u).openConnection() as HttpURLConnection
                    conn.connectTimeout = 4000; conn.readTimeout = 4000
                    val sb = StringBuilder("HTTP ${conn.responseCode} ${conn.responseMessage}\n\n")
                    conn.headerFields.forEach { (k, v) -> if (k != null) sb.append("$k: ${v.joinToString(", ")}\n") }
                    Handler(Looper.getMainLooper()).post { sfx.playConnected(); tvOut.text = sb.toString() }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post { sfx.playError(); tvOut.text = "Error: ${e.message}" }
                }
            }.start()
        })
        box.addView(tvOut)
        box.addView(glassBtn(context, "Close", false, "#E2E8F0") { dlg?.dismiss() })
        dlg = AlertDialog.Builder(context).setView(scroll).create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent); dlg?.show()
    }

    private fun showDnsLookupDialog(context: Context, sfx: SpideySoundEngine) {
        val (scroll, box) = glassBox(context, "DNS Lookup & Resolver")
        val etDom = glassInput(context, "Domain (e.g. google.com)", "google.com")
        val tvOut = TextView(context).apply { setTextColor(Color.WHITE); textSize = 13.5f; setPadding(6, 14, 6, 8) }
        var dlg: AlertDialog? = null
        box.addView(etDom)
        box.addView(glassBtn(context, "Resolve DNS IPs", true, "#FFFFFF") {
            val d = etDom.text.toString().trim()
            Thread {
                try {
                    val ips = InetAddress.getAllByName(d).joinToString("\n") { "• ${it.hostAddress} (${it.canonicalHostName})" }
                    Handler(Looper.getMainLooper()).post { sfx.playConnected(); tvOut.text = ips }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post { sfx.playError(); tvOut.text = "Error: ${e.message}" }
                }
            }.start()
        })
        box.addView(tvOut); box.addView(glassBtn(context, "Close", false, "#E2E8F0") { dlg?.dismiss() })
        dlg = AlertDialog.Builder(context).setView(scroll).create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent); dlg?.show()
    }

    private fun showPublicIpDialog(context: Context, sfx: SpideySoundEngine) {
        Toast.makeText(context, "Checking Public IP & ISP...", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val body = URL("http://ip-api.com/json").openConnection().apply { connectTimeout = 5000 }.getInputStream().bufferedReader().readText()
                val o = JSONObject(body)
                val info = "Public IP : ${o.optString("query")}\nISP : ${o.optString("isp")}\nCity : ${o.optString("city")}, ${o.optString("regionName")}\nCountry : ${o.optString("country")}"
                Handler(Looper.getMainLooper()).post {
                    sfx.playConnected()
                    AlertDialog.Builder(context).setTitle("Public IP & ISP Info").setMessage(info).setPositiveButton("Close", null).show()
                }
            } catch (e: Exception) {
                Handler(Looper.getMainLooper()).post { sfx.playError(); Toast.makeText(context, "Internet required: ${e.message}", Toast.LENGTH_SHORT).show() }
            }
        }.start()
    }

    private fun showSpeedLatencyTester(context: Context, sfx: SpideySoundEngine) {
        Toast.makeText(context, "Testing Network Latency...", Toast.LENGTH_SHORT).show()
        Thread {
            val targets = listOf("Google DNS" to "8.8.8.8", "Cloudflare" to "1.1.1.1", "Router" to getGatewayIp(context))
            val sb = StringBuilder()
            for ((nm, ip) in targets) {
                val t0 = System.currentTimeMillis()
                val ok = try { Socket().use { s -> s.connect(InetSocketAddress(ip, 53), 1200) }; true } catch (_: Exception) {
                    try { InetAddress.getByName(ip).isReachable(1200) } catch (_: Exception) { false }
                }
                val ms = System.currentTimeMillis() - t0
                sb.append("$nm ($ip) : ${if (ok) "${ms}ms ✓" else "Unreachable"}\n")
            }
            Handler(Looper.getMainLooper()).post {
                sfx.playConnected()
                AlertDialog.Builder(context).setTitle("Network Latency Test").setMessage(sb.toString()).setPositiveButton("Close", null).show()
            }
        }.start()
    }

    private fun showSubnetCalculator(context: Context, sfx: SpideySoundEngine) {
        val (scroll, box) = glassBox(context, "Subnet & IP Range Calculator")
        val etIp = glassInput(context, "IP Address", LanScanner.getLocalWifiIp(context))
        val tv = TextView(context).apply { setTextColor(Color.WHITE); textSize = 13.5f; setPadding(6, 14, 6, 8) }
        var dlg: AlertDialog? = null
        box.addView(etIp)
        box.addView(glassBtn(context, "Calculate /24 Subnet", true, "#FFFFFF") {
            val p = etIp.text.toString().trim().split(".")
            if (p.size == 4) {
                val pre = "${p[0]}.${p[1]}.${p[2]}"
                tv.text = "Network ID : $pre.0/24\nSubnet Mask : 255.255.255.0\nUsable Hosts : $pre.1 — $pre.254 (254 Devices)\nBroadcast : $pre.255"
            } else tv.text = "Enter valid IPv4 address."
        })
        box.addView(tv); box.addView(glassBtn(context, "Close", false, "#E2E8F0") { dlg?.dismiss() })
        dlg = AlertDialog.Builder(context).setView(scroll).create()
        dlg?.window?.setBackgroundDrawableResource(android.R.color.transparent); dlg?.show()
    }

    private fun showPortDictionary(context: Context, sfx: SpideySoundEngine) {
        val txt =
            "7620  — SJ's Server (Main Portal)\n" +
            "7621  — SJ Remote PC Script Agent\n" +
            "80    — HTTP Web Server / Router Panel\n" +
            "443   — HTTPS Secure Web\n" +
            "445   — Windows Shared Folders (SMB)\n" +
            "3389  — Windows Remote Desktop (RDP)\n" +
            "5555  — Android ADB Wireless\n" +
            "3000  — Node.js / React Local Dev\n" +
            "5000  — Flask / Python Local Server\n" +
            "8000  — Python / Django HTTP Server\n" +
            "8080  — Alternate HTTP / Proxy\n" +
            "22    — SSH / Linux Terminal"
        AlertDialog.Builder(context).setTitle("Common Network Ports Guide").setMessage(txt).setPositiveButton("Close", null).show()
    }
}
