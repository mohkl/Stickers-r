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
        enableEdgeToEdge()
        Prefs.init(this); Store.init(this)
        val shared = mutableListOf<Uri>()
        if (intent?.action == Intent.ACTION_SEND) (intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM))?.let { shared.add(it) }
        if (intent?.action == Intent.ACTION_SEND_MULTIPLE) intent.getParcelableArrayListExtra<Uri>(Intent.EXTRA_STREAM)?.let { shared.addAll(it) }
        setContent { AppTheme { val intro = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(true) }; if (intro.value) SplashScreen { intro.value = false } else AppRoot(shared.take(20)) } }
    }
}
