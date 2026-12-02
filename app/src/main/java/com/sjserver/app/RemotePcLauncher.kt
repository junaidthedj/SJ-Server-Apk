package com.sjserver.app

import android.app.AlertDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.text.InputType
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.widget.AppCompatButton
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

object RemotePcLauncher {

    fun showLauncherDialog(
        context: Context,
        storage: ServerStorage,
        sfx: SpideySoundEngine,
        theme: ThemeManager,
        defaultHost: String,
        onServerStarted: () -> Unit
    ) {
        sfx.playSpiderSense()
        val density = context.resources.displayMetrics.density
        fun dp(v: Int): Int = (v * density).toInt()

        val scroll = ScrollView(context).apply { setBackgroundColor(theme.bgColor()) }
        val box = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(18))
        }

        val etHost = EditText(context).apply {
            hint = "PC IP (Same Wi-Fi or Remote/Tailscale IP)"
            setText(defaultHost.ifEmpty { storage.remoteAgentHost })
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 13.5f
        }
        val etPort = EditText(context).apply {
            hint = "PC Agent Port (default 7621)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(storage.remoteAgentPort.toString())
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 13.5f
        }
        val etPin = EditText(context).apply {
            hint = "PC Agent PIN (default 7620)"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setText(storage.remoteAgentPin)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 13.5f
        }
        val etFolder = EditText(context).apply {
            hint = "PC Folder (e.g. F:\\ALKA SAREE\\SJ SERVER)"
            setText(storage.remoteScriptFolder)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 12.5f
        }

        val tvStatus = TextView(context).apply {
            text = "Tap 'Fetch PC Scripts List' to see all .bat / .ps1 / .py files on PC."
            setTextColor(theme.accentColor())
            textSize = 12f
            setPadding(0, dp(8), 0, dp(8))
        }

        val scriptsListBox = LinearLayout(context).apply { orientation = LinearLayout.VERTICAL }

        // Manual Run by File Name
        val etManualFile = EditText(context).apply {
            hint = "Or type filename (e.g. SJ Server.bat)"
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 13f
        }

        fun getAgentBase(): Triple<String, String, String> {
            val h = etHost.text.toString().trim()
            val p = etPort.text.toString().trim().toIntOrNull() ?: AppConfig.REMOTE_AGENT_PORT
            val pin = etPin.text.toString().trim()
            val folder = etFolder.text.toString().trim()
            storage.remoteAgentHost = h
            storage.remoteAgentPort = p
            storage.remoteAgentPin = pin
            storage.remoteScriptFolder = folder
            return Triple("http://$h:$p", pin, folder)
        }

        fun runScriptOnPc(filePathOrName: String) {
            val (base, pin, folder) = getAgentBase()
            tvStatus.text = "Starting '$filePathOrName' on PC..."
            Thread {
                try {
                    val qs = "pin=${URLEncoder.encode(pin, "UTF-8")}&file=${URLEncoder.encode(filePathOrName, "UTF-8")}&dir=${URLEncoder.encode(folder, "UTF-8")}"
                    val conn = URL("$base/api/run?$qs").openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.connectTimeout = 3500
                    conn.readTimeout = 4000
                    val code = conn.responseCode
                    val resp = BufferedReader(InputStreamReader(if (code in 200..299) conn.inputStream else conn.errorStream)).readText()
                    Handler(Looper.getMainLooper()).post {
                        if (code in 200..299) {
                            sfx.playConnected()
                            tvStatus.text = "Launched: $resp"
                            Toast.makeText(context, "PC Script Started! Connecting...", Toast.LENGTH_LONG).show()
                            Handler(Looper.getMainLooper()).postDelayed({ onServerStarted() }, 2200)
                        } else {
                            sfx.playError()
                            tvStatus.text = "Error ($code): $resp"
                        }
                    }
                } catch (e: Exception) {
                    Handler(Looper.getMainLooper()).post {
                        sfx.playError()
                        tvStatus.text = "PC Agent not reachable at $base.\nPC par 'Install_SJ_PC_Agent_AutoStart.bat' ek baar run karein."
                    }
                }
            }.start()
        }

        fun fetchScriptsList() {
            val (base, pin, folder) = getAgentBase()
            tvStatus.text = "Fetching .bat / .ps1 / .py / .cmd scripts from PC..."
            scriptsListBox.removeAllViews()
            Thread {
                try {
                    val qs = "pin=${URLEncoder.encode(pin, "UTF-8")}&dir=${URLEncoder.encode(folder, "UTF-8")}"
                    val conn = URL("$base/api/scripts?$qs").openConnection() as HttpURLConnection
                    conn.connectTimeout = 3500
                    conn.readTimeout = 4500
                    val code = conn.responseCode
                    val body = BufferedReader(InputStreamReader(if (code in 200..299) conn.inputStream else conn.errorStream)).readText()
                    Handler(Looper.getMainLooper()).post {
                        if (code in 200..299) {
                            sfx.playConnected()
                            val json = JSONObject(body)
                            val arr = json.optJSONArray("files")
                            if (arr == null || arr.length() == 0) {
                                tvStatus.text = "Is folder me koi .bat / .ps1 / .py file nahi mili."
                            } else {
                                tvStatus.text = "Found ${arr.length()} script(s) on PC! Tap Start to launch:"
                                for (i in 0 until arr.length()) {
                                    val fo = arr.getJSONObject(i)
                                    val fn = fo.optString("name")
                                    val fp = fo.optString("path")
                                    val ext = fo.optString("ext")

                                    val row = LinearLayout(context).apply {
                                        orientation = LinearLayout.HORIZONTAL
                                        setBackgroundResource(R.drawable.bg_server_card)
                                        setPadding(dp(10), dp(8), dp(10), dp(8))
                                        layoutParams = LinearLayout.LayoutParams(
                                            LinearLayout.LayoutParams.MATCH_PARENT,
                                            LinearLayout.LayoutParams.WRAP_CONTENT
                                        ).apply { bottomMargin = dp(6) }
                                    }
                                    val infoCol = LinearLayout(context).apply {
                                        orientation = LinearLayout.VERTICAL
                                        layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                                    }
                                    infoCol.addView(TextView(context).apply {
                                        text = fn
                                        setTextColor(Color.WHITE)
                                        textSize = 13f
                                        setTypeface(null, Typeface.BOLD)
                                    })
                                    infoCol.addView(TextView(context).apply {
                                        text = "$ext  •  $fp"
                                        setTextColor(Color.parseColor("#94A3B8"))
                                        textSize = 10f
                                        maxLines = 1
                                    })
                                    val btnStart = AppCompatButton(context).apply {
                                        text = "Start"
                                        setTextColor(Color.WHITE)
                                        textSize = 11.5f
                                        setTypeface(null, Typeface.BOLD)
                                        isAllCaps = false
                                        minHeight = dp(34)
                                        minWidth = dp(64)
                                        setPadding(dp(10), dp(4), dp(10), dp(4))
                                        background = theme.makePrimaryButtonDrawable(10f, density)
                                        setOnClickListener {
                                            sfx.playWebShoot()
                                            runScriptOnPc(fp)
                                        }
                                    }
                                    row.addView(infoCol)
                                    row.addView(btnStart)
                                    scriptsListBox.addView(row)
                                }
                            }
                        } else {
                            sfx.playError()
                            tvStatus.text = "Agent Error ($code): $body"
                        }
                    }
                } catch (_: Exception) {
                    Handler(Looper.getMainLooper()).post {
                        sfx.playError()
                        tvStatus.text = "PC Agent ($base) reachable nahi hai.\n\n1-Time Setup: ZIP ke 'PC_Remote_Agent' folder me 'Install_SJ_PC_Agent_AutoStart.bat' PC par chalayein (ye Windows start hote hi background me chalu rahega)."
                    }
                }
            }.start()
        }

        val btnFetch = AppCompatButton(context).apply {
            text = "Fetch PC Scripts List (.bat / .ps1 / .py)"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(44)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = theme.makePrimaryButtonDrawable(12f, density)
            setOnClickListener { sfx.playWebShoot(); fetchScriptsList() }
        }

        val btnManualRun = AppCompatButton(context).apply {
            text = "Start Typed Filename on PC"
            setTextColor(Color.parseColor("#4ADE80"))
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(42)
            setPadding(dp(12), dp(8), dp(12), dp(8))
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnClickListener {
                val nm = etManualFile.text.toString().trim()
                if (nm.isNotEmpty()) { sfx.playWebShoot(); runScriptOnPc(nm) }
                else Toast.makeText(context, "Pehle script ka naam likhein", Toast.LENGTH_SHORT).show()
            }
        }

        box.addView(TextView(context).apply { text = "PC IP / Remote Host:"; setTextColor(theme.accentColor()); textSize = 11.5f })
        box.addView(etHost)
        box.addView(TextView(context).apply { text = "PC Agent Port & PIN:"; setTextColor(theme.accentColor()); textSize = 11.5f })
        box.addView(etPort)
        box.addView(etPin)
        box.addView(TextView(context).apply { text = "PC Server Scripts Folder:"; setTextColor(theme.accentColor()); textSize = 11.5f })
        box.addView(etFolder)
        box.addView(btnFetch)
        box.addView(tvStatus)
        box.addView(scriptsListBox)
        box.addView(etManualFile)
        box.addView(btnManualRun)

        scroll.addView(box)

        AlertDialog.Builder(context)
            .setTitle("Remote PC Script Launcher")
            .setView(scroll)
            .setNegativeButton("Close") { _, _ -> sfx.playWebZip() }
            .show()
    }
}
