package com.sjserver.app

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlertDialog
import android.app.DownloadManager
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.text.InputType
import android.util.Base64
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var topProgress: ProgressBar
    private lateinit var splashOverlay: LinearLayout
    private lateinit var offlineOverlay: LinearLayout
    private lateinit var offlineDetails: TextView
    private lateinit var floatingSettingsPill: LinearLayout
    private lateinit var floatingServerLabel: TextView
    private lateinit var secretSettingsZone: View

    private lateinit var storage: ServerStorage
    private lateinit var activeServer: ServerEntry

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cameraPhotoUri: Uri? = null
    private var lastBackPressed = 0L
    private var secretTapCount = 0
    private var lastSecretTapTime = 0L
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    private val cameraAndFileLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val cb = filePathCallback
        filePathCallback = null
        if (cb == null) return@registerForActivityResult

        if (result.resultCode == RESULT_OK) {
            val data = result.data
            val uris = mutableListOf<Uri>()
            if (data == null || (data.data == null && data.clipData == null)) {
                cameraPhotoUri?.let { uris.add(it) }
            } else {
                val clip: ClipData? = data.clipData
                if (clip != null) {
                    for (i in 0 until clip.itemCount) {
                        clip.getItemAt(i).uri?.let { uris.add(it) }
                    }
                } else {
                    data.data?.let { uris.add(it) }
                }
            }
            cb.onReceiveValue(if (uris.isNotEmpty()) uris.toTypedArray() else null)
        } else {
            cb.onReceiveValue(null)
        }
        cameraPhotoUri = null
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (AppConfig.KEEP_SCREEN_ON) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        if (AppConfig.BLOCK_SCREENSHOTS) {
            window.setFlags(
                WindowManager.LayoutParams.FLAG_SECURE,
                WindowManager.LayoutParams.FLAG_SECURE
            )
        }
        if (AppConfig.IMMERSIVE_STATUS_BAR) {
            window.statusBarColor = Color.parseColor(AppConfig.COLOR_BG)
            window.navigationBarColor = Color.parseColor(AppConfig.COLOR_BG)
        }

        setContentView(R.layout.activity_main)

        storage = ServerStorage(this)
        activeServer = storage.getDefaultServer()

        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        topProgress = findViewById(R.id.topProgress)
        splashOverlay = findViewById(R.id.splashOverlay)
        offlineOverlay = findViewById(R.id.offlineOverlay)
        offlineDetails = findViewById(R.id.offlineDetails)
        floatingSettingsPill = findViewById(R.id.floatingSettingsPill)
        floatingServerLabel = findViewById(R.id.floatingServerLabel)
        secretSettingsZone = findViewById(R.id.secretSettingsZone)

        findViewById<TextView>(R.id.splashTitle).text = AppConfig.APP_NAME
        findViewById<TextView>(R.id.splashSub).text = AppConfig.CREATED_BY

        floatingSettingsPill.visibility = if (AppConfig.SHOW_FLOATING_SETTINGS_PILL) View.VISIBLE else View.GONE
        floatingServerLabel.text = activeServer.name
        floatingSettingsPill.setOnClickListener {
            haptic(it)
            openProtectedServerSettings()
        }

        secretSettingsZone.setOnClickListener {
            val now = System.currentTimeMillis()
            if (now - lastSecretTapTime > 900) secretTapCount = 0
            lastSecretTapTime = now
            secretTapCount++
            if (secretTapCount >= AppConfig.SECRET_CORNER_TAPS) {
                secretTapCount = 0
                haptic(it)
                openProtectedServerSettings()
            }
        }

        findViewById<Button>(R.id.btnRetry).setOnClickListener {
            haptic(it)
            loadServer(activeServer)
        }
        findViewById<Button>(R.id.btnOfflineSwitchServer).setOnClickListener {
            haptic(it)
            openProtectedServerSettings()
        }
        findViewById<Button>(R.id.btnAutoScanIp).setOnClickListener {
            haptic(it)
            runQuickLanAutoFind()
        }

        swipeRefresh.isEnabled = AppConfig.PULL_TO_REFRESH_ENABLED
        swipeRefresh.setColorSchemeColors(
            Color.parseColor(AppConfig.COLOR_PRIMARY),
            Color.parseColor(AppConfig.COLOR_ACCENT)
        )
        swipeRefresh.setOnRefreshListener {
            webView.reload()
        }

        setupWebView()
        setupBackNavigation()
        registerWifiAutoReconnect()
        requestEssentialPermissions()

        if (AppConfig.BIOMETRIC_APP_LOCK) {
            showBiometricLock { startAppFlow() }
        } else {
            startAppFlow()
        }
    }

    private fun startAppFlow() {
        loadServer(activeServer)
        if (AppConfig.SPLASH_ENABLED) {
            Handler(Looper.getMainLooper()).postDelayed({
                splashOverlay.animate().alpha(0f).setDuration(320).withEndAction {
                    splashOverlay.visibility = View.GONE
                }.start()
            }, AppConfig.SPLASH_DURATION_MS)
        } else {
            splashOverlay.visibility = View.GONE
        }
    }

    private fun showBiometricLock(onUnlocked: () -> Unit) {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onUnlocked()
            }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                Toast.makeText(this@MainActivity, "Unlock required: $errString", Toast.LENGTH_SHORT).show()
                finish()
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(AppConfig.APP_NAME)
            .setSubtitle("Verify Fingerprint / Device Lock to open")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or
                BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }

    private fun requestEssentialPermissions() {
        val perms = mutableListOf(Manifest.permission.CAMERA)
        if (Build.VERSION.SDK_INT <= 28) {
            perms.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }
        val missing = perms.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        val ws = webView.settings
        ws.javaScriptEnabled = true
        ws.domStorageEnabled = true
        ws.databaseEnabled = true
        ws.allowFileAccess = true
        ws.allowContentAccess = true
        ws.mediaPlaybackRequiresUserGesture = false
        ws.mixedContentMode = WebSettings.MIXED_CONTENT_ALWAYS_ALLOW
        ws.cacheMode = WebSettings.LOAD_DEFAULT
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        ws.setSupportZoom(true)
        ws.builtInZoomControls = true
        ws.displayZoomControls = false

        webView.addJavascriptInterface(AndroidBridge(), "SJAndroid")

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                swipeRefresh.isRefreshing = false
                topProgress.visibility = View.GONE
                injectNativePdfBridge()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    swipeRefresh.isRefreshing = false
                    topProgress.visibility = View.GONE
                    showOfflineScreen("Server reachable nahi hai:\n${activeServer.url}\n\nPC par SJ Server.bat chalu hai ya Wi-Fi connected hai, check karein.")
                }
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            override fun onProgressChanged(view: WebView?, newProgress: Int) {
                if (newProgress < 100) {
                    topProgress.visibility = View.VISIBLE
                    topProgress.progress = newProgress
                } else {
                    topProgress.visibility = View.GONE
                    swipeRefresh.isRefreshing = false
                }
            }

            override fun onPermissionRequest(request: PermissionRequest?) {
                request?.grant(request.resources)
            }

            override fun onShowFileChooser(
                webView: WebView?,
                filePathCallback: ValueCallback<Array<Uri>>?,
                fileChooserParams: FileChooserParams?
            ): Boolean {
                this@MainActivity.filePathCallback?.onReceiveValue(null)
                this@MainActivity.filePathCallback = filePathCallback

                val isCapture = fileChooserParams?.isCaptureEnabled == true
                val cameraIntent = createCameraIntent()

                if (isCapture && cameraIntent != null) {
                    cameraAndFileLauncher.launch(cameraIntent)
                    return true
                }

                val contentIntent = Intent(Intent.ACTION_GET_CONTENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "*/*"
                    putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
                }

                val chooser = Intent.createChooser(contentIntent, "Select Photo or Document")
                if (cameraIntent != null) {
                    chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(cameraIntent))
                }
                cameraAndFileLauncher.launch(chooser)
                return true
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("blob:")) {
                return@setDownloadListener
            }
            try {
                val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                val req = DownloadManager.Request(Uri.parse(url))
                req.setMimeType(mimeType)
                req.addRequestHeader("User-Agent", userAgent)
                req.setTitle(fileName)
                req.setDescription("Downloading from ${AppConfig.APP_NAME}")
                req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, "SJ_Server/$fileName")
                val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
                dm.enqueue(req)
                Toast.makeText(this, "Downloading: $fileName", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Download error: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    private fun injectNativePdfBridge() {
        val js = """
            (function(){
                if (window.__sjNativeHooked) return;
                window.__sjNativeHooked = true;
                var origClick = HTMLAnchorElement.prototype.click;
                HTMLAnchorElement.prototype.click = function() {
                    try {
                        if (this.href && this.href.indexOf('blob:') === 0 && window.SJAndroid) {
                            var fn = this.download || ('Ledger_' + Date.now() + '.pdf');
                            fetch(this.href).then(function(r){ return r.blob(); }).then(function(b){
                                var fr = new FileReader();
                                fr.onloadend = function() {
                                    var b64 = String(fr.result || '').split(',')[1] || '';
                                    if (b64) window.SJAndroid.saveAndShareBase64(b64, fn, b.type || 'application/pdf');
                                };
                                fr.readAsDataURL(b);
                            });
                            return;
                        }
                    } catch(e) {}
                    return origClick.apply(this, arguments);
                };
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    inner class AndroidBridge {
        @JavascriptInterface
        fun saveAndShareBase64(base64Data: String, fileName: String, mimeType: String) {
            runOnUiThread {
                try {
                    val bytes = Base64.decode(base64Data, Base64.DEFAULT)
                    val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val dir = File(cacheDir, "shared_docs")
                    if (!dir.exists()) dir.mkdirs()
                    val outFile = File(dir, safeName)
                    FileOutputStream(outFile).use { it.write(bytes) }

                    try {
                        val dlDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "SJ_Server")
                        if (!dlDir.exists()) dlDir.mkdirs()
                        FileOutputStream(File(dlDir, safeName)).use { it.write(bytes) }
                    } catch (_: Exception) { }

                    val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", outFile)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mimeType.ifEmpty { "application/pdf" }
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, safeName)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Share $safeName via"))
                } catch (e: Exception) {
                    Toast.makeText(this@MainActivity, "Share failed: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun createCameraIntent(): Intent? {
        return try {
            val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
            val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val photoFile = File.createTempFile("SJ_CAM_${ts}_", ".jpg", cacheDir)
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", photoFile)
            cameraPhotoUri = uri
            intent.putExtra(MediaStore.EXTRA_OUTPUT, uri)
            intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            intent
        } catch (_: Exception) {
            null
        }
    }

    private fun loadServer(server: ServerEntry) {
        activeServer = server
        offlineOverlay.visibility = View.GONE
        floatingServerLabel.text = server.name
        webView.loadUrl(server.url)
    }

    private fun showOfflineScreen(msg: String) {
        offlineDetails.text = msg
        offlineOverlay.visibility = View.VISIBLE
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    val now = System.currentTimeMillis()
                    if (now - lastBackPressed < 1800) {
                        finish()
                    } else {
                        lastBackPressed = now
                        Toast.makeText(this@MainActivity, "Exit karne ke liye ek baar aur Back dabayein", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    private fun registerWifiAutoReconnect() {
        if (!AppConfig.AUTO_RECONNECT_ON_WIFI) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runOnUiThread {
                        if (offlineOverlay.visibility == View.VISIBLE) {
                            Toast.makeText(this@MainActivity, "Wi-Fi Connected — Reconnecting...", Toast.LENGTH_SHORT).show()
                            loadServer(activeServer)
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        } catch (_: Exception) { }
    }

    override fun onDestroy() {
        try {
            networkCallback?.let {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.unregisterNetworkCallback(it)
            }
        } catch (_: Exception) { }
        super.onDestroy()
    }

    private fun openProtectedServerSettings() {
        if (!AppConfig.SETTINGS_PIN_ENABLED) {
            showServerManagerDialog()
            return
        }
        val input = EditText(this).apply {
            hint = "Enter Settings PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            setPadding(40, 28, 40, 28)
        }
        AlertDialog.Builder(this)
            .setTitle("Settings Lock")
            .setMessage("Server address change karne ke liye PIN dalein:")
            .setView(input)
            .setPositiveButton("Unlock") { _, _ ->
                if (input.text.toString().trim() == AppConfig.SETTINGS_PIN) {
                    showServerManagerDialog()
                } else {
                    Toast.makeText(this, "Wrong PIN!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showServerManagerDialog() {
        val view = LayoutInflater.from(this).inflate(R.layout.dialog_server_manager, null)
        val dialog = AlertDialog.Builder(this)
            .setView(view)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val tvActive = view.findViewById<TextView>(R.id.tvActiveServerInfo)
        val tvScanStatus = view.findViewById<TextView>(R.id.tvScanStatus)
        val rv = view.findViewById<RecyclerView>(R.id.rvServers)
        val btnClose = view.findViewById<TextView>(R.id.btnCloseMgr)
        val btnAdd = view.findViewById<Button>(R.id.btnAddServer)
        val btnScan = view.findViewById<Button>(R.id.btnScanLan)
        val btnReload = view.findViewById<Button>(R.id.btnReloadPage)
        val btnClear = view.findViewById<Button>(R.id.btnClearCache)
        val btnPingAll = view.findViewById<Button>(R.id.btnPingAll)

        tvActive.text = "Active: ${activeServer.name} (${activeServer.url})"

        var list = storage.getAll()
        lateinit var adapter: ServerAdapter

        fun refreshList() {
            list = storage.getAll()
            adapter.updateData(list, storage.getDefaultServerId())
        }

        fun pingAllServers() {
            for (srv in list) {
                srv.isOnline = null
                srv.pingStatus = "Pinging..."
            }
            adapter.notifyDataSetChanged()
            Thread {
                for (srv in list) {
                    val (ok, ms) = LanScanner.pingUrl(srv.url)
                    srv.isOnline = ok
                    srv.pingStatus = if (ok) "Online (${ms}ms)" else "Offline / Unreachable"
                    runOnUiThread { adapter.notifyDataSetChanged() }
                }
            }.start()
        }

        adapter = ServerAdapter(
            items = list,
            defaultId = storage.getDefaultServerId(),
            onOpen = { srv ->
                dialog.dismiss()
                loadServer(srv)
                Toast.makeText(this, "Switched to ${srv.name}", Toast.LENGTH_SHORT).show()
            },
            onSetDefault = { srv ->
                storage.setDefaultServerId(srv.id)
                refreshList()
                pingAllServers()
                Toast.makeText(this, "${srv.name} set as Default!", Toast.LENGTH_SHORT).show()
            },
            onEdit = { srv ->
                showAddEditServerDialog(srv) {
                    refreshList()
                    pingAllServers()
                }
            },
            onDelete = { srv ->
                if (storage.delete(srv.id)) {
                    refreshList()
                    Toast.makeText(this, "Deleted ${srv.name}", Toast.LENGTH_SHORT).show()
                } else {
                    Toast.makeText(this, "Kam se kam 1 server hona zaroori hai", Toast.LENGTH_SHORT).show()
                }
            }
        )

        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter
        pingAllServers()

        btnClose.setOnClickListener { dialog.dismiss() }
        btnAdd.setOnClickListener {
            showAddEditServerDialog(null) {
                refreshList()
                pingAllServers()
            }
        }
        btnPingAll.setOnClickListener { pingAllServers() }
        btnReload.setOnClickListener {
            dialog.dismiss()
            webView.reload()
        }
        btnClear.setOnClickListener {
            webView.clearCache(true)
            Toast.makeText(this, "Cache cleared!", Toast.LENGTH_SHORT).show()
        }
        btnScan.setOnClickListener {
            tvScanStatus.visibility = View.VISIBLE
            tvScanStatus.text = "Scanning Wi-Fi for port ${AppConfig.AUTO_SCAN_PORT}..."
            LanScanner.scanSubnetForPort(this, AppConfig.AUTO_SCAN_PORT) { found ->
                runOnUiThread {
                    if (found.isEmpty()) {
                        tvScanStatus.text = "Koi active SJ Server nahi mila (Check PC & Wi-Fi)"
                    } else {
                        val existingUrls = storage.getAll().map { it.url }.toSet()
                        var added = 0
                        for (u in found) {
                            if (!existingUrls.contains(u)) {
                                storage.addOrUpdate("Auto Found PC", u)
                                added++
                            }
                        }
                        tvScanStatus.text = "Found ${found.size} server(s): ${found.joinToString(", ")}"
                        if (added > 0) refreshList()
                        pingAllServers()
                    }
                }
            }
        }

        dialog.show()
    }

    private fun showAddEditServerDialog(existing: ServerEntry?, onSaved: () -> Unit) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 24, 44, 10)
        }
        val etName = EditText(this).apply {
            hint = "Server Name (e.g. Shop PC)"
            setText(existing?.name ?: "")
        }
        val etUrl = EditText(this).apply {
            hint = "http://192.168.1.6:7620"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.url ?: "http://192.168.1.6:${AppConfig.AUTO_SCAN_PORT}")
        }
        box.addView(etName)
        box.addView(etUrl)

        AlertDialog.Builder(this)
            .setTitle(if (existing == null) "Add New Server" else "Edit Server")
            .setView(box)
            .setPositiveButton("Save") { _, _ ->
                val name = etName.text.toString().trim()
                val url = etUrl.text.toString().trim()
                if (url.isNotEmpty()) {
                    val saved = storage.addOrUpdate(name, url, existing?.id)
                    if (existing != null && activeServer.id == existing.id) {
                        activeServer = saved
                        floatingServerLabel.text = saved.name
                    }
                    onSaved()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun runQuickLanAutoFind() {
        Toast.makeText(this, "Scanning Wi-Fi for SJ Server (Port ${AppConfig.AUTO_SCAN_PORT})...", Toast.LENGTH_SHORT).show()
        LanScanner.scanSubnetForPort(this, AppConfig.AUTO_SCAN_PORT) { found ->
            runOnUiThread {
                if (found.isNotEmpty()) {
                    val firstUrl = found.first()
                    val existing = storage.getAll().firstOrNull { it.url == firstUrl }
                    val target = existing ?: storage.addOrUpdate("Auto Found PC", firstUrl)
                    storage.setDefaultServerId(target.id)
                    Toast.makeText(this, "Found & Connected: $firstUrl", Toast.LENGTH_LONG).show()
                    loadServer(target)
                } else {
                    Toast.makeText(this, "Koi SJ Server nahi mila. PC par SJ Server.bat chalu karein.", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun haptic(v: View) {
        if (AppConfig.HAPTIC_FEEDBACK_ENABLED) {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }
}
