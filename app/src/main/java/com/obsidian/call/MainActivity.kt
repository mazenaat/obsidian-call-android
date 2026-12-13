package com.obsidian.call

import android.Manifest
import android.app.Activity
import android.app.role.RoleManager
import android.app.WallpaperManager
import android.content.Context
import android.content.res.Configuration
import android.util.TypedValue
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.telecom.TelecomManager
import android.telecom.CallAudioState
import android.telecom.VideoProfile
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.ConsoleMessage
import android.view.View
import android.widget.Toast
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView
    private var pendingNumber: String = ""
    private var pageReady: Boolean = false
    private val permissionQueue = mutableListOf<String>()
    private var permissionQueueIndex: Int = 0
    private var permissionRequestActive: Boolean = false
    private val dataExecutor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        androidx.core.view.WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = false
            isAppearanceLightNavigationBars = false
        }
        webView = WebView(this).apply {
            setBackgroundColor(android.graphics.Color.rgb(9, 10, 14))
            isClickable = true
            isFocusable = true
            isFocusableInTouchMode = true
            setLayerType(View.LAYER_TYPE_HARDWARE, null)
            isLongClickable = false
            setOnLongClickListener { true }
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            settings.javaScriptCanOpenWindowsAutomatically = false
            webChromeClient = object : WebChromeClient() {
                override fun onConsoleMessage(message: ConsoleMessage): Boolean {
                    if (message.messageLevel() == ConsoleMessage.MessageLevel.ERROR) {
                        android.util.Log.e("OBSIDIAN_WEB", message.message() + " (" + message.lineNumber() + ")")
                        runOnUiThread {
                            Toast.makeText(this@MainActivity, "OBSIDIAN UI error: " + message.message(), Toast.LENGTH_LONG).show()
                        }
                    }
                    return true
                }
            }
            webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView, url: String) {
                    super.onPageFinished(view, url)
                    android.util.Log.d("OBSIDIAN_WEB", "Loaded " + url)
                    pageReady = true
                    refreshPageData()
                    injectDefaultDialerControl()
                }
            }
            addJavascriptInterface(AndroidBridge(), "ObsidianNative")
        }
        setContentView(webView)
        ViewCompat.setOnApplyWindowInsetsListener(webView) { view, windowInsets ->
            val bars = windowInsets.getInsets(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            androidx.core.view.WindowInsetsCompat.Builder(windowInsets)
                .setInsets(
                    WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
                    androidx.core.graphics.Insets.NONE
                ).build()
        }
        ViewCompat.requestApplyInsets(webView)
        webView.loadUrl("file:///android_asset/index.html")
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (!::webView.isInitialized || isFinishing || isDestroyed) return
                webView.evaluateJavascript("window.handleAndroidBack ? window.handleAndroidBack() : false") { result ->
                    if (result != "true") {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                        isEnabled = true
                    }
                }
            }
        })
        requestDataPermissions()
    }

    // Ask for one runtime permission at a time. Chained dialogs avoid overlapping
    // permission flows on Android 13+ and OEM builds.
    private fun requestDataPermissions() {
        if (permissionRequestActive) return
        permissionQueue.clear()
        permissionQueueIndex = 0

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED)
            permissionQueue += Manifest.permission.READ_CONTACTS

        val roleManager = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) getSystemService(RoleManager::class.java) else null
        val isDefaultDialer = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) == true
        if (isDefaultDialer &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED)
            permissionQueue += Manifest.permission.READ_CALL_LOG

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            permissionQueue += Manifest.permission.POST_NOTIFICATIONS

        requestNextPermission()
    }

    private fun requestNextPermission() {
        if (isFinishing || isDestroyed || permissionRequestActive) return
        while (permissionQueueIndex < permissionQueue.size) {
            val permission = permissionQueue[permissionQueueIndex++]
            if (ContextCompat.checkSelfPermission(this, permission) == PackageManager.PERMISSION_GRANTED) continue
            permissionRequestActive = true
            requestPermissions(arrayOf(permission), REQ_DATA)
            return
        }
        permissionQueue.clear()
        permissionQueueIndex = 0
        refreshPageData()
    }

    override fun onResume() {
        super.onResume()
        val darkSystem = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        WindowInsetsControllerCompat(window, window.decorView).apply {
            isAppearanceLightStatusBars = !darkSystem
            isAppearanceLightNavigationBars = !darkSystem
        }
        if (::webView.isInitialized) {
            webView.post { webView.evaluateJavascript("window.syncSystemTheme && window.syncSystemTheme()", null) }
        }
    }

    private fun refreshPageData() {
        if (!::webView.isInitialized || !pageReady || isFinishing || isDestroyed) return
        dataExecutor.execute {
            val payload = try {
                getNativeData().toString()
            } catch (error: Exception) {
                android.util.Log.e("OBSIDIAN_DATA", "Failed to read contacts/call log", error)
                JSONObject().put("contacts", JSONArray()).put("recents", JSONArray()).toString()
            }
            val quoted = JSONObject.quote(payload)
            runOnUiThread {
                if (!isFinishing && !isDestroyed && pageReady && ::webView.isInitialized) {
                    webView.evaluateJavascript("if(window.refreshNativeData){window.refreshNativeData($quoted);}", null)
                }
            }
        }
    }

    private fun injectDefaultDialerControl() {
        val js = """
            (function(){
              const panel=document.querySelector('.settings-screen');
              if(!panel || document.getElementById('nativeDialerSetting')) return;
              const row=document.createElement('div');
              row.className='setting-row'; row.id='nativeDialerSetting';
              row.innerHTML='<div class="setting-main"><div class="setting-title">Default phone app</div><div class="setting-sub">Enable OBSIDIAN CALL as the Android dialer</div></div><button class="action-pill primary" type="button">Set default</button>';
              row.querySelector('button').addEventListener('click',function(){ if(window.ObsidianNative) window.ObsidianNative.requestDefaultDialer(); });
              panel.appendChild(row);
            })();
        """.trimIndent()
        webView.evaluateJavascript(js, null)
    }

    private fun beginCall(number: String) {
        val clean = number.trim()
        if (clean.isBlank()) return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager?.isRoleHeld(RoleManager.ROLE_DIALER) != true) {
                pendingNumber = clean
                requestDefaultDialer()
                Toast.makeText(this, "Set OBSIDIAN CALL as the default phone app to use its call screen", Toast.LENGTH_LONG).show()
                return
            }
        }

        if (ContextCompat.checkSelfPermission(this, Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
            pendingNumber = clean
            requestPermissions(arrayOf(Manifest.permission.CALL_PHONE), REQ_CALL)
            return
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val telecom = getSystemService(TelecomManager::class.java)
                telecom.placeCall(Uri.fromParts("tel", clean, null), Bundle())
            } else {
                startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", clean, null)))
            }
        } catch (error: Exception) {
            android.util.Log.e("OBSIDIAN_CALL", "TelecomManager.placeCall failed", error)
            Toast.makeText(this, "Unable to start call. Check default dialer and call permissions.", Toast.LENGTH_LONG).show()
        }
    }

    private fun requestDefaultDialer() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val manager = getSystemService(RoleManager::class.java)
            if (manager != null && manager.isRoleAvailable(RoleManager.ROLE_DIALER) &&
                !manager.isRoleHeld(RoleManager.ROLE_DIALER)) {
                startActivityForResult(manager.createRequestRoleIntent(RoleManager.ROLE_DIALER), REQ_DIALER_ROLE)
            }
        } else startActivity(Intent(Intent.ACTION_DIAL))
    }

    private fun getNativeData(): JSONObject = JSONObject().apply {
        put("contacts", readContacts())
        put("recents", readRecents())
    }

    private fun readContacts(): JSONArray {
        val rows = JSONArray()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return rows
        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.Contacts.STARRED
        )
        contentResolver.query(
            ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            projection, null, null,
            "${ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME} COLLATE LOCALIZED ASC"
        )?.use { cursor ->
            val nameCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
            val numberCol = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
            val starCol = cursor.getColumnIndex(ContactsContract.Contacts.STARRED)
            while (cursor.moveToNext()) {
                val number = cursor.getString(numberCol) ?: continue
                val name = cursor.getString(nameCol) ?: number
                rows.put(JSONObject().apply {
                    put("id", number)
                    put("name", name)
                    put("number", number)
                    put("vip", starCol >= 0 && cursor.getInt(starCol) == 1)
                    put("note", "")
                    put("calls", JSONArray())
                })
            }
        }
        return rows
    }

    private fun readRecents(): JSONArray {
        val rows = JSONArray()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return rows
        val projection = arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION)
        contentResolver.query(CallLog.Calls.CONTENT_URI, projection, null, null, "${CallLog.Calls.DATE} DESC")?.use { cursor ->
            val nameCol = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
            val numberCol = cursor.getColumnIndex(CallLog.Calls.NUMBER)
            val typeCol = cursor.getColumnIndex(CallLog.Calls.TYPE)
            val dateCol = cursor.getColumnIndex(CallLog.Calls.DATE)
            val durationCol = cursor.getColumnIndex(CallLog.Calls.DURATION)
            while (cursor.moveToNext()) {
                val number = cursor.getString(numberCol) ?: ""
                val name = cursor.getString(nameCol)?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Unknown number" }
                val type = cursor.getInt(typeCol)
                val direction = if (type == CallLog.Calls.OUTGOING_TYPE) "Outgoing" else "Incoming"
                val missed = type == CallLog.Calls.MISSED_TYPE || type == CallLog.Calls.REJECTED_TYPE
                val duration = cursor.getLong(durationCol)
                val time = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(cursor.getLong(dateCol)))
                rows.put(JSONObject().apply {
                    put("id", cursor.getLong(dateCol))
                    put("name", name)
                    put("number", number)
                    put("time", time)
                    put("status", if (missed) "normal" else "normal")
                    put("note", "")
                    put("calls", JSONArray().put(JSONObject().apply {
                        put("id", cursor.getLong(dateCol).toString())
                        put("dir", direction)
                        put("type", if (missed) "Missed call" else "Call · ${duration}s")
                        put("when", time)
                        put("recTitle", JSONObject.NULL)
                        put("duration", JSONObject.NULL)
                    }))
                })
            }
        }
        return rows
    }

    @Deprecated("Deprecated in Android API")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == REQ_DIALER_ROLE && resultCode == Activity.RESULT_OK) {
            requestDataPermissions()
            refreshPageData()
            if (pendingNumber.isNotBlank()) {
                val number = pendingNumber
                pendingNumber = ""
                beginCall(number)
            }
        } else if (requestCode == REQ_DIALER_ROLE && pendingNumber.isNotBlank()) {
            pendingNumber = ""
            Toast.makeText(this, "OBSIDIAN CALL must be the default phone app to use its own call screen.", Toast.LENGTH_LONG).show()
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        when (requestCode) {
            REQ_CALL -> if (grantResults.firstOrNull() == PackageManager.PERMISSION_GRANTED && pendingNumber.isNotBlank()) {
                val number = pendingNumber
                pendingNumber = ""
                beginCall(number)
            }
            REQ_DATA -> {
                permissionRequestActive = false
                requestNextPermission()
            }
        }
    }

    inner class AndroidBridge {
        @JavascriptInterface fun requestData(): String = JSONObject().put("contacts", JSONArray()).put("recents", JSONArray()).toString()
        @JavascriptInterface fun getThemeInfo(): String = themeInfoJson(this@MainActivity)
        @JavascriptInterface fun placeCall(number: String) { runOnUiThread { beginCall(number) } }
        @JavascriptInterface fun requestDefaultDialer() { runOnUiThread { this@MainActivity.requestDefaultDialer() } }
        @JavascriptInterface fun openSms(number: String) {
            runOnUiThread { startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null))) }
        }
        @JavascriptInterface fun setMuted(muted: Boolean) { runOnUiThread { ObsidianInCallService.instance?.setMuted(muted) } }
        @JavascriptInterface fun setSpeaker(enabled: Boolean) {
            runOnUiThread {
                ObsidianInCallService.instance?.setAudioRoute(
                    if (enabled) CallAudioState.ROUTE_SPEAKER else CallAudioState.ROUTE_EARPIECE
                )
            }
        }
        @JavascriptInterface fun setHold(hold: Boolean) {
            runOnUiThread {
                val call = ObsidianInCallService.currentCall ?: return@runOnUiThread
                if (hold) call.hold() else call.unhold()
            }
        }
        @JavascriptInterface fun sendDtmf(tone: String) {
            runOnUiThread {
                val call = ObsidianInCallService.currentCall ?: return@runOnUiThread
                tone.firstOrNull()?.let { digit ->
                    call.playDtmfTone(digit)
                    android.os.Handler(mainLooper).postDelayed({ call.stopDtmfTone() }, 120)
                }
            }
        }
        @JavascriptInterface fun answerCall() { runOnUiThread { ObsidianInCallService.currentCall?.answer(VideoProfile.STATE_AUDIO_ONLY) } }
        @JavascriptInterface fun rejectCall() { runOnUiThread { ObsidianInCallService.currentCall?.reject(false, null) } }
        @JavascriptInterface fun endCall() { runOnUiThread { ObsidianInCallService.currentCall?.disconnect() } }
    }

    override fun onDestroy() {
        dataExecutor.shutdownNow()
        super.onDestroy()
    }

    companion object {
        private const val REQ_CALL = 501
        private const val REQ_DATA = 502
        private const val REQ_NOTIFICATIONS = 503
        private const val REQ_DIALER_ROLE = 504
    }
}

