package com.ytmusic.rust.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import com.ytmusic.rust.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    /** Maximum 2 lightweight conditional requests per day (well under GitHub's 60 req/hr limit). */
    const val AUTO_UPDATE_CHECK_INTERVAL_MS = 12L * 60 * 60 * 1000L

    /** Cooldown applied when user taps "Recordar más tarde" on an update prompt. */
    const val REMIND_LATER_SNOOZE_MS = 24L * 60 * 60 * 1000L

    private val _pendingUpdate = MutableStateFlow<ReleaseUpdateInfo?>(null)
    val pendingUpdate: StateFlow<ReleaseUpdateInfo?> = _pendingUpdate.asStateFlow()

    fun setPendingUpdate(info: ReleaseUpdateInfo?) {
        _pendingUpdate.value = info
    }

    private fun serializeReleaseInfo(info: ReleaseUpdateInfo): String {
        return JSONObject().apply {
            put("tagName", info.tagName)
            put("versionName", info.versionName)
            put("title", info.title)
            put("releaseNotes", info.releaseNotes)
            put("htmlUrl", info.htmlUrl)
            if (info.apkDownloadUrl != null) {
                put("apkDownloadUrl", info.apkDownloadUrl)
            } else {
                put("apkDownloadUrl", JSONObject.NULL)
            }
            put("apkFileName", info.apkFileName)
            put("apkSizeBytes", info.apkSizeBytes)
        }.toString()
    }

    private fun deserializeReleaseInfo(raw: String): ReleaseUpdateInfo? {
        if (raw.isBlank()) return null
        return runCatching {
            val obj = JSONObject(raw)
            val tagName = obj.optString("tagName").trim()
            if (tagName.isBlank()) return@runCatching null
            val apkUrl = if (obj.isNull("apkDownloadUrl")) {
                null
            } else {
                obj.optString("apkDownloadUrl").trim().ifBlank { null }
            }
            ReleaseUpdateInfo(
                tagName = tagName,
                versionName = obj.optString("versionName").ifBlank { tagName.removePrefix("v").removePrefix("V") },
                title = obj.optString("title").ifBlank { "Rust Music $tagName" },
                releaseNotes = obj.optString("releaseNotes"),
                htmlUrl = obj.optString("htmlUrl").ifBlank { "https://github.com/${BuildConfig.GITHUB_REPO}/releases" },
                apkDownloadUrl = apkUrl,
                apkFileName = obj.optString("apkFileName").ifBlank { "RustMusic-$tagName.apk" },
                apkSizeBytes = obj.optLong("apkSizeBytes", 0L)
            )
        }.getOrNull()
    }

    /**
     * Restores a previously discovered update from persistent storage on startup
     * and clears obsolete snooze state once the app has been upgraded.
     */
    fun hydrateFromCache(currentVersion: String = BuildConfig.VERSION_NAME) {
        val s = AppSettingsStore.current
        val cached = deserializeReleaseInfo(s.cachedLatestReleaseJson)
        if (cached != null && compareSemVer(cached.tagName, currentVersion) > 0) {
            _pendingUpdate.value = cached
        } else {
            _pendingUpdate.value = null
            if (s.updateSnoozedTag.isNotBlank() && compareSemVer(s.updateSnoozedTag, currentVersion) <= 0) {
                AppSettingsStore.update {
                    it.copy(updateSnoozedTag = "", updateSnoozedUntilMs = 0L)
                }
            }
        }
    }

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

    private const val WHAT_IS_NEW_SUMMARY_ES = """- **Reproducción continua sin pausas:** ahora las canciones conectadas en álbumes suenan seguidas y sin microcortes.
- **Audio de estudio preferido:** si reproduces un videoclip oficial, se elige automáticamente la versión limpia del álbum cuando existe.
- **Selector de salida de audio:** cambia fácilmente entre el altavoz del teléfono, Bluetooth o audífonos desde el reproductor.
- **Navegación sin duplicados y letras más rápidas:** evita abrir álbumes o listas dos veces al tocar rápido y agiliza el selector de letras.
- **Más fluidez en gama baja y estilo Original:** mejor rendimiento automático en equipos modestos (o sin animaciones) y apariencia *Original* por defecto al instalar."""

    private const val WHAT_IS_NEW_SUMMARY_EN = """- **Gapless playback:** continuous album tracks now transition seamlessly without micro-pauses.
- **Studio audio priority:** automatically plays the clean album/studio version instead of official music videos when matched.
- **Audio output switcher:** switch between phone speaker, Bluetooth, or wired/USB headphones right from the player.
- **Duplicate-tap guard & faster lyrics:** prevents opening albums or playlists twice on rapid taps and speeds up the lyrics source picker.
- **Smoother low-end mode & Original default:** auto-adapts effects on low-RAM or reduced-animation phones, and defaults fresh installs to *Original*."""

    fun currentVersionShortSummaryBlocks(
        preferSpanish: Boolean = Locale.getDefault().language.startsWith("es", ignoreCase = true)
    ): List<ReleaseNoteBlock> {
        val raw = if (preferSpanish) WHAT_IS_NEW_SUMMARY_ES else WHAT_IS_NEW_SUMMARY_EN
        return parseLocalizedReleaseNotes(raw, preferSpanish = false)
    }

    private const val LOCAL_CURRENT_NOTES_ES = """### Añadido
- **Reproducción sin pausas (Gapless Playback):** prioriza **WebM/Opus (`itag 251`)** vía `ANDROID_VR` con metadatos nativos `CodecDelay`/`DiscardPadding`, precarga temprana de la siguiente pista (`600 ms`, `2 MB`) y recorte ultraconservador de silencio digital (`< -72 dBFS`, máx. `55 ms`) para flujos AAC de respaldo. Interruptor en *Ajustes → Reproducción y cola*.
- **Priorizar audio de estudio / álbum sobre videos oficiales:** detecta `OMV`/`UGC` vs `ATV` desde InnerTube (`Track.is_video`), resuelve la versión oficial de estudio mediante `SearchFilter::Songs` con matching estricto sin falsos positivos y caché SQLite (`studio_track_map`, 30 días), y asegura cortes de álbum en `get_album`. Interruptor en *Ajustes → Reproducción y cola*.
- **Selector de salida de audio en el reproductor:** cambia entre el **altavoz del teléfono**, **audífonos/parlantes Bluetooth**, **cable/USB** o el **panel multimedia del sistema** desde el reproductor a pantalla completa (`AudioOutputManager` + `SessionCommand`).
- **Modo de rendimiento adaptable (`Automático`, `Fluidez (Gama baja)`, `Efectos completos`):** detecta RAM baja y la escala de animaciones del sistema Android (`ANIMATOR_DURATION_SCALE`) para ofrecer fluidez total sin afectar equipos de gama media/alta.
- **Resumen rápido «Qué hay de nuevo» al actualizar:** se muestra una sola vez al abrir la app tras una actualización (sin aparecer en instalaciones nuevas), manteniendo el changelog detallado en *Ajustes → Acerca de → Novedades de esta versión*.

### Cambiado
- **Apariencia inicial predeterminada:** las instalaciones nuevas ahora comienzan con el estilo **Original** por defecto (conservando la preferencia actual en instalaciones previas).
- **Optimización en la búsqueda de letras (`LRC.red`, `KuGou`, `NetEase 163`):** lookup de `ISRC` en paralelo con caché en memoria para `LRC.red`, `https://` y filtro temprano de duración en `KuGou`, endpoint `cloudsearch/pc` con fallback en `NetEase`, timeouts de `3.2 s` por paso y pre-sondeo completo en segundo plano desde `TrackPreloader`.

### Corregido
- **Aperturas duplicadas de álbumes, artistas y playlists:** añadidos `navigateDetailSafe` (cooldown de `420 ms`, validación `Lifecycle.State.RESUMED`, `launchSingleTop = true`), `popBackStackSafe` y `rememberDebouncedClick` en tarjetas."""

    private const val LOCAL_CURRENT_NOTES_EN = """### Added
- **Gapless playback:** prioritizes **WebM/Opus (`itag 251`)** via `ANDROID_VR` with native `CodecDelay`/`DiscardPadding` metadata, aggressive next-track preloading (`600 ms`, `2 MB`), and an ultra-conservative start-of-stream digital padding trimmer (`< -72 dBFS`, max `55 ms`) for fallback AAC streams. Toggleable under *Settings → Playback & Queue*.
- **Studio / album audio priority over official videos:** detects `OMV`/`UGC` vs `ATV` from InnerTube (`Track.is_video`), resolves clean studio versions via `SearchFilter::Songs` with strict zero-false-positive matching and persistent SQLite caching (`studio_track_map`, 30-day TTL), and ensures studio cuts inside `get_album`. Toggleable under *Settings → Playback & Queue*.
- **Audio output device switcher in player:** switch between **phone speaker**, **Bluetooth headphones/speakers**, **wired/USB audio**, or the **system media output panel** directly from the full-screen player (`AudioOutputManager` + `SessionCommand`).
- **Adaptive performance mode (`Auto`, `Low-end`, `Full`):** detects low-RAM hardware and Android's `ANIMATOR_DURATION_SCALE` to keep low-end phones silky smooth without changing the mid/high-end experience.
- **Short post-update "What's New" dialog:** displays a concise, dismissible summary once on launch after upgrading (skipped on fresh installs), keeping the detailed changelog under *Settings → About → What's new in this version*.

### Changed
- **Default visual style on fresh install:** new installations now start with **Original** (existing user choices are preserved).
- **Faster lyrics source lookup (`LRC.red`, `KuGou`, `NetEase 163`):** parallel Deezer `ISRC` lookups with in-memory caching for `LRC.red`, `https://` + early duration guard for `KuGou`, `cloudsearch/pc` with fallback for `NetEase`, `3.2 s` per-step timeouts, and full background provider pre-probing in `TrackPreloader`.

### Fixed
- **Duplicate album, artist & playlist opens:** added `navigateDetailSafe` (`420 ms` debounce, `Lifecycle.State.RESUMED` check, `launchSingleTop = true`), `popBackStackSafe`, and `rememberDebouncedClick` on cards."""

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
        repo: String = BuildConfig.GITHUB_REPO,
        forceRefresh: Boolean = false
    ): UpdateCheckResult = withContext(Dispatchers.IO) {
        runCatching {
            val s = AppSettingsStore.current
            val cachedInfo = deserializeReleaseInfo(s.cachedLatestReleaseJson)
            val reqBuilder = Request.Builder()
                .url("https://api.github.com/repos/$repo/releases/latest")
                .header("Accept", "application/vnd.github+json")
                .header("User-Agent", "RustMusic/$currentVersion")
            if (!forceRefresh && cachedInfo != null && s.updateLatestEtag.isNotBlank()) {
                reqBuilder.header("If-None-Match", s.updateLatestEtag)
            }
            httpClient.newCall(reqBuilder.build()).execute().use { resp ->
                if (resp.code == 304) {
                    AppSettingsStore.update { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
                    return@withContext if (cachedInfo != null && compareSemVer(cachedInfo.tagName, currentVersion) > 0) {
                        _pendingUpdate.value = cachedInfo
                        UpdateCheckResult.UpdateAvailable(cachedInfo)
                    } else {
                        _pendingUpdate.value = null
                        UpdateCheckResult.UpToDate(currentVersion, cachedInfo?.tagName)
                    }
                }
                if (resp.code == 403 || resp.code == 429) {
                    return@withContext UpdateCheckResult.Error("Límite de peticiones de GitHub alcanzado. Intenta más tarde.")
                }
                if (resp.code == 404) {
                    AppSettingsStore.update { it.copy(lastUpdateCheckMs = System.currentTimeMillis()) }
                    _pendingUpdate.value = null
                    return@withContext UpdateCheckResult.UpToDate(currentVersion, null)
                }
                if (!resp.isSuccessful) {
                    return@withContext UpdateCheckResult.Error("Error HTTP ${resp.code} al consultar GitHub")
                }
                val newEtag = resp.header("ETag")?.takeIf { it.isNotBlank() }
                val body = resp.body?.string().orEmpty()
                val json = JSONObject(body)
                val tagName = json.optString("tag_name").trim()
                if (tagName.isBlank()) {
                    AppSettingsStore.update {
                        it.copy(
                            lastUpdateCheckMs = System.currentTimeMillis(),
                            updateLatestEtag = newEtag ?: it.updateLatestEtag
                        )
                    }
                    _pendingUpdate.value = null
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
                val info = ReleaseUpdateInfo(
                    tagName = tagName,
                    versionName = versionClean,
                    title = title,
                    releaseNotes = notes,
                    htmlUrl = htmlUrl,
                    apkDownloadUrl = apkUrl,
                    apkFileName = apkName,
                    apkSizeBytes = apkSize
                )
                val isNewer = compareSemVer(tagName, currentVersion) > 0
                val serialized = serializeReleaseInfo(info)
                AppSettingsStore.update { cur ->
                    val clearSnooze = isNewer &&
                        cur.updateSnoozedTag.isNotBlank() &&
                        compareSemVer(tagName, cur.updateSnoozedTag) > 0
                    cur.copy(
                        lastUpdateCheckMs = System.currentTimeMillis(),
                        updateLatestEtag = newEtag ?: cur.updateLatestEtag,
                        cachedLatestReleaseJson = serialized,
                        updateSnoozedTag = if (clearSnooze) "" else cur.updateSnoozedTag,
                        updateSnoozedUntilMs = if (clearSnooze) 0L else cur.updateSnoozedUntilMs
                    )
                }
                if (isNewer) {
                    _pendingUpdate.value = info
                    UpdateCheckResult.UpdateAvailable(info)
                } else {
                    _pendingUpdate.value = null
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
