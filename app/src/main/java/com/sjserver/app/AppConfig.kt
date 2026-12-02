package com.sjserver.app

/**
 * =========================================================================
 *   SJ'S SERVER ANDROID APP v3.0 PRO — MASTER CODE CUSTOMIZATION
 *   Created & Powered by Junaid
 * =========================================================================
 */
object AppConfig {

    // 1. BRANDING & SPLASH
    const val APP_NAME = "SJ's Server"
    const val POWERED_BY = "Powered by Junaid"
    const val CREATED_BY = "Created by Junaid"
    const val APP_VERSION = "3.0 Pro"
    const val SPLASH_ENABLED = true
    const val SPLASH_DURATION_MS = 1550L

    // 2. DEFAULT SERVER & MULTI-PORT WI-FI SCANNER
    const val DEFAULT_SERVER_NAME = "Main Server"
    const val DEFAULT_SERVER_URL = "http://192.168.1.6:7620"
    const val AUTO_SCAN_PORT = 7620

    // Default ports scanned when using "Discover All Wi-Fi Servers"
    const val DEFAULT_SCAN_PORTS = "7620, 8899, 8080, 8000, 5000, 3000, 80"

    // 3. REMOTE PC LAUNCHER (PC par SJ_Remote_Starter.ps1 port 7621 par chalta hai)
    const val REMOTE_STARTER_PORT = 7621
    const val REMOTE_STARTER_PIN = "7620"

    // 4. PRE-LOADED SERVERS (Optional)
    val PRESET_SERVERS: List<Pair<String, String>> = listOf(
        "Main Server" to "http://192.168.1.6:7620"
    )

    // 5. FEATURES & SECURITY DEFAULTS
    const val AUTO_FIND_IP_ON_FAIL_DEFAULT = true
    const val SOUND_EFFECTS_DEFAULT = true
    const val HAPTIC_FEEDBACK_ENABLED = true
    const val SETTINGS_PIN_ENABLED_DEFAULT = false
    const val SETTINGS_PIN_DEFAULT = "7620"
    const val BIOMETRIC_APP_LOCK = false
    const val BLOCK_SCREENSHOTS = false
    const val SHOW_TOP_BAR = true
    const val KEEP_SCREEN_ON_DEFAULT = true
    const val PULL_TO_REFRESH_DEFAULT = true
    const val AUTO_RECONNECT_ON_WIFI = true

    // 6. SPIDER-MAN THEME COLORS
    const val COLOR_BG = "#070B14"
    const val COLOR_PRIMARY = "#E50914"
    const val COLOR_ACCENT = "#38BDF8"
}
