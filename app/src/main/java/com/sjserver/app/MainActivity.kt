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
import android.graphics.Typeface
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
import androidx.appcompat.widget.AppCompatButton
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
import java.util.concurrent.atomic.AtomicBoolean

class MainActivity : AppCompatActivity() {

    private lateinit var drawerLayout: DrawerLayout
    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var topProgress: ProgressBar
    private lateinit var splashOverlay: FrameLayout
    private lateinit var splashPopupCard: LinearLayout
    private lateinit var offlineOverlay: FrameLayout
    private lateinit var offlineDetails: TextView
    private lateinit var tvNetBanner: TextView
    private lateinit var topStatusDot: View
    private lateinit var tvTopBrand: TextView
    private lateinit var tvTopSub: TextView
    private lateinit var btnTopSound: ImageButton
    private lateinit var drawerActiveUrl: TextView
    private lateinit var drawerServerList: LinearLayout
    private lateinit var drawerHeaderBox: LinearLayout
    private lateinit var sideDrawer: LinearLayout
    private lateinit var topAccentLine: View
    private lateinit var splashWebAnim: SpiderWebView
    private lateinit var offlineWebAnim: SpiderWebView

    private lateinit var storage: ServerStorage
    private lateinit var sfx: SpideySoundEngine
    private lateinit var theme: ThemeManager
    private var activeServer: ServerEntry? = null

    private var lastLoadedUrl: String? = null
    private var pageEverLoadedOk = false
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
        theme = ThemeManager(this)

        if (storage.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (AppConfig.BLOCK_SCREENSHOTS) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }

        setContentView(R.layout.activity_main)

        drawerLayout = findViewById(R.id.drawerLayout)
        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        topProgress = findViewById(R.id.topProgress)
        splashOverlay = findViewById(R.id.splashOverlay)
        splashPopupCard = findViewById(R.id.splashPopupCard)
        offlineOverlay = findViewById(R.id.offlineOverlay)
        offlineDetails = findViewById(R.id.offlineDetails)
        tvNetBanner = findViewById(R.id.tvNetBanner)
        topStatusDot = findViewById(R.id.topStatusDot)
        tvTopBrand = findViewById(R.id.tvTopBrand)
        tvTopSub = findViewById(R.id.tvTopSub)
        btnTopSound = findViewById(R.id.btnTopSound)
        drawerActiveUrl = findViewById(R.id.drawerActiveUrl)
        drawerServerList = findViewById(R.id.drawerServerList)
        drawerHeaderBox = findViewById(R.id.drawerHeaderBox)
        sideDrawer = findViewById(R.id.sideDrawer)
        topAccentLine = findViewById(R.id.topAccentLine)
        splashWebAnim = findViewById(R.id.splashWebAnim)
        offlineWebAnim = findViewById(R.id.offlineWebAnim)

        findViewById<TextView>(R.id.splashTitle).text = AppConfig.APP_NAME.uppercase()
        findViewById<TextView>(R.id.splashPowered).text = AppConfig.POWERED_BY.uppercase()
        findViewById<TextView>(R.id.drawerBrandTitle).text = AppConfig.APP_NAME
        findViewById<TextView>(R.id.drawerPoweredBy).text = AppConfig.POWERED_BY
        findViewById<TextView>(R.id.drawerFooter).text = "${AppConfig.APP_NAME} ${AppConfig.APP_VERSION} • ${AppConfig.CREATED_BY}"

        // Top Bar Controls
        findViewById<ImageButton>(R.id.btnOpenDrawer).setOnClickListener {
            spideyClickFx(it); sfx.playSpiderSense()
            renderDrawerServers()
            drawerLayout.openDrawer(GravityCompat.START)
        }
        findViewById<View>(R.id.topTitleArea).setOnClickListener {
            spideyClickFx(it); sfx.playWebShoot()
            renderDrawerServers()
            drawerLayout.openDrawer(GravityCompat.START)
        }
        btnTopSound.setOnClickListener {
            spideyClickFx(it)
            sfx.isEnabled = !sfx.isEnabled
            syncSoundIcon()
            if (sfx.isEnabled) sfx.playSpiderSense()
            Toast.makeText(this, if (sfx.isEnabled) "Spider-Man SFX ON" else "Sound Effects OFF", Toast.LENGTH_SHORT).show()
        }
        findViewById<ImageButton>(R.id.btnTopOfflineTools).setOnClickListener {
            spideyClickFx(it)
            showOfflineToolsQuickPicker()
        }
        findViewById<ImageButton>(R.id.btnTopRefresh).setOnClickListener {
            spideyClickFx(it); sfx.playWebShoot()
            if (pageEverLoadedOk && !lastLoadedUrl.isNullOrEmpty() && offlineOverlay.visibility != View.VISIBLE) {
                webView.reload()
            } else {
                activeServer?.let { s -> loadServer(s, resetAutoScan = true) }
                    ?: drawerLayout.openDrawer(GravityCompat.START)
            }
        }

