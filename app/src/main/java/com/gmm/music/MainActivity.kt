package com.gmm.music

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.gmm.music.ui.LocalContainer
import com.gmm.music.ui.MusicRoot
import com.gmm.music.ui.theme.MusicTheme
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen() // must come before super.onCreate
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= 29) window.decorView.isForceDarkAllowed = false
        val container = (application as MusicApp).container

        lifecycleScope.launch(Dispatchers.IO) {
            try {
                YoutubeDL.getInstance().init(applicationContext)
                FFmpeg.getInstance().init(applicationContext)

                Log.d("YoutubeDL", "Initialized")

                val status = YoutubeDL.getInstance().updateYoutubeDL(
                    applicationContext,
                    YoutubeDL.UpdateChannel.STABLE
                )

                Log.d("YoutubeDL", "Update result: $status")
                Log.d(
                    "YoutubeDL",
                    "yt-dlp version: ${YoutubeDL.getInstance().versionName(applicationContext)}"
                )

            } catch (e: Exception) {
                Log.e("YoutubeDL", "Initialization/update failed", e)
            }
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)

        setContent {
            val settings by container.settings.flow.collectAsStateWithLifecycle()
            CompositionLocalProvider(LocalContainer provides container) {
                MusicTheme(settings.themeMode, settings.glassQuality, settings.reducedMotion, settings.haptics) {
                    val ctx = LocalContext.current
                    LaunchedEffect(Unit) { container.player.messages.collect { Toast.makeText(ctx, it, Toast.LENGTH_SHORT).show() } }
                    MusicRoot()
                }
            }
        }
    }
}
