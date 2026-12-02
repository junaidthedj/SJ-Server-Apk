package com.sjserver.app

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class ServerEntry(
    val id: String,
    var name: String,
    var url: String,
    var pingStatus: String = "Tap Check Ping",
    var isOnline: Boolean? = null
)

class ServerStorage(context: Context) {
    private val prefs = context.getSharedPreferences("sj_server_store_v1", Context.MODE_PRIVATE)

    init {
        if (!prefs.contains("servers_json")) {
            val initial = mutableListOf<ServerEntry>()
            val seen = mutableSetOf<String>()

            val defId = UUID.randomUUID().toString()
            initial.add(ServerEntry(defId, AppConfig.DEFAULT_SERVER_NAME, normalizeUrl(AppConfig.DEFAULT_SERVER_URL)))
            seen.add(normalizeUrl(AppConfig.DEFAULT_SERVER_URL))

            for ((n, u) in AppConfig.PRESET_SERVERS) {
                val nu = normalizeUrl(u)
                if (nu.isNotEmpty() && !seen.contains(nu)) {
                    initial.add(ServerEntry(UUID.randomUUID().toString(), n, nu))
                    seen.add(nu)
                }
            }
            saveAll(initial)
            setDefaultServerId(defId)
        }
    }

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
                        name = o.optString("name", "SJ Server"),
                        url = o.optString("url", AppConfig.DEFAULT_SERVER_URL)
                    )
                )
            }
        } catch (_: Exception) { }
        if (list.isEmpty()) {
            val d = ServerEntry(UUID.randomUUID().toString(), AppConfig.DEFAULT_SERVER_NAME, normalizeUrl(AppConfig.DEFAULT_SERVER_URL))
            list.add(d)
            saveAll(list)
            setDefaultServerId(d.id)
        }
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

    fun getDefaultServerId(): String {
        return prefs.getString("default_server_id", "") ?: ""
    }

    fun setDefaultServerId(id: String) {
        prefs.edit().putString("default_server_id", id).apply()
    }

    fun getDefaultServer(): ServerEntry {
        val all = getAll()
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
        return entry
    }

    fun delete(id: String): Boolean {
        val list = getAll()
        if (list.size <= 1) return false
        val removed = list.removeAll { it.id == id }
        if (removed) {
            saveAll(list)
            if (getDefaultServerId() == id && list.isNotEmpty()) {
                setDefaultServerId(list.first().id)
            }
        }
        return removed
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
    }
}
