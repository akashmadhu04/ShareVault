package com.sharevault.app.ui.screens

import android.annotation.SuppressLint
import android.database.sqlite.SQLiteDatabase
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sharevault.app.engine.ExtractedMediaInfo
import com.sharevault.app.engine.PlaylistEntry
import com.sharevault.app.engine.UrlUtils
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Utility matching Seal's WebView cookie extraction: reads Android's Chromium SQLite
 * cookie DB first for accurate subdomain/path/expiry/HttpOnly flags, falling back to
 * CookieManager.getCookie() when needed.
 */
object InstagramCookieHelper {
    private const val WEBKIT_EPOCH_DIFF_SEC = 11_644_473_600L
    private const val DEFAULT_COOKIE_TTL_SEC = 60L * 60L * 24L * 180L
    private val INSTAGRAM_DOMAINS = listOf(
        "https://www.instagram.com",
        "https://instagram.com",
        "https://i.instagram.com",
        "https://m.instagram.com",
    )

    fun cleanUserAgent(rawUa: String): String = rawUa
        .replace("; wv)", ")")
        .replace(" wv)", ")")
        .replace(Regex("""\s+Version/\d+\.\d+"""), "")
        .replace(Regex("""\s+"""), " ")
        .trim()

    fun hasValidSessionCookie(cookiesFilePath: String?): Boolean {
        if (cookiesFilePath.isNullOrBlank()) return false
        val file = File(cookiesFilePath)
        if (!file.exists() || file.length() <= 0L) return false
        val nowSec = System.currentTimeMillis() / 1000L
        return runCatching {
            file.useLines { seq ->
                seq.any { rawLine ->
                    val line = rawLine.trim()
                    if (line.isEmpty() || (line.startsWith("#") && !line.startsWith("#HttpOnly_"))) {
                        return@any false
                    }
                    val parts = line.removePrefix("#HttpOnly_").split('\t')
                    if (parts.size < 7) return@any false
                    val domain = parts[0]
                    val expiry = parts[4].toLongOrNull() ?: 0L
                    val name = parts[5]
                    val value = parts[6]
                    domain.contains("instagram.com", ignoreCase = true) &&
                        name == "sessionid" &&
                        value.isNotBlank() &&
                        (expiry <= 0L || expiry > nowSec)
                }
            }
        }.getOrDefault(false)
    }

