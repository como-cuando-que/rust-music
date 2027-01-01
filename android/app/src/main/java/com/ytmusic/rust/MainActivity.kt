package com.ytmusic.rust

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import com.ytmusic.rust.playback.PlaybackController
import com.ytmusic.rust.ui.YtMusicRoot
import com.ytmusic.rust.ui.theme.YtMusicTheme

class MainActivity : ComponentActivity() {

    private lateinit var playbackController: PlaybackController

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* playback works either way */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Request highest available display refresh rate (e.g. 120 Hz)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            runCatching {
                val maxMode = display?.supportedModes?.maxByOrNull { it.refreshRate }
                if (maxMode != null) {
                    window.attributes = window.attributes.apply {
                        preferredDisplayModeId = maxMode.modeId
                    }
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }

        playbackController = PlaybackController(this, YtMusicApp.engine)
        playbackController.connect()

        setContent {
            YtMusicTheme {
                YtMusicRoot(
                    engine = YtMusicApp.engine,
                    controller = playbackController
                )
            }
        }
    }

    override fun onDestroy() {
        playbackController.release()
        super.onDestroy()
    }
}
