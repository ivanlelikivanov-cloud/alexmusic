package com.alexmusic.app

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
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

    // Обновление, ожидающее разрешения «Установка из неизвестных источников»:
    // после возврата из настроек сразу начинаем скачивание.
    private val pendingInstallInfo = mutableStateOf<UpdateInfo?>(null)

    // Прогресс загрузки: null — не качаем.
    private val downloadProgress = mutableStateOf<Float?>(null)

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
                downloadProgress.value?.let { p ->
                    AlertDialog(
                        onDismissRequest = { },
                        title = { Text("Загрузка обновления") },
                        text = { Text("${(p * 100).toInt()}%") },
                        confirmButton = { }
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
        }

        // Проверяем и при возврате в приложение: кто не закрывает приложение,
        // иначе о новой версии не узнает.
        checkForUpdate()
    }

    private fun checkForUpdate() {
        if (updateInfo.value != null || downloadProgress.value != null) return
        lifecycleScope.launch {
            val latest = UpdateManager.fetchLatest() ?: return@launch
            if (dismissedVersion == latest.version) return@launch
            updateInfo.value = latest
        }
    }

    /** Пользователь нажал «Обновить»: сначала проверяем право на установку. */
    private fun beginInstall(info: UpdateInfo) {
        if (!UpdateManager.canInstall(this)) {
            pendingInstallInfo.value = info
            updateInfo.value = null
            UpdateManager.openInstallPermissionSettings(this)
            return
        }
        downloadAndInstall(info)
    }

    private fun downloadAndInstall(info: UpdateInfo) {
        updateInfo.value = null
        downloadProgress.value = 0f
        lifecycleScope.launch {
            val apk = UpdateManager.download(this@MainActivity, info) { p ->
                downloadProgress.value = p
            }
            if (apk == null) {
                downloadProgress.value = null
                // Скачать не удалось — вернём диалог, чтобы можно было повторить.
                updateInfo.value = info
                return@launch
            }
            downloadProgress.value = null
            UpdateManager.install(this@MainActivity, apk)
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(
                android.Manifest.permission.POST_NOTIFICATIONS
            )
        }
    }
}