    fun readSessionIdFromWebView(): String? {
        val cm = CookieManager.getInstance()
        for (domain in INSTAGRAM_DOMAINS) {
            val cookieStr = cm.getCookie(domain).orEmpty()
            for (part in cookieStr.split(';')) {
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val k = part.substring(0, idx).trim()
                    val v = part.substring(idx + 1).trim()
                    if (k == "sessionid" && v.isNotBlank()) return v
                }
            }
        }
        return null
    }

    fun clearInstagramCookies(context: android.content.Context, onDone: (() -> Unit)? = null) {
        val cm = CookieManager.getInstance()
        // Delete saved master cookies.txt and any temp file first
        runCatching { File(context.filesDir, "cookies.txt").delete() }
        runCatching { File(context.filesDir, "cookies.txt.tmp").delete() }

        // Expire known Instagram cookies across all subdomains (WebView is Instagram-only in ShareVault)
        val expiredDomains = listOf(".instagram.com", "www.instagram.com", "instagram.com", "i.instagram.com", "m.instagram.com")
        val cookieNames = mutableSetOf("sessionid", "ds_user_id", "csrftoken", "rur", "mid", "ig_did", "ig_nrcb", "shbid", "shbts", "datr")
        INSTAGRAM_DOMAINS.forEach { d ->
            cm.getCookie(d).orEmpty().split(';').forEach { part ->
                val name = part.substringBefore('=').trim()
                if (name.isNotBlank()) cookieNames.add(name)
            }
        }
        INSTAGRAM_DOMAINS.forEach { url ->
            cookieNames.forEach { name ->
                expiredDomains.forEach { dom ->
                    cm.setCookie(url, "$name=; Domain=$dom; Path=/; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Secure")
                }
                cm.setCookie(url, "$name=; Path=/; Max-Age=0; Expires=Thu, 01 Jan 1970 00:00:00 GMT; Secure")
            }
        }
        // Also clear Chromium's full WebView cookie store so HttpOnly cookies are guaranteed gone
        cm.removeAllCookies {
            runCatching { cm.flush() }
            onDone?.invoke()
        }
    }

    fun exportCookiesToFile(context: android.content.Context): Pair<String, Boolean> {
        val cm = CookieManager.getInstance()
        runCatching { cm.flush() }

        val nowSec = System.currentTimeMillis() / 1000L
        val fallbackExpiry = nowSec + DEFAULT_COOKIE_TTL_SEC
        val lines = mutableListOf<String>()
        val seenKeys = mutableSetOf<String>()
        val seenNames = mutableSetOf<String>()
        var hasSession = false

        // 1. Seal's method: read Chromium SQLite cookie DB directly (preserves real host/path/secure/expiry!)
        val dbCandidates = listOf(
            File(context.dataDir, "app_webview/Default/Cookies"),
            File(context.dataDir, "app_webview/Cookies"),
        )
        val sqliteDb = dbCandidates.firstOrNull { it.exists() && it.length() > 0L }
        if (sqliteDb != null) {
            runCatching {
                SQLiteDatabase.openDatabase(sqliteDb.absolutePath, null, SQLiteDatabase.OPEN_READONLY).use { db ->
                    db.rawQuery(
                        "SELECT host_key, path, is_secure, expires_utc, name, value FROM cookies WHERE host_key LIKE '%instagram.com%'",
                        null,
                    ).use { cursor ->
                        while (cursor.moveToNext()) {
                            val rawHost = cursor.getString(0)?.trim() ?: continue
                            val path = cursor.getString(1)?.ifBlank { "/" } ?: "/"
                            val secure = if (cursor.getLong(2) == 1L) "TRUE" else "FALSE"
                            val rawExpiry = cursor.getLong(3)
                            // Chromium stores expires_utc in microseconds since 1601-01-01
                            val expirySec = when {
                                rawExpiry <= 0L -> fallbackExpiry
                                rawExpiry > 100_000_000_000_000L -> ((rawExpiry / 1_000_000L) - WEBKIT_EPOCH_DIFF_SEC).coerceAtLeast(0L)
                                else -> rawExpiry
                            }
                            if (rawExpiry > 0L && expirySec <= nowSec) continue
                            val name = cursor.getString(4)?.trim() ?: continue
                            val value = cursor.getString(5)?.trim() ?: ""
                            if (name.isBlank() || value.isBlank()) continue
                            val includeSubdomains = if (rawHost.startsWith(".")) "TRUE" else "FALSE"
                            val key = "$rawHost|$path|$name"
                            if (!seenKeys.add(key)) continue
                            seenNames.add(name)
                            if (name == "sessionid") hasSession = true
                            lines.add("$rawHost\t$includeSubdomains\t$path\t$secure\t$expirySec\t$name\t$value")
                        }
                    }
                }
            }
        }

        // 2. Fallback / supplement from CookieManager across all Instagram subdomains
        INSTAGRAM_DOMAINS.forEach { d ->
            cm.getCookie(d).orEmpty().split(';').forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val k = part.substring(0, idx).trim()
                    val v = part.substring(idx + 1).trim()
                    if (k.isNotBlank() && v.isNotBlank() && k !in seenNames) {
                        seenNames.add(k)
                        seenKeys.add(".instagram.com|/|$k")
                        if (k == "sessionid") hasSession = true
                        lines.add(".instagram.com\tTRUE\t/\tTRUE\t$fallbackExpiry\t$k\t$v")
                    }
                }
            }
        }

        if (lines.isEmpty()) return "" to false
        val outFile = File(context.filesDir, "cookies.txt")
        // Never overwrite an existing valid session cookie file with a session-less snapshot
        if (!hasSession && hasValidSessionCookie(outFile.absolutePath)) {
            return outFile.absolutePath to true
        }
        val content = buildString {
            appendLine("# Netscape HTTP Cookie File")
            appendLine("# Exported locally by ShareVault")
            lines.forEach { appendLine(it) }
        }
        val tmpFile = File(context.filesDir, "cookies.txt.tmp")
        tmpFile.writeText(content)
        if (!tmpFile.renameTo(outFile)) {
            outFile.writeText(content)
            tmpFile.delete()
        }
        return outFile.absolutePath to hasSession
    }
}