fun themeInfoJson(context: Context): String {
    val nightMode = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
    val isDark = nightMode == Configuration.UI_MODE_NIGHT_YES
    val fallback = TypedValue()
    val resolved = context.theme.resolveAttribute(android.R.attr.colorAccent, fallback, true)
    val fallbackColor = if (resolved) fallback.data else android.graphics.Color.rgb(103, 80, 164)
    val dynamicScheme = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        try {
            if (isDark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        } catch (_: Exception) { null }
    } else null
    val wallpaperAccent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
        try {
            WallpaperManager.getInstance(context).getWallpaperColors(WallpaperManager.FLAG_SYSTEM)
                ?.primaryColor?.toArgb() ?: fallbackColor
        } catch (_: Exception) { fallbackColor }
    } else fallbackColor
    fun hex(color: Int): String = String.format(Locale.US, "#%06X", 0xFFFFFF and color)
    val result = JSONObject().put("dark", isDark)
        .put("accent", hex(dynamicScheme?.primary?.toArgb() ?: wallpaperAccent))
    if (dynamicScheme != null) {
        result.put("background", hex(dynamicScheme.background.toArgb()))
            .put("text", hex(dynamicScheme.onBackground.toArgb()))
            .put("muted", hex(dynamicScheme.onSurfaceVariant.toArgb()))
            .put("surface", hex(dynamicScheme.surface.toArgb()))
            .put("surfaceVariant", hex(dynamicScheme.surfaceVariant.toArgb()))
            .put("outline", hex(dynamicScheme.outline.toArgb()))
            .put("onPrimary", hex(dynamicScheme.onPrimary.toArgb()))
    }
    return result.toString()
}