        // Drawer Controls
        findViewById<AppCompatButton>(R.id.btnDrawerDiscoverAll).setOnClickListener {
            spideyClickFx(it); drawerLayout.closeDrawers()
            showNetworkAndPortScannerDialog()
        }
        findViewById<AppCompatButton>(R.id.btnDrawerRemotePc).setOnClickListener {
            spideyClickFx(it); drawerLayout.closeDrawers()
            openRemotePcLauncher()
        }
        findViewById<TextView>(R.id.btnDrawerAddServer).setOnClickListener {
            spideyClickFx(it); sfx.playWebShoot()
            withPinGuard { showAddEditServerDialog(null) }
        }
        findViewById<TextView>(R.id.btnDrawerPingAll).setOnClickListener {
            spideyClickFx(it); sfx.playWebShoot()
            pingAllDrawerServers()
        }
        findViewById<AppCompatButton>(R.id.btnToolCollection).setOnClickListener {
            spideyClickFx(it); drawerLayout.closeDrawers()
            CollectionManager.showCollectionDialog(this, sfx, theme, null)
        }
        findViewById<AppCompatButton>(R.id.btnToolCalc).setOnClickListener {
            spideyClickFx(it); drawerLayout.closeDrawers()
            OfflineTools.showGstCalculator(this, sfx, theme)
        }
        findViewById<AppCompatButton>(R.id.btnToolNotes).setOnClickListener {
            spideyClickFx(it); drawerLayout.closeDrawers()
            OfflineTools.showOfflineNotes(this, sfx, theme)
        }
        findViewById<AppCompatButton>(R.id.btnToolDownloads).setOnClickListener {
            spideyClickFx(it); drawerLayout.closeDrawers()
            OfflineTools.showOfflineDownloads(this, sfx)
        }
        findViewById<AppCompatButton>(R.id.btnDrawerTheme).setOnClickListener {
            spideyClickFx(it); drawerLayout.closeDrawers()
            showThemeCustomizerDialog()
        }
        findViewById<AppCompatButton>(R.id.btnDrawerSettings).setOnClickListener {
            spideyClickFx(it); sfx.playWebShoot()
            drawerLayout.closeDrawers()
            withPinGuard { showAppSettingsDialog() }
        }
        findViewById<AppCompatButton>(R.id.btnDrawerAbout).setOnClickListener {
            spideyClickFx(it); drawerLayout.closeDrawers()
            OfflineTools.showAboutDialog(this, sfx, theme)
        }

        // Offline Screen Controls
        findViewById<AppCompatButton>(R.id.btnOfflineRemoteStart).setOnClickListener {
            spideyClickFx(it); openRemotePcLauncher()
        }
        findViewById<AppCompatButton>(R.id.btnRetry).setOnClickListener {
            spideyClickFx(it); sfx.playWebShoot()
            val targetUrl = lastLoadedUrl
            if (!targetUrl.isNullOrEmpty() && pageEverLoadedOk) {
                offlineOverlay.visibility = View.GONE
                webView.loadUrl(targetUrl)
            } else {
                activeServer?.let { s -> loadServer(s, resetAutoScan = true) }
            }
        }
        findViewById<AppCompatButton>(R.id.btnAutoScanIp).setOnClickListener {
            spideyClickFx(it); showNetworkAndPortScannerDialog()
        }
        findViewById<AppCompatButton>(R.id.btnOfflineCollection).setOnClickListener {
            spideyClickFx(it); CollectionManager.showCollectionDialog(this, sfx, theme, null)
        }
        findViewById<AppCompatButton>(R.id.btnOfflineToolsOpen).setOnClickListener {
            spideyClickFx(it); showOfflineToolsQuickPicker()
        }
        findViewById<AppCompatButton>(R.id.btnOfflineOpenMenu).setOnClickListener {
            spideyClickFx(it); sfx.playSpiderSense()
            renderDrawerServers()
            drawerLayout.openDrawer(GravityCompat.START)
        }

        swipeRefresh.isEnabled = storage.pullToRefresh
        swipeRefresh.setOnRefreshListener {
            sfx.playWebShoot()
            webView.reload()
        }

        applyCurrentTheme()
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

