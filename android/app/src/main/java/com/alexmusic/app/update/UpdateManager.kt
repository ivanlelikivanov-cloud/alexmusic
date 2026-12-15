package com.alexmusic.app.update

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import android.widget.Toast
import com.alexmusic.app.BuildConfig
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

data class UpdateInfo(
    val version: String,
    val apkUrl: String,
    val notes: String,
    /** Обычная ссылка на файл — работает, если репозиторий публичный. */
    val apkFallbackUrl: String = ""
)

/**
 * Онлайн-обновление через GitHub Releases.
 *
 * Работает в двух режимах:
 *  - репозиторий публичный: релиз и APK доступны анонимно (токен не нужен);
 *  - репозиторий приватный: запросы идут с токеном только на api.github.com,
 *    а APK качается по API-адресу ассета (Accept: application/octet-stream).
 *
 * Установка — через PackageInstaller, ставится поверх, подпись не меняется.
 */
object UpdateManager {
    private const val TAG = "AlexMusicUpdate"
    private const val REPO = "ivanlelikivanov-cloud/alexmusic"
    private const val API = "https://api.github.com/repos/$REPO/releases/latest"

    private val client = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .addInterceptor { chain ->
            val request = chain.request()
            // Токен — только для api.github.com. Хранилище файлов после редиректа
            // (objects.githubusercontent.com) токен не принимает и отвечает 400.
            val outgoing = if (
                request.url.host == "api.github.com" && BuildConfig.UPDATE_TOKEN.isNotBlank()
            ) {
                request.newBuilder()
                    .header("Authorization", "Bearer ${BuildConfig.UPDATE_TOKEN}")
                    .build()
            } else {
                request
            }
            chain.proceed(outgoing)
        }
        .build()

    private val json = Json { ignoreUnknownKeys = true }

