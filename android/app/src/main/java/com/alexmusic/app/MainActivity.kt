package com.alexmusic.app

import android.app.DownloadManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import com.alexmusic.app.ui.MainScaffold
import com.alexmusic.app.ui.theme.AlexMusicTheme
import com.alexmusic.app.update.UpdateDialog
import com.alexmusic.app.update.UpdateInfo
import com.alexmusic.app.update.UpdateManager
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val updateInfo = mutableStateOf<UpdateInfo?>(null)
    private var pendingDownloadId = -1L
    private var updateReceiver: BroadcastReceiver? = null

    // Разрешение на уведомление (Android 13+): без него не будет плашки
    // плеера в шторке/локскрине с кнопками переключения треков.
    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestNotificationPermissionIfNeeded()
        registerUpdateReceiver()

        setContent {
            AlexMusicTheme {
                MainScaffold(modifier = Modifier.fillMaxSize())
                updateInfo.value?.let { info ->
                    UpdateDialog(
                        info = info,
                        onInstall = {
                            pendingDownloadId = UpdateManager.startDownload(this, info)
                            updateInfo.value = null
                        },
                        onDismiss = { updateInfo.value = null }
                    )
                }
            }
        }

        // Проверка обновлений на GitHub — в фоне, не блокирует запуск.
        lifecycleScope.launch {
            val latest = UpdateManager.fetchLatest()
            if (latest != null) updateInfo.value = latest
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun registerUpdateReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                if (intent?.action != DownloadManager.ACTION_DOWNLOAD_COMPLETE) return
                val id = intent.getLongExtra(DownloadManager.EXTRA_DOWNLOAD_ID, -1L)
                if (id != -1L && id == pendingDownloadId) {
                    UpdateManager.install(this@MainActivity, id)
                }
            }
        }
        updateReceiver = receiver
        val filter = IntentFilter(DownloadManager.ACTION_DOWNLOAD_COMPLETE)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(receiver, filter)
        }
    }

    override fun onDestroy() {
        updateReceiver?.let { runCatching { unregisterReceiver(it) } }
        updateReceiver = null
        super.onDestroy()
    }
}
