package com.sjserver.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ServerEntry(
    val id: String,
    var name: String,
    var url: String,
    var pingStatus: String = "Tap PING ALL",
    var isOnline: Boolean? = null
)

class ServerStorage(context: Context) {
    private val prefs = context.getSharedPreferences("sj_server_store_v4", Context.MODE_PRIVATE)

    init {
        if (!prefs.contains("initialized_v4")) {
            val defUrl = normalizeUrl(AppConfig.DEFAULT_SERVER_URL)
            val defId = UUID.randomUUID().toString()
            saveAll(listOf(ServerEntry(defId, AppConfig.DEFAULT_SERVER_NAME, defUrl)))
            setDefaultServerId(defId)
            prefs.edit().putBoolean("initialized_v4", true).apply()
        }
    }

    var autoFindIpOnFail: Boolean
        get() = prefs.getBoolean("auto_find_ip", AppConfig.AUTO_FIND_IP_ON_FAIL_DEFAULT)
        set(v) = prefs.edit().putBoolean("auto_find_ip", v).apply()

    var autoScanPort: Int
        get() = prefs.getInt("auto_scan_port", AppConfig.DEFAULT_SCAN_PORT)
        set(v) = prefs.edit().putInt("auto_scan_port", v).apply()

    var remoteAgentPort: Int
        get() = prefs.getInt("remote_agent_port", AppConfig.DEFAULT_REMOTE_AGENT_PORT)
        set(v) = prefs.edit().putInt("remote_agent_port", v).apply()

    var remoteAgentPin: String
        get() = prefs.getString("remote_agent_pin", AppConfig.DEFAULT_REMOTE_PIN) ?: AppConfig.DEFAULT_REMOTE_PIN
        set(v) = prefs.edit().putString("remote_agent_pin", v).apply()

    var geminiApiKey: String
        get() = prefs.getString("gemini_api_key", "") ?: ""
        set(v) = prefs.edit().putString("gemini_api_key", v.trim()).apply()

    var keepScreenOn: Boolean
        get() = prefs.getBoolean("keep_screen_on", AppConfig.KEEP_SCREEN_ON_DEFAULT)
        set(v) = prefs.edit().putBoolean("keep_screen_on", v).apply()

    var pullToRefresh: Boolean
        get() = prefs.getBoolean("pull_refresh", AppConfig.PULL_TO_REFRESH_DEFAULT)
        set(v) = prefs.edit().putBoolean("pull_refresh", v).apply()

    var desktopMode: Boolean
        get() = prefs.getBoolean("desktop_mode", false)
        set(v) = prefs.edit().putBoolean("desktop_mode", v).apply()

    var touchAnimEnabled: Boolean
        get() = prefs.getBoolean("touch_anim_en", AppConfig.TOUCH_ANIM_ENABLED_DEFAULT)
        set(v) = prefs.edit().putBoolean("touch_anim_en", v).apply()

    var touchAnimStyle: Int
        get() = prefs.getInt("touch_anim_style", AppConfig.TOUCH_ANIM_STYLE_DEFAULT)
        set(v) = prefs.edit().putInt("touch_anim_style", v).apply()

    var settingsPinEnabled: Boolean
        get() = prefs.getBoolean("settings_pin_en", AppConfig.SETTINGS_PIN_ENABLED_DEFAULT)
        set(v) = prefs.edit().putBoolean("settings_pin_en", v).apply()

    var settingsPin: String
        get() = prefs.getString("settings_pin", AppConfig.SETTINGS_PIN_DEFAULT) ?: AppConfig.SETTINGS_PIN_DEFAULT
        set(v) = prefs.edit().putString("settings_pin", v).apply()

    fun getAll(): MutableList<ServerEntry> {
        val raw = prefs.getString("servers_json", "[]") ?: "[]"
        val list = mutableListOf<ServerEntry>()
        try {
            val arr = JSONArray(raw)
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                list.add(
                    ServerEntry(
                        id = o.optString("id", UUID.randomUUID().toString()),
                        name = o.optString("name", "Server"),
                        url = o.optString("url", AppConfig.DEFAULT_SERVER_URL)
                    )
                )
            }
        } catch (_: Exception) { }
        return list
    }

    fun saveAll(list: List<ServerEntry>) {
        val arr = JSONArray()
        for (s in list) {
            val o = JSONObject()
            o.put("id", s.id)
            o.put("name", s.name)
            o.put("url", normalizeUrl(s.url))
            arr.put(o)
        }
        prefs.edit().putString("servers_json", arr.toString()).apply()
    }

    fun getDefaultServerId(): String = prefs.getString("default_server_id", "") ?: ""

    fun setDefaultServerId(id: String) {
        prefs.edit().putString("default_server_id", id).apply()
    }

    fun getDefaultServer(): ServerEntry? {
        val all = getAll()
        if (all.isEmpty()) return null
        val defId = getDefaultServerId()
        return all.firstOrNull { it.id == defId } ?: all.first()
    }

    fun addOrUpdate(name: String, url: String, existingId: String? = null): ServerEntry {
        val list = getAll()
        val cleanUrl = normalizeUrl(url)
        val cleanName = name.trim().ifEmpty { "SJ Server" }
        if (existingId != null) {
            val idx = list.indexOfFirst { it.id == existingId }
            if (idx >= 0) {
                list[idx].name = cleanName
                list[idx].url = cleanUrl
                saveAll(list)
                return list[idx]
            }
        }
        val entry = ServerEntry(UUID.randomUUID().toString(), cleanName, cleanUrl)
        list.add(entry)
        saveAll(list)
        if (list.size == 1 || getDefaultServerId().isEmpty()) {
            setDefaultServerId(entry.id)
        }
        return entry
    }

    fun delete(id: String): Boolean {
        val list = getAll()
        val removed = list.removeAll { it.id == id }
        if (removed) {
            saveAll(list)
            if (getDefaultServerId() == id) {
                setDefaultServerId(list.firstOrNull()?.id ?: "")
            }
        }
        return removed
    }


    fun saveHttpAuth(host: String, user: String, pass: String) {
        prefs.edit()
            .putString("auth_u_$host", user)
            .putString("auth_p_$host", pass)
            .apply()
    }

    fun getHttpAuth(host: String): Pair<String, String>? {
        val u = prefs.getString("auth_u_$host", null) ?: return null
        val p = prefs.getString("auth_p_$host", null) ?: return null
        return u to p
    }

    companion object {
        fun normalizeUrl(raw: String): String {
            var u = raw.trim()
            if (u.isEmpty()) return ""
            if (!u.startsWith("http://", ignoreCase = true) && !u.startsWith("https://", ignoreCase = true)) {
                u = "http://$u"
            }
            return u.trimEnd('/')
        }

        fun extractHost(urlStr: String): String {
            return try {
                urlStr.replace("http://", "", true)
                    .replace("https://", "", true)
                    .substringBefore("/")
                    .substringBefore(":")
            } catch (_: Exception) { "192.168.1.76" }
        }

        fun extractPort(urlStr: String, fallback: Int): Int {
            return try {
                val cleaned = urlStr.replace("http://", "", true).replace("https://", "", true).substringBefore("/")
                if (cleaned.contains(":")) cleaned.substringAfter(":").toIntOrNull() ?: fallback else fallback
            } catch (_: Exception) { fallback }
        }
    }
}
