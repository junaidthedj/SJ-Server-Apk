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
import android.graphics.drawable.GradientDrawable
import android.net.ConnectivityManager
import android.net.Network
import android.net.Uri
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
import android.view.animation.OvershootInterpolator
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
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var topProgress: ProgressBar
    private lateinit var splashOverlay: FrameLayout
    private lateinit var offlineOverlay: ScrollView
    private lateinit var offlineDetails: TextView
    private lateinit var topStatusDot: View
    private lateinit var tvTopBrand: TextView
    private lateinit var tvTopSub: TextView
    private lateinit var btnTopSound: ImageButton
    private lateinit var drawerActiveUrl: TextView
    private lateinit var drawerServerList: LinearLayout
    private lateinit var tvDrawerScanStatus: TextView

    private lateinit var storage: ServerStorage
    private lateinit var sfx: SpideySoundEngine
    private var activeServer: ServerEntry? = null

    private var filePathCallback: ValueCallback<Array<Uri>>? = null
    private var cameraPhotoUri: Uri? = null
    private var lastBackPressed = 0L
    private var autoScanAttemptedForCurrentFail = false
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
                    for (i in 0 until clip.itemCount) clip.getItemAt(i).uri?.let { uris.add(it) }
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

        storage = ServerStorage(this)
        sfx = SpideySoundEngine(this)

        if (storage.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (AppConfig.BLOCK_SCREENSHOTS) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }
        window.statusBarColor = Color.parseColor(AppConfig.COLOR_BG)
        window.navigationBarColor = Color.parseColor(AppConfig.COLOR_BG)

        setContentView(R.layout.activity_main)

        drawerLayout = findViewById(R.id.drawerLayout)
        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        topProgress = findViewById(R.id.topProgress)
        splashOverlay = findViewById(R.id.splashOverlay)
        offlineOverlay = findViewById(R.id.offlineOverlay)
        offlineDetails = findViewById(R.id.offlineDetails)
        topStatusDot = findViewById(R.id.topStatusDot)
        tvTopBrand = findViewById(R.id.tvTopBrand)
        tvTopSub = findViewById(R.id.tvTopSub)
        btnTopSound = findViewById(R.id.btnTopSound)
        drawerActiveUrl = findViewById(R.id.drawerActiveUrl)
        drawerServerList = findViewById(R.id.drawerServerList)
        tvDrawerScanStatus = findViewById(R.id.tvDrawerScanStatus)

        // Apply Branding from AppConfig
        findViewById<TextView>(R.id.splashTitle).text = AppConfig.APP_NAME.uppercase()
        findViewById<TextView>(R.id.splashPowered).text = AppConfig.POWERED_BY.uppercase()
        findViewById<TextView>(R.id.drawerBrandTitle).text = AppConfig.APP_NAME
        findViewById<TextView>(R.id.drawerPoweredBy).text = AppConfig.POWERED_BY
        findViewById<TextView>(R.id.drawerFooter).text = "${AppConfig.APP_NAME} ${AppConfig.APP_VERSION} • ${AppConfig.CREATED_BY}"

        if (!AppConfig.SHOW_TOP_BAR) {
            findViewById<View>(R.id.topAppBar).visibility = View.GONE
        }

        // Top Bar Controls
        findViewById<ImageButton>(R.id.btnOpenDrawer).setOnClickListener {
            haptic(it); sfx.playSpiderSense()
            renderDrawerServers()
            drawerLayout.openDrawer(GravityCompat.START)
        }
        findViewById<View>(R.id.topTitleArea).setOnClickListener {
            haptic(it); sfx.playWebShoot()
            renderDrawerServers()
            drawerLayout.openDrawer(GravityCompat.START)
        }
        btnTopSound.setOnClickListener {
            haptic(it)
            sfx.isEnabled = !sfx.isEnabled
            syncSoundIcon()
            if (sfx.isEnabled) sfx.playSpiderSense()
            Toast.makeText(this, if (sfx.isEnabled) "Spider-Man SFX ON" else "Sound Effects OFF", Toast.LENGTH_SHORT).show()
        }
        findViewById<ImageButton>(R.id.btnTopOfflineTools).setOnClickListener {
            haptic(it)
            showOfflineToolsQuickPicker()
        }
        findViewById<ImageButton>(R.id.btnTopRefresh).setOnClickListener {
            haptic(it); sfx.playWebShoot()
            val cur = activeServer
            if (cur != null) loadServer(cur, resetAutoScan = true)
            else drawerLayout.openDrawer(GravityCompat.START)
        }

        // Drawer Buttons
        findViewById<Button>(R.id.btnDrawerAddServer).setOnClickListener {
            haptic(it); sfx.playWebShoot()
            withPinGuard { showAddEditServerDialog(null) }
        }
        findViewById<Button>(R.id.btnDrawerScanIp).setOnClickListener {
            haptic(it); sfx.playSpiderSense()
            scanWifiAndAddFromDrawer()
        }
        findViewById<TextView>(R.id.btnDrawerPingAll).setOnClickListener {
            haptic(it); sfx.playWebShoot()
            pingAllDrawerServers()
        }
        findViewById<Button>(R.id.btnToolCalc).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showGstCalculator(this, sfx)
        }
        findViewById<Button>(R.id.btnToolNotes).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showOfflineNotes(this, sfx)
        }
        findViewById<Button>(R.id.btnToolDownloads).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showOfflineDownloads(this, sfx)
        }
        findViewById<Button>(R.id.btnToolNetInfo).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showNetworkDiagnostics(this, storage, sfx) { foundUrl ->
                connectToAutoFoundUrl(foundUrl)
            }
        }
        findViewById<Button>(R.id.btnDrawerSettings).setOnClickListener {
            haptic(it); sfx.playWebShoot()
            drawerLayout.closeDrawers()
            withPinGuard { showAppSettingsDialog() }
        }
        findViewById<Button>(R.id.btnDrawerAbout).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showAboutDialog(this, sfx)
        }

        // Offline Screen Buttons
        findViewById<Button>(R.id.btnRetry).setOnClickListener {
            haptic(it); sfx.playWebShoot()
            activeServer?.let { s -> loadServer(s, resetAutoScan = true) }
        }
        findViewById<Button>(R.id.btnAutoScanIp).setOnClickListener {
            haptic(it); sfx.playSpiderSense()
            runAutoFindAndConnect(manualTrigger = true)
        }
        findViewById<Button>(R.id.btnOfflineToolsOpen).setOnClickListener {
            haptic(it); showOfflineToolsQuickPicker()
        }
        findViewById<Button>(R.id.btnOfflineOpenMenu).setOnClickListener {
            haptic(it); sfx.playSpiderSense()
            renderDrawerServers()
            drawerLayout.openDrawer(GravityCompat.START)
        }

        swipeRefresh.isEnabled = storage.pullToRefresh
        swipeRefresh.setColorSchemeColors(
            Color.parseColor(AppConfig.COLOR_PRIMARY),
            Color.parseColor(AppConfig.COLOR_ACCENT)
        )
        swipeRefresh.setOnRefreshListener {
            sfx.playWebShoot()
            webView.reload()
        }

        syncSoundIcon()
        setupWebView()
        setupBackNavigation()
        registerWifiAutoReconnect()
        requestEssentialPermissions()

        if (AppConfig.BIOMETRIC_APP_LOCK) {
            showBiometricLock { startAppWithSplash() }
        } else {
            startAppWithSplash()
        }
    }

    private fun startAppWithSplash() {
        activeServer = storage.getDefaultServer()
        renderDrawerServers()
        if (activeServer != null) {
            loadServer(activeServer!!, resetAutoScan = true)
        } else {
            showOfflineScreen("Koi server saved nahi hai. Side Menu se '+ Add Server' ya 'Scan Wi-Fi IP' karein.")
        }

        if (AppConfig.SPLASH_ENABLED) {
            runSplashSpiderAnimation()
            sfx.playSpiderSense()
            Handler(Looper.getMainLooper()).postDelayed({
                splashOverlay.animate().alpha(0f).setDuration(360).withEndAction {
                    splashOverlay.visibility = View.GONE
                }.start()
            }, AppConfig.SPLASH_DURATION_MS)
        } else {
            splashOverlay.visibility = View.GONE
        }
    }

    private fun runSplashSpiderAnimation() {
        val logo = findViewById<ImageView>(R.id.splashLogo)
        val r1 = findViewById<View>(R.id.splashRing1)
        val r2 = findViewById<View>(R.id.splashRing2)
        val title = findViewById<TextView>(R.id.splashTitle)
        val sub = findViewById<TextView>(R.id.splashPowered)

        logo.scaleX = 0.35f; logo.scaleY = 0.35f; logo.alpha = 0f
        logo.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(680).setInterpolator(OvershootInterpolator(1.3f)).start()

        title.translationY = 30f; title.alpha = 0f
        title.animate().translationY(0f).alpha(1f).setStartDelay(220).setDuration(500).start()

        sub.translationY = 24f; sub.alpha = 0f
        sub.animate().translationY(0f).alpha(1f).setStartDelay(380).setDuration(500).start()

        r1.scaleX = 0.6f; r1.scaleY = 0.6f; r1.alpha = 0.9f
        r1.animate().scaleX(2.6f).scaleY(2.6f).alpha(0f).setDuration(1250).start()

        r2.scaleX = 0.6f; r2.scaleY = 0.6f; r2.alpha = 0.85f
        r2.animate().scaleX(3.0f).scaleY(3.0f).alpha(0f).setStartDelay(260).setDuration(1300).start()
    }

    private fun syncSoundIcon() {
        btnTopSound.setImageResource(if (sfx.isEnabled) R.drawable.ic_sound_on else R.drawable.ic_sound_off)
    }

    private fun setTopStatus(online: Boolean?, serverName: String, url: String) {
        tvTopBrand.text = serverName.ifEmpty { AppConfig.APP_NAME }
        tvTopSub.text = "${AppConfig.POWERED_BY} • ${url.replace("http://", "")}"
        drawerActiveUrl.text = if (url.isNotEmpty()) "$serverName ($url)" else "No server selected"
        val bg = topStatusDot.background
        val color = when (online) {
            true -> Color.parseColor("#22C55E")
            false -> Color.parseColor("#EF4444")
            null -> Color.parseColor("#FACC15")
        }
        if (bg is GradientDrawable) bg.setColor(color) else topStatusDot.setBackgroundColor(color)
    }

    private fun showBiometricLock(onUnlocked: () -> Unit) {
        val executor = ContextCompat.getMainExecutor(this)
        val prompt = BiometricPrompt(this, executor, object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onUnlocked() }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                Toast.makeText(this@MainActivity, "Unlock required: $errString", Toast.LENGTH_SHORT).show()
                finish()
            }
        })
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(AppConfig.APP_NAME)
            .setSubtitle("Verify Fingerprint / Lock to continue")
            .setAllowedAuthenticators(
                BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL
            )
            .build()
        prompt.authenticate(info)
    }

    private fun requestEssentialPermissions() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
            permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA))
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
                if (offlineOverlay.visibility != View.VISIBLE) {
                    activeServer?.let { setTopStatus(true, it.name, it.url) }
                }
                injectNativePdfBridge()
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    swipeRefresh.isRefreshing = false
                    topProgress.visibility = View.GONE
                    activeServer?.let { setTopStatus(false, it.name, it.url) }

                    // AUTO-FIND SAME WI-FI IP IF ENABLED!
                    if (storage.autoFindIpOnFail && !autoScanAttemptedForCurrentFail) {
                        autoScanAttemptedForCurrentFail = true
                        showOfflineScreen("Saved IP reachable nahi hai...\nSame Wi-Fi par automatically naya IP scan ho raha hai (Port ${storage.autoScanPort})...")
                        runAutoFindAndConnect(manualTrigger = false)
                    } else {
                        sfx.playError()
                        showOfflineScreen("Server reachable nahi hai:\n${activeServer?.url ?: ""}\n\nPC par SJ Server.bat chalu hai ya Wi-Fi connected hai, check karein.")
                    }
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
                val chooser = Intent.createChooser(contentIntent, "Select Photo or File")
                if (cameraIntent != null) chooser.putExtra(Intent.EXTRA_INITIAL_INTENTS, arrayOf(cameraIntent))
                cameraAndFileLauncher.launch(chooser)
                return true
            }
        }

        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            if (url.startsWith("blob:")) return@setDownloadListener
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
                sfx.playConnected()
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

                    sfx.playConnected()
                    val uri = FileProvider.getUriForFile(this@MainActivity, "$packageName.fileprovider", outFile)
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = mimeType.ifEmpty { "application/pdf" }
                        putExtra(Intent.EXTRA_STREAM, uri)
                        putExtra(Intent.EXTRA_SUBJECT, safeName)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    startActivity(Intent.createChooser(shareIntent, "Share $safeName via"))
                } catch (e: Exception) {
                    sfx.playError()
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
        } catch (_: Exception) { null }
    }

    private fun loadServer(server: ServerEntry, resetAutoScan: Boolean) {
        if (resetAutoScan) autoScanAttemptedForCurrentFail = false
        activeServer = server
        offlineOverlay.visibility = View.GONE
        setTopStatus(null, server.name, server.url)
        webView.loadUrl(server.url)
    }

    private fun showOfflineScreen(msg: String) {
        offlineDetails.text = msg
        offlineOverlay.visibility = View.VISIBLE
    }

    // -------------------------------------------------------------------------
    // AUTO-SCAN SAME WI-FI IP & AUTO-CONNECT
    // -------------------------------------------------------------------------
    private fun runAutoFindAndConnect(manualTrigger: Boolean) {
        val port = activeServer?.let { ServerStorage.extractPort(it.url, storage.autoScanPort) } ?: storage.autoScanPort
        if (manualTrigger) {
            Toast.makeText(this, "Scanning Wi-Fi for SJ Server (Port $port)...", Toast.LENGTH_SHORT).show()
        }
        LanScanner.scanSubnetForPort(this, port) { found ->
            runOnUiThread {
                if (found.isNotEmpty()) {
                    connectToAutoFoundUrl(found.first())
                } else {
                    sfx.playError()
                    showOfflineScreen("Same Wi-Fi par Port $port ka koi active SJ Server nahi mila.\n\nPC par SJ Server.bat chalu karein ya Side Menu se manual IP add karein.")
                }
            }
        }
    }

    private fun connectToAutoFoundUrl(foundUrl: String) {
        val cur = activeServer
        val updated = if (cur != null) {
            // Update active server's IP seamlessly so future opens connect directly!
            storage.addOrUpdate(cur.name, foundUrl, cur.id)
        } else {
            val existing = storage.getAll().firstOrNull { it.url == foundUrl }
            existing ?: storage.addOrUpdate("Main Server", foundUrl)
        }
        storage.setDefaultServerId(updated.id)
        sfx.playConnected()
        Toast.makeText(this, "Auto-Connected: $foundUrl", Toast.LENGTH_LONG).show()
        renderDrawerServers()
        loadServer(updated, resetAutoScan = false)
    }

    // -------------------------------------------------------------------------
    // SIDE MENU SERVER LIST (ADD / EDIT / DELETE ANY SERVER INCLUDING DEFAULT)
    // -------------------------------------------------------------------------
    private var cachedDrawerItems: MutableList<ServerEntry> = mutableListOf()

    private fun renderDrawerServers() {
        cachedDrawerItems = storage.getAll()
        val defId = storage.getDefaultServerId()
        drawerServerList.removeAllViews()

        if (cachedDrawerItems.isEmpty()) {
            drawerServerList.addView(TextView(this).apply {
                text = "Koi server saved nahi hai. Upar '+ Add Server' ya 'Scan Wi-Fi IP' dabao."
                setTextColor(Color.parseColor("#94A3B8"))
                textSize = 12f
                setPadding(6, 10, 6, 10)
            })
            return
        }

        val inflater = LayoutInflater.from(this)
        for (srv in cachedDrawerItems) {
            val card = inflater.inflate(R.layout.item_server, drawerServerList, false)
            val dot = card.findViewById<View>(R.id.statusDot)
            val tvName = card.findViewById<TextView>(R.id.tvSrvName)
            val tvDef = card.findViewById<TextView>(R.id.tvDefaultBadge)
            val tvUrl = card.findViewById<TextView>(R.id.tvSrvUrl)
            val tvPing = card.findViewById<TextView>(R.id.tvPingStatus)
            val btnOpen = card.findViewById<Button>(R.id.btnConnect)
            val btnDef = card.findViewById<Button>(R.id.btnSetDefault)
            val btnEdit = card.findViewById<Button>(R.id.btnEditSrv)
            val btnDel = card.findViewById<Button>(R.id.btnDelSrv)

            tvName.text = srv.name
            tvUrl.text = srv.url
            tvPing.text = srv.pingStatus
            val isDef = (srv.id == defId)
            tvDef.visibility = if (isDef) View.VISIBLE else View.GONE
            btnDef.alpha = if (isDef) 0.45f else 1f
            btnDef.isEnabled = !isDef

            val dotColor = when (srv.isOnline) {
                true -> Color.parseColor("#22C55E")
                false -> Color.parseColor("#EF4444")
                null -> Color.parseColor("#94A3B8")
            }
            val bg = dot.background
            if (bg is GradientDrawable) bg.setColor(dotColor) else dot.setBackgroundColor(dotColor)

            btnOpen.setOnClickListener {
                haptic(it); sfx.playWebShoot()
                drawerLayout.closeDrawers()
                loadServer(srv, resetAutoScan = true)
            }
            btnDef.setOnClickListener {
                haptic(it); sfx.playConnected()
                withPinGuard {
                    storage.setDefaultServerId(srv.id)
                    renderDrawerServers()
                    Toast.makeText(this, "${srv.name} Default set ho gaya!", Toast.LENGTH_SHORT).show()
                }
            }
            btnEdit.setOnClickListener {
                haptic(it); sfx.playWebShoot()
                withPinGuard { showAddEditServerDialog(srv) }
            }
            btnDel.setOnClickListener {
                haptic(it); sfx.playWebZip()
                withPinGuard {
                    AlertDialog.Builder(this)
                        .setTitle("Delete Server?")
                        .setMessage("'${srv.name}' (${srv.url}) ko delete karein?")
                        .setPositiveButton("Delete") { _, _ ->
                            storage.delete(srv.id)
                            if (activeServer?.id == srv.id) {
                                activeServer = storage.getDefaultServer()
                                if (activeServer != null) loadServer(activeServer!!, resetAutoScan = true)
                                else {
                                    setTopStatus(false, AppConfig.APP_NAME, "")
                                    showOfflineScreen("Server delete ho gaya. Naya server add karein ya Wi-Fi scan karein.")
                                }
                            }
                            renderDrawerServers()
                            Toast.makeText(this, "Deleted ${srv.name}", Toast.LENGTH_SHORT).show()
                        }
                        .setNegativeButton("Cancel", null)
                        .show()
                }
            }
            drawerServerList.addView(card)
        }
    }

    private fun pingAllDrawerServers() {
        val list = cachedDrawerItems
        if (list.isEmpty()) return
        list.forEach { it.isOnline = null; it.pingStatus = "Pinging..." }
        renderDrawerServers()
        Thread {
            for (srv in list) {
                val (ok, ms) = LanScanner.pingUrl(srv.url)
                srv.isOnline = ok
                srv.pingStatus = if (ok) "Online (${ms}ms)" else "Offline"
            }
            runOnUiThread {
                // Re-bind cards with updated ping statuses
                for (i in 0 until drawerServerList.childCount) {
                    if (i >= list.size) break
                    val card = drawerServerList.getChildAt(i)
                    val srv = list[i]
                    card.findViewById<TextView>(R.id.tvPingStatus).text = srv.pingStatus
                    val dot = card.findViewById<View>(R.id.statusDot)
                    val c = if (srv.isOnline == true) Color.parseColor("#22C55E") else Color.parseColor("#EF4444")
                    val bg = dot.background
                    if (bg is GradientDrawable) bg.setColor(c) else dot.setBackgroundColor(c)
                }
            }
        }.start()
    }

    private fun scanWifiAndAddFromDrawer() {
        val port = storage.autoScanPort
        tvDrawerScanStatus.visibility = View.VISIBLE
        tvDrawerScanStatus.text = "Scanning Wi-Fi for Port $port..."
        LanScanner.scanSubnetForPort(this, port) { found ->
            runOnUiThread {
                if (found.isEmpty()) {
                    sfx.playError()
                    tvDrawerScanStatus.text = "Port $port par koi PC nahi mila."
                } else {
                    sfx.playConnected()
                    val existingUrls = storage.getAll().map { it.url }.toSet()
                    for (u in found) {
                        if (!existingUrls.contains(u)) storage.addOrUpdate("Auto Server", u)
                    }
                    tvDrawerScanStatus.text = "Found: ${found.joinToString(", ")}"
                    renderDrawerServers()
                    pingAllDrawerServers()
                }
            }
        }
    }

    private fun showAddEditServerDialog(existing: ServerEntry?) {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(44, 24, 44, 10)
        }
        val etName = EditText(this).apply {
            hint = "Server Name (e.g. Main PC, Laptop)"
            setText(existing?.name ?: "")
        }
        val etUrl = EditText(this).apply {
            hint = "http://192.168.1.6:${storage.autoScanPort}"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.url ?: "http://192.168.1.6:${storage.autoScanPort}")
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
                    sfx.playConnected()
                    val saved = storage.addOrUpdate(name, url, existing?.id)
                    renderDrawerServers()
                    if (existing != null && activeServer?.id == existing.id) {
                        loadServer(saved, resetAutoScan = true)
                    } else if (activeServer == null) {
                        loadServer(saved, resetAutoScan = true)
                    }
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // -------------------------------------------------------------------------
    // APP SETTINGS DIALOG (SOUND, AUTO-IP, PORT, PIN LOCK, SCREEN ON, CACHE)
    // -------------------------------------------------------------------------
    private fun showAppSettingsDialog() {
        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 20)
            setBackgroundColor(Color.parseColor("#0D1528"))
        }

        fun addSwitch(label: String, initial: Boolean, onToggle: (Boolean) -> Unit) {
            val sw = Switch(this).apply {
                text = label
                isChecked = initial
                setTextColor(Color.WHITE)
                textSize = 13.5f
                setPadding(0, 14, 0, 14)
                setOnCheckedChangeListener { _, checked ->
                    onToggle(checked)
                }
            }
            box.addView(sw)
        }

        addSwitch("Auto-Scan & Connect IP on Same Wi-Fi", storage.autoFindIpOnFail) {
            storage.autoFindIpOnFail = it
        }
        addSwitch("Spider-Man Sound Effects (SFX)", sfx.isEnabled) {
            sfx.isEnabled = it
            syncSoundIcon()
            if (it) sfx.playSpiderSense()
        }
        addSwitch("Keep Screen Always On", storage.keepScreenOn) {
            storage.keepScreenOn = it
            if (it) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        addSwitch("Pull-to-Refresh Swipe", storage.pullToRefresh) {
            storage.pullToRefresh = it
            swipeRefresh.isEnabled = it
        }
        addSwitch("Settings PIN Lock", storage.settingsPinEnabled) {
            storage.settingsPinEnabled = it
        }

        val etPort = EditText(this).apply {
            hint = "Auto-Scan Port (e.g. 7620)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(storage.autoScanPort.toString())
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }
        val etPin = EditText(this).apply {
            hint = "Settings PIN (e.g. 7620)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(storage.settingsPin)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
        }

        val btnClearCache = Button(this).apply {
            text = "Clear App Web Cache"
            setTextColor(Color.parseColor("#FCA5A5"))
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 110
            ).apply { topMargin = 18 }
            setOnClickListener {
                sfx.playWebZip()
                webView.clearCache(true)
                Toast.makeText(this@MainActivity, "Cache Cleared!", Toast.LENGTH_SHORT).show()
            }
        }

        box.addView(TextView(this).apply {
            text = "Auto-Scan Port:"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 11.5f
            setPadding(0, 16, 0, 2)
        })
        box.addView(etPort)
        box.addView(TextView(this).apply {
            text = "Settings PIN:"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 11.5f
            setPadding(0, 10, 0, 2)
        })
        box.addView(etPin)
        box.addView(btnClearCache)
        scroll.addView(box)

        AlertDialog.Builder(this)
            .setTitle("SJ's Server Settings")
            .setView(scroll)
            .setPositiveButton("Save") { _, _ ->
                etPort.text.toString().toIntOrNull()?.let { if (it in 1..65535) storage.autoScanPort = it }
                val np = etPin.text.toString().trim()
                if (np.isNotEmpty()) storage.settingsPin = np
                sfx.playConnected()
                Toast.makeText(this, "Settings Saved!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showOfflineToolsQuickPicker() {
        sfx.playWebShoot()
        val opts = arrayOf(
            "GST & Bill Discount Calculator",
            "Offline Quick Notes & Checklist",
            "Offline Saved PDFs & Downloads",
            "Wi-Fi IP & Port Diagnostics"
        )
        AlertDialog.Builder(this)
            .setTitle("Offline Tools (No Server Needed)")
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> OfflineTools.showGstCalculator(this, sfx)
                    1 -> OfflineTools.showOfflineNotes(this, sfx)
                    2 -> OfflineTools.showOfflineDownloads(this, sfx)
                    3 -> OfflineTools.showNetworkDiagnostics(this, storage, sfx) { connectToAutoFoundUrl(it) }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun withPinGuard(onAllowed: () -> Unit) {
        if (!storage.settingsPinEnabled) {
            onAllowed()
            return
        }
        val input = EditText(this).apply {
            hint = "Enter PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setPadding(44, 26, 44, 26)
        }
        AlertDialog.Builder(this)
            .setTitle("PIN Required")
            .setMessage("Enter Settings PIN to modify servers/settings:")
            .setView(input)
            .setPositiveButton("Unlock") { _, _ ->
                if (input.text.toString().trim() == storage.settingsPin) {
                    sfx.playConnected()
                    onAllowed()
                } else {
                    sfx.playError()
                    Toast.makeText(this, "Wrong PIN!", Toast.LENGTH_SHORT).show()
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (drawerLayout.isDrawerOpen(GravityCompat.START)) {
                    sfx.playWebZip()
                    drawerLayout.closeDrawers()
                } else if (webView.canGoBack()) {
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
                            activeServer?.let { loadServer(it, resetAutoScan = true) }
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

    private fun haptic(v: View) {
        if (AppConfig.HAPTIC_FEEDBACK_ENABLED) {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }
}
