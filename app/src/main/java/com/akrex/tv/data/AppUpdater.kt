package com.akrex.tv.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.akrex.tv.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

data class UpdateInfo(
    val versionName: String,
    val versionCode: Int,
    val apkUrl: String,
    val notes: String?,
)

/**
 * Uygulama içi güncelleme: GitHub Releases'taki update.json dosyasını okur,
 * daha yeni sürüm varsa APK'yı indirir ve Android kurulum ekranını açar.
 * Tüm sürümler aynı anahtarla imzalandığı için mevcut uygulamanın üzerine kurulur (silmeye gerek yok).
 */
object AppUpdater {
    private const val LATEST_API = "https://api.github.com/repos/hknkaradogan-cpu/Akrextv/releases/latest"

    suspend fun check(): UpdateInfo? = withContext(Dispatchers.IO) {
        val release = JSONObject(get(LATEST_API))
        val assets = release.optJSONArray("assets") ?: return@withContext null
        var updateJsonUrl: String? = null
        val apkByName = mutableMapOf<String, String>()
        for (i in 0 until assets.length()) {
            val a = assets.getJSONObject(i)
            val name = a.optString("name")
            val url = a.optString("browser_download_url")
            if (name == "update.json") updateJsonUrl = url
            if (name.endsWith(".apk")) apkByName[name] = url
        }
        val meta = JSONObject(get(updateJsonUrl ?: return@withContext null))
        val code = meta.optInt("versionCode", 0)
        if (code <= BuildConfig.VERSION_CODE) return@withContext null
        val apkName = if (BuildConfig.DEBUG) meta.optString("debugApk") else meta.optString("releaseApk")
        val apkUrl = apkByName[apkName] ?: return@withContext null
        UpdateInfo(
            versionName = meta.optString("versionName", release.optString("tag_name")),
            versionCode = code,
            apkUrl = apkUrl,
            notes = release.optString("body").takeIf { it.isNotBlank() }?.take(600),
        )
    }

    /** APK'yı indirir; ilerleme 0..1 arası bildirilir. */
    suspend fun download(context: Context, info: UpdateInfo, onProgress: (Float) -> Unit): File =
        withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "updates").apply { mkdirs() }
            dir.listFiles()?.forEach { it.delete() }
            val target = File(dir, "AkrexTV-${info.versionName}.apk")
            val conn = open(info.apkUrl)
            try {
                val total = conn.contentLengthLong.takeIf { it > 0 } ?: -1L
                conn.inputStream.use { input ->
                    target.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n)
                            done += n
                            if (total > 0) onProgress(done.toFloat() / total)
                        }
                    }
                }
            } finally {
                conn.disconnect()
            }
            require(target.length() > 1_000_000) { "İndirilen dosya eksik" }
            target
        }

    /** Bilinmeyen kaynak izni gerekiyorsa false döner (izin ekranı açılır). */
    fun canInstall(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()

    fun openInstallPermission(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    fun install(context: Context, apk: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apk)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }

    private fun open(url: String): HttpURLConnection {
        var current = url
        repeat(6) {
            val c = (URL(current).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15_000
                readTimeout = 30_000
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", "AkrexTV/${BuildConfig.VERSION_NAME}")
            }
            val code = c.responseCode
            if (code in 300..399) {
                current = c.getHeaderField("Location") ?: error("Yönlendirme hatası")
                c.disconnect()
            } else if (code == 200) {
                return c
            } else {
                c.disconnect(); error("HTTP $code")
            }
        }
        error("Çok fazla yönlendirme")
    }

    private fun get(url: String): String {
        val c = open(url)
        return try { c.inputStream.bufferedReader().use { it.readText() } } finally { c.disconnect() }
    }
}