    suspend fun fetchLatest(): UpdateInfo? = withContext(Dispatchers.IO) {
        try {
            val request = Request.Builder()
                .url(API)
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "AlexMusic")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "latest: HTTP ${response.code}")
                    return@withContext null
                }
                val text = response.body?.string() ?: return@withContext null
                val root = json.parseToJsonElement(text).jsonObject
                val tag = root["tag_name"]?.jsonPrimitive?.content?.removePrefix("v")
                    ?: return@withContext null
                val notes = root["body"]?.jsonPrimitive?.content.orEmpty()
                val asset = root["assets"]?.jsonArray
                    ?.mapNotNull { it as? JsonObject }
                    ?.firstOrNull {
                        it["name"]?.jsonPrimitive?.content?.endsWith(".apk", true) == true
                    } ?: return@withContext null
                val assetApi = asset["url"]?.jsonPrimitive?.content
                val browserUrl = asset["browser_download_url"]?.jsonPrimitive?.content
                val apkUrl = assetApi ?: browserUrl ?: return@withContext null
                if (!isNewer(tag, BuildConfig.VERSION_NAME)) return@withContext null
                UpdateInfo(
                    version = tag,
                    apkUrl = apkUrl,
                    notes = notes.trim().take(600),
                    apkFallbackUrl = browserUrl.orEmpty()
                )
            }
        } catch (e: Exception) {
            Log.w(TAG, "latest failed: $e")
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

    fun canInstall(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openInstallPermissionSettings(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        runCatching {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:${context.packageName}")
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }.onFailure {
            Toast.makeText(
                context,
                "Разрешите установку приложений для AlexMusic",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    // --- Загрузка ---

    /** Качает APK в cache/updates. @return файл или null при ошибке. */
    suspend fun download(
        context: Context,
        info: UpdateInfo,
        onProgress: (Float) -> Unit
    ): File? = withContext(Dispatchers.IO) {
        val dir = File(context.cacheDir, "updates")
        runCatching {
            dir.mkdirs()
            dir.listFiles()?.forEach { it.delete() }
        }
        val file = File(dir, "alexmusic-${info.version}.apk")

        // Сначала API-ассет (нужен для приватного репо), затем обычная ссылка
        // (если репозиторий публичный или токен истёк).
        val urls = listOf(info.apkUrl, info.apkFallbackUrl)
            .filter { it.isNotBlank() }
            .distinct()
        for (url in urls) {
            if (fetchTo(url, file, onProgress)) return@withContext file
        }
        Log.w(TAG, "download failed for ${info.version}")
        file.delete()
        null
    }

    private fun fetchTo(url: String, file: File, onProgress: (Float) -> Unit): Boolean {
        try {
            val request = Request.Builder()
                .url(url)
                .header("Accept", "application/octet-stream")
                .header("User-Agent", "AlexMusic")
                .build()
            client.newCall(request).execute().use { response ->
                if (!response.isSuccessful) {
                    Log.w(TAG, "apk: HTTP ${response.code} $url")
                    return false
                }
                val body = response.body ?: return false
                val total = body.contentLength()
                body.byteStream().use { input ->
                    file.outputStream().use { out ->
                        val buf = ByteArray(128 * 1024)
                        var done = 0L
                        var last = 0L
                        while (true) {
                            val read = input.read(buf)
                            if (read < 0) break
                            out.write(buf, 0, read)
                            done += read
                            if (total > 0 && done - last > 512 * 1024) {
                                last = done
                                onProgress((done.toFloat() / total).coerceIn(0f, 1f))
                            }
                        }
                    }
                }
            }
            if (file.length() < 1024) {
                Log.w(TAG, "apk too small: ${file.length()}")
                file.delete()
                return false
            }
            onProgress(1f)
            return true
        } catch (e: Exception) {
            Log.w(TAG, "download failed ($url): $e")
            file.delete()
            return false
        }
    }

    // --- Установка ---

    private val pending = ConcurrentHashMap<Int, CompletableDeferred<Boolean>>()

    suspend fun install(context: Context, apk: File): Boolean {
        val installer = context.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(
            PackageInstaller.SessionParams.MODE_FULL_INSTALL
        ).apply {
            setAppPackageName(context.packageName)
            setSize(apk.length())
            // Android 12+: обновление без подтверждения, если ставили мы сами.
            if (Build.VERSION.SDK_INT >= 31) {
                setRequireUserAction(PackageInstaller.SessionParams.USER_ACTION_NOT_REQUIRED)
            }
        }
        val id = installer.createSession(params)
        val result = CompletableDeferred<Boolean>()
        pending[id] = result
        try {
            installer.openSession(id).use { session ->
                session.openWrite("base.apk", 0, apk.length()).use { out ->
                    apk.inputStream().use { it.copyTo(out, 128 * 1024) }
                    session.fsync(out)
                }
                val intent = Intent(context, InstallReceiver::class.java)
                    .putExtra(InstallReceiver.EXTRA_SESSION, id)
                val pi = PendingIntent.getBroadcast(
                    context, id, intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_MUTABLE
                )
                session.commit(pi.intentSender)
            }
        } catch (e: Exception) {
            Log.w(TAG, "install: $e")
            pending.remove(id)
            return false
        }
        runCatching { apk.delete() }
        // Ответ установщика может не прийти, если пользователь отменил подтверждение.
        return withTimeoutOrNull(10 * 60_000L) { result.await() } ?: false.also { pending.remove(id) }
    }

    internal fun onInstallResult(sessionId: Int, ok: Boolean) {
        pending.remove(sessionId)?.complete(ok)
    }
}

/** Ответ PackageInstaller: просит подтверждение у пользователя или сообщает результат. */
class InstallReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_SESSION, -1)
        when (val status = intent.getIntExtra(
            PackageInstaller.EXTRA_STATUS,
            PackageInstaller.STATUS_FAILURE
        )) {
            PackageInstaller.STATUS_PENDING_USER_ACTION -> {
                val confirm = if (Build.VERSION.SDK_INT >= 33) {
                    intent.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_INTENT)
                }
                if (confirm != null) {
                    confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(confirm) }
                        .onFailure { Log.w("AlexMusicUpdate", "confirm: ${it.message}") }
                }
            }
            PackageInstaller.STATUS_SUCCESS -> UpdateManager.onInstallResult(id, true)
            else -> {
                val msg = intent.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE).orEmpty()
                Log.w("AlexMusicUpdate", "install failed: $status $msg")
                val text = when {
                    "INCOMPATIBLE" in msg.uppercase() ->
                        "Подпись другая — удалите AlexMusic и установите снова"
                    msg.isNotBlank() -> "Обновление не установлено: $msg"
                    else -> "Обновление не установлено ($status)"
                }
                Toast.makeText(context, text, Toast.LENGTH_LONG).show()
                UpdateManager.onInstallResult(id, false)
            }
        }
    }

    companion object {
        const val EXTRA_SESSION = "session"
    }
}

/** После самообновления процесс убивается — открываем AlexMusic заново. */
class UpdatedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_MY_PACKAGE_REPLACED) return
        try {
            context.startActivity(
                Intent(context, com.alexmusic.app.MainActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        } catch (e: Exception) {
            Log.w("AlexMusicUpdate", "relaunch failed: $e")
        }
    }
}