    private fun applyCurrentTheme() {
        val bg = theme.bgColor()
        val pri = theme.primaryColor()
        val acc = theme.accentColor()
        val d = resources.displayMetrics.density

        window.statusBarColor = bg
        window.navigationBarColor = bg
        drawerLayout.setBackgroundColor(bg)
        sideDrawer.setBackgroundColor(bg)
        offlineOverlay.setBackgroundColor(bg)
        drawerHeaderBox.background = theme.makeHeaderDrawable()
        topAccentLine.background = theme.makePrimaryButtonDrawable(0f, d)
        tvTopSub.setTextColor(acc)
        findViewById<TextView>(R.id.drawerPoweredBy).setTextColor(acc)
        findViewById<TextView>(R.id.splashPowered).setTextColor(acc)
        swipeRefresh.setColorSchemeColors(pri, acc)
        splashWebAnim.setThemeColors(pri, acc)
        offlineWebAnim.setThemeColors(pri, acc)

        // Update primary buttons with active theme gradient
        val priBtnIds = intArrayOf(
            R.id.btnDrawerDiscoverAll, R.id.btnDrawerRemotePc,
            R.id.btnOfflineRemoteStart, R.id.btnRetry
        )
        for (id in priBtnIds) {
            findViewById<View>(id)?.background = theme.makePrimaryButtonDrawable(13f, d)
        }
        renderDrawerServers()
    }

    private fun startAppWithSplash() {
        activeServer = storage.getDefaultServer()
        renderDrawerServers()
        if (activeServer != null) {
            loadServer(activeServer!!, resetAutoScan = true)
        } else {
            showOfflineScreen("Koi server saved nahi hai. Side Menu se '+ ADD' ya 'Scan All Wi-Fi Servers' karein.")
        }

        // Speak "SJ App Powered By Junaid" on app open!
        sfx.speakGreeting(AppConfig.VOICE_GREETING)

        if (AppConfig.SPLASH_ENABLED) {
            runPopupSplashAnimation()
            sfx.playSpiderSense()
            Handler(Looper.getMainLooper()).postDelayed({
                sfx.playWebZip()
                splashPopupCard.animate().scaleX(1.12f).scaleY(1.12f).alpha(0f).setDuration(280).start()
                splashOverlay.animate().alpha(0f).setDuration(320).withEndAction {
                    splashOverlay.visibility = View.GONE
                }.start()
            }, AppConfig.SPLASH_DURATION_MS)
        } else {
            splashOverlay.visibility = View.GONE
        }
    }

