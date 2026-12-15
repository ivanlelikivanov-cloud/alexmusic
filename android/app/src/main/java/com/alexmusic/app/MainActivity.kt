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
    private var updateReceiver: BroadcastReceiver? = null

    // Обновление, ожидающее разрешения «Установка из неизвестных источников»:
    // после возврата из настроек сразу начинаем загрузку.
    private val pendingInstallInfo = mutableStateOf<UpdateInfo?>(null)

    // id загрузки, который ждём для установки после выдачи разрешения.
    private var blockedDownloadId = -1L

    // Версию, которую пользователь отклонил кнопкой «Позже», не показываем
    // повторно до следующего запуска.
    private var dismissedVersion: String? = null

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
                        onInstall = { beginInstall(info) },
                        onDismiss = {
                            dismissedVersion = info.version
                            updateInfo.value = null
                        }
                    )
                }
            }
        }

        // Проверка обновлений на GitHub — в фоне, не блокирует запуск.
        checkForUpdate()
    }

    override fun onResume() {
        super.onResume()

        // Пользователь вернулся из настроек «Установка неизвестных приложений».
        val pending = pendingInstallInfo.value
        if (pending != null && UpdateManager.canInstall(this)) {
            pendingInstallInfo.value = null
            downloadAndInstall(pending)
        } else if (blockedDownloadId != -1L && UpdateManager.canInstall(this)) {
            // APK уже скачан, не хватало только разрешения — ставим.
            val id = blockedDownloadId
            blockedDownloadId = -1L
            UpdateManager.install(this, id)
        }

        // Проверяем и при возврате в приложение: кто не закрывает приложение,
        // иначе о новой версии не узнает.
        checkForUpdate()
    }

    private fun checkForUpdate() {
        if (updateInfo.value != null) return
        lifecycleScope.launch {
            val latest = UpdateManager.fetchLatest() ?: return@launch
            if (dismissedVersion == latest.version) return@launch
            updateInfo.value = latest
        }
    }

    /** Пользователь нажал «Обновить»: сначала проверяем право на установку. */
    private fun beginInstall(info: UpdateInfo) {
        if (!UpdateManager.canInstall(this)) {
            // Без разрешения скачивание бесполезно — установщик просто не
            // откроется. Просим разрешить источник, затем качаем сами.
            pendingInstallInfo.value = info
            updateInfo.value = null
            UpdateManager.openInstallPermissionSettings(this)
            return
        }
        downloadAndInstall(info)
    }

    private fun downloadAndInstall(info: UpdateInfo) {
        val id = UpdateManager.startDownload(this, info)
        UpdateManager.savePendingDownloadId(this, id)
        updateInfo.value = null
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
                val expected = UpdateManager.pendingDownloadId(this@MainActivity)
                if (id == -1L || id != expected) return

                if (!UpdateManager.canInstall(this@MainActivity)) {
                    // Разрешения нет — сохраняем id и открываем настройки,
                    // установка доделается в onResume после возврата.
                    blockedDownloadId = id
                    UpdateManager.openInstallPermissionSettings(this@MainActivity)
                    return
                }
                UpdateManager.clearPendingDownloadId(this@MainActivity)
                UpdateManager.install(this@MainActivity, id)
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
