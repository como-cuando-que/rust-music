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

sealed class ReleaseNoteBlock {
    data class SectionHeading(val title: String) : ReleaseNoteBlock()
    data class BulletItem(val text: String) : ReleaseNoteBlock()
    data class Paragraph(val text: String) : ReleaseNoteBlock()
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
    private var cachedTagBlocks: Pair<String, List<ReleaseNoteBlock>>? = null

    private const val LOCAL_CURRENT_NOTES_ES = """### Añadido
- **Tarjeta destacada en Búsqueda:** nueva tarjeta `Resultado principal` adaptable al tema activo (*Original*, *Material You* o *Liquid Glass*) y botón **«Ver todo»** por categoría.
- **Selector de proveedores de letras instantáneo y progresivo:** abre al instante y actualiza cada fuente de forma independiente apenas responde, con caché en memoria por canción.

### Cambiado
- **Fluidez de letras a 60/120 Hz:** reloj de interpolación `withFrameNanos` sincronizado con el reproductor, barrido progresivo carácter por carácter con resplandor vocal en karaoke, escala GPU suave por línea y auto-scroll centrado que respeta el desplazamiento manual.
- **Búsqueda y relevancia mejoradas:** consulta paralela `All + Songs` en *Todo*, ranking insensible a tildes que prioriza coincidencias oficiales y penaliza ruido (*karaoke*, *8D*, *sped up*), filtro de podcasts/perfiles y descarga paralela `.ttml` + `.lrc` en LRC.red.
- **Carga instantánea de Biblioteca:** precarga de SQLite en `< 5 ms` + sincronización paralela de *Me gusta*, *Playlists* e *Historial* de Google al iniciar la app, con actualización optimista al marcar *Me gusta*.

### Corregido
- **Estabilidad de sugerencias al escribir:** altura fija en el buscador, transición limpia por *fade*, filas ancladas sin saltos verticales y resaltado del texto coincidente, además del parámetro corregido para el filtro *Playlists*."""

    private const val LOCAL_CURRENT_NOTES_EN = """### Added
- **Featured Top Result card in Search:** adaptive `Top Result` card (*Original*, *Material You*, or *Liquid Glass*) plus per-shelf **«Ver todo»** (*See all*) shortcuts.
- **Instant progressive lyrics provider picker:** opens immediately with all sources listed and updates each provider row independently as it responds, backed by per-track in-memory probe caching.

### Changed
- **60/120 Hz lyrics & syllable focus:** frame-rate interpolation (`withFrameNanos`) with instant seek detection, character-by-character smoothstep karaoke sweep with soft vocal glow, GPU line scaling without font-size layout jumps, and manual-scroll-aware centered auto-scrolling.
- **Smarter search & relevance ranking:** parallel `All + Songs` query in *All*, accent-insensitive relevance scoring that prioritizes official studio tracks and penalizes noise (*karaoke*, *8D*, *sped up*), non-music podcast/profile filtering, and parallel `.ttml` + `.lrc` fetching on LRC.red.
- **Zero-wait Library startup:** `< 5 ms` local SQLite pre-warm + concurrent Google *Likes*, *Playlists*, and *History* sync on app launch with optimistic *Like* updates.

### Fixed
- **Stable search suggestions while typing:** fixed search-bar vertical geometry, smooth fade transitions, slot-anchored suggestion rows with matched-text highlighting (eliminating upward layout jumps), and fixed InnerTube *Playlists* search filter parameter."""

    private fun extractLocalizedMarkdown(
        rawMarkdown: String,
        preferSpanish: Boolean
    ): String {
        val normalized = rawMarkdown.replace("\r\n", "\n").trim()
        if (normalized.isEmpty()) return ""

        val detailsRegex = Regex("""(?im)^[ \t]*<details\b[^>]*>[ \t]*\n([\s\S]*?)^[ \t]*</details>[ \t]*$""")
        val summaryRegex = Regex("""(?is)^\s*<summary\b[^>]*>[\s\S]*?</summary>\s*""")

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

        // Remove leading GitHub alert callout blocks (e.g. > [!TIP] / > [!NOTE])
        val alertHeaderRegex = Regex("""^>\s*\[!(?:TIP|NOTE|IMPORTANT|WARNING|CAUTION)\]\s*$""", RegexOption.IGNORE_CASE)
        val filteredLines = mutableListOf<String>()
        var skippingAlert = false
        for (line in selectedSection.lines()) {
            val trimmed = line.trim()
            if (alertHeaderRegex.matches(trimmed)) {
                skippingAlert = true
                continue
            }
            if (skippingAlert) {
                if (trimmed.startsWith(">")) {
                    continue
                } else if (trimmed.isEmpty()) {
                    skippingAlert = false
                    continue
                } else {
                    skippingAlert = false
                }
            }
            filteredLines.add(line)
        }

        val inlineCodeOrHtmlRegex = Regex(
            """(`[^`]+`)|</?(?:strong|em|b|i|p|div|span)[^>]*>""",
            RegexOption.IGNORE_CASE
        )

        return filteredLines.joinToString("\n")
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
            .replace(inlineCodeOrHtmlRegex) { match -> match.groups[1]?.value ?: "" }
            .replace(Regex("""\[([^\]]+)]\([^)]+\)"""), "$1")
            .replace(Regex("""^-{3,}\s*$""", RegexOption.MULTILINE), "")
            .trim()
    }

