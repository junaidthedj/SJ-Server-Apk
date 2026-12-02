package com.sjserver.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable

data class SpideyTheme(
    val id: String,
    val name: String,
    val bgHex: String,
    val primaryHex: String,
    val secondaryHex: String,
    val accentHex: String
)

class ThemeManager(context: Context) {
    private val prefs = context.getSharedPreferences("sj_theme_v3", Context.MODE_PRIVATE)

    val presets: List<SpideyTheme> = listOf(
        SpideyTheme("classic", "Classic Spider-Man (Red & Blue)", "#070B14", "#E50914", "#1D4ED8", "#38BDF8"),
        SpideyTheme("symbiote", "Symbiote Black (Venom Dark)", "#050608", "#334155", "#0F172A", "#F8FAFC"),
        SpideyTheme("iron", "Iron Spider (Crimson & Gold)", "#0B0812", "#DC2626", "#B45309", "#FACC15"),
        SpideyTheme("miles", "Miles Morales (Neon Red & Black)", "#09050C", "#FF1E56", "#18181B", "#FB7185"),
        SpideyTheme("cyber", "Cyber Spidey 2099 (Deep Cyan)", "#040D1A", "#0284C7", "#4F46E5", "#22D3EE")
    )

    var bgHex: String
        get() = prefs.getString("bg_hex", AppConfig.COLOR_BG) ?: AppConfig.COLOR_BG
        set(v) = prefs.edit().putString("bg_hex", safeHex(v, AppConfig.COLOR_BG)).apply()

    var primaryHex: String
        get() = prefs.getString("pri_hex", AppConfig.COLOR_PRIMARY) ?: AppConfig.COLOR_PRIMARY
        set(v) = prefs.edit().putString("pri_hex", safeHex(v, AppConfig.COLOR_PRIMARY)).apply()

    var secondaryHex: String
        get() = prefs.getString("sec_hex", AppConfig.COLOR_SECONDARY) ?: AppConfig.COLOR_SECONDARY
        set(v) = prefs.edit().putString("sec_hex", safeHex(v, AppConfig.COLOR_SECONDARY)).apply()

    var accentHex: String
        get() = prefs.getString("acc_hex", AppConfig.COLOR_ACCENT) ?: AppConfig.COLOR_ACCENT
        set(v) = prefs.edit().putString("acc_hex", safeHex(v, AppConfig.COLOR_ACCENT)).apply()

    fun applyPreset(t: SpideyTheme) {
        bgHex = t.bgHex
        primaryHex = t.primaryHex
        secondaryHex = t.secondaryHex
        accentHex = t.accentHex
    }

    fun bgColor(): Int = parseColorSafe(bgHex, "#070B14")
    fun primaryColor(): Int = parseColorSafe(primaryHex, "#E50914")
    fun secondaryColor(): Int = parseColorSafe(secondaryHex, "#1D4ED8")
    fun accentColor(): Int = parseColorSafe(accentHex, "#38BDF8")

    fun makePrimaryButtonDrawable(radiusDp: Float = 13f, density: Float = 2.5f): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(primaryColor(), secondaryColor())
        ).apply {
            cornerRadius = radiusDp * density
            setStroke((1f * density).toInt().coerceAtLeast(1), Color.parseColor("#66FFFFFF"))
        }
    }

    fun makeHeaderDrawable(): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(primaryColor(), bgColor(), secondaryColor())
        )
    }

    companion object {
        fun safeHex(raw: String, fallback: String): String {
            var s = raw.trim()
            if (!s.startsWith("#")) s = "#$s"
            return try {
                Color.parseColor(s)
                s.uppercase()
            } catch (_: Exception) {
                fallback
            }
        }

        fun parseColorSafe(hex: String, fallback: String): Int {
            return try { Color.parseColor(hex) } catch (_: Exception) { Color.parseColor(fallback) }
        }
    }
}
