package com.opensource.tuentherd

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.io.File
import org.json.JSONObject

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    @Volatile private var alarmRingingLocked = false
    private var pendingAlarmId = -1
    private var pageLoaded = false

    companion object {
        const val DATA_FILE_NAME = "tuen_therd_data.json"
        const val EXTRA_TRIGGER_ALARM_ID = "EXTRA_TRIGGER_ALARM_ID"
    }

    private val exportBackupLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val file = File(filesDir, DATA_FILE_NAME)
                val json = if (file.exists()) file.readText(Charsets.UTF_8) else "{}"
                contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            }.onSuccess {
                Toast.makeText(this, "ส่งออกไฟล์สำรองข้อมูลแล้ว", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "ส่งออกไฟล์ไม่สำเร็จ: ${it.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val importBackupLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val json = contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                    ?: error("ไม่สามารถอ่านไฟล์ได้")
                JSONObject(json) // Validate that the selected file is a JSON object.
                File(filesDir, DATA_FILE_NAME).writeText(json, Charsets.UTF_8)
                json
            }.onSuccess {
                if (::webView.isInitialized) {
                    webView.post {
                        webView.evaluateJavascript("window.onLocalFileImported && window.onLocalFileImported();", null)
                    }
                }
                Toast.makeText(this, "นำเข้าข้อมูลสำเร็จ", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(this, "ไฟล์ไม่ถูกต้องหรือเสียหาย", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (!granted) {
            Toast.makeText(this, "กรุณาอนุญาตการแจ้งเตือน เพื่อให้การปลุกแสดงผลได้", Toast.LENGTH_LONG).show()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }

        requestNotificationPermissionIfNeeded()
        AlarmNotifications.createChannel(this)

        webView = WebView(this)
        webView.setBackgroundColor(android.graphics.Color.WHITE)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = true
            allowContentAccess = true
            mediaPlaybackRequiresUserGesture = false
        }
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                pageLoaded = true
                if (pendingAlarmId != -1) {
                    dispatchAlarmToPage(pendingAlarmId)
                    pendingAlarmId = -1
                }
            }
        }
        webView.addJavascriptInterface(AndroidLocalBridge(), "AndroidBridge")
        setContentView(webView)
        webView.loadUrl("file:///android_asset/www/index.html")

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (alarmRingingLocked) {
                    Toast.makeText(this@MainActivity, "กรุณาทำภารกิจให้สำเร็จก่อนปิดเสียงปลุก", Toast.LENGTH_SHORT).show()
                } else if (webView.canGoBack()) {
                    webView.goBack()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })

        handleAlarmIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleAlarmIntent(intent)
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.removeJavascriptInterface("AndroidBridge")
            webView.destroy()
        }
        super.onDestroy()
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun handleAlarmIntent(intent: Intent?) {
        val id = intent?.getIntExtra(EXTRA_TRIGGER_ALARM_ID, -1) ?: -1
        if (id != -1) {
            if (pageLoaded) dispatchAlarmToPage(id) else pendingAlarmId = id
        }
    }

    private fun dispatchAlarmToPage(alarmId: Int) {
        if (!::webView.isInitialized) return
        webView.post {
            webView.evaluateJavascript("window.triggerNativeAlarm && window.triggerNativeAlarm($alarmId);", null)
        }
    }

    inner class AndroidLocalBridge {

        @JavascriptInterface
        fun saveStateToFile(jsonData: String): Boolean = runCatching {
            val parsed = JSONObject(jsonData)
            val target = File(filesDir, DATA_FILE_NAME)
            val temp = File(filesDir, "$DATA_FILE_NAME.tmp")
            temp.writeText(parsed.toString(), Charsets.UTF_8)
            if (target.exists() && !target.delete()) error("ไม่สามารถแทนที่ไฟล์ข้อมูลเดิมได้")
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            true
        }.getOrDefault(false)

        @JavascriptInterface
        fun loadStateFromFile(): String = runCatching {
            val file = File(filesDir, DATA_FILE_NAME)
            if (file.exists()) file.readText(Charsets.UTF_8) else ""
        }.getOrDefault("")

        @JavascriptInterface
        fun getLocalFileInfo(): String {
            val file = File(filesDir, DATA_FILE_NAME)
            val sizeKb = if (file.exists()) String.format("%.1f KB", file.length() / 1024.0) else "0 KB"
            return "${file.name} ($sizeKb)"
        }

        @JavascriptInterface
        fun exportBackupFile() {
            runOnUiThread { exportBackupLauncher.launch("tuen_therd_backup.json") }
        }

        @JavascriptInterface
        fun importBackupFile() {
            runOnUiThread { importBackupLauncher.launch(arrayOf("application/json", "text/json", "*/*")) }
        }

        @JavascriptInterface
        fun setAlarmRingingLock(locked: Boolean) {
            alarmRingingLocked = locked
        }

        @JavascriptInterface
        fun scheduleAlarms(alarmsJson: String) {
            runCatching { AlarmScheduler.replaceAll(this@MainActivity, alarmsJson) }
                .onFailure { runOnUiThread { Toast.makeText(this@MainActivity, "ตั้งเวลาปลุกไม่สำเร็จ: ${it.message}", Toast.LENGTH_LONG).show() } }
        }
    }
}
