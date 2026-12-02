package com.sjserver.app

/**
 * =========================================================================
 *   SJ'S SERVER ANDROID APP v2.0 PRO — MASTER CODE CUSTOMIZATION
 *   Created & Powered by Junaid
 * =========================================================================
 *   Yahan se poori app ki branding, default server, auto-IP scan, sound
 *   effects, security lock, aur theme colors customize kar sakte ho.
 */
object AppConfig {

    // 1. BRANDING & SPLASH
    const val APP_NAME = "SJ's Server"
    const val POWERED_BY = "Powered by Junaid"
    const val CREATED_BY = "Created by Junaid"
    const val APP_VERSION = "2.0 Pro"
    const val SPLASH_ENABLED = true
    const val SPLASH_DURATION_MS = 1650L

    // 2. DEFAULT SERVER & AUTO-SCAN PORT (User in-app se rename/edit/delete kar sakta hai)
    const val DEFAULT_SERVER_NAME = "Main Server"
    const val DEFAULT_SERVER_URL = "http://192.168.1.6:7620"
    const val AUTO_SCAN_PORT = 7620

    // Pre-loaded extra servers (optional — khali rakhna ho toh emptyList() kar do)
    val PRESET_SERVERS: List<Pair<String, String>> = listOf(
        "Main Server" to "http://192.168.1.6:7620"
    )

    // 3. AUTO-FIND IP ON SAME WI-FI (IP change hone par khud dhoondh kar connect karega)
    const val AUTO_FIND_IP_ON_FAIL_DEFAULT = true

    // 4. SOUND EFFECTS & ANIMATIONS
    const val SOUND_EFFECTS_DEFAULT = true
    const val HAPTIC_FEEDBACK_ENABLED = true

    // 5. SECURITY & ACCESS CONTROLS
    const val SETTINGS_PIN_ENABLED_DEFAULT = false   // Settings kholne par PIN lock (In-app Settings se bhi ON/OFF kar sakte ho)
    const val SETTINGS_PIN_DEFAULT = "7620"
    const val BIOMETRIC_APP_LOCK = false             // true = App open karte hi Fingerprint/Face lock
    const val BLOCK_SCREENSHOTS = false              // true = Screenshots & Screen recording block

    // 6. UI & EXPERIENCE
    const val SHOW_TOP_BAR = true                    // Sleek Native Top Bar (Menu + Sound + Offline Tools + Refresh)
    const val KEEP_SCREEN_ON_DEFAULT = true
    const val PULL_TO_REFRESH_DEFAULT = true
    const val AUTO_RECONNECT_ON_WIFI = true

    // 7. SPIDER-MAN THEME COLORS
    const val COLOR_BG = "#070B14"
    const val COLOR_PRIMARY = "#E50914"
    const val COLOR_ACCENT = "#38BDF8"
}
