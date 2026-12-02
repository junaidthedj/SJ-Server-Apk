package com.sjserver.app

object AppConfig {
    const val APP_NAME = "SJ's Server"
    const val POWERED_BY = "Powered by Juned"
    const val CREATED_BY = "Created by Junaid"
    const val APP_VERSION = "5.0 Ultra"
    const val STARTUP_VOICE_MSG = "SJ App Powered By Juned"

    const val DEFAULT_SERVER_NAME = "Main Server"
    const val DEFAULT_SERVER_URL = "http://192.168.1.76:7620"
    const val DEFAULT_SCAN_PORT = 7620
    const val DEFAULT_REMOTE_AGENT_PORT = 7621
    const val DEFAULT_REMOTE_PIN = "7620"

    val COMMON_SERVER_PORTS = intArrayOf(7620, 8899, 8080, 8000, 3000, 5000, 5500, 80, 443, 8443, 9000, 7621)

    const val SPLASH_ENABLED = true
    const val SOUND_EFFECTS_DEFAULT = true
    const val STARTUP_VOICE_DEFAULT = true
    const val TOUCH_ANIM_ENABLED_DEFAULT = true
    const val TOUCH_ANIM_STYLE_DEFAULT = 0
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
