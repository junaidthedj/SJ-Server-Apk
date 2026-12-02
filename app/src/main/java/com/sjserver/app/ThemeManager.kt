package com.sjserver.app

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.GradientDrawable

data class SpideyTheme(
    val id: String,
    val title: String,
    val bgHex: String,
    val primaryHex: String,
    val secondaryHex: String,
    val accentHex: String
)

class ThemeManager(context: Context) {
    private val prefs = context.getSharedPreferences("sj_theme_v4", Context.MODE_PRIVATE)

    val presets = listOf(
        SpideyTheme("classic", "Classic Spider-Man (Red & Blue)", "#070B14", "#E50914", "#1D4ED8", "#38BDF8"),
        SpideyTheme("iron",    "Iron Spider (Crimson & Gold)",    "#0B0810", "#DC2626", "#D97706", "#FACC15"),
        SpideyTheme("symbiote","Symbiote Suit (Pitch Black)",     "#050608", "#334155", "#0F172A", "#F8FAFC"),
        SpideyTheme("miles",   "Miles Morales (Neon Red)",        "#09060E", "#FF1E56", "#1E1B4B", "#FB7185"),
        SpideyTheme("cyber",   "Stealth Cyber (Electric Cyan)",   "#040D14", "#0284C7", "#0F766E", "#22D3EE")
    )

    var bgHex: String
        get() = prefs.getString("bg_hex", "#070B14") ?: "#070B14"
        set(v) = prefs.edit().putString("bg_hex", sanitizeHex(v, "#070B14")).apply()

    var primaryHex: String
        get() = prefs.getString("primary_hex", "#E50914") ?: "#E50914"
        set(v) = prefs.edit().putString("primary_hex", sanitizeHex(v, "#E50914")).apply()

    var secondaryHex: String
        get() = prefs.getString("secondary_hex", "#1D4ED8") ?: "#1D4ED8"
        set(v) = prefs.edit().putString("secondary_hex", sanitizeHex(v, "#1D4ED8")).apply()

    var accentHex: String
        get() = prefs.getString("accent_hex", "#38BDF8") ?: "#38BDF8"
        set(v) = prefs.edit().putString("accent_hex", sanitizeHex(v, "#38BDF8")).apply()

    fun applyPreset(t: SpideyTheme) {
        bgHex = t.bgHex
        primaryHex = t.primaryHex
        secondaryHex = t.secondaryHex
        accentHex = t.accentHex
    }

    fun bgColor(): Int = safeParse(bgHex, "#070B14")
    fun primaryColor(): Int = safeParse(primaryHex, "#E50914")
    fun secondaryColor(): Int = safeParse(secondaryHex, "#1D4ED8")
    fun accentColor(): Int = safeParse(accentHex, "#38BDF8")

    fun makePrimaryGradient(radiusDp: Float = 12f): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(primaryColor(), secondaryColor())
        ).apply {
            cornerRadius = radiusDp * 2.8f
            setStroke(2, Color.parseColor("#66FFFFFF"))
        }
    }

    fun makeHeaderGradient(): GradientDrawable {
        return GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(primaryColor(), bgColor(), secondaryColor())
        )
    }

    companion object {
        fun sanitizeHex(raw: String, fallback: String): String {
            val s = raw.trim().let { if (it.startsWith("#")) it else "#$it" }
            return try { Color.parseColor(s); s.uppercase() } catch (_: Exception) { fallback }
        }
        fun safeParse(hex: String, fallback: String): Int {
            return try { Color.parseColor(hex) } catch (_: Exception) { Color.parseColor(fallback) }
        }
    }
}
