package com.rfm.stickermaker

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge

class MainActivity : ComponentActivity() {
    @Suppress("DEPRECATION")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // --- Debug: يعرض سبب آخر وقوع (امسح البلوك ده بعد ما التطبيق يشتغل) ---
        val dbg = getSharedPreferences("dbg", MODE_PRIVATE)
        val last = dbg.getLong("last", 0L)
        val sb = StringBuilder()
        val crash = java.io.File(filesDir, "crash.txt")
        if (crash.exists()) { sb.append("JAVA CRASH:\n").append(crash.readText()).append("\n\n"); crash.delete() }
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                val am = getSystemService(android.app.ActivityManager::class.java)
                var maxT = last
                am.getHistoricalProcessExitReasons(packageName, 0, 3).forEach {
                    if (it.timestamp > last) {
                        if (it.reason in 4..7) { // crash, native crash, ANR, init failure
                            sb.append("EXIT reason=${it.reason} status=${it.status}\ndesc=${it.description}\n\n")
                        }
                        if (it.timestamp > maxT) maxT = it.timestamp
                    }
                }
                dbg.edit().putLong("last", maxT).apply()
            } catch (_: Throwable) {}
        }
        if (sb.isNotEmpty()) {
            setContentView(android.widget.ScrollView(this).apply {
                addView(android.widget.TextView(this@MainActivity).apply {
                    text = sb.toString(); textSize = 11f; setTextIsSelectable(true); setPadding(24, 48, 24, 24)
                })
            })
            return
        }
        // --- نهاية بلوك الـ Debug ---

        enableEdgeToEdge()
        Prefs.init(this); Store.init(this)
        val shared = mutableListOf<Uri>()
        if (intent?.action == Intent.ACTION_SEND) (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { shared.add(it) }
        if (intent?.action == Intent.ACTION_SEND_MULTIPLE) intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { shared.addAll(it) }
        setContent { AppTheme { val intro = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }; if (intro.value) SplashScreen { intro.value = false } else AppRoot(shared.take(20)) } }
    }
}
