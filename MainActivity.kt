package com.max.jarvis

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.provider.Settings
import android.webkit.JavascriptInterface
import android.webkit.PermissionRequest
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private var permStep = 0

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        webView = WebView(this)
        setContentView(webView)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            mediaPlaybackRequiresUserGesture = false
            allowFileAccess = true
        }

        webView.webViewClient = WebViewClient()
        webView.webChromeClient = object : WebChromeClient() {
            override fun onPermissionRequest(request: PermissionRequest) {
                runOnUiThread {
                    request.grant(request.resources)
                }
            }
        }

        webView.addJavascriptInterface(AndroidBridge(), "AndroidBridge")
        webView.loadUrl("file:///android_asset/index.html")

        // App open hote hi ek ke baad ek permissions mangna
        checkPermissionsSequentially()
    }

    override fun onResume() {
        super.onResume()
        if (permStep in 1..3) {
            checkPermissionsSequentially()
        }
    }

    private fun checkPermissionsSequentially() {
        val micOk = ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        val callOk = ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED

        if (!micOk || !callOk) {
            permStep = 1
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.CALL_PHONE),
                101
            )
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            if (permStep < 2) {
                permStep = 2
                Toast.makeText(this, "Step 2: MAX. ko 'Display over other apps' permission dein", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")))
            }
            return
        }

        if (MaxAccessibilityService.instance == null) {
            if (permStep < 3) {
                permStep = 3
                Toast.makeText(this, "Step 3: Installed Apps me 'MAX. Jarvis Control' ON karein", Toast.LENGTH_LONG).show()
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
            return
        }

        permStep = 4
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 101) {
            checkPermissionsSequentially()
        }
    }

    inner class AndroidBridge {

        @JavascriptInterface
        fun openAppByName(appName: String): Boolean {
            val target = appName.lowercase().trim()
            val pm = packageManager

            // Direct shortcuts for popular apps/games
            val knownPackages = mapOf(
                "free fire" to listOf("com.dts.freefiremax", "com.dts.freefireth"),
                "bgmi" to listOf("com.pubg.imobile", "com.tencent.ig"),
                "whatsapp" to listOf("com.whatsapp", "com.whatsapp.w4b"),
                "youtube" to listOf("com.google.android.youtube"),
                "instagram" to listOf("com.instagram.android"),
                "facebook" to listOf("com.facebook.katana"),
                "chrome" to listOf("com.android.chrome")
            )

            if (target.contains("camera") || target.contains("कैमरा")) {
                val intent = Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                return try { startActivity(intent); true } catch (e: Exception) { false }
            }

            for ((key, pkgs) in knownPackages) {
                if (target.contains(key)) {
                    for (pkg in pkgs) {
                        val launch = pm.getLaunchIntentForPackage(pkg)
                        if (launch != null) {
                            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            startActivity(launch)
                            return true
                        }
                    }
                }
            }

            // Fallback: Search all installed apps by label
            val intent = Intent(Intent.ACTION_MAIN, null).apply { addCategory(Intent.CATEGORY_LAUNCHER) }
            val apps = pm.queryIntentActivities(intent, 0)
            for (info in apps) {
                val label = info.loadLabel(pm).toString().lowercase()
                if (label.contains(target)) {
                    val launch = pm.getLaunchIntentForPackage(info.activityInfo.packageName)
                    if (launch != null) {
                        launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        startActivity(launch)
                        return true
                    }
                }
            }
            return false
        }

        @JavascriptInterface
        fun tapText(text: String): Boolean {
            return MaxAccessibilityService.instance?.clickByText(text) ?: false
        }

        @JavascriptInterface
        fun goHome(): Boolean = MaxAccessibilityService.instance?.goHome() ?: false

        @JavascriptInterface
        fun goBack(): Boolean = MaxAccessibilityService.instance?.goBack() ?: false

        @JavascriptInterface
        fun scrollDown(): Boolean = MaxAccessibilityService.instance?.scrollScreen(true) ?: false

        @JavascriptInterface
        fun scrollUp(): Boolean = MaxAccessibilityService.instance?.scrollScreen(false) ?: false

        @JavascriptInterface
        fun callNumber(num: String) {
            val clean = num.replace(Regex("[^0-9+]"), "")
            if (clean.length >= 3) {
                val intent = Intent(Intent.ACTION_CALL, Uri.parse("tel:$clean")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) {
                    startActivity(intent)
                }
            }
        }

        @JavascriptInterface
        fun openPermissionsAgain() {
            runOnUiThread {
                permStep = 0
                checkPermissionsSequentially()
            }
        }
    }
}