    /**
     * Parses a bilingual GitHub Release Markdown body into structured blocks
     * (section headings, bullet items, and paragraphs) preserving inline Markdown
     * for rich native Compose rendering.
     */
    fun parseLocalizedReleaseNotes(
        rawMarkdown: String,
        preferSpanish: Boolean = Locale.getDefault().language.startsWith("es", ignoreCase = true)
    ): List<ReleaseNoteBlock> {
        val md = extractLocalizedMarkdown(rawMarkdown, preferSpanish)
        if (md.isBlank()) return emptyList()

        val headingRegex = Regex("""^#{1,6}\s+(.+)$""")
        val bulletRegex = Regex("""^\s*[-*•]\s+(.+)$""")
        val wrapperHeadingRegex = Regex("""^(?:✨\s*)?(?:what'?s\s+new|novedades)\s*$""", RegexOption.IGNORE_CASE)

        val blocks = mutableListOf<ReleaseNoteBlock>()
        for (rawLine in md.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            val headingMatch = headingRegex.find(line)
            if (headingMatch != null) {
                val title = headingMatch.groupValues[1].trim()
                if (title.isNotEmpty() && !wrapperHeadingRegex.matches(title)) {
                    blocks.add(ReleaseNoteBlock.SectionHeading(title))
                }
                continue
            }
            val bulletMatch = bulletRegex.find(rawLine)
            if (bulletMatch != null) {
                val content = bulletMatch.groupValues[1].trim()
                if (content.isNotEmpty()) {
                    blocks.add(ReleaseNoteBlock.BulletItem(content))
                }
                continue
            }
            val cleaned = line.removePrefix(">").trim()
            if (cleaned.isNotEmpty()) {
                blocks.add(ReleaseNoteBlock.Paragraph(cleaned))
            }
        }
        return blocks
    }

    /**
     * Extracts the localized portion (Spanish <details> block or English main notes)
     * from a bilingual GitHub Release Markdown body and cleans Markdown/HTML tokens
     * for crisp plain-text rendering.
     */
    fun formatLocalizedReleaseNotes(
        rawMarkdown: String,
        preferSpanish: Boolean = Locale.getDefault().language.startsWith("es", ignoreCase = true)
    ): String {
        val selectedSection = extractLocalizedMarkdown(rawMarkdown, preferSpanish)
        if (selectedSection.isEmpty()) return ""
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
            .replace(Regex("""^>\s?""", RegexOption.MULTILINE), "")
            .replace(Regex("""^#{1,6}\s+(.+)$""", RegexOption.MULTILINE), "$1")
            .replace("**", "")
            .replace("__", "")
            .replace(Regex("""\*([^*\s][^*]*?)\*"""), "$1")
            .replace("`", "")
            .replace(Regex("""^(\s*)[-*]\s+""", RegexOption.MULTILINE), "$1• ")
            .replace(Regex("""\n{3,}"""), "\n\n")
            .trim()
        s = s.lines().joinToString("\n") { it.trimEnd() }.replace(Regex("""\n{3,}"""), "\n\n").trim()
        return s
    }

    /**
     * Fetches and parses the release notes for [tagName] from GitHub Releases.
     * Returns Pair(blocks, fromRemote). Falls back to bundled current-version notes if offline.
     */
    suspend fun fetchReleaseNotesForTag(
        tagName: String = "v${BuildConfig.VERSION_NAME}",
        repo: String = BuildConfig.GITHUB_REPO
    ): Pair<List<ReleaseNoteBlock>, Boolean> = withContext(Dispatchers.IO) {
        val preferSpanish = Locale.getDefault().language.startsWith("es", ignoreCase = true)
        cachedTagBlocks?.takeIf { it.first == tagName }?.let {
            return@withContext it.second to true
        }
        val remoteBlocks = runCatching {
            val req = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases/tags/$tagName")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RustMusic/${BuildConfig.VERSION_NAME}")
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string().orEmpty()
                val rawNotes = JSONObject(body).optString("body").trim()
                val parsed = parseLocalizedReleaseNotes(rawNotes, preferSpanish)
                parsed.ifEmpty { null }
            }
        }.getOrNull()

        if (!remoteBlocks.isNullOrEmpty()) {
            cachedTagBlocks = tagName to remoteBlocks
            remoteBlocks to true
        } else {
            val fallbackMd = if (preferSpanish) LOCAL_CURRENT_NOTES_ES else LOCAL_CURRENT_NOTES_EN
            parseLocalizedReleaseNotes(fallbackMd, preferSpanish) to false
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
