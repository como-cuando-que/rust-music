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
import java.util.Locale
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

    @Volatile
    private var cachedTagNotes: Pair<String, String>? = null

    private const val LOCAL_CURRENT_NOTES_ES = """Añadido
• Diálogo de novedades de la versión actual dentro de la app (Ajustes → Acerca de).
• Enlace directo al changelog completo en GitHub (CHANGELOG.es.md / CHANGELOG.md según el idioma del dispositivo).
• Lectura localizada y limpia de las notas de lanzamiento en el actualizador de Acerca de y en el aviso automático al abrir la app."""

    private const val LOCAL_CURRENT_NOTES_EN = """Added
• In-app release notes dialog for the current version (Settings → About).
• Direct link to the full changelog on GitHub (CHANGELOG.md / CHANGELOG.es.md based on device locale).
• Clean localized release-notes formatting in both the About updater card and the startup auto-update dialog."""

    /**
     * Extracts the localized portion (Spanish <details> block or English main notes)
     * from a bilingual GitHub Release Markdown body and cleans Markdown/HTML tokens
     * for crisp plain-text rendering inside Compose dialogs and cards.
     */
    fun formatLocalizedReleaseNotes(
        rawMarkdown: String,
        preferSpanish: Boolean = Locale.getDefault().language.startsWith("es", ignoreCase = true)
    ): String {
        val normalized = rawMarkdown.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return ""

        val detailsRegex = Regex("""<details[^>]*>([\s\S]*?)</details>""", RegexOption.IGNORE_CASE)
        val summaryRegex = Regex("""<summary[^>]*>[\s\S]*?</summary>""", RegexOption.IGNORE_CASE)

        val selectedSection = if (preferSpanish) {
            val esBlock = detailsRegex.findAll(normalized)
                .map { it.groupValues[1] }
                .firstOrNull { block ->
                    block.contains("Español", ignoreCase = true) ||
                        block.contains("Spanish", ignoreCase = true)
                }
                ?: detailsRegex.find(normalized)?.groupValues?.getOrNull(1)
            if (esBlock != null) {
                esBlock.replace(summaryRegex, "")
            } else {
                stripReleaseFooter(normalized)
            }
        } else {
            stripReleaseFooter(normalized.replace(detailsRegex, ""))
        }

        return cleanMarkdownForDisplay(selectedSection)
    }

    private fun stripReleaseFooter(text: String): String {
        var cut = text
        val footerMarkers = listOf(
            "\n## Download & Checksum",
            "\n## Descarga y verificación",
            "\n## Download",
            "\n**Full Changelog:**",
            "\n**Changelog completo:**"
        )
        for (marker in footerMarkers) {
            val idx = cut.indexOf(marker, ignoreCase = true)
            if (idx >= 0) {
                cut = cut.substring(0, idx)
            }
        }
        return cut.trimEnd().removeSuffix("---").trim()
    }

    private fun cleanMarkdownForDisplay(text: String): String {
        var s = text
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(Regex("""</?(?:strong|em|b|i|p|div|span)[^>]*>""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^>\s*\[!(?:TIP|NOTE|IMPORTANT|WARNING|CAUTION)\]\s*$""", RegexOption.MULTILINE), "")
            .replace(Regex("""^>\s?""", RegexOption.MULTILINE), "")
            .replace(Regex("""^#{1,6}\s+(.+)$""", RegexOption.MULTILINE), "$1")
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace("**", "")
            .replace("__", "")
            .replace("`", "")
            .replace(Regex("""^(\s*)[-*]\s+""", RegexOption.MULTILINE), "$1• ")
            .replace(Regex("""^-{3,}\s*$""", RegexOption.MULTILINE), "")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
        // Drop any accidental duplicate horizontal whitespace on blank lines
        s = s.lines().joinToString("\n") { it.trimEnd() }.replace(Regex("""\n{3,}"""), "\n\n").trim()
        return s
    }

    /**
     * Fetches and formats the release notes for [tagName] from GitHub Releases.
     * Returns Pair(formattedNotes, fromRemote). Falls back to bundled current-version notes if offline.
     */
    suspend fun fetchReleaseNotesForTag(
        tagName: String = "v${BuildConfig.VERSION_NAME}",
        repo: String = BuildConfig.GITHUB_REPO
    ): Pair<String, Boolean> = withContext(Dispatchers.IO) {
        val preferSpanish = Locale.getDefault().language.startsWith("es", ignoreCase = true)
        cachedTagNotes?.takeIf { it.first == tagName }?.let {
            return@withContext it.second to true
        }
        val remoteNotes = runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases/tags/$tagName")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RustMusic/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val rawNotes = JSONObject(body).optString("body").trim()
                val formatted = formatLocalizedReleaseNotes(rawNotes, preferSpanish)
                formatted.ifBlank { null }
            }
        }.getOrNull()

        if (!remoteNotes.isNullOrBlank()) {
            cachedTagNotes = tagName to remoteNotes
            remoteNotes to true
        } else {
            val fallback = if (preferSpanish) LOCAL_CURRENT_NOTES_ES else LOCAL_CURRENT_NOTES_EN
            fallback to false
        }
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
