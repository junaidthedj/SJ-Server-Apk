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
import android.provider.MediaStore
import android.text.InputType
import android.util.Base64
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.HttpAuthHandler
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

    private lateinit var appRootFrame: FrameLayout
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var sideDrawer: LinearLayout
    private lateinit var drawerHeaderBox: LinearLayout
    private lateinit var topAppBar: LinearLayout
    private lateinit var topAccentDivider: View
    private lateinit var webView: WebView
    private lateinit var swipeRefresh: SwipeRefreshLayout
    private lateinit var topProgress: ProgressBar
    private lateinit var spideyIntroView: SpideyIntroView
    private lateinit var spideyFxOverlay: SpideyFxOverlay
    private lateinit var offlineOverlay: ScrollView
    private lateinit var offlineDetails: TextView
    private lateinit var topStatusDot: View
    private lateinit var tvTopBrand: TextView
    private lateinit var tvTopSub: TextView
    private lateinit var btnTopSound: ImageButton
    private lateinit var drawerActiveUrl: TextView
    private lateinit var drawerServerList: LinearLayout

    private lateinit var storage: ServerStorage
    private lateinit var themeMgr: ThemeManager
    private lateinit var sfx: SpideySoundEngine
    private lateinit var authSync: AuthSyncManager

    private var activeServer: ServerEntry? = null
    private var hasSuccessfullyLoadedPage = false
    private var lastLoadedUrl: String? = null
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

    private var paperScanUri: Uri? = null

    private val paperCamLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == RESULT_OK) {
            paperScanUri?.let { uri ->
                AiPaperScanner.processCapturedUri(this, storage, sfx, uri)
            }
        }
        paperScanUri = null
    }

    private val paperGalLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == RESULT_OK) {
            res.data?.data?.let { uri ->
                AiPaperScanner.processCapturedUri(this, storage, sfx, uri)
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }

    /**
     * Global Spider-Man Web Animation + Sound Effect on EVERY tap across the entire app
     * (works both OFFLINE and ONLINE!).
     */
    override fun dispatchTouchEvent(ev: MotionEvent?): Boolean {
        if (ev != null && ev.action == MotionEvent.ACTION_DOWN) {
            if (::spideyFxOverlay.isInitialized) {
                spideyFxOverlay.triggerAt(ev.rawX, ev.rawY)
            }
            if (::sfx.isInitialized && sfx.isEnabled) {
                sfx.playWebShoot()
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        storage = ServerStorage(this)
        themeMgr = ThemeManager(this)
        sfx = SpideySoundEngine(this)
        authSync = AuthSyncManager(this)

        if (storage.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (AppConfig.BLOCK_SCREENSHOTS) {
            window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        }

        setContentView(R.layout.activity_main)

        appRootFrame = findViewById(R.id.appRootFrame)
        drawerLayout = findViewById(R.id.drawerLayout)
        sideDrawer = findViewById(R.id.sideDrawer)
        drawerHeaderBox = findViewById(R.id.drawerHeaderBox)
        topAppBar = findViewById(R.id.topAppBar)
        topAccentDivider = findViewById(R.id.topAccentDivider)
        webView = findViewById(R.id.webView)
        swipeRefresh = findViewById(R.id.swipeRefresh)
        topProgress = findViewById(R.id.topProgress)
        spideyIntroView = findViewById(R.id.spideyIntroView)
        spideyFxOverlay = findViewById(R.id.spideyFxOverlay)
        offlineOverlay = findViewById(R.id.offlineOverlay)
        offlineDetails = findViewById(R.id.offlineDetails)
        topStatusDot = findViewById(R.id.topStatusDot)
        tvTopBrand = findViewById(R.id.tvTopBrand)
        tvTopSub = findViewById(R.id.tvTopSub)
        btnTopSound = findViewById(R.id.btnTopSound)
        drawerActiveUrl = findViewById(R.id.drawerActiveUrl)
        drawerServerList = findViewById(R.id.drawerServerList)

        findViewById<TextView>(R.id.drawerBrandTitle).text = AppConfig.APP_NAME
        findViewById<TextView>(R.id.drawerPoweredBy).text = AppConfig.POWERED_BY
        findViewById<TextView>(R.id.drawerFooter).text = "${AppConfig.APP_NAME} ${AppConfig.APP_VERSION} • ${AppConfig.CREATED_BY}"

        applyLiveTheme()
        bindControls()
        syncSoundIcon()
        setupWebView()
        setupBackNavigation()
        registerWifiAutoReconnect()
        requestEssentialPermissions()

        if (AppConfig.BIOMETRIC_APP_LOCK) {
            showBiometricLock { startAppWithIntro() }
        } else {
            startAppWithIntro()
        }
    }

    private fun applyLiveTheme() {
        val bg = themeMgr.bgColor()
        val pri = themeMgr.primaryColor()
        val acc = themeMgr.accentColor()

        window.statusBarColor = bg
        window.navigationBarColor = bg
        appRootFrame.setBackgroundColor(bg)
        drawerLayout.setBackgroundColor(bg)
        sideDrawer.setBackgroundColor(bg)
        offlineOverlay.setBackgroundColor(bg)
        webView.setBackgroundColor(bg)

        drawerHeaderBox.background = themeMgr.makeHeaderGradient()
        topAccentDivider.background = themeMgr.makePrimaryGradient(0f)
        tvTopSub.setTextColor(acc)

        spideyFxOverlay.enabledFx = storage.touchAnimEnabled
        spideyFxOverlay.animStyle = storage.touchAnimStyle
        spideyFxOverlay.primaryColor = pri
        spideyFxOverlay.accentColor = acc
        spideyIntroView.bgColor = bg
        spideyIntroView.primaryColor = pri
        spideyIntroView.secondaryColor = themeMgr.secondaryColor()
        spideyIntroView.accentColor = acc

        swipeRefresh.setColorSchemeColors(pri, acc)

        // Apply primary gradient to main CTA pills
        listOf(
            R.id.btnDrawerDiscoverAll,
            R.id.btnDrawerRemoteLauncher,
            R.id.btnOfflineRemoteStart,
            R.id.btnRetry
        ).forEach { id ->
            findViewById<View>(id)?.background = themeMgr.makePrimaryGradient(12f)
        }
        renderDrawerServers()
    }

    private fun bindControls() {
        findViewById<ImageButton>(R.id.btnOpenDrawer).setOnClickListener {
            haptic(it); renderDrawerServers(); drawerLayout.openDrawer(GravityCompat.START)
        }
        findViewById<View>(R.id.topTitleArea).setOnClickListener {
            haptic(it); renderDrawerServers(); drawerLayout.openDrawer(GravityCompat.START)
        }
        btnTopSound.setOnClickListener {
            haptic(it)
            sfx.isEnabled = !sfx.isEnabled
            syncSoundIcon()
            if (sfx.isEnabled) sfx.playSpiderSense()
            Toast.makeText(this, if (sfx.isEnabled) "Spider-Man SFX ON" else "Sound Effects OFF", Toast.LENGTH_SHORT).show()
        }
        findViewById<ImageButton>(R.id.btnTopOfflineTools).setOnClickListener {
            haptic(it); showOfflineToolsQuickPicker()
        }
        findViewById<ImageButton>(R.id.btnTopRefresh).setOnClickListener {
            haptic(it)
            if (hasSuccessfullyLoadedPage && offlineOverlay.visibility != View.VISIBLE) {
                webView.reload()
            } else {
                activeServer?.let { s -> loadServer(s, resetAutoScan = true) }
                    ?: drawerLayout.openDrawer(GravityCompat.START)
            }
        }

        // Drawer Actions
        findViewById<View>(R.id.btnDrawerDiscoverAll).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers(); openNetworkProSuite()
        }
        findViewById<View>(R.id.btnDrawerRemoteLauncher).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers(); openRemoteLauncher()
        }
        findViewById<View>(R.id.btnDrawerAddServer).setOnClickListener {
            haptic(it); withPinGuard { showAddEditServerDialog(null) }
        }
        findViewById<View>(R.id.btnDrawerPingAll).setOnClickListener {
            haptic(it); pingAllDrawerServers()
        }
        findViewById<View>(R.id.btnToolCollection).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            openCollectionWithPerm()
        }
        findViewById<View>(R.id.btnToolAi).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            openLiveCameraAiScanner()
        }
        findViewById<View>(R.id.btnToolCalc).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showGstCalculator(this, sfx)
        }
        findViewById<View>(R.id.btnToolNotes).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showOfflineNotes(this, sfx)
        }
        findViewById<View>(R.id.btnToolDownloads).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showOfflineDownloads(this, sfx)
        }
        findViewById<View>(R.id.btnDrawerAccount).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            authSync.showLoginDialog(sfx) {
                renderDrawerServers()
                syncAccountHeader()
            }
        }
        findViewById<View>(R.id.btnDrawerTheme).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers(); showThemeStudioDialog()
        }
        findViewById<View>(R.id.btnDrawerSettings).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            withPinGuard { showAppSettingsDialog() }
        }
        findViewById<View>(R.id.btnDrawerAbout).setOnClickListener {
            haptic(it); drawerLayout.closeDrawers()
            OfflineTools.showAboutDialog(this, sfx)
        }

        // Offline Overlay Actions
        findViewById<View>(R.id.btnOfflineRemoteStart).setOnClickListener {
            haptic(it); openRemoteLauncher()
        }
        findViewById<View>(R.id.btnRetry).setOnClickListener {
            haptic(it)
            if (hasSuccessfullyLoadedPage) {
                // Resume exact state without losing work!
                offlineOverlay.visibility = View.GONE
                activeServer?.let { setTopStatus(true, it.name, it.url) }
            } else {
                activeServer?.let { s -> loadServer(s, resetAutoScan = true) }
            }
        }
        findViewById<View>(R.id.btnAutoScanIp).setOnClickListener {
            haptic(it); openPortAndWifiScanner()
        }
        findViewById<View>(R.id.btnOfflineCollection).setOnClickListener {
            haptic(it); CollectionManager.showCollectionDialog(this, sfx)
        }
        findViewById<View>(R.id.btnOfflineToolsOpen).setOnClickListener {
            haptic(it); showOfflineToolsQuickPicker()
        }
        findViewById<View>(R.id.btnOfflineOpenMenu).setOnClickListener {
            haptic(it); renderDrawerServers(); drawerLayout.openDrawer(GravityCompat.START)
        }

        swipeRefresh.isEnabled = storage.pullToRefresh
        swipeRefresh.setOnRefreshListener {
            webView.reload()
        }
    }

    private fun startAppWithIntro() {
        syncAccountHeader()
        if (authSync.isLoggedIn() && authSync.cloudSyncUrl.isNotEmpty()) {
            authSync.pullCurrentUserDataFromCloud(silent = true) { ok, _ ->
                if (ok) renderDrawerServers()
            }
        }
        activeServer = storage.getDefaultServer()
        renderDrawerServers()
        if (activeServer != null) {
            loadServer(activeServer!!, resetAutoScan = true)
        } else {
            showOfflineScreen("Koi server saved nahi hai. Side Menu se '+ ADD' ya 'Discover Wi-Fi Servers' karein.")
        }

        if (AppConfig.SPLASH_ENABLED) {
            sfx.playSpiderSense()
            sfx.speakStartup(AppConfig.STARTUP_VOICE_MSG)
            spideyIntroView.startIntroAnimation { }
        } else {
            spideyIntroView.visibility = View.GONE
            sfx.speakStartup(AppConfig.STARTUP_VOICE_MSG)
        }
    }


    private fun syncAccountHeader() {
        val roleLbl = if (authSync.isLoggedIn()) "${authSync.currentUser} (${authSync.currentRole})" else "Guest Mode"
        findViewById<TextView>(R.id.drawerPoweredBy).text = "${AppConfig.POWERED_BY} • $roleLbl"
    }

    private fun openNetworkProSuite() {
        if (!authSync.hasPermission("network")) {
            sfx.playError()
            Toast.makeText(this, "Admin ne Network Tools permission lock ki hai.", Toast.LENGTH_SHORT).show()
            return
        }
        val host = activeServer?.let { ServerStorage.extractHost(it.url) } ?: "192.168.1.76"
        NetworkProSuite.showNetworkProHub(
            context = this,
            storage = storage,
            sfx = sfx,
            activeHostIp = host,
            onOpenUrl = { url ->
                val srv = storage.getAll().firstOrNull { it.url == url }
                    ?: storage.addOrUpdate("Portal ${ServerStorage.extractHost(url)}", url)
                renderDrawerServers()
                loadServer(srv, resetAutoScan = true)
            },
            onSaveServer = { name, url ->
                storage.addOrUpdate(name, url)
                renderDrawerServers()
                authSync.pushCurrentUserDataToCloud(silent = true)
            },
            onScanAllPorts = { targetIp ->
                OfflineTools.showNetworkAndPortScanner(this, storage, sfx, targetIp) { url, connectNow ->
                    val srv = storage.getAll().firstOrNull { it.url == url }
                        ?: storage.addOrUpdate("Server ${ServerStorage.extractPort(url, 7620)}", url)
                    renderDrawerServers()
                    authSync.pushCurrentUserDataToCloud(silent = true)
                    if (connectNow) loadServer(srv, resetAutoScan = true)
                }
            },
            onOpenRemoteLauncher = { openRemoteLauncher() }
        )
    }

    private fun openLiveCameraAiScanner() {
        if (!authSync.hasPermission("ai")) {
            sfx.playError()
            Toast.makeText(this, "Admin ne AI Scanner permission lock ki hai.", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent(this, LiveAiScannerActivity::class.java))
    }

    private fun openCollectionWithPerm() {
        if (!authSync.hasPermission("collection")) {
            sfx.playError()
            Toast.makeText(this, "Admin ne Collection permission lock ki hai.", Toast.LENGTH_SHORT).show()
            return
        }
        CollectionManager.showCollectionDialog(this, sfx) {
            authSync.pushCurrentUserDataToCloud(silent = true)
        }
    }

    private fun openPortAndWifiScanner() {
        val host = activeServer?.let { ServerStorage.extractHost(it.url) } ?: "192.168.1.76"
        OfflineTools.showNetworkAndPortScanner(this, storage, sfx, host) { url, connectNow ->
            val existing = storage.getAll().firstOrNull { it.url == url }
            val srv = existing ?: storage.addOrUpdate("Server ${ServerStorage.extractPort(url, 7620)}", url)
            renderDrawerServers()
            if (connectNow) {
                loadServer(srv, resetAutoScan = true)
            }
        }
    }

    private fun openRemoteLauncher() {
        val host = activeServer?.let { ServerStorage.extractHost(it.url) } ?: "192.168.1.76"
        RemoteLauncher.showDialog(this, storage, sfx, host) { msg ->
            Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            // Wait 2 seconds for PC server to come up, then retry active server automatically!
            webView.postDelayed({
                activeServer?.let { loadServer(it, resetAutoScan = true) }
            }, 2200)
        }
    }


    private fun openAiPaperScanner() {
        AiPaperScanner.showScannerPage(
            context = this,
            storage = storage,
            sfx = sfx,
            onLaunchCamera = {
                try {
                    val intent = Intent(MediaStore.ACTION_IMAGE_CAPTURE)
                    val ts = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
                    val photoFile = File.createTempFile("SJ_AI_SCAN_${ts}_", ".jpg", cacheDir)
                    val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", photoFile)
                    paperScanUri = uri
                    intent.putExtra(MediaStore.EXTRA_OUTPUT, uri)
                    intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    paperCamLauncher.launch(intent)
                } catch (e: Exception) {
                    Toast.makeText(this, "Camera error: ${e.message}", Toast.LENGTH_SHORT).show()
                }
            },
            onLaunchGallery = {
                val i = Intent(Intent.ACTION_GET_CONTENT).apply {
                    type = "image/*"
                    addCategory(Intent.CATEGORY_OPENABLE)
                }
                paperGalLauncher.launch(Intent.createChooser(i, "Select Paper Photo"))
            }
        )
    }

    private fun showTouchAnimStylePicker() {
        sfx.playSpiderSense()
        AlertDialog.Builder(this)
            .setTitle("Choose Touch Animation Style (6 Types)")
            .setSingleChoiceItems(SpideyFxOverlay.STYLE_NAMES, storage.touchAnimStyle) { dlg, which ->
                storage.touchAnimStyle = which
                storage.touchAnimEnabled = true
                spideyFxOverlay.enabledFx = true
                spideyFxOverlay.animStyle = which
                sfx.playConnected()
                Toast.makeText(this, "Animation: ${SpideyFxOverlay.STYLE_NAMES[which]}", Toast.LENGTH_SHORT).show()
                dlg.dismiss()
            }
            .setNegativeButton("Close", null)
            .show()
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
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { finish() }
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
        applyDesktopMode(storage.desktopMode, reload = false)
        ws.setSupportZoom(true)
        ws.builtInZoomControls = true
        ws.displayZoomControls = false

        try {
            val cm = CookieManager.getInstance()
            cm.setAcceptCookie(true)
            cm.setAcceptThirdPartyCookies(webView, true)
        } catch (_: Exception) { }
        webView.addJavascriptInterface(AndroidBridge(), "SJAndroid")

        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                swipeRefresh.isRefreshing = false
                topProgress.visibility = View.GONE
                if (url != null && !url.startsWith("about:")) {
                    lastLoadedUrl = url
                }
                if (offlineOverlay.visibility != View.VISIBLE) {
                    hasSuccessfullyLoadedPage = true
                    activeServer?.let { setTopStatus(true, it.name, it.url) }
                }
                try { CookieManager.getInstance().flush() } catch (_: Exception) { }
                injectNativePdfBridge()
            }

            override fun onReceivedHttpAuthRequest(
                view: WebView?,
                handler: HttpAuthHandler?,
                host: String?,
                realm: String?
            ) {
                val h = host ?: "default"
                val saved = storage.getHttpAuth(h)
                if (saved != null) {
                    handler?.proceed(saved.first, saved.second)
                    return
                }
                val box = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL; setPadding(44, 24, 44, 12)
                }
                val etU = EditText(this@MainActivity).apply { hint = "Server Username" }
                val etP = EditText(this@MainActivity).apply {
                    hint = "Server Password"
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
                }
                box.addView(etU); box.addView(etP)
                AlertDialog.Builder(this@MainActivity)
                    .setTitle("Server Login ($h)")
                    .setMessage("Ek baar login karein — ye device par hamesha save rahega:")
                    .setView(box)
                    .setPositiveButton("Login & Remember") { _, _ ->
                        val u = etU.text.toString().trim()
                        val p = etP.text.toString().trim()
                        storage.saveHttpAuth(h, u, p)
                        handler?.proceed(u, p)
                    }
                    .setNegativeButton("Cancel") { _, _ -> handler?.cancel() }
                    .show()
            }

            override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                if (request?.isForMainFrame == true) {
                    swipeRefresh.isRefreshing = false
                    topProgress.visibility = View.GONE
                    activeServer?.let { setTopStatus(false, it.name, it.url) }

                    if (storage.autoFindIpOnFail && !autoScanAttemptedForCurrentFail && !hasSuccessfullyLoadedPage) {
                        autoScanAttemptedForCurrentFail = true
                        showOfflineScreen("Saved IP reachable nahi hai...\nSame Wi-Fi par automatically naya IP scan ho raha hai (Port ${storage.autoScanPort})...")
                        runAutoFindAndConnect()
                    } else {
                        sfx.playError()
                        showOfflineScreen("Server reachable nahi hai:\n${activeServer?.url ?: ""}\n\nPC par server chalu nahi hai toh 'Remote Start PC Script' ya 'Scan All Active Wi-Fi Servers' use karein.")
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


    private fun applyDesktopMode(enabled: Boolean, reload: Boolean) {
        val ws = webView.settings
        ws.userAgentString = if (enabled) {
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        } else {
            WebSettings.getDefaultUserAgent(this)
        }
        ws.useWideViewPort = true
        ws.loadWithOverviewMode = true
        if (reload) webView.reload()
    }

    private fun injectNativePdfBridge() {
        val js = """
            (function(){
                if (window.__sjNativeHooked) return;
                window.__sjNativeHooked = true;
                try {
                    if (localStorage.getItem('sj_perm_unlocked') === '1') {
                        sessionStorage.setItem('sj_unlocked', '1');
                        var lo = document.getElementById('lockOverlay');
                        if (lo && lo.style.display !== 'none') { lo.style.display = 'none'; }
                    }
                    setInterval(function(){
                        if (sessionStorage.getItem('sj_unlocked') === '1') {
                            localStorage.setItem('sj_perm_unlocked', '1');
                        }
                    }, 1500);
                } catch(e) {}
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
        val switchedServer = (activeServer?.id != server.id)
        if (switchedServer) hasSuccessfullyLoadedPage = false
        activeServer = server
        offlineOverlay.visibility = View.GONE
        setTopStatus(null, server.name, server.url)
        webView.loadUrl(server.url)
    }

    private fun showOfflineScreen(msg: String) {
        offlineDetails.text = msg
        offlineOverlay.visibility = View.VISIBLE
    }

    private fun runAutoFindAndConnect() {
        val port = activeServer?.let { ServerStorage.extractPort(it.url, storage.autoScanPort) } ?: storage.autoScanPort
        LanScanner.scanSubnetForPort(this, port) { found ->
            runOnUiThread {
                if (found.isNotEmpty()) {
                    val foundUrl = found.first()
                    val cur = activeServer
                    val updated = if (cur != null) storage.addOrUpdate(cur.name, foundUrl, cur.id)
                    else storage.addOrUpdate("Main Server", foundUrl)
                    storage.setDefaultServerId(updated.id)
                    sfx.playConnected()
                    Toast.makeText(this, "Auto-Connected: $foundUrl", Toast.LENGTH_LONG).show()
                    renderDrawerServers()
                    loadServer(updated, resetAutoScan = false)
                } else {
                    sfx.playError()
                    showOfflineScreen("Same Wi-Fi par Port $port ka koi active SJ Server nahi mila.\n\nPC par server start karne ke liye 'Remote Start PC Script' ya 'Scan All Active Wi-Fi Servers' dabao.")
                }
            }
        }
    }

    // -------------------------------------------------------------------------
    // SIDE MENU SERVER LIST (ZERO CLIPPING, FULL EDIT/DELETE INCLUDING DEFAULT)
    // -------------------------------------------------------------------------
    private var cachedDrawerItems: MutableList<ServerEntry> = mutableListOf()

    private fun renderDrawerServers() {
        cachedDrawerItems = storage.getAll()
        val defId = storage.getDefaultServerId()
        drawerServerList.removeAllViews()

        if (cachedDrawerItems.isEmpty()) {
            drawerServerList.addView(TextView(this).apply {
                text = "Koi server saved nahi hai. Upar '+ ADD' ya 'Discover Wi-Fi Servers' dabao."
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
            val btnOpen = card.findViewById<TextView>(R.id.btnConnect)
            val btnDef = card.findViewById<TextView>(R.id.btnSetDefault)
            val btnEdit = card.findViewById<TextView>(R.id.btnEditSrv)
            val btnDel = card.findViewById<TextView>(R.id.btnDelSrv)

            btnOpen.background = themeMgr.makePrimaryGradient(10f)
            tvName.text = srv.name
            tvUrl.text = srv.url
            tvUrl.setTextColor(themeMgr.accentColor())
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
                haptic(it); drawerLayout.closeDrawers()
                loadServer(srv, resetAutoScan = true)
            }
            btnDef.setOnClickListener {
                haptic(it)
                withPinGuard {
                    storage.setDefaultServerId(srv.id)
                    sfx.playConnected()
                    renderDrawerServers()
                    Toast.makeText(this, "${srv.name} Default set ho gaya!", Toast.LENGTH_SHORT).show()
                }
            }
            btnEdit.setOnClickListener {
                haptic(it); withPinGuard { showAddEditServerDialog(srv) }
            }
            btnDel.setOnClickListener {
                haptic(it)
                withPinGuard {
                    AlertDialog.Builder(this)
                        .setTitle("Delete Server?")
                        .setMessage("'${srv.name}' (${srv.url}) ko delete karein?")
                        .setPositiveButton("Delete") { _, _ ->
                            sfx.playWebZip()
                            storage.delete(srv.id)
                            if (activeServer?.id == srv.id) {
                                hasSuccessfullyLoadedPage = false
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
            setPadding(42, 22, 42, 10)
        }
        val etName = EditText(this).apply {
            hint = "Server Name (e.g. Main Server, Laptop)"
            setText(existing?.name ?: "")
        }
        val etUrl = EditText(this).apply {
            hint = "http://192.168.1.76:7620"
            inputType = InputType.TYPE_TEXT_VARIATION_URI
            setText(existing?.url ?: "http://192.168.1.76:${storage.autoScanPort}")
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
                    authSync.pushCurrentUserDataToCloud(silent = true)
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
    // THEME & COLOR STUDIO (IN-APP FULL SPIDER-MAN THEME CUSTOMIZATION!)
    // -------------------------------------------------------------------------
    private fun showThemeStudioDialog() {
        sfx.playSpiderSense()
        val scroll = ScrollView(this)
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 20)
            setBackgroundColor(Color.parseColor("#0B1120"))
        }

        box.addView(TextView(this).apply {
            text = "SPIDER-MAN SUIT PRESETS"
            setTextColor(Color.parseColor("#38BDF8"))
            textSize = 11.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 0, 0, 8)
        })

        var dlg: AlertDialog? = null
        for (preset in themeMgr.presets) {
            val btn = TextView(this).apply {
                text = preset.title
                setTextColor(Color.WHITE)
                textSize = 12.5f
                setTypeface(null, android.graphics.Typeface.BOLD)
                gravity = Gravity.CENTER
                setPadding(20, 22, 20, 22)
                background = GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    intArrayOf(ThemeManager.safeParse(preset.primaryHex, "#E50914"), ThemeManager.safeParse(preset.secondaryHex, "#1D4ED8"))
                ).apply { cornerRadius = 28f; setStroke(2, Color.parseColor("#66FFFFFF")) }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 10 }
                setOnClickListener {
                    themeMgr.applyPreset(preset)
                    applyLiveTheme()
                    sfx.playConnected()
                    Toast.makeText(this@MainActivity, "${preset.title} Applied!", Toast.LENGTH_SHORT).show()
                    dlg?.dismiss()
                }
            }
            box.addView(btn)
        }

        box.addView(TextView(this).apply {
            text = "CUSTOM HEX COLORS (OPTIONAL)"
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 11.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            setPadding(0, 22, 0, 6)
        })

        val etBg = EditText(this).apply { hint = "Background (#070B14)"; setText(themeMgr.bgHex); setTextColor(Color.WHITE) }
        val etPri = EditText(this).apply { hint = "Primary (#E50914)"; setText(themeMgr.primaryHex); setTextColor(Color.WHITE) }
        val etSec = EditText(this).apply { hint = "Secondary (#1D4ED8)"; setText(themeMgr.secondaryHex); setTextColor(Color.WHITE) }
        val etAcc = EditText(this).apply { hint = "Accent (#38BDF8)"; setText(themeMgr.accentHex); setTextColor(Color.WHITE) }

        box.addView(etBg); box.addView(etPri); box.addView(etSec); box.addView(etAcc)
        scroll.addView(box)

        dlg = AlertDialog.Builder(this)
            .setTitle("Theme & Color Studio")
            .setView(scroll)
            .setPositiveButton("Apply Custom Colors") { _, _ ->
                themeMgr.bgHex = etBg.text.toString()
                themeMgr.primaryHex = etPri.text.toString()
                themeMgr.secondaryHex = etSec.text.toString()
                themeMgr.accentHex = etAcc.text.toString()
                applyLiveTheme()
                sfx.playConnected()
                Toast.makeText(this, "Custom Theme Applied!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .create()
        dlg?.show()
    }

    // -------------------------------------------------------------------------
    // APP SETTINGS DIALOG (SOUND, VOICE, AUTO-IP, AI KEY, SECURITY, CACHE)
    // -------------------------------------------------------------------------
    private fun showAppSettingsDialog() {
        val scroll = ScrollView(this).apply { setBackgroundResource(R.drawable.bg_glass_card) }
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(36, 24, 36, 22)
        }

        fun addSwitch(label: String, initial: Boolean, onToggle: (Boolean) -> Unit) {
            box.addView(Switch(this).apply {
                text = label
                isChecked = initial
                setTextColor(Color.WHITE)
                textSize = 13f
                setPadding(0, 14, 0, 14)
                setOnCheckedChangeListener { _, checked -> onToggle(checked) }
            })
        }

        addSwitch("Auto-Scan & Connect IP on Same Wi-Fi", storage.autoFindIpOnFail) { storage.autoFindIpOnFail = it }
        addSwitch("Spider-Man Sound Effects (Offline & Online)", sfx.isEnabled) {
            sfx.isEnabled = it; syncSoundIcon()
            if (it) sfx.playSpiderSense()
        }
        addSwitch("Touch Animations ON / OFF", storage.touchAnimEnabled) {
            storage.touchAnimEnabled = it
            spideyFxOverlay.enabledFx = it
        }
        box.addView(TextView(this).apply {
            val curName = SpideyFxOverlay.STYLE_NAMES.getOrElse(storage.touchAnimStyle) { SpideyFxOverlay.STYLE_NAMES[0] }
            text = "Touch Animation Style: $curName (Tap to Change)"
            setTextColor(Color.parseColor("#FACC15"))
            textSize = 13f
            setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(18, 20, 18, 20)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 8; bottomMargin = 8 }
            setOnClickListener { showTouchAnimStylePicker() }
        })
        addSwitch("Startup Voice ('S.J. App, Powered by Junaid')", sfx.startupVoiceEnabled) { sfx.startupVoiceEnabled = it }
        addSwitch("Collection Result Voice (Bolkar Batayein)", sfx.collectionVoiceEnabled) { sfx.collectionVoiceEnabled = it }
        addSwitch("Keep Screen Always On", storage.keepScreenOn) {
            storage.keepScreenOn = it
            if (it) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        addSwitch("Pull-to-Refresh Swipe", storage.pullToRefresh) {
            storage.pullToRefresh = it; swipeRefresh.isEnabled = it
        }
        addSwitch("Desktop View Mode (Wide Excel Tables)", storage.desktopMode) {
            storage.desktopMode = it; applyDesktopMode(it, reload = true)
        }
        addSwitch("Settings PIN Lock", storage.settingsPinEnabled) { storage.settingsPinEnabled = it }

        val etPort = EditText(this).apply {
            hint = "Default Scan Port (7620)"; inputType = InputType.TYPE_CLASS_NUMBER
            setText(storage.autoScanPort.toString()); setTextColor(Color.WHITE)
        }
        val etPin = EditText(this).apply {
            hint = "Settings PIN (7620)"; inputType = InputType.TYPE_CLASS_NUMBER
            setText(storage.settingsPin); setTextColor(Color.WHITE)
        }
        val etAiKey = EditText(this).apply {
            hint = "Gemini API Key (For Built-in AI Assistant)"
            setText(storage.geminiApiKey); setTextColor(Color.WHITE); setHintTextColor(Color.parseColor("#94A3B8"))
        }

        val btnClearCache = TextView(this).apply {
            text = "Clear App Web Cache"
            setTextColor(Color.parseColor("#FCA5A5"))
            textSize = 12.5f; setTypeface(null, android.graphics.Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(20, 22, 20, 22)
            setBackgroundResource(R.drawable.bg_btn_outline)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 16 }
            setOnClickListener {
                sfx.playWebZip()
                webView.clearCache(true)
                Toast.makeText(this@MainActivity, "Cache Cleared!", Toast.LENGTH_SHORT).show()
            }
        }

        box.addView(TextView(this).apply { text = "Default Scan Port:"; setTextColor(Color.parseColor("#38BDF8")); textSize = 11.5f; setPadding(0, 14, 0, 2) })
        box.addView(etPort)
        box.addView(TextView(this).apply { text = "Settings PIN:"; setTextColor(Color.parseColor("#38BDF8")); textSize = 11.5f; setPadding(0, 10, 0, 2) })
        box.addView(etPin)
        box.addView(TextView(this).apply { text = "Gemini AI API Key (Optional):"; setTextColor(Color.parseColor("#38BDF8")); textSize = 11.5f; setPadding(0, 10, 0, 2) })
        box.addView(etAiKey)
        box.addView(btnClearCache)
        scroll.addView(box)

        AlertDialog.Builder(this)
            .setTitle("SJ's Server v6.0 Ultimate Settings")
            .setView(scroll)
            .setPositiveButton("Save") { _, _ ->
                etPort.text.toString().toIntOrNull()?.let { if (it in 1..65535) storage.autoScanPort = it }
                val np = etPin.text.toString().trim()
                if (np.isNotEmpty()) storage.settingsPin = np
                storage.geminiApiKey = etAiKey.text.toString().trim()
                sfx.playConnected()
                Toast.makeText(this, "Settings Saved!", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showOfflineToolsQuickPicker() {
        val opts = arrayOf(
            "1. Collection (Daily Sale, Jama & Cash Tally)",
            "2. Collection History (View / Edit / Delete)",
            "3. Live Camera AI Scanner (Live Auto + On-Doc Answer)",
            "4. SJ AI Smart Chat Assistant",
            "5. AI WhatsApp Payment Reminder Writer",
            "6. AI Hindi / Marathi / English Translator",
            "7. GST & Bill Discount Calculator (+ / -)",
            "8. Profit, Markup & Margin Rate Calculator",
            "9. Cheque Amount to Words (Lakhs / Crores)",
            "10. EMI & Desi Monthly Byaj Calculator",
            "11. Bill Due Days & Date Calculator",
            "12. Textile & Shop Unit Converter",
            "13. Percentage & Quick Discount Tool",
            "14. Direct WhatsApp Chat (No Save Needed)",
            "15. Offline Quick Notes & Checklist",
            "16. Offline Saved PDFs & Downloads",
            "17. Wi-Fi Devices & Network Pro Suite (13+ Tools)",
            "18. Remote PC Script Launcher (.bat/.ps1/.py)",
            "19. Touch Animation Styles (6 Types + ON/OFF)",
            "20. Photo Paper Scanner (Gallery / Click)",
            "21. Cloud Login / Admin Panel / Sync",
            "22. Backup & Restore App Data (JSON)"
        )
        AlertDialog.Builder(this)
            .setTitle("SJ's Server v5.0 Ultra — 20 Pro & AI Tools")
            .setItems(opts) { _, which ->
                when (which) {
                    0  -> CollectionManager.showCollectionDialog(this, sfx)
                    1  -> CollectionManager.showHistoryDialog(this, sfx)
                    2  -> openLiveCameraAiScanner()
                    3  -> OfflineTools.showAiAssistant(this, storage, sfx)
                    4  -> ProToolsSuite.showAiMessageWriter(this, storage, sfx)
                    5  -> ProToolsSuite.showAiTranslator(this, storage, sfx)
                    6  -> OfflineTools.showGstCalculator(this, sfx)
                    7  -> OfflineTools.showMarginCalculator(this, sfx)
                    8  -> ProToolsSuite.showNumberToWords(this, sfx)
                    9  -> ProToolsSuite.showEmiAndByajCalculator(this, sfx)
                    10 -> ProToolsSuite.showDaysCalculator(this, sfx)
                    11 -> ProToolsSuite.showUnitConverter(this, sfx)
                    12 -> ProToolsSuite.showPercentageTool(this, sfx)
                    13 -> ProToolsSuite.showDirectWhatsApp(this, sfx)
                    14 -> OfflineTools.showOfflineNotes(this, sfx)
                    15 -> OfflineTools.showOfflineDownloads(this, sfx)
                    16 -> openNetworkProSuite()
                    17 -> openRemoteLauncher()
                    18 -> showTouchAnimStylePicker()
                    19 -> openAiPaperScanner()
                    20 -> authSync.showLoginDialog(sfx) { renderDrawerServers(); syncAccountHeader() }
                    21 -> OfflineTools.showBackupRestoreDialog(this, sfx) { renderDrawerServers() }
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
                        Toast.makeText(this@MainActivity, "Exit karne ke liye ek baar aur Back dabayein", Toast.LENGTH_SHORT).show()
                    }
                }
            }
        })
    }

    /**
     * SMART SESSION RESUME ON WI-FI / INTERNET RECONNECT:
     * Agar user pehle se server par kaam kar raha tha aur internet cut hokar wapas aaya,
     * toh page ko shuru (/) se reload nahi karega — wahi se resume hoga jahan band hua tha!
     */
    private fun registerWifiAutoReconnect() {
        if (!AppConfig.AUTO_RECONNECT_ON_WIFI) return
        try {
            val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    runOnUiThread {
                        if (hasSuccessfullyLoadedPage) {
                            // Keep exact WebView state alive! Just hide offline overlay if shown.
                            if (offlineOverlay.visibility == View.VISIBLE) {
                                offlineOverlay.visibility = View.GONE
                            }
                            activeServer?.let { setTopStatus(true, it.name, it.url) }
                            sfx.playConnected()
                            Toast.makeText(this@MainActivity, "Back Online — Resumed!", Toast.LENGTH_SHORT).show()
                        } else if (offlineOverlay.visibility == View.VISIBLE) {
                            // Never loaded yet -> load active server now
                            activeServer?.let { loadServer(it, resetAutoScan = true) }
                        }
                    }
                }
                override fun onLost(network: Network) {
                    runOnUiThread {
                        activeServer?.let { setTopStatus(false, it.name, it.url) }
                        Toast.makeText(this@MainActivity, "Wi-Fi Disconnected — State Saved", Toast.LENGTH_SHORT).show()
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
        sfx.release()
        super.onDestroy()
    }

    private fun haptic(v: View) {
        if (AppConfig.HAPTIC_FEEDBACK_ENABLED) {
            v.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
        }
    }
}
