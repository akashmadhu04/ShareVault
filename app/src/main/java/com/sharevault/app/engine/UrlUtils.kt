package com.sharevault.app.engine

import android.net.Uri
import com.sharevault.app.data.model.ItemType
import java.util.Locale

object UrlUtils {
    private val URL_REGEX = Regex("""https?://[^\s<>"'\]\)]+""", RegexOption.IGNORE_CASE)

    private val DIRECT_VIDEO_EXT = setOf("mp4", "mkv", "webm", "mov", "avi", "m4v", "3gp", "flv", "ts")
    private val DIRECT_AUDIO_EXT = setOf("mp3", "m4a", "opus", "ogg", "flac", "wav", "aac", "wma")
    private val DIRECT_IMAGE_EXT = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp", "heic", "avif")
    private val DIRECT_DOC_EXT = setOf("pdf", "zip", "rar", "7z", "tar", "gz", "apk", "epub", "docx", "xlsx", "pptx", "txt", "csv")

    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = URL_REGEX.find(text.trim())?.value ?: return null
        return match.trimEnd('.', ',', ';', '!', '?', ')', ']', '>')
    }

    fun isValidHttpUrl(url: String): Boolean {
        val u = url.trim()
        return (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) &&
            u.length > 10
    }

    fun isInstagramUrl(url: String?): Boolean {
        val host = domainOf(url) ?: return false
        return host.contains("instagram.com") || host.contains("instagr.am")
    }

    fun isInstagramShareRedirect(url: String?): Boolean {
        if (!isInstagramUrl(url)) return false
        val path = runCatching { Uri.parse(url).path.orEmpty() }.getOrDefault("")
        return path.startsWith("/share/", ignoreCase = true)
    }

    fun normalizeUrl(rawUrl: String): String {
        val url = extractFirstUrl(rawUrl) ?: rawUrl.trim()
        if (!isInstagramUrl(url)) return url
        return runCatching {
            val uri = Uri.parse(url)
            val path = uri.path.orEmpty()
            // If Instagram bounced us to /accounts/login/?next=..., unwrap the real post/reel URL
            if (path.startsWith("/accounts/login", ignoreCase = true)) {
                val next = uri.getQueryParameter("next")
                if (!next.isNullOrBlank()) {
                    val target = if (next.startsWith("http")) next else "https://www.instagram.com$next"
                    return normalizeUrl(target)
                }
            }
            val cleanPath = path
                .replace(Regex("^/reels/"), "/reel/")
                .let { if (it.endsWith("/")) it else "$it/" }
            // yt-dlp's Instagram _VALID_URL only matches (?:www\.)?instagram.com (NOT m.instagram.com or instagr.am)
            Uri.Builder()
                .scheme("https")
                .authority("www.instagram.com")
                .path(cleanPath)
                .build()
                .toString()
        }.getOrDefault(url)
    }

    fun extractInstagramShortcode(url: String?): String? {
        if (!isInstagramUrl(url)) return null
        val match = Regex("""/(?:p|reel|reels|tv)/([A-Za-z0-9_-]+)""").find(url.orEmpty())
        return match?.groupValues?.getOrNull(1)
    }

    /**
     * Converts an Instagram URL shortcode (base64 alphabet) into its numeric media PK
     * for calling /api/v1/media/{pk}/info/ directly.
     */
    fun shortcodeToInstagramPk(shortcode: String): String? {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_"
        val clean = shortcode.take(11) // private posts may append 28 chars after the 11-char shortcode
        if (clean.isBlank()) return null
        var pk = java.math.BigInteger.ZERO
        val base = java.math.BigInteger.valueOf(64)
        for (ch in clean) {
            val idx = alphabet.indexOf(ch)
            if (idx < 0) return null
            pk = pk.multiply(base).add(java.math.BigInteger.valueOf(idx.toLong()))
        }
        return pk.toString()
    }

    fun domainOf(url: String?): String? {
        if (url.isNullOrBlank()) return null
        return runCatching {
            Uri.parse(url).host?.removePrefix("www.")?.removePrefix("m.")?.lowercase(Locale.ROOT)
        }.getOrNull()
    }

    fun detectPlatform(url: String?): String {
        val host = domainOf(url) ?: return "Web"
        return when {
            host.contains("music.youtube.com") -> "YouTube Music"
            host.contains("youtube.com") || host.contains("youtu.be") -> "YouTube"
            host.contains("instagram.com") || host.contains("instagr.am") -> "Instagram"
            host.contains("tiktok.com") -> "TikTok"
            host.contains("twitter.com") || host == "x.com" || host.endsWith(".x.com") || host.contains("t.co") -> "X / Twitter"
            host.contains("reddit.com") || host.contains("redd.it") -> "Reddit"
            host.contains("soundcloud.com") -> "SoundCloud"
            host.contains("facebook.com") || host.contains("fb.watch") || host.contains("fb.com") -> "Facebook"
            host.contains("vimeo.com") -> "Vimeo"
            host.contains("twitch.tv") -> "Twitch"
            host.contains("pinterest.") || host.contains("pin.it") -> "Pinterest"
            host.contains("dailymotion.com") || host.contains("dai.ly") -> "Dailymotion"
            host.contains("bilibili.com") || host.contains("b23.tv") -> "Bilibili"
            host.contains("threads.net") -> "Threads"
            host.contains("bandcamp.com") -> "Bandcamp"
            host.contains("mixcloud.com") -> "Mixcloud"
            host.contains("tumblr.com") -> "Tumblr"
            host.contains("streamable.com") -> "Streamable"
            host.contains("linkedin.com") -> "LinkedIn"
            host.contains("spotify.com") -> "Spotify"
            host.contains("drive.google.com") -> "Google Drive"
            host.contains("github.com") -> "GitHub"
            else -> host.substringBefore('.').replaceFirstChar { it.uppercase() }
        }
    }

    fun isLikelyKnownExtractorSite(url: String): Boolean {
        val host = domainOf(url) ?: return false
        val known = listOf(
            "youtube.com", "youtu.be", "instagram.com", "instagr.am", "tiktok.com",
            "twitter.com", "x.com", "reddit.com", "redd.it", "soundcloud.com",
            "facebook.com", "fb.watch", "vimeo.com", "twitch.tv", "pinterest.",
            "pin.it", "dailymotion.com", "dai.ly", "bilibili.com", "b23.tv",
            "threads.net", "bandcamp.com", "mixcloud.com", "streamable.com",
            "tumblr.com", "linkedin.com", "rumble.com", "odysee.com", "kick.com",
            "ted.com", "archive.org",
        )
        return known.any { host.contains(it) }
    }

    fun guessDirectExtension(url: String): String? {
        val path = runCatching { Uri.parse(url).path }.getOrNull() ?: return null
        val last = path.substringAfterLast('/', "")
        if (!last.contains('.')) return null
        val ext = last.substringAfterLast('.').lowercase(Locale.ROOT)
        return ext.takeIf { it.length in 2..5 }
    }

    fun isLikelyDirectFile(url: String): Boolean {
        if (isLikelyKnownExtractorSite(url)) return false
        val ext = guessDirectExtension(url) ?: return false
        return ext in DIRECT_VIDEO_EXT || ext in DIRECT_AUDIO_EXT || ext in DIRECT_IMAGE_EXT || ext in DIRECT_DOC_EXT
    }

    fun itemTypeFromExtension(ext: String?): ItemType {
        val e = ext?.lowercase(Locale.ROOT)?.trimStart('.') ?: return ItemType.FILE
        return when {
            e in DIRECT_AUDIO_EXT -> ItemType.AUDIO
            e in DIRECT_VIDEO_EXT -> ItemType.VIDEO
            e in DIRECT_IMAGE_EXT -> ItemType.IMAGE
            e == "pdf" -> ItemType.PDF
            else -> ItemType.FILE
        }
    }

    fun itemTypeFromMime(mime: String?): ItemType {
        val m = mime?.lowercase(Locale.ROOT) ?: return ItemType.FILE
        return when {
            m.startsWith("audio/") -> ItemType.AUDIO
            m.startsWith("video/") -> ItemType.VIDEO
            m.startsWith("image/") -> ItemType.IMAGE
            m == "application/pdf" -> ItemType.PDF
            else -> ItemType.FILE
        }
    }

    fun sanitizeFileName(raw: String, maxLen: Int = 80): String {
        val cleaned = raw
            .replace(Regex("""[\\/:*?"<>|\u0000-\u001F]"""), "_")
            .replace(Regex("""\s+"""), " ")
            .trim()
            .trim('.')
        return if (cleaned.isBlank()) "sharevault_media" else cleaned.take(maxLen)
    }

    fun formatBytes(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        return when {
            gb >= 1.0 -> String.format(Locale.US, "%.2f GB", gb)
            mb >= 1.0 -> String.format(Locale.US, "%.1f MB", mb)
            kb >= 1.0 -> String.format(Locale.US, "%.0f KB", kb)
            else -> "$bytes B"
        }
    }

    fun formatDuration(ms: Long): String {
        if (ms <= 0L) return ""
        val totalSec = ms / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        return if (h > 0) String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        else String.format(Locale.US, "%d:%02d", m, s)
    }
}