    private fun runPopupSplashAnimation() {
        val r1 = findViewById<View>(R.id.splashRing1)
        val r2 = findViewById<View>(R.id.splashRing2)

        splashPopupCard.scaleX = 0.28f; splashPopupCard.scaleY = 0.28f; splashPopupCard.alpha = 0f
        splashPopupCard.animate().scaleX(1f).scaleY(1f).alpha(1f)
            .setDuration(620).setInterpolator(OvershootInterpolator(1.25f)).start()

        r1.scaleX = 0.55f; r1.scaleY = 0.55f; r1.alpha = 0.95f
        r1.animate().scaleX(2.8f).scaleY(2.8f).alpha(0f).setDuration(1400).start()

        r2.scaleX = 0.55f; r2.scaleY = 0.55f; r2.alpha = 0.85f
        r2.animate().scaleX(3.2f).scaleY(3.2f).alpha(0f).setStartDelay(260).setDuration(1450).start()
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
            override fun onPageStarted(view: WebView?, url: String?, favicon: android.graphics.Bitmap?) {
                if (!url.isNullOrEmpty() && !url.startsWith("about:")) {
                    lastLoadedUrl = url
                }
            }

            override fun doUpdateVisitedHistory(view: WebView?, url: String?, isReload: Boolean) {
                if (!url.isNullOrEmpty() && !url.startsWith("about:")) {
                    lastLoadedUrl = url
                }
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                swipeRefresh.isRefreshing = false
                topProgress.visibility = View.GONE
                if (offlineOverlay.visibility != View.VISIBLE) {
                    pageEverLoadedOk = true
                    tvNetBanner.visibility = View.GONE
                    activeServer?.let { setTopStatus(true, it.name, it.url) }
                }
                injectNativePdfBridge()
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    swipeRefresh.isRefreshing = false
                    topProgress.visibility = View.GONE
                    activeServer?.let { setTopStatus(false, it.name, it.url) }

                    // If user was already working on a page and internet just dropped briefly,
                    // keep their exact lastLoadedUrl ready to resume!
                    if (storage.autoFindIpOnFail && !autoScanAttemptedForCurrentFail) {
                        autoScanAttemptedForCurrentFail = true
                        showOfflineScreen("Saved IP reachable nahi hai...\nSame Wi-Fi par automatically naya IP scan ho raha hai (Port ${storage.autoScanPort})...")
                        runAutoFindAndConnect()
                    } else {
                        sfx.playError()
                        showOfflineScreen("Server reachable nahi hai (${activeServer?.url ?: ""}).\n\nPC par server band ho toh 'Remote Start PC Script' dabakar mobile se hi chalu kar sakte ho!")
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
        pageEverLoadedOk = false
        lastLoadedUrl = server.url
        offlineOverlay.visibility = View.GONE
        tvNetBanner.visibility = View.GONE
        setTopStatus(null, server.name, server.url)
        webView.loadUrl(server.url)
    }

    private fun showOfflineScreen(msg: String) {
        offlineDetails.text = msg
        offlineOverlay.visibility = View.VISIBLE
    }

    // -------------------------------------------------------------------------
    // SMART WIFI RECONNECT — RESUMES EXACT PAGE WITHOUT RESETTING TO HOME!
    // -------------------------------------------------------------------------
    private fun registerWifiAutoReconnect() {
        if (!AppConfig.AUTO_RECONNECT_ON_WIFI) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onLost(network: Network) {
                    runOnUiThread {
                        if (pageEverLoadedOk && offlineOverlay.visibility != View.VISIBLE) {
                            // Do NOT wipe WebView! Just show sleek reconnect banner.
                            tvNetBanner.text = "Network disconnected — jahan kaam kar rahe the wahi save hai..."
                            tvNetBanner.setBackgroundColor(Color.parseColor("#B45309"))
                            tvNetBanner.visibility = View.VISIBLE
                            activeServer?.let { setTopStatus(false, it.name, it.url) }
                        }
                    }
                }

                override fun onAvailable(network: Network) {
                    runOnUiThread {
                        if (offlineOverlay.visibility == View.VISIBLE) {
                            val resumeUrl = lastLoadedUrl
                            if (pageEverLoadedOk && !resumeUrl.isNullOrEmpty()) {
                                offlineOverlay.visibility = View.GONE
                                webView.loadUrl(resumeUrl)
                            } else {
                                activeServer?.let { loadServer(it, resetAutoScan = true) }
                            }
                        } else if (tvNetBanner.visibility == View.VISIBLE) {
                            tvNetBanner.text = "Connected! Continuing where you left off..."
                            tvNetBanner.setBackgroundColor(Color.parseColor("#16A34A"))
                            activeServer?.let { setTopStatus(true, it.name, it.url) }
                            sfx.playConnected()
                            Handler(Looper.getMainLooper()).postDelayed({
                                tvNetBanner.visibility = View.GONE
                            }, 1800)
                        }
                    }
                }
            }
            cm.registerDefaultNetworkCallback(cb)
            networkCallback = cb
        } catch (_: Exception) { }
    }

    private fun runAutoFindAndConnect() {
        val port = activeServer?.let { ServerStorage.extractPort(it.url, storage.autoScanPort) } ?: storage.autoScanPort
        LanScanner.scanSubnetForPort(this, port) { found ->
            runOnUiThread {
                if (found.isNotEmpty()) {
                    connectToDiscoveredUrl(found.first(), updateActive = true)
                } else {
                    sfx.playError()
                    showOfflineScreen("Same Wi-Fi par Port $port ka koi active server nahi mila.\n\nAgar PC par server band hai toh 'Remote Start PC Script' use karein ya 'Scan All Wi-Fi Servers & Ports' karein.")
                }
            }
        }
    }

    private fun connectToDiscoveredUrl(foundUrl: String, updateActive: Boolean) {
        val cur = activeServer
        val target = if (updateActive && cur != null) {
            storage.addOrUpdate(cur.name, foundUrl, cur.id)
        } else {
            val existing = storage.getAll().firstOrNull { it.url == foundUrl }
            existing ?: storage.addOrUpdate("Server (${ServerStorage.extractPort(foundUrl, 7620)})", foundUrl)
        }
        storage.setDefaultServerId(target.id)
        sfx.playConnected()
        Toast.makeText(this, "Connected: $foundUrl", Toast.LENGTH_LONG).show()
        renderDrawerServers()
        loadServer(target, resetAutoScan = false)
    }

    // -------------------------------------------------------------------------
    // MULTI-PORT WI-FI DISCOVERY + FULL 1..65535 PORT SCANNER DIALOG
    // -------------------------------------------------------------------------
    private fun showNetworkAndPortScannerDialog() {
        sfx.playSpiderSense()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val cancelFlag = AtomicBoolean(false)

        val scroll = ScrollView(this).apply { setBackgroundColor(theme.bgColor()) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(14), dp(14), dp(16))
        }

        val myIp = LanScanner.getLocalWifiIp(this)
        box.addView(TextView(this).apply {
            text = "Your Wi-Fi IP: $myIp"
            setTextColor(theme.accentColor())
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        })

