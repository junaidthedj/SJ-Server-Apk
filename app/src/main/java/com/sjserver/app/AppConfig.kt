package com.sjserver.app

/**
 * =========================================================================
 *   SJ'S SERVER ANDROID APP — MASTER CUSTOMIZATION CONFIG (CODE ONLY)
 *   Created by Junaid
 * =========================================================================
 *   Yahan se tum poori app ki branding, default server, preset servers,
 *   PIN lock, Fingerprint lock, theme colors aur premium features change
 *   kar sakte ho — app ke andar se koi unauthorized banda change nahi kar payega.
 */
object AppConfig {

    // ---------------------------------------------------------------------
    // 1. BRANDING & SPLASH SCREEN
    // ---------------------------------------------------------------------
    const val APP_NAME = "SJ'S SERVER"
    const val CREATED_BY = "CREATED BY JUNAID"
    const val SPLASH_ENABLED = true
    const val SPLASH_DURATION_MS = 1400L

    // ---------------------------------------------------------------------
    // 2. DEFAULT SERVER & MULTI-SERVER PRESETS
    // ---------------------------------------------------------------------
    const val DEFAULT_SERVER_NAME = "Alka Saree Main PC"
    const val DEFAULT_SERVER_URL = "http://192.168.1.6:7620"
    const val AUTO_SCAN_PORT = 7620  // Wi-Fi IP Scanner is port par SJ Server dhoondhega

    /**
     * Pre-loaded servers (App pehli baar install hone par ye sab list me ready milenge).
     * Tum yahan jitne chahe servers add kar sakte ho!
     */
    val PRESET_SERVERS: List<Pair<String, String>> = listOf(
        "Alka Saree Main PC" to "http://192.168.1.6:7620",
        "Backup Laptop"      to "http://192.168.1.10:7620"
    )

    // ---------------------------------------------------------------------
    // 3. SERVER SETTINGS ACCESS & SECURITY
    // ---------------------------------------------------------------------
    // true = Settings kholne se pehle PIN maangega (normal users address change nahi kar payenge)
    const val SETTINGS_PIN_ENABLED = true
    const val SETTINGS_PIN = "7620"

    // true = Bottom-right me subtle translucent "Servers" gear pill dikhega.
    // false = Main screen 100% clean rahegi, aur Settings sirf SECRET TRIPLE-TAP (Top-Right corner 3 baar tap) se khulegi!
    const val SHOW_FLOATING_SETTINGS_PILL = true

    // Secret Top-Right Corner tap count (always active as backup!)
    const val SECRET_CORNER_TAPS = 3

    // ---------------------------------------------------------------------
    // 4. PREMIUM APP FEATURES (ON / OFF TOGGLES)
    // ---------------------------------------------------------------------
    // true = App khulte hi Fingerprint / Face Unlock maangega
    const val BIOMETRIC_APP_LOCK = false

    // true = Shop me kaam karte waqt phone ki screen apne aap band nahi hogi
    const val KEEP_SCREEN_ON = true

    // true = Screen niche swipe karne par page refresh hoga
    const val PULL_TO_REFRESH_ENABLED = true

    // true = Screenshots & Screen Recording block kar dega (Extra Privacy)
    const val BLOCK_SCREENSHOTS = false

    // true = Wi-Fi wapas aate hi Offline screen apne aap reconnect ho jayegi
    const val AUTO_RECONNECT_ON_WIFI = true

    // true = Button clicks par light haptic vibration milega
    const val HAPTIC_FEEDBACK_ENABLED = true

    // true = Fullscreen immersive edge-to-edge native app feel
    const val IMMERSIVE_STATUS_BAR = true

    // ---------------------------------------------------------------------
    // 5. THEME COLORS (HEX)
    // ---------------------------------------------------------------------
    const val COLOR_BG = "#070B14"
    const val COLOR_PRIMARY = "#E50914"
    const val COLOR_ACCENT = "#38BDF8"
}
