package com.sjserver.app

/**
 * =========================================================================
 *   SJ'S SERVER APP VERSION 4.0 PRO — MASTER CONFIG
 *   Created by Junaid | Powered by Juned
 * =========================================================================
 */
object AppConfig {
    const val APP_NAME = "SJ's Server"
    const val POWERED_BY = "Powered by Juned"
    const val CREATED_BY = "Created by Junaid"
    const val APP_VERSION = "4.0 Pro"
    const val STARTUP_VOICE_MSG = "SJ App Powered By Juned"

    // Default Server (In-app se edit ya delete kar sakte ho)
    const val DEFAULT_SERVER_NAME = "Main Server"
    const val DEFAULT_SERVER_URL = "http://192.168.1.76:7620"
    const val DEFAULT_SCAN_PORT = 7620
    const val DEFAULT_REMOTE_AGENT_PORT = 7621
    const val DEFAULT_REMOTE_PIN = "7620"

    // Common ports scanned during fast Same Wi-Fi multi-port discovery
    val COMMON_SERVER_PORTS = intArrayOf(7620, 8899, 8080, 8000, 3000, 5000, 5500, 80, 443, 8443, 9000, 7621)

    const val SPLASH_ENABLED = true
    const val SOUND_EFFECTS_DEFAULT = true
    const val STARTUP_VOICE_DEFAULT = true
    const val AUTO_FIND_IP_ON_FAIL_DEFAULT = true
    const val KEEP_SCREEN_ON_DEFAULT = true
    const val PULL_TO_REFRESH_DEFAULT = true
    const val SETTINGS_PIN_ENABLED_DEFAULT = false
    const val SETTINGS_PIN_DEFAULT = "7620"
    const val BIOMETRIC_APP_LOCK = false
    const val BLOCK_SCREENSHOTS = false
    const val HAPTIC_FEEDBACK_ENABLED = true
    const val AUTO_RECONNECT_ON_WIFI = true
}
