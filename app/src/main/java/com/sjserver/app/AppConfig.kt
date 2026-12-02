package com.sjserver.app

/**
 * =========================================================================
 *   SJ'S SERVER ANDROID APP v3.0 PRO — MASTER CODE CUSTOMIZATION
 *   Created & Powered by Junaid
 * =========================================================================
 */
object AppConfig {
    const val APP_NAME = "SJ's Server"
    const val POWERED_BY = "Powered by Junaid"
    const val CREATED_BY = "Created by Junaid"
    const val VOICE_GREETING = "SJ App Powered By Junaid"
    const val APP_VERSION = "3.0 Pro"

    const val SPLASH_ENABLED = true
    const val SPLASH_DURATION_MS = 1900L

    // Default Server & Ports
    const val DEFAULT_SERVER_NAME = "Main Server"
    const val DEFAULT_SERVER_URL = "http://192.168.1.6:7620"
    const val AUTO_SCAN_PORT = 7620
    const val REMOTE_AGENT_PORT = 7621
    const val REMOTE_AGENT_PIN = "7620"
    const val DEFAULT_PC_SCRIPT_FOLDER = "F:\\ALKA SAREE\\SJ SERVER"

    // Common ports scanned during fast Wi-Fi Multi-Server discovery
    val COMMON_DISCOVERY_PORTS = intArrayOf(7620, 7621, 8899, 8080, 8000, 3000, 5000, 5500, 80, 443)

    val PRESET_SERVERS: List<Pair<String, String>> = listOf(
        "Main Server" to "http://192.168.1.6:7620"
    )

    // Defaults (all toggleable inside App Settings too!)
    const val AUTO_FIND_IP_ON_FAIL_DEFAULT = true
    const val SOUND_EFFECTS_DEFAULT = true
    const val VOICE_GREETING_DEFAULT = true
    const val HAPTIC_FEEDBACK_ENABLED = true
    const val SETTINGS_PIN_ENABLED_DEFAULT = false
    const val SETTINGS_PIN_DEFAULT = "7620"
    const val BIOMETRIC_APP_LOCK = false
    const val BLOCK_SCREENSHOTS = false
    const val KEEP_SCREEN_ON_DEFAULT = true
    const val PULL_TO_REFRESH_DEFAULT = true
    const val AUTO_RECONNECT_ON_WIFI = true

    // Default Spider-Man Theme Colors
    const val COLOR_BG = "#070B14"
    const val COLOR_PRIMARY = "#E50914"
    const val COLOR_SECONDARY = "#1D4ED8"
    const val COLOR_ACCENT = "#38BDF8"
}
