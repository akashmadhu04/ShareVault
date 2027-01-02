package com.sharevault.app.engine

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.webkit.MimeTypeMap
import com.sharevault.app.data.model.ItemType
import com.sharevault.app.ui.screens.InstagramCookieHelper
import com.yausername.aria2c.Aria2c
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.util.concurrent.TimeUnit

data class DownloadOutcome(
    val file: File,
    val title: String,
    val uploader: String,
    val itemType: ItemType,
    val mimeType: String,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val thumbnailPath: String?,
    val remoteThumbnailUrl: String?,
    val formatLabel: String,
)

class MediaExtractorEngine(private val context: Context) {

    private val initMutex = Mutex()
    private val _status = MutableStateFlow(EngineStatus())
    val status: StateFlow<EngineStatus> = _status.asStateFlow()

    val httpClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .followRedirects(true)
        .followSslRedirects(true)
        .build()

    private val noRedirectClient: OkHttpClient = httpClient.newBuilder()
        .followRedirects(false)
        .followSslRedirects(false)
        .build()

    private val progressRegex = Regex("""\[download]\s+(\d+(?:\.\d+)?)%(?:.*?at\s+(\S+))?(?:.*?ETA\s+(\S+))?""")

    private val mediaRootDir: File
        get() = File(context.filesDir, "media").apply { mkdirs() }

    private val thumbsDir: File
        get() = File(context.filesDir, "thumbs").apply { mkdirs() }

    suspend fun ensureInitialized(): EngineStatus = withContext(Dispatchers.IO) {
        initMutex.withLock {
            if (_status.value.ytDlpReady) return@withContext _status.value

            var ytReady = false
            var ffReady = false
            var ariaReady = false
            var err: String? = null
            var ver = ""

            try {
                YoutubeDL.getInstance().init(context)
                ytReady = true
                ver = runCatching { YoutubeDL.getInstance().version(context).orEmpty() }.getOrDefault("")
                // Upgrade users migrating from v3.0.0 whose on-disk yt-dlp binary is still 2025.11.12
                if (ver.isBlank() || ver < "2026.12.01") {
                    runCatching {
                        val ytdlpBin = File(context.noBackupFilesDir, "youtubedl-android/yt-dlp/yt-dlp")
                        if (ytdlpBin.parentFile?.exists() == true) {
                            context.resources.openRawResource(com.sharevault.app.R.raw.ytdlp).use { input ->
                                FileOutputStream(ytdlpBin).use { output -> input.copyTo(output) }
                            }
                            ytdlpBin.setExecutable(true, true)
                            ver = runCatching { YoutubeDL.getInstance().version(context).orEmpty() }.getOrDefault("2026.12.12")
                        }
                    }
                }
            } catch (t: Throwable) {
                err = "yt-dlp init failed: ${t.message ?: t.javaClass.simpleName}"
            }

            if (ytReady) {
                ffReady = runCatching {
                    FFmpeg.getInstance().init(context)
                    true
                }.getOrDefault(false)

                ariaReady = runCatching {
                    Aria2c.getInstance().init(context)
                    true
                }.getOrDefault(false)
            }

            val newStatus = EngineStatus(
                ytDlpReady = ytReady,
                ffmpegReady = ffReady,
                aria2cReady = ariaReady,
                ytDlpVersion = ver,
                initError = err,
            )
            _status.value = newStatus
            newStatus
        }
    }

