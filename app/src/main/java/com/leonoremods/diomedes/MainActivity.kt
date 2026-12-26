package com.leonoremods.diomedes

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.core.content.ContextCompat
import com.leonoremods.diomedes.data.SecureSettings
import com.leonoremods.diomedes.ui.DiomedesApp
import com.leonoremods.diomedes.voice.VoiceController

class MainActivity : ComponentActivity() {
    private lateinit var secureSettings: SecureSettings
    private lateinit var voiceController: VoiceController

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        secureSettings = SecureSettings(this)
        voiceController = VoiceController(this)

        setContent {
            var audioGranted by remember {
                mutableStateOf(ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
            }
            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { audioGranted = it }
            val notificationLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { }

            LaunchedEffect(Unit) {
                if (android.os.Build.VERSION.SDK_INT >= 33 &&
                    ContextCompat.checkSelfPermission(this@MainActivity, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }
            }

            DiomedesApp(
                settings = secureSettings,
                voiceController = voiceController,
                audioPermissionGranted = audioGranted,
                requestAudioPermission = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) }
            )
        }
    }

    override fun onStart() {
        super.onStart()
        com.leonoremods.diomedes.core.Assistant.appVisible = true
    }

    override fun onStop() {
        com.leonoremods.diomedes.core.Assistant.appVisible = false
        super.onStop()
    }

    override fun onDestroy() {
        if (::voiceController.isInitialized) voiceController.destroy()
        super.onDestroy()
    }
}
