package com.ytmusic.rust.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ytmusic.rust.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.TimeUnit

data class ReleaseUpdateInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val releaseNotes: String,
    val htmlUrl: String,
    val apkDownloadUrl: String?,
    val apkFileName: String,
    val apkSizeBytes: Long
)

sealed class UpdateCheckResult {
    data class UpdateAvailable(val info: ReleaseUpdateInfo) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String, val latestTag: String?) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

object AppUpdater {
    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(60, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()
    }

    /**
     * Compares two SemVer strings (e.g. "v1.2.3" vs "1.2.3-beta.1").
     * Returns > 0 if [a] is newer than [b], 0 if equal, < 0 if older.
     */
    fun compareSemVer(a: String, b: String): Int {
        val (aCore, aPre) = splitSemVer(a)
        val (bCore, bPre) = splitSemVer(b)
        for (i in 0 until 3) {
            val diff = aCore[i] - bCore[i]
            if (diff != 0) return diff
        }
        return when {
            aPre == null && bPre == null -> 0
            aPre == null -> 1
            bPre == null -> -1
            else -> aPre.compareTo(bPre)
        }
    }

    private fun splitSemVer(raw: String): Pair<IntArray, String?> {
        val trimmed = raw.trim().removePrefix("v").removePrefix("V")
        val hyphenIdx = trimmed.indexOf('-')
        val corePart = if (hyphenIdx >= 0) trimmed.substring(0, hyphenIdx) else trimmed
        val prePart = if (hyphenIdx >= 0) trimmed.substring(hyphenIdx + 1).ifBlank { null } else null
        val nums = corePart.split(".")
        val arr = IntArray(3) { idx ->
            nums.getOrNull(idx)?.takeWhile { it.isDigit() }?.toIntOrNull() ?: 0
        }
        return arr to prePart
    }

    suspend fun checkForUpdates(
        currentVersion: String = BuildConfig.VERSION_NAME,
        repo: String = BuildConfig.GITHUB_REPO
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RustMusic/$currentVersion")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (resp.code == 404) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion, null)
                }
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("Error HTTP ${resp.code} al consultar GitHub")
                }
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                if (tagName.isBlank()) {
                    return@withContext UpdateCheckResult.UpToDate(currentVersion, null)
                }
                val title = json.optString("name").ifBlank { "Rust Music $tagName" }
                val notes = json.optString("body").trim()
                val htmlUrl = json.optString("html_url").ifBlank { "https://github.com/$repo/releases" }

                var apkUrl: String? = null
                var apkName = "RustMusic-$tagName.apk"
                var apkSize = 0L
                val assets = json.optJSONArray("assets")
                if (assets != null) {
                    for (i in 0 until assets.length()) {
                        val asset = assets.optJSONObject(i) ?: continue
                        val name = asset.optString("name")
                        if (name.endsWith(".apk", ignoreCase = true)) {
                            apkUrl = asset.optString("browser_download_url").ifBlank { null }
                            apkName = name
                            apkSize = asset.optLong("size", 0L)
                            break
                        }
                    }
                }

                val versionClean = tagName.removePrefix("v").removePrefix("V")
                if (compareSemVer(tagName, currentVersion) > 0) {
                    UpdateCheckResult.UpdateAvailable(
                        ReleaseUpdateInfo(
                            tagName = tagName,
                            versionName = versionClean,
                            title = title,
                            releaseNotes = notes,
                            htmlUrl = htmlUrl,
                            apkDownloadUrl = apkUrl,
                            apkFileName = apkName,
                            apkSizeBytes = apkSize
                        )
                    )
                } else {
                    UpdateCheckResult.UpToDate(currentVersion, tagName)
                }
            }
        }.getOrElse { err ->
            UpdateCheckResult.Error(err.message ?: "No se pudo comprobar actualizaciones")
        }
    }

    suspend fun downloadApk(
        context: Context,
        info: ReleaseUpdateInfo,
        onProgress: (fraction: Float, downloadedBytes: Long, totalBytes: Long) -> Unit
    ): Result<File> = withContext(Dispatchers.IO) {
        runCatching {
            val url = info.apkDownloadUrl ?: throw IllegalStateException("Esta versión no incluye un APK adjunto")
            val dir = File(context.cacheDir, "updates").apply {
                mkdirs()
                listFiles()?.filter { it.extension.equals("apk", ignoreCase = true) }?.forEach { it.delete() }
            }
            val safeName = info.apkFileName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val target = File(dir, safeName)

            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "RustMusic/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) {
                    throw IllegalStateException("Error HTTP ${resp.code} al descargar el APK")
                }
                val body = resp.body ?: throw IllegalStateException("Respuesta vacía al descargar el APK")
                val total = if (body.contentLength() > 0L) body.contentLength() else info.apkSizeBytes
                var downloaded = 0L
                val buf = ByteArray(32 * 1024)
                var lastReportMs = 0L

                body.byteStream().use { input ->
                    FileOutputStream(target).use { output ->
                        while (true) {
                            val read = input.read(buf)
                            if (read <= 0) break
                            output.write(buf, 0, read)
                            downloaded += read
                            val now = System.currentTimeMillis()
                            if (now - lastReportMs >= 100L) {
                                lastReportMs = now
                                val frac = if (total > 0L) (downloaded.toFloat() / total.toFloat()).coerceIn(0f, 1f) else -1f
                                withContext(Dispatchers.Main) {
                                    onProgress(frac, downloaded, total)
                                }
                            }
                        }
                    }
                }
                withContext(Dispatchers.Main) {
                    onProgress(1f, downloaded, total.coerceAtLeast(downloaded))
                }
            }
            target
        }
    }

    fun canInstallPackages(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.packageManager.canRequestPackageInstalls()
        } else {
            true
        }

    fun openUnknownSourcesSettings(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:${context.packageName}")
            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    }

    fun launchApkInstaller(context: Context, apkFile: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }
}
