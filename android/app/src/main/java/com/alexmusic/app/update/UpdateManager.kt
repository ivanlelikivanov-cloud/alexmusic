package com.alexmusic.app.update

import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import com.alexmusic.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val apkUrl: String,
    val notes: String
)

/**
 * Онлайн-обновление через GitHub Releases публичного репозитория.
 * Приложение само проверяет последний релиз, качает APK и ставит его поверх.
 */
object UpdateManager {
    private const val REPO = "ivanlelikivanov-cloud/alexmusic"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    // DownloadManager отдаёт APK асинхронно, а приложение может быть
    // пересоздано во время загрузки. id держим в SharedPreferences, иначе
    // после перезапуска установка никогда не запускается.
    private const val PREFS = "alexmusic_updates"
    private const val KEY_DOWNLOAD_ID = "pending_download_id"

    private val client = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(12, TimeUnit.SECONDS)
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AlexMusic")
                .apply {
                    // Репозиторий приватный: без токена GitHub отдаёт 404.
                    if (BuildConfig.UPDATE_TOKEN.isNotBlank()) {
                        header("Authorization", "Bearer ${BuildConfig.UPDATE_TOKEN}")
                    }
                }
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext null
                val text = response.body?.string() ?: return@withContext null
                val root = json.parseToJsonElement(text).jsonObject
                val tag = root["tag_name"]?.jsonPrimitive?.content?.removePrefix("v")
                    ?: return@withContext null
                val notes = root["body"]?.jsonPrimitive?.content.orEmpty()
                val asset = root["assets"]?.jsonArray
                    ?.mapNotNull { it.jsonObject }
                    ?.firstOrNull { it["name"]?.jsonPrimitive?.content?.endsWith(".apk") == true }
                val apkUrl = asset?.get("browser_download_url")?.jsonPrimitive?.content
                    ?: return@withContext null
                if (!isNewer(tag, BuildConfig.VERSION_NAME)) return@withContext null
                UpdateInfo(tag, apkUrl, notes.trim().take(600))
            }
        } catch (_: Exception) {
            null
        }
    }

    /** Сравнение версий по числам: 1.0.10 > 1.0.9. */
    private fun isNewer(remote: String, local: String): Boolean {
        fun parts(v: String) = v.split('.', '-', ' ').mapNotNull { it.toIntOrNull() }
        val r = parts(remote)
        val l = parts(local)
        if (r.isEmpty()) return false
        val n = maxOf(r.size, l.size)
        for (i in 0 until n) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }

    // --- Разрешение «Установка из неизвестных источников» ---

    /** Android 8+: без этого разрешения установка APK молча не запускается. */
    fun canInstall(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    /** Открываем экран «Установка неизвестных приложений» для нашего пакета. */
    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            context.startActivity(intent)
        }
    }

    // --- Персист id загрузки ---

    fun savePendingDownloadId(context: Context, id: Long) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putLong(KEY_DOWNLOAD_ID, id).apply()
    }

    fun pendingDownloadId(context: Context): Long =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getLong(KEY_DOWNLOAD_ID, -1L)

    fun clearPendingDownloadId(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_DOWNLOAD_ID).apply()
    }

    fun startDownload(context: Context, info: UpdateInfo): Long {
        val fileName = "alexmusic-${info.version}.apk"
        val request = DownloadManager.Request(Uri.parse(info.apkUrl))
            .setTitle("AlexMusic ${info.version}")
            .setDescription("Загрузка обновления")
            .setNotificationVisibility(
                DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED
            )
            .setDestinationInExternalFilesDir(
                context,
                Environment.DIRECTORY_DOWNLOADS,
                fileName
            )
            .setMimeType("application/vnd.android.package-archive")
            .addRequestHeader("User-Agent", "AlexMusic")
            .apply {
                // APK приватного релиза тоже отдаётся только с токеном.
                if (BuildConfig.UPDATE_TOKEN.isNotBlank()) {
                    addRequestHeader("Authorization", "Bearer ${BuildConfig.UPDATE_TOKEN}")
                }
            }
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        return dm.enqueue(request)
    }

    /** @return true, если интент установщика удалось запустить. */
    fun install(context: Context, downloadId: Long): Boolean {
        val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
        val uri: Uri = dm.getUriForDownloadedFile(downloadId) ?: return false
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}