    suspend fun updateYtDlp(channelName: String): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val st = ensureInitialized()
            check(st.ytDlpReady) { st.initError ?: "yt-dlp engine is not ready" }
            val channel = if (channelName.equals("nightly", ignoreCase = true)) {
                YoutubeDL.UpdateChannel.NIGHTLY
            } else {
                YoutubeDL.UpdateChannel.STABLE
            }
            val result = YoutubeDL.getInstance().updateYoutubeDL(context, channel)
            val newVersion = runCatching { YoutubeDL.getInstance().version(context).orEmpty() }.getOrDefault("")
            _status.value = _status.value.copy(ytDlpVersion = newVersion)
            when (result) {
                YoutubeDL.UpdateStatus.DONE -> "Updated to $newVersion"
                YoutubeDL.UpdateStatus.ALREADY_UP_TO_DATE -> "Already up to date ($newVersion)"
                else -> "Update check finished ($newVersion)"
            }
        }
    }

    fun cancelProcess(processId: String) {
        runCatching { YoutubeDL.getInstance().destroyProcessById(processId) }
    }

    /**
     * Probes either a direct file URL or runs yt-dlp --dump-single-json to fetch rich metadata,
     * thumbnails, playlist entries, and all selectable video/audio formats.
     */
    suspend fun fetchInfo(
        rawUrl: String,
        cookiesFilePath: String = "",
        instagramUserAgent: String = "",
    ): Result<ExtractedMediaInfo> = withContext(Dispatchers.IO) {
        runCatching {
            val extracted = UrlUtils.extractFirstUrl(rawUrl) ?: rawUrl.trim()
            require(UrlUtils.isValidHttpUrl(extracted)) { "Please enter a valid http/https URL" }
            val resolved = if (UrlUtils.isInstagramShareRedirect(extracted)) {
                resolveInstagramRedirect(extracted) ?: extracted
            } else extracted
            val url = UrlUtils.normalizeUrl(resolved)
            val platform = UrlUtils.detectPlatform(url)
            val isIg = UrlUtils.isInstagramUrl(url)
            val effectiveCookies = resolveEffectiveCookies(cookiesFilePath)

            // Fast path for obvious direct files (pdf, mp4, jpg, apk, zip, etc.)
            if (UrlUtils.isLikelyDirectFile(url)) {
                probeDirectUrl(url, platform)?.let { return@runCatching it }
            }

            // Try yt-dlp extraction (now bundled with yt-dlp 2026.12.12!)
            val st = ensureInitialized()
            var primaryError: Throwable? = null
            if (st.ytDlpReady) {
                val ytdlpResult = runCatching {
                    fetchWithYtDlp(url, platform, effectiveCookies, instagramUserAgent)
                }
                if (ytdlpResult.isSuccess) return@runCatching ytdlpResult.getOrThrow()
                primaryError = ytdlpResult.exceptionOrNull()
            } else {
                primaryError = IllegalStateException(st.initError ?: "yt-dlp is initializing, please try again")
            }

            // Instagram fallback chain:
            // 1. Authenticated /api/v1/media/{pk}/info/ (Reels, photos, AND full carousels!)
            // 2. Upgraded /embed/captioned/ & /reel/{code}/embed/ scraper (public posts & single photos)
            if (isIg) {
                probeInstagramApiWithCookies(url, platform, effectiveCookies, instagramUserAgent)
                    ?.let { return@runCatching it }
                probeInstagramEmbedFallback(url, platform)?.let { return@runCatching it }
            }

            probeDirectUrl(url, platform)?.let { return@runCatching it }
            probeHtmlMediaFallback(url, platform)?.let { return@runCatching it }

            val rawErr = primaryError?.message.orEmpty()
            if (isIg && (rawErr.contains("login", true) || rawErr.contains("cookies", true) ||
                    rawErr.contains("rate-limit", true) || rawErr.contains("empty media", true) ||
                    rawErr.contains("not available", true))
            ) {
                val hasSession = InstagramCookieHelper.hasValidSessionCookie(effectiveCookies)
                val hint = if (hasSession) {
                    "Instagram temporarily rate-limited or blocked automated extraction (your login cookie is still saved). Tap \"Browser Extract\" below to grab it with Chromium, or wait a moment and retry."
                } else {
                    "Instagram requires login/cookies for this link (or anonymous rate-limit reached). Tap \"Sign in to Instagram\" below, then retry."
                }
                throw IllegalStateException("$hint\n\nDetail: ${rawErr.take(180)}")
            }
            throw primaryError ?: IllegalStateException("Could not extract media from link")
        }
    }

    private fun resolveEffectiveCookies(configured: String): String {
        if (configured.isNotBlank() && File(configured).exists() && File(configured).length() > 0L) {
            return configured
        }
        val defaultFile = File(context.filesDir, "cookies.txt")
        return if (defaultFile.exists() && defaultFile.length() > 0L) defaultFile.absolutePath else ""
    }

    /**
     * Copies the saved cookies.txt to an isolated per-invocation temp file for yt-dlp.
     *
     * yt-dlp always calls cookiejar.save() on exit, and InstagramIE clears `sessionid` from
     * the jar on any transient login redirect / rate-limit. Running against a snapshot ensures
     * the master cookies.txt is never mutated, truncated, or raced by concurrent workers.
     */
    private inline fun <T> withCookieSnapshot(cookiesFilePath: String, block: (String?) -> T): T {
        val source = resolveEffectiveCookies(cookiesFilePath)
            .takeIf { it.isNotBlank() }
            ?.let(::File)
            ?.takeIf { it.exists() && it.length() > 0L }
            ?: return block(null)

        val snapDir = File(context.cacheDir, "cookie_snapshots").apply { mkdirs() }
        val snapFile = File(snapDir, "cookies_${System.nanoTime()}_${(1000..9999).random()}.txt")
        return try {
            source.copyTo(snapFile, overwrite = true)
            block(snapFile.absolutePath)
        } finally {
            runCatching { snapFile.delete() }
        }
    }

    private fun resolveInstagramRedirect(shareUrl: String): String? {
        return runCatching {
            var current = shareUrl
            repeat(5) {
                val req = Request.Builder()
                    .url(current)
                    .header("User-Agent", DESKTOP_USER_AGENT)
                    .build()
                noRedirectClient.newCall(req).execute().use { resp ->
                    val location = resp.header("Location") ?: return@use
                    val nextUrl = if (location.startsWith("http")) location
                    else "https://www.instagram.com$location"
                    // Unwrap /accounts/login/?next=/reel/SHORTCODE/ immediately so we never lose the ID!
                    if (nextUrl.contains("/accounts/login", ignoreCase = true)) {
                        val unwrapped = UrlUtils.normalizeUrl(nextUrl)
                        if (UrlUtils.extractInstagramShortcode(unwrapped) != null) return unwrapped
                    }
                    if (!UrlUtils.isInstagramShareRedirect(nextUrl) &&
                        UrlUtils.extractInstagramShortcode(nextUrl) != null
                    ) {
                        return UrlUtils.normalizeUrl(nextUrl)
                    }
                    current = nextUrl
                }
            }
            UrlUtils.normalizeUrl(current).takeIf { UrlUtils.extractInstagramShortcode(it) != null }
        }.getOrNull()
    }

    private fun fetchWithYtDlp(
        url: String,
        platform: String,
        cookiesFilePath: String,
        instagramUserAgent: String,
    ): ExtractedMediaInfo = withCookieSnapshot(cookiesFilePath) { snapshotPath ->
        val isIg = UrlUtils.isInstagramUrl(url)
        val request = YoutubeDLRequest(url).apply {
            addOption("--dump-single-json")
            addOption("--no-warnings")
            addOption("--skip-download")
            addOption("--flat-playlist")
            if (!snapshotPath.isNullOrBlank()) {
                addOption("--cookies", snapshotPath)
                if (isIg) {
                    val cleanUa = InstagramCookieHelper.cleanUserAgent(instagramUserAgent)
                    if (cleanUa.isNotBlank()) {
                        addOption("--user-agent", cleanUa)
                    }
                }
            }
            if (isIg) {
                addOption("-R", "2")
                addOption("--socket-timeout", "10")
            }
        }
        val response = YoutubeDL.getInstance().execute(request, "info_${System.currentTimeMillis()}", null)
        val out = response.out.trim()
        val jsonStart = out.indexOf('{')
        check(jsonStart >= 0) { "No metadata returned by yt-dlp" }
        val json = JSONObject(out.substring(jsonStart))

        val type = json.optString("_type", "")
        val extractorKey = json.optString("extractor_key", "").lowercase(Locale.ROOT)
        val isYouTube = extractorKey.contains("youtube") || platform.contains("YouTube", ignoreCase = true)
        val entriesArr = json.optJSONArray("entries")
        if (type == "playlist" && entriesArr != null && entriesArr.length() > 0) {
            val entries = mutableListOf<PlaylistEntry>()
            for (i in 0 until entriesArr.length()) {
                val e = entriesArr.optJSONObject(i) ?: continue
                val rawEntryUrl = e.optString("webpage_url").ifBlank { e.optString("url") }
                val normalized = when {
                    rawEntryUrl.startsWith("http") -> rawEntryUrl
                    isYouTube && rawEntryUrl.isNotBlank() -> "https://www.youtube.com/watch?v=$rawEntryUrl"
                    else -> extractBestThumbnail(e)
                }
                if (normalized.isBlank()) continue
                entries.add(
                    PlaylistEntry(
                        id = e.optString("id", i.toString()),
                        title = e.optString("title", if (UrlUtils.isInstagramUrl(url)) "Slide ${i + 1}" else "Item ${i + 1}"),
                        url = normalized,
                        uploader = e.optString("uploader").ifBlank { e.optString("channel") },
                        durationSec = e.optLong("duration", 0L),
                        thumbnailUrl = extractBestThumbnail(e),
                    )
                )
            }
            if (entries.isNotEmpty()) {
                return ExtractedMediaInfo(
                    url = url,
                    title = json.optString("title", if (UrlUtils.isInstagramUrl(url)) "Instagram Carousel" else "$platform Playlist"),
                    uploader = json.optString("uploader").ifBlank { json.optString("channel") },
                    platform = platform,
                    description = json.optString("description", ""),
                    thumbnailUrl = extractBestThumbnail(json).ifBlank { entries.firstOrNull()?.thumbnailUrl.orEmpty() },
                    isPlaylist = true,
                    playlistEntries = entries,
                )
            }
        }

        val formatsArr = json.optJSONArray("formats")
        val formatOptions = mutableListOf<MediaFormatOption>()
        if (formatsArr != null) {
            for (i in 0 until formatsArr.length()) {
                val f = formatsArr.optJSONObject(i) ?: continue
                val formatId = f.optString("format_id")
                val ext = f.optString("ext", "mp4")
                if (formatId.isBlank() || ext == "mhtml") continue
                val vcodec = f.optString("vcodec", "none")
                val acodec = f.optString("acodec", "none")
                val hasVideo = vcodec != "none" && vcodec.isNotBlank()
                val hasAudio = acodec != "none" && acodec.isNotBlank()
                if (!hasVideo && !hasAudio) continue

                val height = f.optInt("height", 0)
                val width = f.optInt("width", 0)
                val fps = f.optInt("fps", 0)
                val tbr = f.optDouble("tbr", f.optDouble("abr", 0.0))
                val size = f.optLong("filesize", f.optLong("filesize_approx", 0L))
                val resolution = if (hasVideo && height > 0) "${height}p" + (if (fps > 30) "$fps" else "")
                else if (hasVideo && width > 0) "${width}x$height"
                else "Audio"

                val label = when {
                    hasVideo && hasAudio -> "$resolution • $ext (merged)"
                    hasVideo -> "$resolution • $ext (video+auto audio)"
                    else -> {
                        val abr = f.optInt("abr", tbr.toInt())
                        if (abr > 0) "${abr} kbps • $ext" else "$ext audio"
                    }
                }
                formatOptions.add(
                    MediaFormatOption(
                        formatId = formatId,
                        ext = ext,
                        label = label,
                        resolution = resolution,
                        vcodec = if (hasVideo) vcodec.substringBefore('.') else "",
                        acodec = if (hasAudio) acodec.substringBefore('.') else "",
                        fps = fps,
                        tbrKbps = tbr,
                        filesizeBytes = size,
                        isAudioOnly = !hasVideo && hasAudio,
                        isVideoOnly = hasVideo && !hasAudio,
                        hasBoth = hasVideo && hasAudio,
                    )
                )
            }
        }

        val sortedFormats = formatOptions
            .sortedWith(
                compareByDescending<MediaFormatOption> { it.isAudioOnly.not() }
                    .thenByDescending { parseResolutionHeight(it.resolution) }
                    .thenByDescending { it.tbrKbps }
            )

        return ExtractedMediaInfo(
            url = json.optString("webpage_url").ifBlank { url },
            title = json.optString("title", "Untitled Media"),
            uploader = json.optString("uploader").ifBlank { json.optString("channel") },
            platform = json.optString("extractor_key").ifBlank { platform },
            description = json.optString("description", "").take(600),
            durationSec = json.optLong("duration", 0L),
            thumbnailUrl = extractBestThumbnail(json),
            isPlaylist = false,
            formats = sortedFormats,
        )
    }

    private fun extractBestThumbnail(json: JSONObject): String {
        val direct = json.optString("thumbnail")
        if (direct.startsWith("http")) return direct
        val arr = json.optJSONArray("thumbnails") ?: return ""
        for (i in arr.length() - 1 downTo 0) {
            val u = arr.optJSONObject(i)?.optString("url").orEmpty()
            if (u.startsWith("http")) return u
        }
        return ""
    }

    private fun parseResolutionHeight(res: String): Int =
        Regex("""(\d+)p""").find(res)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0

    private fun probeDirectUrl(url: String, platform: String): ExtractedMediaInfo? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .head()
                .header("User-Agent", USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val mime = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
                val isDirectMime = mime.startsWith("video/") ||
                    mime.startsWith("audio/") ||
                    mime.startsWith("image/") ||
                    mime == "application/pdf" ||
                    mime == "application/zip" ||
                    mime == "application/octet-stream" ||
                    mime == "application/vnd.android.package-archive"
                if (!isDirectMime && !UrlUtils.isLikelyDirectFile(url)) return null

                val length = resp.header("Content-Length")?.toLongOrNull() ?: 0L
                val name = url.substringAfterLast('/').substringBefore('?').ifBlank { "Downloaded File" }
                ExtractedMediaInfo(
                    url = url,
                    title = name,
                    platform = platform,
                    isDirectFile = true,
                    directMimeType = mime.ifBlank { guessMimeFromUrl(url) },
                    directFileSizeBytes = length,
                )
            }
        }.getOrNull()
    }

    private fun readCookiesForInstagram(cookiesFilePath: String): Map<String, String> {
        val path = resolveEffectiveCookies(cookiesFilePath)
        if (path.isBlank()) return emptyMap()
        val nowSec = System.currentTimeMillis() / 1000L
        val map = LinkedHashMap<String, String>()
        runCatching {
            File(path).forEachLine { rawLine ->
                val trimmed = rawLine.trim()
                if (trimmed.isEmpty() || (trimmed.startsWith("#") && !trimmed.startsWith("#HttpOnly_"))) {
                    return@forEachLine
                }
                val parts = trimmed.removePrefix("#HttpOnly_").split('\t')
                if (parts.size >= 7 && parts[0].contains("instagram.com", ignoreCase = true)) {
                    val expiry = parts[4].toLongOrNull() ?: 0L
                    if (expiry > 0L && expiry <= nowSec) return@forEachLine
                    val name = parts[5].trim()
                    val value = parts[6].trim()
                    if (name.isNotBlank() && value.isNotBlank()) {
                        map[name] = value
                    }
                }
            }
        }
        return map
    }

    /**
     * Direct authenticated Instagram private web API (/api/v1/media/{pk}/info/).
     * Works for Reels, single Videos, single Photos, AND Carousels using saved WebView cookies!
     */
    private fun probeInstagramApiWithCookies(
        url: String,
        platform: String,
        cookiesFilePath: String,
        instagramUserAgent: String,
    ): ExtractedMediaInfo? {
        val cookies = readCookiesForInstagram(cookiesFilePath)
        if (cookies["sessionid"].isNullOrBlank()) return null
        val shortcode = UrlUtils.extractInstagramShortcode(url) ?: return null
        val pk = UrlUtils.shortcodeToInstagramPk(shortcode) ?: return null

        val cookieHeader = cookies.entries.joinToString("; ") { "${it.key}=${it.value}" }
        val csrf = cookies["csrftoken"].orEmpty()
        val ua = InstagramCookieHelper.cleanUserAgent(instagramUserAgent).ifBlank { USER_AGENT }

        return runCatching {
            val req = Request.Builder()
                .url("https://www.instagram.com/api/v1/media/$pk/info/")
                .header("User-Agent", ua)
                .header("Cookie", cookieHeader)
                .header("X-IG-App-ID", "936619743392459")
                .header("X-ASBD-ID", "359341")
                .header("X-IG-WWW-Claim", "0")
                .header("X-CSRFToken", csrf)
                .header("X-Requested-With", "XMLHttpRequest")
                .header("Origin", "https://www.instagram.com")
                .header("Accept", "*/*")
                .header("Referer", url)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val body = resp.body?.string() ?: return null
                val root = JSONObject(body)
                val items = root.optJSONArray("items") ?: return null
                val item = items.optJSONObject(0) ?: return null
                val userObj = item.optJSONObject("user")
                val username = userObj?.optString("username").orEmpty()
                val captionText = item.optJSONObject("caption")?.optString("text").orEmpty()
                val title = captionText.lineSequence().firstOrNull()?.trim()?.take(80)?.ifBlank { null }
                    ?: if (username.isNotBlank()) "Instagram by @$username ($shortcode)" else "Instagram $shortcode"

                val carousel = item.optJSONArray("carousel_media")
                if (carousel != null && carousel.length() > 0) {
                    val entries = mutableListOf<PlaylistEntry>()
                    for (i in 0 until carousel.length()) {
                        val slide = carousel.optJSONObject(i) ?: continue
                        val slideVideo = slide.optJSONArray("video_versions")?.optJSONObject(0)?.optString("url").orEmpty()
                        val slideImg = slide.optJSONObject("image_versions2")?.optJSONArray("candidates")
                            ?.optJSONObject(0)?.optString("url").orEmpty()
                        val mediaUrl = slideVideo.ifBlank { slideImg }
                        if (mediaUrl.isBlank()) continue
                        entries.add(
                            PlaylistEntry(
                                id = slide.optString("id", "slide_$i"),
                                title = "$title — Slide ${i + 1}",
                                url = mediaUrl,
                                uploader = username,
                                durationSec = slide.optDouble("video_duration", 0.0).toLong(),
                                thumbnailUrl = slideImg.ifBlank { mediaUrl },
                            )
                        )
                    }
                    if (entries.isNotEmpty()) {
                        return ExtractedMediaInfo(
                            url = url,
                            title = title,
                            uploader = username,
                            platform = platform,
                            description = captionText.take(400),
                            thumbnailUrl = entries.first().thumbnailUrl,
                            isPlaylist = true,
                            playlistEntries = entries,
                        )
                    }
                }

                val videoUrl = item.optJSONArray("video_versions")?.optJSONObject(0)?.optString("url").orEmpty()
                val imageUrl = item.optJSONObject("image_versions2")?.optJSONArray("candidates")
                    ?.optJSONObject(0)?.optString("url").orEmpty()
                val mediaUrl = videoUrl.ifBlank { imageUrl }
                if (mediaUrl.isBlank()) return null

                ExtractedMediaInfo(
                    url = mediaUrl,
                    title = title,
                    uploader = username,
                    platform = platform,
                    description = captionText.take(400),
                    durationSec = item.optDouble("video_duration", 0.0).toLong(),
                    thumbnailUrl = imageUrl.ifBlank { mediaUrl },
                    isDirectFile = true,
                    directMimeType = if (videoUrl.isNotBlank()) "video/mp4" else "image/jpeg",
                )
            }
        }.getOrNull()
    }

    private fun probeInstagramEmbedFallback(url: String, platform: String): ExtractedMediaInfo? {
        val shortcode = UrlUtils.extractInstagramShortcode(url) ?: return null
        val endpoints = listOf(
            "https://www.instagram.com/reel/$shortcode/embed/captioned/",
            "https://www.instagram.com/p/$shortcode/embed/captioned/",
            "https://www.instagram.com/p/$shortcode/embed/",
        )
        fun unescapeIg(s: String): String = s
            .replace("\\\\/", "/")
            .replace("\\/", "/")
            .replace("\\\\u0026", "&")
            .replace("\\u0026", "&")
            .replace("\\u0025", "%")
            .replace("&amp;", "&")
            .replace("\\\"", "\"")
            .trim()

        for (embedUrl in endpoints) {
            val found = runCatching {
                val req = Request.Builder()
                    .url(embedUrl)
                    .header("User-Agent", DESKTOP_USER_AGENT)
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "en-US,en;q=0.9")
                    .build()
                httpClient.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val html = resp.body?.string()?.take(500_000) ?: return@use null

                    val videoUrl = Regex("""\\?"video_url\\?"\s*:\s*\\?"(https?[^"\\]+(?:\\.[^"\\]*)*)\\?"""").find(html)
                        ?.groupValues?.getOrNull(1)?.let(::unescapeIg)
                        ?: Regex("""\\?"video_versions\\?"\s*:\s*\[\s*\{[^}]*\\?"url\\?"\s*:\s*\\?"(https?[^"\\]+(?:\\.[^"\\]*)*)\\?"""").find(html)
                            ?.groupValues?.getOrNull(1)?.let(::unescapeIg)
                        ?: Regex("""<video[^>]+src=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
                            ?.groupValues?.getOrNull(1)?.let(::unescapeIg)
                        ?: Regex("""<meta[^>]+property=["']og:video(?::secure_url)?["'][^>]+content=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
                            ?.groupValues?.getOrNull(1)?.let(::unescapeIg)

                    val displayUrl = Regex("""\\?"display_url\\?"\s*:\s*\\?"(https?[^"\\]+(?:\\.[^"\\]*)*)\\?"""").find(html)
                        ?.groupValues?.getOrNull(1)?.let(::unescapeIg)
                        ?: Regex("""class=["']EmbeddedMediaImage["'][^>]+src=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
                            ?.groupValues?.getOrNull(1)?.let(::unescapeIg)
                        ?: Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE).find(html)
                            ?.groupValues?.getOrNull(1)?.let(::unescapeIg)

                    val mediaUrl = videoUrl ?: displayUrl ?: return@use null
                    val username = Regex("""class=["']UsernameText["'][^>]*>([^<]+)<""").find(html)
                        ?.groupValues?.getOrNull(1)?.let(::decodeHtmlEntities).orEmpty()
                    val title = if (username.isNotBlank()) "Instagram by @$username ($shortcode)"
                    else "Instagram $shortcode"

                    ExtractedMediaInfo(
                        url = mediaUrl,
                        title = title,
                        uploader = username,
                        platform = platform,
                        thumbnailUrl = displayUrl ?: mediaUrl,
                        isDirectFile = true,
                        directMimeType = if (videoUrl != null) "video/mp4" else "image/jpeg",
                    )
                }
            }.getOrNull()
            if (found != null) return found
        }
        return null
    }

    private fun probeHtmlMediaFallback(url: String, platform: String): ExtractedMediaInfo? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", DESKTOP_USER_AGENT)
                .build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val ct = resp.header("Content-Type").orEmpty()
                if (!ct.contains("text/html", ignoreCase = true)) return null
                val html = resp.body?.string()?.take(250_000) ?: return null

                val title = Regex("""<meta[^>]+property=["']og:title["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)
                    ?: Regex("""<title[^>]*>([^<]+)</title>""", RegexOption.IGNORE_CASE)
                        .find(html)?.groupValues?.getOrNull(1)
                    ?: platform

                val mediaUrl = Regex("""<meta[^>]+property=["']og:video(?::secure_url)?["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1)
                    ?: Regex("""<(?:video|audio|source)[^>]+src=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
                        .find(html)?.groupValues?.getOrNull(1)
                    ?: Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["']([^"']+)["']""", RegexOption.IGNORE_CASE)
                        .find(html)?.groupValues?.getOrNull(1)
                    ?: return null

                val thumb = Regex("""<meta[^>]+property=["']og:image["'][^>]+content=["'](https?://[^"']+)["']""", RegexOption.IGNORE_CASE)
                    .find(html)?.groupValues?.getOrNull(1).orEmpty()

                ExtractedMediaInfo(
                    url = mediaUrl,
                    title = decodeHtmlEntities(title),
                    platform = platform,
                    thumbnailUrl = thumb,
                    isDirectFile = true,
                    directMimeType = guessMimeFromUrl(mediaUrl),
                )
            }
        }.getOrNull()
    }

    private fun decodeHtmlEntities(s: String): String = s
        .replace("&amp;", "&")
        .replace("&quot;", "\"")
        .replace("&#39;", "'")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .trim()

    suspend fun download(
        url: String,
        processId: String,
        options: DownloadRequestOptions,
        onProgress: (percent: Int, speed: String, eta: String, stage: String) -> Unit,
    ): DownloadOutcome = withContext(Dispatchers.IO) {
        val extracted = UrlUtils.extractFirstUrl(url) ?: url.trim()
        val resolved = if (UrlUtils.isInstagramShareRedirect(extracted)) {
            resolveInstagramRedirect(extracted) ?: extracted
        } else extracted
        val cleanUrl = UrlUtils.normalizeUrl(resolved)
        val isIg = UrlUtils.isInstagramUrl(cleanUrl)
        val effectiveCookies = resolveEffectiveCookies(options.cookiesFilePath)
        val effectiveOptions = options.copy(cookiesFilePath = effectiveCookies)
        val isObviousDirect = options.mode == DownloadMode.DIRECT || UrlUtils.isLikelyDirectFile(cleanUrl)

        if (isObviousDirect) {
            return@withContext downloadDirectFile(cleanUrl, effectiveOptions, onProgress)
        }

        val st = ensureInitialized()
        var primaryError: Throwable? = null
        if (st.ytDlpReady) {
            val ytdlpTry = runCatching {
                downloadWithYtDlp(cleanUrl, processId, effectiveOptions, st, onProgress)
            }
            if (ytdlpTry.isSuccess) return@withContext ytdlpTry.getOrThrow()

            val err = ytdlpTry.exceptionOrNull()
            if (err is YoutubeDL.CanceledException) throw err
            primaryError = err

            // If --embed-thumbnail caused a 403/post-processing failure (common on Instagram CDN), retry without it!
            if (effectiveOptions.embedThumbnail &&
                (err?.message.orEmpty().contains("thumbnail", true) ||
                    err?.message.orEmpty().contains("EmbedThumbnail", true) ||
                    err?.message.orEmpty().contains("403", true))
            ) {
                val retryNoThumb = runCatching {
                    downloadWithYtDlp(cleanUrl, "${processId}_nt", effectiveOptions.copy(embedThumbnail = false), st, onProgress)
                }
                if (retryNoThumb.isSuccess) return@withContext retryNoThumb.getOrThrow()
            }
        }

        // Fallbacks for Instagram (authenticated API -> multi-endpoint embed -> direct/HTML)
        val platform = UrlUtils.detectPlatform(cleanUrl)
        if (isIg) {
            val apiProbed = probeInstagramApiWithCookies(cleanUrl, platform, effectiveCookies, effectiveOptions.instagramUserAgent)
            if (apiProbed != null) {
                val targetMediaUrl = if (apiProbed.isPlaylist) apiProbed.playlistEntries.firstOrNull()?.url ?: "" else apiProbed.url
                if (targetMediaUrl.isNotBlank()) {
                    val dl = runCatching {
                        downloadDirectFile(
                            targetMediaUrl,
                            effectiveOptions.copy(
                                expectedTitle = apiProbed.title,
                                expectedUploader = apiProbed.uploader.ifBlank { effectiveOptions.expectedUploader },
                                expectedThumbnailUrl = apiProbed.thumbnailUrl.ifBlank { effectiveOptions.expectedThumbnailUrl },
                            ),
                            onProgress,
                        )
                    }
                    if (dl.isSuccess) return@withContext dl.getOrThrow()
                }
            }

            val embedProbed = probeInstagramEmbedFallback(cleanUrl, platform)
            if (embedProbed != null) {
                val dl = runCatching {
                    downloadDirectFile(
                        embedProbed.url,
                        effectiveOptions.copy(
                            expectedTitle = embedProbed.title,
                            expectedUploader = embedProbed.uploader.ifBlank { effectiveOptions.expectedUploader },
                            expectedThumbnailUrl = embedProbed.thumbnailUrl.ifBlank { effectiveOptions.expectedThumbnailUrl },
                        ),
                        onProgress,
                    )
                }
                if (dl.isSuccess) return@withContext dl.getOrThrow()
            }
        }

        val otherProbed = probeDirectUrl(cleanUrl, platform) ?: probeHtmlMediaFallback(cleanUrl, platform)
        if (otherProbed != null) {
            val dl = runCatching {
                downloadDirectFile(
                    otherProbed.url,
                    effectiveOptions.copy(
                        expectedTitle = otherProbed.title,
                        expectedThumbnailUrl = otherProbed.thumbnailUrl.ifBlank { effectiveOptions.expectedThumbnailUrl },
                    ),
                    onProgress,
                )
            }
            if (dl.isSuccess) return@withContext dl.getOrThrow()
        }

        val rawErr = primaryError?.message.orEmpty()
        if (isIg && (rawErr.contains("login", true) || rawErr.contains("cookies", true) ||
                rawErr.contains("rate-limit", true) || rawErr.contains("empty media", true) ||
                rawErr.contains("not available", true))
        ) {
            val hasSession = InstagramCookieHelper.hasValidSessionCookie(effectiveCookies)
            val msg = if (hasSession) {
                "Instagram temporarily rate-limited automated download (your login cookie is still saved). Open Download → Browser Extract or retry in a moment."
            } else {
                "Instagram requires login/cookies. Open Settings → Sign in to Instagram, then retry."
            }
            throw IllegalStateException(msg)
        }
        throw primaryError ?: IllegalStateException("Download failed")
    }

    private fun downloadWithYtDlp(
        url: String,
        processId: String,
        options: DownloadRequestOptions,
        engineStatus: EngineStatus,
        onProgress: (percent: Int, speed: String, eta: String, stage: String) -> Unit,
    ): DownloadOutcome = withCookieSnapshot(options.cookiesFilePath) { snapshotPath ->
        val jobDir = File(mediaRootDir, "job_${System.currentTimeMillis()}_${(100..999).random()}").apply { mkdirs() }
        val outputTemplate = File(jobDir, "%(title).90B [%(id)s].%(ext)s").absolutePath
        val isIg = UrlUtils.isInstagramUrl(url)

        val request = YoutubeDLRequest(url).apply {
            addOption("-o", outputTemplate)
            addOption("--no-mtime")
            addOption("--no-playlist")
            addOption("--newline")
            addOption("--no-warnings")
            addOption("--print", "after_move:filepath")

            if (!snapshotPath.isNullOrBlank()) {
                addOption("--cookies", snapshotPath)
                if (isIg) {
                    val cleanUa = InstagramCookieHelper.cleanUserAgent(options.instagramUserAgent)
                    if (cleanUa.isNotBlank()) {
                        addOption("--user-agent", cleanUa)
                    }
                }
            }
            if (isIg) {
                addOption("-R", "2")
                addOption("--socket-timeout", "15")
            }

            if (options.useAria2c && engineStatus.aria2cReady && !isIg) {
                addOption("--downloader", "libaria2c.so")
                addOption("--external-downloader-args", "aria2c:--summary-interval=1")
            }

            when (options.mode) {
                DownloadMode.AUDIO -> {
                    addOption("-x")
                    addOption("--audio-format", options.audioFormat.lowercase(Locale.ROOT))
                    if (options.audioFormat.lowercase(Locale.ROOT) != "flac") {
                        addOption("--audio-quality", "${options.audioBitrateKbps}K")
                    }
                    addOption("-f", "bestaudio/best")
                }

                DownloadMode.CUSTOM -> {
                    val sel = options.customFormatSelector?.trim().orEmpty()
                    if (sel.isNotBlank()) {
                        if (sel.contains("+") || sel.contains("/")) {
                            addOption("-f", sel)
                        } else {
                            addOption("-f", "$sel+bestaudio/$sel/best")
                        }
                        if (engineStatus.ffmpegReady) {
                            addOption("--merge-output-format", "mp4")
                        }
                    } else {
                        addOption("-f", "bestvideo*+bestaudio/best")
                    }
                }

                DownloadMode.VIDEO, DownloadMode.DIRECT -> {
                    val maxH = options.videoMaxHeight
                    val selector = when {
                        isIg -> "best[ext=mp4]/bv*[ext=mp4]+ba[ext=m4a]/bv*+ba/best"
                        maxH != null && maxH > 0 ->
                            "bv*[height<=${maxH}][ext=mp4]+ba[ext=m4a]/bv*[height<=${maxH}]+ba/b[height<=${maxH}]/best"
                        else -> "bv*[ext=mp4]+ba[ext=m4a]/bv*+ba/best"
                    }
                    addOption("-f", selector)
                    if (engineStatus.ffmpegReady) {
                        addOption("--merge-output-format", "mp4")
                    }
                }
            }

            if (options.embedMetadata && engineStatus.ffmpegReady) {
                addOption("--embed-metadata")
            }
            if (options.embedThumbnail && engineStatus.ffmpegReady) {
                addOption("--embed-thumbnail")
                addOption("--convert-thumbnails", "jpg")
            }
            if (options.downloadSubtitles && !isIg) {
                addOption("--write-subs")
                addOption("--write-auto-subs")
                addOption("--sub-langs", options.subtitleLang.ifBlank { "en" })
                if (options.mode == DownloadMode.VIDEO && engineStatus.ffmpegReady) {
                    addOption("--embed-subs")
                }
            }
            if (options.sponsorBlock && engineStatus.ffmpegReady && !isIg) {
                addOption("--sponsorblock-remove", "sponsor,intro,outro,selfpromo")
            }

            // Extra user-defined yt-dlp flags (Seal-style power user feature)
            if (options.customArgs.isNotBlank()) {
                splitShellArgs(options.customArgs).forEach { addOption(it) }
            }
        }

        onProgress(0, "", "", "Extracting link...")

        var lastPrintedPath: String? = null
        val response = YoutubeDL.getInstance().execute(request, processId) { progress, etaInSeconds, line ->
            val pct = progress.toInt().coerceIn(0, 100)
            var speed = ""
            var eta = if (etaInSeconds > 0) "${etaInSeconds}s" else ""
            val m = progressRegex.find(line)
            if (m != null) {
                speed = m.groupValues.getOrNull(2).orEmpty()
                if (eta.isBlank()) eta = m.groupValues.getOrNull(3).orEmpty()
            }
            val stage = when {
                line.contains("[ExtractAudio]", ignoreCase = true) -> "Extracting audio..."
                line.contains("[Merger]", ignoreCase = true) -> "Merging video & audio..."
                line.contains("[EmbedThumbnail]", ignoreCase = true) -> "Embedding artwork..."
                line.contains("[Metadata]", ignoreCase = true) -> "Writing tags..."
                line.contains("[SponsorBlock]", ignoreCase = true) -> "Trimming sponsors..."
                else -> "Downloading..."
            }
            if (line.startsWith(jobDir.absolutePath)) {
                lastPrintedPath = line.trim()
            }
            onProgress(pct, speed, eta, stage)
        }

        val candidates = jobDir.walkTopDown()
            .filter { it.isFile && !it.name.endsWith(".part") && !it.name.endsWith(".ytdl") && !it.name.endsWith(".temp") }
            .filter { it.extension.lowercase(Locale.ROOT) !in setOf("jpg", "jpeg", "png", "webp", "vtt", "srt", "json") }
            .toList()

        val resultFile = lastPrintedPath?.let { File(it) }?.takeIf { it.exists() }
            ?: candidates.maxByOrNull { it.length() }
            ?: jobDir.walkTopDown().filter { it.isFile && !it.name.endsWith(".part") }.maxByOrNull { it.length() }
            ?: throw IllegalStateException("Download completed but output file was not found. ${response.err.take(200)}")

        // Move to permanent flat folder for clean paths
        val finalName = UrlUtils.sanitizeFileName(resultFile.nameWithoutExtension) + "." + resultFile.extension.lowercase(Locale.ROOT)
        var finalFile = File(mediaRootDir, finalName)
        if (finalFile.exists()) {
            finalFile = File(mediaRootDir, "${finalFile.nameWithoutExtension}_${System.currentTimeMillis()}.${finalFile.extension}")
        }
        resultFile.copyTo(finalFile, overwrite = true)

        // Check if thumbnail file was saved alongside
        val localThumbFile = jobDir.walkTopDown()
            .firstOrNull { it.isFile && it.extension.lowercase(Locale.ROOT) in setOf("jpg", "jpeg", "png", "webp") }
        val savedThumbPath = when {
            localThumbFile != null -> {
                val t = File(thumbsDir, "thumb_${System.currentTimeMillis()}.${localThumbFile.extension}")
                runCatching { localThumbFile.copyTo(t, overwrite = true); t.absolutePath }.getOrNull()
            }
            !options.expectedThumbnailUrl.isNullOrBlank() -> downloadThumbnail(options.expectedThumbnailUrl)
            else -> null
        }

        jobDir.deleteRecursively()

        val itemType = if (options.mode == DownloadMode.AUDIO) ItemType.AUDIO
        else UrlUtils.itemTypeFromExtension(finalFile.extension)

        val meta = readLocalMediaMeta(finalFile, itemType)
        val thumbFinal = savedThumbPath ?: meta.extractedThumbPath

        val prettyTitle = options.expectedTitle?.takeIf { it.isNotBlank() }
            ?: finalFile.nameWithoutExtension.replace(Regex("""\s\[[A-Za-z0-9_-]{6,15}]$"""), "")

        val fmtLabel = options.formatLabel.ifBlank {
            if (itemType == ItemType.AUDIO) "${finalFile.extension.uppercase()} • ${options.audioBitrateKbps}k"
            else "${options.videoMaxHeight?.let { "${it}p" } ?: "Best"} • ${finalFile.extension.uppercase()}"
        }

        return DownloadOutcome(
            file = finalFile,
            title = prettyTitle,
            uploader = options.expectedUploader.orEmpty(),
            itemType = itemType,
            mimeType = guessMimeFromExtension(finalFile.extension),
            durationMs = if (meta.durationMs > 0) meta.durationMs else options.expectedDurationMs,
            width = meta.width,
            height = meta.height,
            thumbnailPath = thumbFinal,
            remoteThumbnailUrl = options.expectedThumbnailUrl,
            formatLabel = fmtLabel,
        )
    }

    private fun downloadDirectFile(
        url: String,
        options: DownloadRequestOptions,
        onProgress: (percent: Int, speed: String, eta: String, stage: String) -> Unit,
    ): DownloadOutcome {
        onProgress(0, "", "", "Connecting...")
        val isMetaCdn = url.contains("cdninstagram.com", ignoreCase = true) ||
            url.contains("fbcdn.net", ignoreCase = true)
        val ua = if (isMetaCdn) {
            InstagramCookieHelper.cleanUserAgent(options.instagramUserAgent).ifBlank { USER_AGENT }
        } else {
            USER_AGENT
        }
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", ua)
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) throw IllegalStateException("HTTP ${resp.code} while downloading direct link")
            val body = resp.body ?: throw IllegalStateException("Empty response body")
            val total = body.contentLength()
            val contentType = resp.header("Content-Type")?.substringBefore(';')?.trim()?.lowercase(Locale.ROOT).orEmpty()
            val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(contentType)
            val ext = UrlUtils.guessDirectExtension(url) ?: extFromMime ?: "bin"

            val rawTitle = options.expectedTitle?.takeIf { it.isNotBlank() }
                ?: url.substringAfterLast('/').substringBefore('?').substringBeforeLast('.').ifBlank { "ShareVault_${System.currentTimeMillis()}" }
            val safeName = UrlUtils.sanitizeFileName(rawTitle) + "." + ext.lowercase(Locale.ROOT)
            var outFile = File(mediaRootDir, safeName)
            if (outFile.exists()) {
                outFile = File(mediaRootDir, "${outFile.nameWithoutExtension}_${System.currentTimeMillis()}.$ext")
            }

            body.byteStream().use { input ->
                FileOutputStream(outFile).use { output ->
                    val buffer = ByteArray(32 * 1024)
                    var read: Int
                    var downloaded = 0L
                    var lastEmit = 0L
                    val startTime = System.currentTimeMillis()
                    while (input.read(buffer).also { read = it } != -1) {
                        output.write(buffer, 0, read)
                        downloaded += read
                        val now = System.currentTimeMillis()
                        if (now - lastEmit > 250L) {
                            lastEmit = now
                            val elapsedSec = ((now - startTime) / 1000.0).coerceAtLeast(0.1)
                            val bps = (downloaded / elapsedSec).toLong()
                            val speed = "${UrlUtils.formatBytes(bps)}/s"
                            val pct = if (total > 0) ((downloaded * 100) / total).toInt().coerceIn(0, 99) else 0
                            val eta = if (total > 0 && bps > 0) "${((total - downloaded) / bps)}s" else ""
                            onProgress(pct, speed, eta, "Downloading...")
                        }
                    }
                }
            }

            val itemType = when {
                contentType.isNotBlank() && contentType != "application/octet-stream" -> UrlUtils.itemTypeFromMime(contentType)
                else -> UrlUtils.itemTypeFromExtension(ext)
            }
            val meta = readLocalMediaMeta(outFile, itemType)
            val savedThumb = when {
                itemType == ItemType.IMAGE -> outFile.absolutePath
                !options.expectedThumbnailUrl.isNullOrBlank() -> downloadThumbnail(options.expectedThumbnailUrl)
                else -> meta.extractedThumbPath
            }

            return DownloadOutcome(
                file = outFile,
                title = rawTitle,
                uploader = options.expectedUploader.orEmpty(),
                itemType = itemType,
                mimeType = contentType.ifBlank { guessMimeFromExtension(ext) },
                durationMs = meta.durationMs,
                width = meta.width,
                height = meta.height,
                thumbnailPath = savedThumb,
                remoteThumbnailUrl = options.expectedThumbnailUrl,
                formatLabel = "DIRECT • ${ext.uppercase()}",
            )
        }
    }

    private fun downloadThumbnail(url: String): String? {
        return runCatching {
            val req = Request.Builder().url(url).header("User-Agent", USER_AGENT).build()
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return null
                val bytes = resp.body?.bytes() ?: return null
                val out = File(thumbsDir, "thumb_${System.currentTimeMillis()}.jpg")
                out.writeBytes(bytes)
                out.absolutePath
            }
        }.getOrNull()
    }

    private data class LocalMeta(
        val durationMs: Long = 0L,
        val width: Int = 0,
        val height: Int = 0,
        val extractedThumbPath: String? = null,
    )

    private fun readLocalMediaMeta(file: File, type: ItemType): LocalMeta {
        if (type != ItemType.VIDEO && type != ItemType.AUDIO) return LocalMeta()
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val duration = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val width = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val height = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            var thumbPath: String? = null
            if (type == ItemType.VIDEO) {
                val frame = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                if (frame != null) {
                    val out = File(thumbsDir, "vthumb_${System.currentTimeMillis()}.jpg")
                    FileOutputStream(out).use { fos -> frame.compress(Bitmap.CompressFormat.JPEG, 82, fos) }
                    frame.recycle()
                    thumbPath = out.absolutePath
                }
            } else if (type == ItemType.AUDIO) {
                val art = retriever.embeddedPicture
                if (art != null) {
                    val out = File(thumbsDir, "athumb_${System.currentTimeMillis()}.jpg")
                    out.writeBytes(art)
                    thumbPath = out.absolutePath
                }
            }
            LocalMeta(duration, width, height, thumbPath)
        } catch (_: Throwable) {
            LocalMeta()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun splitShellArgs(raw: String): List<String> {
        val out = mutableListOf<String>()
        val matcher = Regex("""[^\s"']+|"([^"]*)"|'([^']*)'""").findAll(raw)
        for (m in matcher) {
            out.add(m.groupValues[1].ifEmpty { m.groupValues[2].ifEmpty { m.value } })
        }
        return out
    }

    private fun guessMimeFromUrl(url: String): String =
        guessMimeFromExtension(UrlUtils.guessDirectExtension(url).orEmpty())

    private fun guessMimeFromExtension(ext: String): String {
        val e = ext.lowercase(Locale.ROOT).trimStart('.')
        return MimeTypeMap.getSingleton().getMimeTypeFromExtension(e) ?: when (e) {
            "mp3" -> "audio/mpeg"
            "m4a" -> "audio/mp4"
            "opus" -> "audio/opus"
            "flac" -> "audio/flac"
            "webm" -> "video/webm"
            "mkv" -> "video/x-matroska"
            "mp4" -> "video/mp4"
            "pdf" -> "application/pdf"
            "apk" -> "application/vnd.android.package-archive"
            else -> "application/octet-stream"
        }
    }

    companion object {
        const val USER_AGENT =
            "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0 Mobile Safari/537.36"
        const val DESKTOP_USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    }
}
