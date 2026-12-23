package com.obsidian.call

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.provider.CallLog
import android.provider.ContactsContract
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import org.json.JSONArray
import org.json.JSONObject

class MainActivity : ComponentActivity() {
    private lateinit var webView: WebView

    private val permissionLauncher = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        webView.evaluateJavascript("window.refreshNativeData && window.refreshNativeData();", null)
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)

        webView = WebView(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            overScrollMode = WebView.OVER_SCROLL_NEVER
            isVerticalScrollBarEnabled = false
            isHorizontalScrollBarEnabled = false
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = true
            settings.allowContentAccess = false
            webViewClient = WebViewClient()
            webChromeClient = WebChromeClient()
            addJavascriptInterface(NativeBridge(), "ObsidianAndroid")
            loadUrl("file:///android_asset/obsidian_call_design.html")
        }
        setContentView(webView)
    }

    private inner class NativeBridge {
        @JavascriptInterface fun requestPhoneData() {
            runOnUiThread { permissionLauncher.launch(arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.READ_CALL_LOG, Manifest.permission.CALL_PHONE)) }
        }

        @JavascriptInterface fun makeCall(number: String) {
            runOnUiThread {
                val clean = number.trim()
                if (clean.isBlank()) return@runOnUiThread
                val action = if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.CALL_PHONE) == PackageManager.PERMISSION_GRANTED) Intent.ACTION_CALL else Intent.ACTION_DIAL
                startActivity(Intent(action, Uri.parse("tel:${Uri.encode(clean)}")))
            }
        }

        @JavascriptInterface fun contactsJson(): String {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) return "[]"
            val result = JSONArray()
            contentResolver.query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI, arrayOf(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME, ContactsContract.CommonDataKinds.Phone.NUMBER), null, null, ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " ASC")?.use { cursor ->
                val nameIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
                val numberIndex = cursor.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                val seen = HashSet<String>()
                while (cursor.moveToNext() && result.length() < 500) {
                    val name = cursor.getString(nameIndex).orEmpty().ifBlank { "رقم غير محفوظ" }
                    val number = cursor.getString(numberIndex).orEmpty()
                    if (number.isNotBlank() && seen.add(number)) result.put(JSONObject().put("name", name).put("number", number))
                }
            }
            return result.toString()
        }

        @JavascriptInterface fun callLogJson(): String {
            if (ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.READ_CALL_LOG) != PackageManager.PERMISSION_GRANTED) return "[]"
            val result = JSONArray()
            contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.CACHED_NAME, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE), null, null, CallLog.Calls.DATE + " DESC")?.use { cursor ->
                while (cursor.moveToNext() && result.length() < 100) {
                    val name = cursor.getString(0).orEmpty().ifBlank { cursor.getString(1).orEmpty() }
                    val number = cursor.getString(1).orEmpty()
                    val type = cursor.getInt(2)
                    val detail = when (type) { CallLog.Calls.INCOMING_TYPE -> "مكالمة واردة"; CallLog.Calls.OUTGOING_TYPE -> "مكالمة صادرة"; else -> "مكالمة فائتة" }
                    result.put(JSONObject().put("name", name).put("number", number).put("detail", detail).put("missed", type == CallLog.Calls.MISSED_TYPE).put("date", cursor.getLong(3)))
                }
            }
            return result.toString()
        }
    }

    override fun onDestroy() {
        if (::webView.isInitialized) { webView.removeJavascriptInterface("ObsidianAndroid"); webView.stopLoading(); webView.loadUrl("about:blank"); webView.destroy() }
        super.onDestroy()
    }
}
