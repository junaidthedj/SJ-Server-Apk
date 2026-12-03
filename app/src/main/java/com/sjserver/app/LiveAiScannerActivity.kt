package com.sjserver.app

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Base64
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL

/**
 * Full-Screen Live Camera AI Scanner:
 * - Shows live camera feed over the document
 * - LIVE AUTO-SCAN toggle solves numbers / questions continuously WITHOUT clicking photo!
 * - Overlay HUD shows the exact Answer / Step-by-step Total DIRECTLY ON TOP OF THE DOCUMENT!
 */
class LiveAiScannerActivity : AppCompatActivity() {

    private lateinit var textureView: TextureView
    private lateinit var frozenView: ImageView
    private lateinit var tvOverlayResult: TextView
    private lateinit var tvStatusChip: TextView
    private lateinit var btnFreezeResume: TextView
    private lateinit var swLiveAuto: Switch

    private lateinit var storage: ServerStorage
    private lateinit var sfx: SpideySoundEngine

    private var cameraDevice: CameraDevice? = null
    private var captureSession: CameraCaptureSession? = null
    private var isScanning = false
    private var isFrozen = false
    private var liveAutoOn = false
    private var scanMode = "AUTO"
    private var lastAnswer = ""

    private val mainHandler = Handler(Looper.getMainLooper())
    private val autoScanRunnable = object : Runnable {
        override fun run() {
            if (liveAutoOn && !isFrozen && !isScanning && !isFinishing) {
                grabAndSolveFrame(freezeAfter = false)
            }
            if (liveAutoOn && !isFinishing) {
                mainHandler.postDelayed(this, 4500L)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        storage = ServerStorage(this)
        sfx = SpideySoundEngine(this)

        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        val root = FrameLayout(this).apply { setBackgroundColor(Color.BLACK) }

        // 1. Live Camera Preview
        textureView = TextureView(this).apply {
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }
        // 2. Frozen Document Image (when user taps Freeze & Solve)
        frozenView = ImageView(this).apply {
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT
            )
        }

        // 3. Top Control Glass Bar
        val topBar = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#B8070B14"))
            setPadding(24, 24, 24, 16)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP
            )
        }
        val topRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val btnBack = TextView(this).apply {
            text = "✕ Close"; setTextColor(Color.WHITE); textSize = 13.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            setBackgroundResource(R.drawable.bg_btn_outline); setPadding(20, 12, 20, 12)
            setOnClickListener { sfx.playWebZip(); finish() }
        }
        tvStatusChip = TextView(this).apply {
            text = "LIVE AI SCANNER READY"
            setTextColor(Color.parseColor("#38BDF8")); textSize = 13f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        swLiveAuto = Switch(this).apply {
            text = "Live Auto "; setTextColor(Color.parseColor("#4ADE80")); textSize = 12.5f
            setOnCheckedChangeListener { _, checked ->
                liveAutoOn = checked
                if (checked) {
                    isFrozen = false; frozenView.visibility = View.GONE
                    btnFreezeResume.text = "Freeze & Solve"
                    tvStatusChip.text = "LIVE AUTO-SCANNING..."
                    mainHandler.removeCallbacks(autoScanRunnable)
                    mainHandler.post(autoScanRunnable)
                } else {
                    mainHandler.removeCallbacks(autoScanRunnable)
                    tvStatusChip.text = "LIVE READY (TAP SCAN)"
                }
            }
        }
        topRow.addView(btnBack); topRow.addView(tvStatusChip); topRow.addView(swLiveAuto)

        // Mode Chips Row
        val modeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT).apply { topMargin = 12 }
        }
        fun modeBtn(lbl: String, m: String): TextView = TextView(this).apply {
            text = lbl; setTextColor(Color.WHITE); textSize = 11.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(10, 12, 10, 12); setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 6 }
            setOnClickListener { sfx.playWebShoot(); scanMode = m; Toast.makeText(this@LiveAiScannerActivity, "Mode: $lbl", Toast.LENGTH_SHORT).show() }
        }
        modeRow.addView(modeBtn("Auto Smart", "AUTO"))
        modeRow.addView(modeBtn("Bill Total", "MATH"))
        modeRow.addView(modeBtn("Q & A", "QA"))
        modeRow.addView(modeBtn("Invoice", "INV"))
        topBar.addView(topRow); topBar.addView(modeRow)

        // 4. ON-DOCUMENT OVERLAY ANSWER HUD (Floats directly over the scanned paper!)
        val overlayScroll = ScrollView(this).apply {
            setBackgroundResource(R.drawable.bg_glass_card)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, 460, Gravity.BOTTOM
            ).apply { setMargins(22, 0, 22, 175) }
        }
        tvOverlayResult = TextView(this).apply {
            text = if (storage.geminiApiKey.isEmpty())
                "Settings me Gemini API Key save karein taaki Live AI Scanner kaam kar sake."
            else
                "Paper par camera rakho!\n• Upar 'Live Auto' ON karo (bina click kiye live answer aayega)\n• Ya neeche 'Scan Live' / 'Freeze & Solve' dabao — Answer seedha yahi document ke upar aayega!"
            setTextColor(Color.WHITE); textSize = 15f; setLineSpacing(5f, 1.0f); setPadding(24, 22, 24, 22)
        }
        overlayScroll.addView(tvOverlayResult)

        // 5. Bottom Action Dock
        val bottomDock = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setBackgroundColor(Color.parseColor("#CC070B14"))
            setPadding(20, 18, 20, 22)
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM
            )
        }

        val btnScanNow = TextView(this).apply {
            text = "Scan Live"; setTextColor(Color.WHITE); textSize = 13.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(14, 20, 14, 20); setBackgroundResource(R.drawable.bg_btn_primary)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply { marginEnd = 8 }
            setOnClickListener { sfx.playWebShoot(); grabAndSolveFrame(freezeAfter = false) }
        }
        btnFreezeResume = TextView(this).apply {
            text = "Freeze & Solve"; setTextColor(Color.parseColor("#FACC15")); textSize = 13f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(12, 20, 12, 20); setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.1f).apply { marginEnd = 8 }
            setOnClickListener {
                sfx.playWebShoot()
                if (isFrozen) {
                    isFrozen = false; frozenView.visibility = View.GONE; btnFreezeResume.text = "Freeze & Solve"
                } else {
                    grabAndSolveFrame(freezeAfter = true)
                }
            }
        }
        val btnSpeak = TextView(this).apply {
            text = "Speak"; setTextColor(Color.parseColor("#4ADE80")); textSize = 12.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(10, 20, 10, 20); setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.7f).apply { marginEnd = 8 }
            setOnClickListener { if (lastAnswer.isNotEmpty()) sfx.speakClear(lastAnswer.take(300)) }
        }
        val btnCopy = TextView(this).apply {
            text = "Copy"; setTextColor(Color.parseColor("#38BDF8")); textSize = 12.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER; setPadding(10, 20, 10, 20); setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 0.65f)
            setOnClickListener {
                if (lastAnswer.isNotEmpty()) {
                    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("SJ Live AI", lastAnswer))
                    Toast.makeText(this@LiveAiScannerActivity, "Copied!", Toast.LENGTH_SHORT).show()
                }
            }
        }

        bottomDock.addView(btnScanNow); bottomDock.addView(btnFreezeResume); bottomDock.addView(btnSpeak); bottomDock.addView(btnCopy)

        root.addView(textureView); root.addView(frozenView); root.addView(topBar); root.addView(overlayScroll); root.addView(bottomDock)
        setContentView(root)

        textureView.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { openBackCamera() }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { closeCamera(); return true }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
        }
    }

    @SuppressLint("MissingPermission")
    private fun openBackCamera() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "Camera permission required!", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        try {
            val mgr = getSystemService(Context.CAMERA_SERVICE) as CameraManager
            var camId = mgr.cameraIdList.firstOrNull() ?: return
            for (id in mgr.cameraIdList) {
                val facing = mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING)
                if (facing == CameraCharacteristics.LENS_FACING_BACK) { camId = id; break }
            }
            mgr.openCamera(camId, object : CameraDevice.StateCallback() {
                override fun onOpened(camera: CameraDevice) {
                    cameraDevice = camera
                    startPreview()
                }
                override fun onDisconnected(camera: CameraDevice) { camera.close(); cameraDevice = null }
                override fun onError(camera: CameraDevice, error: Int) { camera.close(); cameraDevice = null }
            }, mainHandler)
        } catch (e: Exception) {
            Toast.makeText(this, "Camera open error: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun startPreview() {
        val cam = cameraDevice ?: return
        val st = textureView.surfaceTexture ?: return
        try {
            val surface = Surface(st)
            val req = cam.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply {
                addTarget(surface)
                set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE)
            }
            cam.createCaptureSession(listOf(surface), object : CameraCaptureSession.StateCallback() {
                override fun onConfigured(session: CameraCaptureSession) {
                    captureSession = session
                    try { session.setRepeatingRequest(req.build(), null, mainHandler) } catch (_: Exception) {}
                }
                override fun onConfigureFailed(session: CameraCaptureSession) {}
            }, mainHandler)
        } catch (_: Exception) {}
    }

    private fun closeCamera() {
        try { captureSession?.close(); captureSession = null } catch (_: Exception) {}
        try { cameraDevice?.close(); cameraDevice = null } catch (_: Exception) {}
    }

    private fun grabAndSolveFrame(freezeAfter: Boolean) {
        val key = storage.geminiApiKey.trim()
        if (key.isEmpty()) {
            tvOverlayResult.text = "Pehle Settings me Gemini API Key save karein!"
            return
        }
        if (isScanning) return
        val frame = textureView.bitmap ?: return

        if (freezeAfter) {
            isFrozen = true
            frozenView.setImageBitmap(frame)
            frozenView.visibility = View.VISIBLE
            btnFreezeResume.text = "Resume Live"
        }

        isScanning = true
        tvStatusChip.text = "AI SOLVING..."
        tvOverlayResult.setTextColor(Color.parseColor("#FACC15"))
        tvOverlayResult.text = "AI live document read kar raha hai..."

        // Scale down cleanly for instant response
        val maxDim = 1024
        val scale = minOf(1f, maxDim.toFloat() / maxOf(frame.width, frame.height))
        val bmp = if (scale < 1f) Bitmap.createScaledBitmap(frame, (frame.width * scale).toInt(), (frame.height * scale).toInt(), true) else frame
        val baos = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, baos)
        val b64 = Base64.encodeToString(baos.toByteArray(), Base64.NO_WRAP)

        val prompt = when (scanMode) {
            "MATH" -> "Read all numbers/additions/subtractions on this paper. Show each number and the exact FINAL TOTAL clearly in short Hinglish/English."
            "QA"   -> "Read the question on this paper and give a clear, accurate short answer in Hinglish/English."
            "INV"  -> "Extract Party Name, Bill No, Date, Items/Qty and Grand Total from this invoice/slip cleanly."
            else   -> "Read this paper. If it has numbers/bill/math (add/subtract/multiply), list them and calculate exact FINAL TOTAL. If it has a question, answer it directly and concisely in Hinglish/English."
        }

        Thread {
            var answer = ""
            var err = ""
            try {
                val models = arrayOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.5-flash", "gemini-2.5-flash")
                for (m in models) {
                    val conn = URL("https://generativelanguage.googleapis.com/v1beta/models/$m:generateContent?key=$key").openConnection() as HttpURLConnection
                    conn.requestMethod = "POST"
                    conn.setRequestProperty("Content-Type", "application/json")
                    conn.doOutput = true
                    conn.connectTimeout = 12000; conn.readTimeout = 22000
                    val partsArr = JSONArray()
                        .put(JSONObject().put("text", prompt))
                        .put(JSONObject().put("inline_data", JSONObject().put("mime_type", "image/jpeg").put("data", b64)))
                    val payload = JSONObject().put("contents", JSONArray().put(JSONObject().put("parts", partsArr)))
                    conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }
                    if (conn.responseCode in 200..299) {
                        val resp = JSONObject(conn.inputStream.bufferedReader().readText())
                        val pOut = resp.getJSONArray("candidates").getJSONObject(0).getJSONObject("content").getJSONArray("parts")
                        val sb = StringBuilder()
                        for (i in 0 until pOut.length()) sb.append(pOut.getJSONObject(i).optString("text", ""))
                        answer = sb.toString().trim()
                        break
                    } else {
                        err = "HTTP ${conn.responseCode}"
                        if (conn.responseCode != 404 && conn.responseCode != 503) break
                    }
                }
            } catch (e: Exception) {
                err = e.message ?: "Network error"
            }

            mainHandler.post {
                isScanning = false
                tvStatusChip.text = if (liveAutoOn) "LIVE AUTO ON" else "SCAN COMPLETE"
                if (answer.isNotEmpty()) {
                    lastAnswer = answer
                    sfx.playConnected()
                    tvOverlayResult.setTextColor(Color.WHITE)
                    tvOverlayResult.text = answer
                } else {
                    sfx.playError()
                    tvOverlayResult.setTextColor(Color.parseColor("#FCA5A5"))
                    tvOverlayResult.text = "Error: $err"
                }
            }
        }.start()
    }

    override fun onDestroy() {
        liveAutoOn = false
        mainHandler.removeCallbacks(autoScanRunnable)
        closeCamera()
        sfx.release()
        super.onDestroy()
    }
}