/**
 * Built-in Chromium WebView extractor for Instagram Reels, Posts, Carousels, and Stories.
 * Uses real Chromium TLS + live JS + the user's WebView cookies to bypass Python/urllib
 * 429 blocks and React-only embed pages, automatically intercepting video_versions,
 * progressive .mp4 streams, and high-res photos!
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InstagramWebViewExtractorDialog(
    targetUrl: String,
    onDismiss: () -> Unit,
    onExtracted: (ExtractedMediaInfo) -> Unit,
    onCookiesUpdated: (cookiesPath: String, cleanUa: String) -> Unit,
) {
    val context = LocalContext.current
    val normalizedUrl = remember(targetUrl) { UrlUtils.normalizeUrl(targetUrl) }
    val shortcode = remember(normalizedUrl) { UrlUtils.extractInstagramShortcode(normalizedUrl).orEmpty() }
    val mediaPk = remember(shortcode) { UrlUtils.shortcodeToInstagramPk(shortcode) }

    var progress by remember { mutableIntStateOf(0) }
    var statusText by remember { mutableStateOf("Loading Instagram with Chromium...") }
    var capturedInfo by remember { mutableStateOf<ExtractedMediaInfo?>(null) }
    var delivered by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun deliver(info: ExtractedMediaInfo) {
        if (delivered) return
        delivered = true
        capturedInfo = info
        // Also persist cookies + clean UA if signed in
        val (cookiePath, hasSession) = InstagramCookieHelper.exportCookiesToFile(context)
        val ua = webViewRef?.settings?.userAgentString?.let(InstagramCookieHelper::cleanUserAgent).orEmpty()
        if (hasSession && cookiePath.isNotBlank()) {
            onCookiesUpdated(cookiePath, ua)
        }
        onExtracted(info)
    }

    // Active JS poller: tries (1) in-browser /api/v1/media/{pk}/info/ fetch, (2) DOM <video>/<img>, (3) performance resources
    LaunchedEffect(webViewRef, delivered) {
        val wv = webViewRef ?: return@LaunchedEffect
        var attempts = 0
        while (!delivered && attempts < 60) {
            delay(1000L)
            attempts++
            if (attempts == 3 && mediaPk != null) {
                // Run authenticated/browser-TLS fetch right inside Chromium!
                val jsApi = """
                    (async () => {
                        try {
                            const m = document.cookie.match(/csrftoken=([^;]+)/);
                            const csrf = m ? m[1] : '';
                            const r = await fetch('https://www.instagram.com/api/v1/media/$mediaPk/info/', {
                                credentials: 'include',
                                headers: {
                                    'X-IG-App-ID': '936619743392459',
                                    'X-CSRFToken': csrf,
                                    'X-Requested-With': 'XMLHttpRequest'
                                }
                            });
                            if (r.ok) {
                                const j = await r.json();
                                if (j && j.items && j.items.length > 0) {
                                    window.SVBridge.onApiJson(JSON.stringify(j.items[0]));
                                }
                            }
                        } catch (e) {}
                    })();
                """.trimIndent()
                wv.evaluateJavascript(jsApi, null)
            }

            // Always inspect DOM <video>, <source>, performance resources, and high-res <img>
            val jsDom = """
                (() => {
                    const out = { videos: [], images: [], title: document.title || '' };
                    document.querySelectorAll('video').forEach(v => {
                        if (v.currentSrc && v.currentSrc.startsWith('http')) out.videos.push(v.currentSrc);
                        if (v.src && v.src.startsWith('http')) out.videos.push(v.src);
                        v.querySelectorAll('source').forEach(s => {
                            if (s.src && s.src.startsWith('http')) out.videos.push(s.src);
                        });
                    });
                    try {
                        performance.getEntriesByType('resource').forEach(r => {
                            const u = r.name || '';
                            if ((u.includes('cdninstagram.com') || u.includes('fbcdn.net')) &&
                                !u.includes('static.cdninstagram.com') &&
                                (u.includes('.mp4') || u.includes('video'))) {
                                out.videos.push(u);
                            }
                        });
                    } catch (e) {}
                    document.querySelectorAll('meta[property="og:video"], meta[property="og:video:secure_url"]').forEach(m => {
                        if (m.content && m.content.startsWith('http')) out.videos.push(m.content);
                    });
                    document.querySelectorAll('img').forEach(im => {
                        const u = im.currentSrc || im.src || '';
                        if (u.startsWith('http') &&
                            (u.includes('cdninstagram.com') || u.includes('fbcdn.net')) &&
                            !u.includes('static.cdninstagram.com') &&
                            !u.includes('rsrc.php') &&
                            (im.naturalWidth >= 400 || im.width >= 300)) {
                            out.images.push(u);
                        }
                    });
                    return JSON.stringify(out);
                })();
            """.trimIndent()
            wv.evaluateJavascript(jsDom) { raw ->
                if (delivered || raw.isNullOrBlank() || raw == "null") return@evaluateJavascript
                runCatching {
                    val unquoted = JSONObject("{\"v\":$raw}").getString("v")
                    val obj = JSONObject(unquoted)
                    val vids = obj.optJSONArray("videos") ?: JSONArray()
                    for (i in 0 until vids.length()) {
                        val vUrl = vids.optString(i)
                        if (vUrl.startsWith("http") && !vUrl.contains("bytestart=")) {
                            deliver(
                                ExtractedMediaInfo(
                                    url = vUrl,
                                    title = obj.optString("title").ifBlank { "Instagram $shortcode" }.take(90),
                                    platform = "Instagram",
                                    isDirectFile = true,
                                    directMimeType = "video/mp4",
                                )
                            )
                            return@evaluateJavascript
                        }
                    }
                    // Save image candidate only after waiting a few seconds in case a video is still loading
                    if (attempts >= 5) {
                        val imgs = obj.optJSONArray("images") ?: JSONArray()
                        if (imgs.length() > 0) {
                            val imgUrl = imgs.optString(0)
                            if (imgUrl.startsWith("http")) {
                                statusText = "Found photo — tap Download Photo or keep scrolling/signing in"
                                capturedInfo = ExtractedMediaInfo(
                                    url = imgUrl,
                                    title = obj.optString("title").ifBlank { "Instagram $shortcode" }.take(90),
                                    platform = "Instagram",
                                    thumbnailUrl = imgUrl,
                                    isDirectFile = true,
                                    directMimeType = "image/jpeg",
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onDismiss) { Icon(Icons.Rounded.Close, "Close") }
                        Column {
                            Text("Instagram Extractor", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (!delivered) {
                                    CircularProgressIndicator(modifier = Modifier.size(11.dp), strokeWidth = 1.5.dp)
                                    Spacer(Modifier.width(5.dp))
                                } else {
                                    Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                    Spacer(Modifier.width(4.dp))
                                }
                                Text(
                                    statusText,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    capturedInfo?.let { info ->
                        Button(
                            onClick = { deliver(info) },
                            modifier = Modifier.padding(end = 8.dp),
                        ) {
                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(if (info.directMimeType.startsWith("video")) "Save Video" else "Save Photo")
                        }
                    }
                }

                if (progress in 1..99) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                }

                Surface(color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "If Instagram asks you to sign in, log in right here — ShareVault saves your session locally and grabs the Reel/Post automatically.",
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.mediaPlaybackRequiresUserGesture = false
                            settings.userAgentString = InstagramCookieHelper.cleanUserAgent(settings.userAgentString)
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)

                            addJavascriptInterface(
                                object {
                                    @JavascriptInterface
                                    fun onApiJson(rawItemJson: String) {
                                        runCatching {
                                            val item = JSONObject(rawItemJson)
                                            val username = item.optJSONObject("user")?.optString("username").orEmpty()
                                            val caption = item.optJSONObject("caption")?.optString("text").orEmpty()
                                            val title = caption.lineSequence().firstOrNull()?.trim()?.take(80)?.ifBlank { null }
                                                ?: if (username.isNotBlank()) "Instagram by @$username ($shortcode)" else "Instagram $shortcode"

                                            val carousel = item.optJSONArray("carousel_media")
                                            if (carousel != null && carousel.length() > 0) {
                                                val entries = mutableListOf<PlaylistEntry>()
                                                for (i in 0 until carousel.length()) {
                                                    val s = carousel.optJSONObject(i) ?: continue
                                                    val v = s.optJSONArray("video_versions")?.optJSONObject(0)?.optString("url").orEmpty()
                                                    val im = s.optJSONObject("image_versions2")?.optJSONArray("candidates")
                                                        ?.optJSONObject(0)?.optString("url").orEmpty()
                                                    val m = v.ifBlank { im }
                                                    if (m.isNotBlank()) {
                                                        entries.add(
                                                            PlaylistEntry(
                                                                id = s.optString("id", "slide_$i"),
                                                                title = "$title — Slide ${i + 1}",
                                                                url = m,
                                                                uploader = username,
                                                                durationSec = s.optDouble("video_duration", 0.0).toLong(),
                                                                thumbnailUrl = im.ifBlank { m },
                                                            )
                                                        )
                                                    }
                                                }
                                                if (entries.isNotEmpty()) {
                                                    post {
                                                        statusText = "Captured ${entries.size}-slide carousel!"
                                                        deliver(
                                                            ExtractedMediaInfo(
                                                                url = normalizedUrl,
                                                                title = title,
                                                                uploader = username,
                                                                platform = "Instagram",
                                                                description = caption.take(400),
                                                                thumbnailUrl = entries.first().thumbnailUrl,
                                                                isPlaylist = true,
                                                                playlistEntries = entries,
                                                            )
                                                        )
                                                    }
                                                    return
                                                }
                                            }

                                            val videoUrl = item.optJSONArray("video_versions")?.optJSONObject(0)?.optString("url").orEmpty()
                                            val imgUrl = item.optJSONObject("image_versions2")?.optJSONArray("candidates")
                                                ?.optJSONObject(0)?.optString("url").orEmpty()
                                            val mediaUrl = videoUrl.ifBlank { imgUrl }
                                            if (mediaUrl.isNotBlank()) {
                                                post {
                                                    statusText = if (videoUrl.isNotBlank()) "Captured video!" else "Captured photo!"
                                                    deliver(
                                                        ExtractedMediaInfo(
                                                            url = mediaUrl,
                                                            title = title,
                                                            uploader = username,
                                                            platform = "Instagram",
                                                            description = caption.take(400),
                                                            durationSec = item.optDouble("video_duration", 0.0).toLong(),
                                                            thumbnailUrl = imgUrl.ifBlank { mediaUrl },
                                                            isDirectFile = true,
                                                            directMimeType = if (videoUrl.isNotBlank()) "video/mp4" else "image/jpeg",
                                                        )
                                                    )
                                                }
                                            }
                                        }
                                    }
                                },
                                "SVBridge",
                            )

                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }

                            webViewClient = object : WebViewClient() {
                                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                                    val u = request?.url?.toString().orEmpty()
                                    if (!delivered &&
                                        (u.contains("cdninstagram.com") || u.contains("fbcdn.net")) &&
                                        !u.contains("static.cdninstagram.com") &&
                                        !u.contains("rsrc.php") &&
                                        (u.contains(".mp4") && !u.contains("bytestart="))
                                    ) {
                                        post {
                                            statusText = "Intercepted MP4 stream!"
                                            deliver(
                                                ExtractedMediaInfo(
                                                    url = u,
                                                    title = "Instagram $shortcode",
                                                    platform = "Instagram",
                                                    isDirectFile = true,
                                                    directMimeType = "video/mp4",
                                                )
                                            )
                                        }
                                    }
                                    return super.shouldInterceptRequest(view, request)
                                }

                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!delivered) {
                                        statusText = "Scanning page for video/photo..."
                                    }
                                }
                            }

                            webViewRef = this
                            loadUrl(normalizedUrl)
                        }
                    },
                )
            }
        }
    }
}
