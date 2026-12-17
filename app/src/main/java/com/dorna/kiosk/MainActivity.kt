package com.dorna.kiosk

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.KeyguardManager
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.FrameLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.view.MotionEvent
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.drawerlayout.widget.DrawerLayout

// 1.8: test release to confirm updates install while the screen is pinned.
class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs
    private lateinit var drawerLayout: DrawerLayout
    private lateinit var webView: WebView

    private val handler = Handler(Looper.getMainLooper())
    private var mainFrameError = false
    private var loadedStartUrl = ""

    private var customView: View? = null
    private var customViewCallback: WebChromeClient.CustomViewCallback? = null

    private val retryRunnable = object : Runnable {
        override fun run() {
            if (mainFrameError) {
                webView.reload()
                handler.postDelayed(this, RETRY_INTERVAL_MS)
            }
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            runOnUiThread { if (mainFrameError) webView.reload() }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        prefs = Prefs(this)

        setContentView(R.layout.activity_main)
        drawerLayout = findViewById(R.id.drawerLayout)
        webView = findViewById(R.id.webView)

        // Opening the kiosk again undoes a temporary "Exit kiosk".
        restoreLauncherModeAfterExit()

        WindowCompat.setDecorFitsSystemWindows(window, false)
        showOverLockScreen()
        setupWebView()
        setupDrawerMenu()

        // Back never leaves the kiosk; it navigates page history only.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    drawerLayout.isDrawerOpen(Gravity.START) -> drawerLayout.closeDrawers()
                    webView.canGoBack() -> webView.goBack()
                }
            }
        })

        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.registerDefaultNetworkCallback(networkCallback)
    }

    override fun onResume() {
        super.onResume()

        if (!prefs.isConfigured) {
            // First run: open setup directly.
            startActivity(Intent(this, SettingsActivity::class.java))
            return
        }

        applyImmersiveMode()
        applyBrightness(prefs.brightness)

        if (prefs.keepScreenOn) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }

        // (Re)load if the configured URL changed in settings.
        if (prefs.startUrl != loadedStartUrl) {
            loadedStartUrl = prefs.startUrl
            webView.loadUrl(loadedStartUrl)
        }

        if (prefs.lockTask) {
            lockTaskAttempts = 0
            handler.removeCallbacks(lockTaskRunnable)
            lockTaskRunnable.run()
        } else {
            handler.removeCallbacks(lockTaskRunnable)
            stopLockTaskIfNeeded()
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) {
            applyImmersiveMode()
            // After boot the first pin attempt can happen before the window has
            // focus and silently fail — try again as soon as we gain focus.
            if (prefs.lockTask) startLockTaskIfNeeded()
        }
    }

    override fun onDestroy() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        runCatching { cm.unregisterNetworkCallback(networkCallback) }
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    /**
     * Shows the kiosk above the lock screen and auto-dismisses a swipe-only
     * keyguard, so a rebooted tablet goes straight to the page.
     * (A PIN/pattern lock cannot be bypassed — use Screen lock: None or Swipe.)
     */
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                    WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
            )
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val km = getSystemService(Context.KEYGUARD_SERVICE) as KeyguardManager
            km.requestDismissKeyguard(this, null)
        }
    }

    private fun applyImmersiveMode() {
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.hide(WindowInsetsCompat.Type.systemBars())
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            databaseEnabled = true
            mediaPlaybackRequiresUserGesture = false
            useWideViewPort = true
            loadWithOverviewMode = true
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            setSupportZoom(false)
        }
        CookieManager.getInstance().setAcceptCookie(true)

        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView, request: WebResourceRequest
            ): Boolean {
                val scheme = request.url.scheme ?: return true
                // Keep everything inside the kiosk; block external schemes (tel:, intent:, ...)
                return scheme != "http" && scheme != "https"
            }

            override fun onReceivedError(
                view: WebView, request: WebResourceRequest, error: WebResourceError
            ) {
                if (request.isForMainFrame) {
                    mainFrameError = true
                    handler.removeCallbacks(retryRunnable)
                    handler.postDelayed(retryRunnable, RETRY_INTERVAL_MS)
                }
            }

            override fun onPageFinished(view: WebView, url: String) {
                if (!mainFrameError) handler.removeCallbacks(retryRunnable)
                mainFrameError = false
            }
        }

        webView.webChromeClient = object : WebChromeClient() {
            // Fullscreen HTML5 video support.
            override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                if (customView != null) {
                    callback.onCustomViewHidden(); return
                }
                customView = view
                customViewCallback = callback
                (window.decorView as ViewGroup).addView(
                    view,
                    ViewGroup.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT,
                        ViewGroup.LayoutParams.MATCH_PARENT
                    )
                )
            }

            override fun onHideCustomView() {
                customView?.let { (window.decorView as ViewGroup).removeView(it) }
                customView = null
                customViewCallback?.onCustomViewHidden()
                customViewCallback = null
            }

            override fun onPermissionRequest(request: PermissionRequest) {
                request.deny()
            }
        }
    }

    private fun setupDrawerMenu() {
        findViewById<Button>(R.id.menuReload).setOnClickListener {
            drawerLayout.closeDrawers()
            webView.reload()
        }
        findViewById<Button>(R.id.menuHome).setOnClickListener {
            drawerLayout.closeDrawers()
            if (prefs.isConfigured) webView.loadUrl(prefs.startUrl)
        }
        findViewById<Button>(R.id.menuSettings).setOnClickListener {
            drawerLayout.closeDrawers()
            requirePin { startActivity(Intent(this, SettingsActivity::class.java)) }
        }
        findViewById<Button>(R.id.menuExit).setOnClickListener {
            drawerLayout.closeDrawers()
            requirePin { exitKiosk() }
        }
        setupBrightnessBar()
        setupVersionFooter()
    }

    // ---- Exit -------------------------------------------------------------

    /**
     * Leaves the kiosk until it is opened again: unpins the screen and, if
     * launcher mode is on, switches it off for now so the home button goes to
     * the normal launcher instead of straight back here.
     */
    private fun exitKiosk() {
        handler.removeCallbacks(lockTaskRunnable)
        stopLockTaskIfNeeded()
        if (isLauncherModeEnabled()) {
            prefs.launcherSuspended = true
            setLauncherMode(false)
        }
        // Go straight to the tablet's own home screen. Without this, Android
        // has no default Home app once ours is switched off and shows its
        // "choose a Home app" screen instead.
        otherLauncherIntent()?.let { runCatching { startActivity(it) } }
        finishAffinity()
    }

    /** The device's own launcher (never ours, never the Settings fallback screen). */
    private fun otherLauncherIntent(): Intent? {
        val home = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val candidates = packageManager.queryIntentActivities(home, 0)
            .filter {
                val pkg = it.activityInfo.packageName
                pkg != packageName && pkg != "com.android.settings"
            }
        val best = candidates.firstOrNull {
            (it.activityInfo.applicationInfo.flags and
                android.content.pm.ApplicationInfo.FLAG_SYSTEM) != 0
        } ?: candidates.firstOrNull() ?: return null
        return Intent(home)
            .setClassName(best.activityInfo.packageName, best.activityInfo.name)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun restoreLauncherModeAfterExit() {
        if (prefs.launcherSuspended) {
            prefs.launcherSuspended = false
            setLauncherMode(true)
        }
    }

    private fun homeAlias() = ComponentName(this, "$packageName.HomeAlias")

    private fun isLauncherModeEnabled(): Boolean =
        packageManager.getComponentEnabledSetting(homeAlias()) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    private fun setLauncherMode(enabled: Boolean) {
        runCatching {
            packageManager.setComponentEnabledSetting(
                homeAlias(),
                if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
                PackageManager.DONT_KILL_APP
            )
        }
    }

    // ---- Brightness -------------------------------------------------------

    @SuppressLint("ClickableViewAccessibility")
    private fun setupBrightnessBar() {
        val bar = findViewById<SeekBar>(R.id.brightnessBar)
        val label = findViewById<TextView>(R.id.brightnessLabel)

        val start = prefs.brightness.takeIf { it >= 0f } ?: systemBrightness()
        bar.progress = (start * 100).toInt().coerceIn(0, 100)
        label.text = getString(R.string.brightness_value, bar.progress)

        // Keep the drawer from treating a slide on the bar as a swipe to close.
        bar.setOnTouchListener { v, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                v.parent?.requestDisallowInterceptTouchEvent(true)
            }
            false
        }
        bar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) {
                if (!fromUser) return
                // Never fully black: 0% maps to the dimmest visible level.
                val value = (progress / 100f).coerceAtLeast(MIN_BRIGHTNESS)
                applyBrightness(value)
                label.text = getString(R.string.brightness_value, progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar) {}
            override fun onStopTrackingTouch(seekBar: SeekBar) {
                prefs.brightness = (seekBar.progress / 100f).coerceAtLeast(MIN_BRIGHTNESS)
            }
        })
    }

    /** Sets the kiosk window's brightness (no system permission needed). -1 = system default. */
    private fun applyBrightness(value: Float) {
        val lp = window.attributes
        lp.screenBrightness =
            if (value < 0f) WindowManager.LayoutParams.BRIGHTNESS_OVERRIDE_NONE else value
        window.attributes = lp
    }

    private fun systemBrightness(): Float =
        runCatching {
            Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS) / 255f
        }.getOrDefault(0.5f)

    // ---- Version and updates ---------------------------------------------

    private fun setupVersionFooter() {
        val current = Updater.currentVersion(this)
        findViewById<TextView>(R.id.versionText).text = getString(R.string.version_text, current)
        findViewById<Button>(R.id.menuUpdate).setOnClickListener { checkForUpdate(current) }
    }

    private fun checkForUpdate(current: String) {
        Toast.makeText(this, R.string.update_checking, Toast.LENGTH_SHORT).show()
        Thread {
            val result = runCatching { Updater.fetchLatest() }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                result.onFailure {
                    Toast.makeText(
                        this, getString(R.string.update_failed, it.message ?: it.javaClass.simpleName),
                        Toast.LENGTH_LONG
                    ).show()
                }
                result.onSuccess { release ->
                    if (release == null || !Updater.isNewer(release.version, current)) {
                        Toast.makeText(this, getString(R.string.update_latest, current), Toast.LENGTH_LONG).show()
                    } else {
                        offerUpdate(release, current)
                    }
                }
            }
        }.start()
    }

    private fun offerUpdate(release: Updater.Release, current: String) {
        AlertDialog.Builder(this)
            .setTitle(R.string.update_available_title)
            .setMessage(getString(R.string.update_available_message, release.version, current))
            .setPositiveButton(R.string.update_install) { _, _ ->
                drawerLayout.closeDrawers()
                requirePin { downloadAndInstall(release) }
            }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }

    private fun downloadAndInstall(release: Updater.Release) {
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        val deviceOwner = dpm.isDeviceOwnerApp(packageName)
        if (!deviceOwner && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            !packageManager.canRequestPackageInstalls()
        ) {
            // One-time: allow Dorna Kiosk to install updates, then tap Update again.
            stopLockTaskIfNeeded()
            runCatching {
                startActivity(
                    Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                        .setData(android.net.Uri.parse("package:$packageName"))
                )
            }
            return
        }
        Toast.makeText(this, R.string.update_downloading, Toast.LENGTH_LONG).show()
        Thread {
            val apk = runCatching { Updater.download(this, release.apkUrl) }
            runOnUiThread {
                apk.onFailure { showInstallFailure(it); return@runOnUiThread }
                // Without device owner, Android shows its own "Update this app?"
                // screen, which screen pinning blocks ("user rejected"). Unpin
                // first and stay unpinned until the update finishes or is cancelled.
                if (!deviceOwner) {
                    Updater.updateInProgress = true
                    handler.removeCallbacks(lockTaskRunnable)
                    stopLockTaskIfNeeded()
                }
                Thread {
                    val installed = runCatching { Updater.install(this, apk.getOrThrow()) }
                    runOnUiThread {
                        installed.onFailure {
                            Updater.updateInProgress = false
                            showInstallFailure(it)
                            if (prefs.lockTask) startLockTaskIfNeeded()
                        }
                    }
                }.start()
            }
        }.start()
    }

    private fun showInstallFailure(e: Throwable) {
        Toast.makeText(
            this, getString(R.string.update_install_failed, e.message ?: e.javaClass.simpleName),
            Toast.LENGTH_LONG
        ).show()
    }

    /** Runs [action] immediately if no PIN is set, otherwise asks for it first. */
    private fun requirePin(action: () -> Unit) {
        val pin = prefs.pin
        if (pin.isBlank()) {
            action(); return
        }
        val input = AppCompatEditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD
            hint = getString(R.string.pin_hint)
        }
        val pad = (16 * resources.displayMetrics.density).toInt()
        val container = FrameLayout(this).apply {
            setPadding(pad, pad / 2, pad, 0)
            addView(input)
        }
        AlertDialog.Builder(this)
            .setTitle(R.string.pin_title)
            .setView(container)
            .setPositiveButton(android.R.string.ok) { _, _ ->
                if (input.text?.toString() == pin) action()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    // Right after boot, startLockTask() can fail while the system UI is still
    // settling — keep retrying every 2 s (up to 1 min) until pinning sticks.
    private var lockTaskAttempts = 0
    private val lockTaskRunnable = object : Runnable {
        override fun run() {
            if (!prefs.lockTask || isPinned() || Updater.updateInProgress) return
            if (hasWindowFocus()) startLockTaskIfNeeded()
            if (!isPinned() && ++lockTaskAttempts < 30) {
                handler.postDelayed(this, 2_000)
            }
        }
    }

    private fun isPinned(): Boolean {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        return am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE
    }

    private fun startLockTaskIfNeeded() {
        if (Updater.updateInProgress) return
        if (isPinned()) return

        // If provisioned as device owner, whitelist ourselves first so lock task
        // starts silently (no "app is pinned" popup, no escape via back+recents).
        val dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        if (dpm.isDeviceOwnerApp(packageName)) {
            runCatching {
                dpm.setLockTaskPackages(
                    ComponentName(this, KioskAdminReceiver::class.java),
                    arrayOf(packageName)
                )
            }
        }
        runCatching { startLockTask() }
    }

    private fun stopLockTaskIfNeeded() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        if (am.lockTaskModeState != ActivityManager.LOCK_TASK_MODE_NONE) {
            runCatching { stopLockTask() }
        }
    }

    companion object {
        private const val RETRY_INTERVAL_MS = 8_000L
        private const val MIN_BRIGHTNESS = 0.02f
    }
}