        val tvScanInfo = TextView(this).apply {
            text = "Option 1: Scan same Wi-Fi for ALL active servers.\nOption 2: Scan ALL ports (1 to 65535) on any PC IP."
            setTextColor(Color.parseColor("#CBD5E1"))
            textSize = 12f
            setPadding(0, 0, 0, dp(8))
        }

        val progBar = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            visibility = View.GONE
        }

        val resultsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

        lateinit var scanDialog: AlertDialog

        fun addFoundItemRow(srv: DiscoveredServer) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setBackgroundResource(R.drawable.bg_server_card)
                setPadding(dp(10), dp(8), dp(10), dp(8))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = dp(6) }
            }
            val info = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            }
            info.addView(TextView(this).apply {
                text = srv.url
                setTextColor(Color.WHITE)
                textSize = 13f
                setTypeface(null, Typeface.BOLD)
            })
            info.addView(TextView(this).apply {
                text = "Port ${srv.port} • Online (${srv.latencyMs}ms)"
                setTextColor(Color.parseColor("#4ADE80"))
                textSize = 11f
            })
            val bOpen = AppCompatButton(this).apply {
                text = "Connect"
                setTextColor(Color.WHITE)
                textSize = 11f
                setTypeface(null, Typeface.BOLD)
                isAllCaps = false
                minHeight = dp(34)
                minWidth = 0
                setPadding(dp(10), dp(4), dp(10), dp(4))
                background = theme.makePrimaryButtonDrawable(10f, d)
                setOnClickListener {
                    cancelFlag.set(true)
                    scanDialog.dismiss()
                    connectToDiscoveredUrl(srv.url, updateActive = false)
                }
            }
            val bAdd = AppCompatButton(this).apply {
                text = "+ Save"
                setTextColor(Color.parseColor("#FACC15"))
                textSize = 11f
                isAllCaps = false
                minHeight = dp(34)
                minWidth = 0
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setBackgroundResource(R.drawable.bg_btn_outline)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.WRAP_CONTENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { marginStart = dp(5) }
                setOnClickListener {
                    sfx.playConnected()
                    storage.addOrUpdate("Server :${srv.port}", srv.url)
                    renderDrawerServers()
                    Toast.makeText(this@MainActivity, "Saved ${srv.url}", Toast.LENGTH_SHORT).show()
                }
            }
            row.addView(info); row.addView(bOpen); row.addView(bAdd)
            resultsBox.addView(row)
        }

        // Button 1: Fast Multi-Port Wi-Fi Discovery across all IPs
        val btnScanWifiAll = AppCompatButton(this).apply {
            text = "Scan Same Wi-Fi (All Active Servers)"
            setTextColor(Color.WHITE)
            textSize = 13f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(44)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            background = theme.makePrimaryButtonDrawable(12f, d)
            setOnClickListener {
                spideyClickFx(it); sfx.playWebShoot()
                cancelFlag.set(false)
                resultsBox.removeAllViews()
                progBar.visibility = View.VISIBLE
                progBar.progress = 0
                val ports = (AppConfig.COMMON_DISCOVERY_PORTS.toSet() + storage.autoScanPort).toIntArray()
                tvScanInfo.text = "Scanning Wi-Fi subnet on ${ports.size} server ports..."
                LanScanner.scanWifiAllServers(
                    context = this@MainActivity,
                    ports = ports,
                    cancelFlag = cancelFlag,
                    onFound = { item ->
                        runOnUiThread { sfx.playConnected(); addFoundItemRow(item) }
                    },
                    onProgress = { done, total ->
                        runOnUiThread {
                            progBar.progress = ((done * 100) / total.coerceAtLeast(1))
                            tvScanInfo.text = "Scanning Wi-Fi... $done / $total checks"
                        }
                    },
                    onFinished = { list ->
                        runOnUiThread {
                            progBar.visibility = View.GONE
                            tvScanInfo.text = if (list.isEmpty()) "Koi active server nahi mila (Check Wi-Fi / PC)."
                            else "Scan complete! Found ${list.size} active server(s)."
                        }
                    }
                )
            }
        }

        // Section 2: Full 1 to 65535 Port Scanner on any PC IP!
        val defaultTargetIp = activeServer?.let { ServerStorage.extractHost(it.url) }?.ifEmpty { storage.remoteAgentHost } ?: storage.remoteAgentHost
        val etTargetIp = EditText(this).apply {
            hint = "Target PC IP (e.g. 192.168.1.6)"
            setText(defaultTargetIp)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            textSize = 13.5f
        }
        val portRangeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val etFromPort = EditText(this).apply {
            hint = "From Port"
            setText("1")
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
        }
        val etToPort = EditText(this).apply {
            hint = "To Port"
            setText("65535")
            inputType = InputType.TYPE_CLASS_NUMBER
            setTextColor(Color.WHITE)
            setHintTextColor(Color.parseColor("#94A3B8"))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
        }
        portRangeRow.addView(etFromPort); portRangeRow.addView(etToPort)

        val btnScanFullPorts = AppCompatButton(this).apply {
            text = "Scan ALL Ports (1 to 65535) on This IP"
            setTextColor(theme.accentColor())
            textSize = 12.5f
            setTypeface(null, Typeface.BOLD)
            isAllCaps = false
            minHeight = dp(44)
            setPadding(dp(12), dp(10), dp(12), dp(10))
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnClickListener {
                spideyClickFx(it); sfx.playSpiderSense()
                val ip = etTargetIp.text.toString().trim()
                val p1 = etFromPort.text.toString().toIntOrNull() ?: 1
                val p2 = etToPort.text.toString().toIntOrNull() ?: 65535
                if (ip.isEmpty()) {
                    Toast.makeText(this@MainActivity, "PC IP dalein", Toast.LENGTH_SHORT).show()
                    return@setOnClickListener
                }
                cancelFlag.set(false)
                resultsBox.removeAllViews()
                progBar.visibility = View.VISIBLE
                progBar.progress = 0
                tvScanInfo.text = "Scanning $ip ports $p1..$p2..."
                LanScanner.scanAllPortsOnHost(
                    hostIp = ip,
                    startPort = p1,
                    endPort = p2,
                    cancelFlag = cancelFlag,
                    onFound = { item ->
                        runOnUiThread { sfx.playConnected(); addFoundItemRow(item) }
                    },
                    onProgress = { done, total ->
                        runOnUiThread {
                            progBar.progress = ((done * 100) / total.coerceAtLeast(1))
                            tvScanInfo.text = "Scanning $ip... $done / $total ports"
                        }
                    },
                    onFinished = { list ->
                        runOnUiThread {
                            progBar.visibility = View.GONE
                            tvScanInfo.text = "Done! Found ${list.size} open port(s) on $ip."
                        }
                    }
                )
            }
        }

        val btnStopScan = AppCompatButton(this).apply {
            text = "Stop Scan"
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 11.5f
            isAllCaps = false
            minHeight = dp(36)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(6) }
            setOnClickListener {
                cancelFlag.set(true)
                sfx.playWebZip()
                progBar.visibility = View.GONE
                tvScanInfo.text = "Scan stopped."
            }
        }

        box.addView(btnScanWifiAll)
        box.addView(TextView(this).apply {
            text = "FULL PORT SCANNER (1–65535)"
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 11.5f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(14), 0, dp(4))
        })
        box.addView(etTargetIp)
        box.addView(portRangeRow)
        box.addView(btnScanFullPorts)
        box.addView(btnStopScan)
        box.addView(progBar)
        box.addView(tvScanInfo)
        box.addView(resultsBox)
        scroll.addView(box)

        scanDialog = AlertDialog.Builder(this)
            .setTitle("Wi-Fi Server & Port Scanner")
            .setView(scroll)
            .setNegativeButton("Close") { _, _ -> cancelFlag.set(true); sfx.playWebZip() }
            .create()
        scanDialog.setOnDismissListener { cancelFlag.set(true) }
        scanDialog.show()
    }

    private fun openRemotePcLauncher() {
        val host = activeServer?.let { ServerStorage.extractHost(it.url) }?.ifEmpty { storage.remoteAgentHost } ?: storage.remoteAgentHost
        RemotePcLauncher.showLauncherDialog(this, storage, sfx, theme, host) {
            activeServer?.let { loadServer(it, resetAutoScan = true) }
        }
    }

    // -------------------------------------------------------------------------
    // FULL THEME & COLOR CUSTOMIZER DIALOG
    // -------------------------------------------------------------------------
    private fun showThemeCustomizerDialog() {
        sfx.playSpiderSense()
        val d = resources.displayMetrics.density
        fun dp(v: Int) = (v * d).toInt()
        val scroll = ScrollView(this).apply { setBackgroundColor(theme.bgColor()) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(16))
        }

        box.addView(TextView(this).apply {
            text = "SPIDER-MAN THEME PRESETS"
            setTextColor(theme.accentColor())
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, 0, 0, dp(8))
        })

        lateinit var dialog: AlertDialog
        for (preset in theme.presets) {
            val b = AppCompatButton(this).apply {
                text = preset.name
                setTextColor(Color.WHITE)
                textSize = 12.5f
                setTypeface(null, Typeface.BOLD)
                isAllCaps = false
                minHeight = dp(42)
                setPadding(dp(12), dp(8), dp(12), dp(8))
                background = GradientDrawable(
                    GradientDrawable.Orientation.TL_BR,
                    intArrayOf(Color.parseColor(preset.primaryHex), Color.parseColor(preset.secondaryHex))
                ).apply { cornerRadius = dp(12).toFloat() }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(7) }
                setOnClickListener {
                    spideyClickFx(it); sfx.playConnected()
                    theme.applyPreset(preset)
                    applyCurrentTheme()
                    Toast.makeText(this@MainActivity, "Theme Applied: ${preset.name}", Toast.LENGTH_SHORT).show()
                    dialog.dismiss()
                }
            }
            box.addView(b)
        }

        box.addView(TextView(this).apply {
            text = "CUSTOM HEX COLORS"
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 12f
            setTypeface(null, Typeface.BOLD)
            setPadding(0, dp(10), 0, dp(4))
        })

        val etPri = EditText(this).apply { hint = "Primary Hex (e.g. #E50914)"; setText(theme.primaryHex); setTextColor(Color.WHITE) }
        val etSec = EditText(this).apply { hint = "Secondary Hex (e.g. #1D4ED8)"; setText(theme.secondaryHex); setTextColor(Color.WHITE) }
        val etAcc = EditText(this).apply { hint = "Accent Hex (e.g. #38BDF8)"; setText(theme.accentHex); setTextColor(Color.WHITE) }
        val etBg  = EditText(this).apply { hint = "Background Hex (e.g. #070B14)"; setText(theme.bgHex); setTextColor(Color.WHITE) }

        box.addView(etPri); box.addView(etSec); box.addView(etAcc); box.addView(etBg)
        scroll.addView(box)

        dialog = AlertDialog.Builder(this)
            .setTitle("Theme & Color Customizer")
            .setView(scroll)
            .setPositiveButton("Apply Custom Colors") { _, _ ->
                theme.primaryHex = etPri.text.toString()
                theme.secondaryHex = etSec.text.toString()
                theme.accentHex = etAcc.text.toString()
                theme.bgHex = etBg.text.toString()
                applyCurrentTheme()
                sfx.playConnected()
                Toast.makeText(this, "Custom Theme Applied!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .create()
        dialog.show()
    }

    // -------------------------------------------------------------------------
    // SIDE MENU SERVER LIST
    // -------------------------------------------------------------------------
    private var cachedDrawerItems: MutableList<ServerEntry> = mutableListOf()

    private fun renderDrawerServers() {
        cachedDrawerItems = storage.getAll()
        val defId = storage.getDefaultServerId()
        val d = resources.displayMetrics.density
        drawerServerList.removeAllViews()

        if (cachedDrawerItems.isEmpty()) {
            drawerServerList.addView(TextView(this).apply {
                text = "Koi server saved nahi hai. Upar '+ ADD' ya 'Scan All Wi-Fi Servers' dabao."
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
            val btnOpen = card.findViewById<AppCompatButton>(R.id.btnConnect)
            val btnDef = card.findViewById<AppCompatButton>(R.id.btnSetDefault)
            val btnEdit = card.findViewById<AppCompatButton>(R.id.btnEditSrv)
            val btnDel = card.findViewById<AppCompatButton>(R.id.btnDelSrv)

            tvName.text = srv.name
            tvUrl.text = srv.url
            tvUrl.setTextColor(theme.accentColor())
            tvPing.text = srv.pingStatus
            btnOpen.background = theme.makePrimaryButtonDrawable(10f, d)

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
                spideyClickFx(it); sfx.playWebShoot()
                drawerLayout.closeDrawers()
                loadServer(srv, resetAutoScan = true)
            }
            btnDef.setOnClickListener {
                spideyClickFx(it); sfx.playConnected()
                withPinGuard {
                    storage.setDefaultServerId(srv.id)
                    renderDrawerServers()
                    Toast.makeText(this, "${srv.name} Default set ho gaya!", Toast.LENGTH_SHORT).show()
                }
            }
            btnEdit.setOnClickListener {
                spideyClickFx(it); sfx.playWebShoot()
                withPinGuard { showAddEditServerDialog(srv) }
            }
            btnDel.setOnClickListener {
                spideyClickFx(it); sfx.playWebZip()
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
        box.addView(etName); box.addView(etUrl)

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
                    if (existing != null && activeServer?.id == existing.id) loadServer(saved, resetAutoScan = true)
                    else if (activeServer == null) loadServer(saved, resetAutoScan = true)
                }
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    private fun showAppSettingsDialog() {
        val scroll = ScrollView(this).apply { setBackgroundColor(theme.bgColor()) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 24, 40, 20)
        }

        fun addSwitch(label: String, initial: Boolean, onToggle: (Boolean) -> Unit) {
            box.addView(Switch(this).apply {
                text = label
                isChecked = initial
                setTextColor(Color.WHITE)
                textSize = 13.5f
                setPadding(0, 14, 0, 14)
                setOnCheckedChangeListener { _, checked -> onToggle(checked) }
            })
        }

        addSwitch("Auto-Scan & Connect IP on Same Wi-Fi", storage.autoFindIpOnFail) { storage.autoFindIpOnFail = it }
        addSwitch("Spider-Man Sound Effects (SFX)", sfx.isEnabled) {
            sfx.isEnabled = it; syncSoundIcon(); if (it) sfx.playSpiderSense()
        }
        addSwitch("Launch Voice ('SJ App Powered By Junaid')", sfx.voiceGreetingEnabled) {
            sfx.voiceGreetingEnabled = it; if (it) sfx.speakGreeting()
        }
        addSwitch("Keep Screen Always On", storage.keepScreenOn) {
            storage.keepScreenOn = it
            if (it) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        addSwitch("Pull-to-Refresh Swipe", storage.pullToRefresh) {
            storage.pullToRefresh = it; swipeRefresh.isEnabled = it
        }
        addSwitch("Settings PIN Lock", storage.settingsPinEnabled) { storage.settingsPinEnabled = it }

        val etPort = EditText(this).apply {
            hint = "Auto-Scan Port (e.g. 7620)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(storage.autoScanPort.toString())
            setTextColor(Color.WHITE)
        }
        val etPin = EditText(this).apply {
            hint = "Settings PIN (e.g. 7620)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setText(storage.settingsPin)
            setTextColor(Color.WHITE)
        }

        val btnClearCache = AppCompatButton(this).apply {
            text = "Clear App Web Cache"
            setTextColor(Color.parseColor("#FCA5A5"))
            isAllCaps = false
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 20 }
            setOnClickListener {
                spideyClickFx(it); sfx.playWebZip()
                webView.clearCache(true)
                Toast.makeText(this@MainActivity, "Cache Cleared!", Toast.LENGTH_SHORT).show()
            }
        }

        box.addView(TextView(this).apply { text = "Auto-Scan Port:"; setTextColor(theme.accentColor()); textSize = 11.5f; setPadding(0, 14, 0, 2) })
        box.addView(etPort)
        box.addView(TextView(this).apply { text = "Settings PIN:"; setTextColor(theme.accentColor()); textSize = 11.5f; setPadding(0, 10, 0, 2) })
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
            "Collection (Daily Sales & Cash Tally)",
            "GST & Bill Discount Calculator",
            "Offline Quick Notes & Checklist",
            "Offline Saved PDFs & Downloads",
            "Wi-Fi Server & Port Scanner (1–65535)"
        )
        AlertDialog.Builder(this)
            .setTitle("Offline Tools (No Server Needed)")
            .setItems(opts) { _, which ->
                when (which) {
                    0 -> CollectionManager.showCollectionDialog(this, sfx, theme, null)
                    1 -> OfflineTools.showGstCalculator(this, sfx, theme)
                    2 -> OfflineTools.showOfflineNotes(this, sfx, theme)
                    3 -> OfflineTools.showOfflineDownloads(this, sfx)
                    4 -> showNetworkAndPortScannerDialog()
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun withPinGuard(onAllowed: () -> Unit) {
        if (!storage.settingsPinEnabled) { onAllowed(); return }
        val input = EditText(this).apply {
            hint = "Enter PIN"
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            setPadding(44, 26, 44, 26)
        }
        AlertDialog.Builder(this)
            .setTitle("PIN Required")
            .setMessage("Enter Settings PIN:")
            .setView(input)
            .setPositiveButton("Unlock") { _, _ ->
                if (input.text.toString().trim() == storage.settingsPin) {
                    sfx.playConnected(); onAllowed()
                } else {
                    sfx.playError(); Toast.makeText(this, "Wrong PIN!", Toast.LENGTH_SHORT).show()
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
                        sfx.playWebZip()
                        Toast.makeText(this@MainActivity, "Exit karne ke liye dobara Back dabayein", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    override fun onDestroy() {
        try {
            networkCallback?.let {
                val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.unregisterNetworkCallback(it)
            }
        } catch (_: Exception) { }
        sfx.shutdown()
        super.onDestroy()
    }

    // Spider-Man button click pulse animation + haptic!
    private fun spideyClickFx(v: View) {
        if (AppConfig.HAPTIC_FEEDBACK_ENABLED) {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
        v.animate().scaleX(0.93f).scaleY(0.93f).setDuration(75).withEndAction {
            v.animate().scaleX(1f).scaleY(1f).setDuration(120)
                .setInterpolator(OvershootInterpolator(2.0f)).start()
        }.start()
    }
}
