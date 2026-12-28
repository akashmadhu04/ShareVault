package com.sharevault.app.data.prefs

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sharevault.app.data.model.ThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.vaultDataStore by preferencesDataStore(name = "sharevault_settings")

data class UserSettings(
    val defaultVideoQuality: String = "1080", // best, 1080, 720, 480, 360
    val defaultAudioFormat: String = "mp3",   // mp3, m4a, opus, flac
    val defaultAudioBitrate: Int = 192,       // 320, 256, 192, 128
    val embedThumbnail: Boolean = true,
    val embedMetadata: Boolean = true,
    val downloadSubtitles: Boolean = false,
    val subtitleLang: String = "en",
    val sponsorBlock: Boolean = false,
    val useAria2c: Boolean = false,
    val autoExportMediaStore: Boolean = true,
    val biometricLock: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val dynamicColor: Boolean = false,
    val customYtDlpArgs: String = "",
    val cookiesFilePath: String = "",
    val instagramUserAgent: String = "",
    val ytDlpChannel: String = "stable",      // stable, nightly
    val ytDlpVersion: String = "",
)

class AppSettings(private val context: Context) {
    private object Keys {
        val VIDEO_QUALITY = stringPreferencesKey("video_quality")
        val AUDIO_FORMAT = stringPreferencesKey("audio_format")
        val AUDIO_BITRATE = intPreferencesKey("audio_bitrate")
        val EMBED_THUMBNAIL = booleanPreferencesKey("embed_thumbnail")
        val EMBED_METADATA = booleanPreferencesKey("embed_metadata")
        val DOWNLOAD_SUBTITLES = booleanPreferencesKey("download_subtitles")
        val SUBTITLE_LANG = stringPreferencesKey("subtitle_lang")
        val SPONSOR_BLOCK = booleanPreferencesKey("sponsor_block")
        val USE_ARIA2C = booleanPreferencesKey("use_aria2c")
        val AUTO_EXPORT = booleanPreferencesKey("auto_export_mediastore")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val DYNAMIC_COLOR = booleanPreferencesKey("dynamic_color")
        val CUSTOM_ARGS = stringPreferencesKey("custom_ytdlp_args")
        val COOKIES_PATH = stringPreferencesKey("cookies_file_path")
        val IG_USER_AGENT = stringPreferencesKey("instagram_user_agent")
        val YTDLP_CHANNEL = stringPreferencesKey("ytdlp_channel")
        val YTDLP_VERSION = stringPreferencesKey("ytdlp_version")
    }

    val settings: Flow<UserSettings> = context.vaultDataStore.data.map { p ->
        UserSettings(
            defaultVideoQuality = p[Keys.VIDEO_QUALITY] ?: "1080",
            defaultAudioFormat = p[Keys.AUDIO_FORMAT] ?: "mp3",
            defaultAudioBitrate = p[Keys.AUDIO_BITRATE] ?: 192,
            embedThumbnail = p[Keys.EMBED_THUMBNAIL] ?: true,
            embedMetadata = p[Keys.EMBED_METADATA] ?: true,
            downloadSubtitles = p[Keys.DOWNLOAD_SUBTITLES] ?: false,
            subtitleLang = p[Keys.SUBTITLE_LANG] ?: "en",
            sponsorBlock = p[Keys.SPONSOR_BLOCK] ?: false,
            useAria2c = p[Keys.USE_ARIA2C] ?: false,
            autoExportMediaStore = p[Keys.AUTO_EXPORT] ?: true,
            biometricLock = p[Keys.BIOMETRIC_LOCK] ?: false,
            themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: "DARK") }.getOrDefault(ThemeMode.DARK),
            dynamicColor = p[Keys.DYNAMIC_COLOR] ?: false,
            customYtDlpArgs = p[Keys.CUSTOM_ARGS] ?: "",
            cookiesFilePath = p[Keys.COOKIES_PATH] ?: "",
            instagramUserAgent = p[Keys.IG_USER_AGENT] ?: "",
            ytDlpChannel = p[Keys.YTDLP_CHANNEL] ?: "stable",
            ytDlpVersion = p[Keys.YTDLP_VERSION] ?: "",
        )
    }

    suspend fun update(transform: (UserSettings) -> UserSettings) {
        context.vaultDataStore.edit { p ->
            val current = UserSettings(
                defaultVideoQuality = p[Keys.VIDEO_QUALITY] ?: "1080",
                defaultAudioFormat = p[Keys.AUDIO_FORMAT] ?: "mp3",
                defaultAudioBitrate = p[Keys.AUDIO_BITRATE] ?: 192,
                embedThumbnail = p[Keys.EMBED_THUMBNAIL] ?: true,
                embedMetadata = p[Keys.EMBED_METADATA] ?: true,
                downloadSubtitles = p[Keys.DOWNLOAD_SUBTITLES] ?: false,
                subtitleLang = p[Keys.SUBTITLE_LANG] ?: "en",
                sponsorBlock = p[Keys.SPONSOR_BLOCK] ?: false,
                useAria2c = p[Keys.USE_ARIA2C] ?: false,
                autoExportMediaStore = p[Keys.AUTO_EXPORT] ?: true,
                biometricLock = p[Keys.BIOMETRIC_LOCK] ?: false,
                themeMode = runCatching { ThemeMode.valueOf(p[Keys.THEME_MODE] ?: "DARK") }.getOrDefault(ThemeMode.DARK),
                dynamicColor = p[Keys.DYNAMIC_COLOR] ?: false,
                customYtDlpArgs = p[Keys.CUSTOM_ARGS] ?: "",
                cookiesFilePath = p[Keys.COOKIES_PATH] ?: "",
                instagramUserAgent = p[Keys.IG_USER_AGENT] ?: "",
                ytDlpChannel = p[Keys.YTDLP_CHANNEL] ?: "stable",
                ytDlpVersion = p[Keys.YTDLP_VERSION] ?: "",
            )
            val next = transform(current)
            p[Keys.VIDEO_QUALITY] = next.defaultVideoQuality
            p[Keys.AUDIO_FORMAT] = next.defaultAudioFormat
            p[Keys.AUDIO_BITRATE] = next.defaultAudioBitrate
            p[Keys.EMBED_THUMBNAIL] = next.embedThumbnail
            p[Keys.EMBED_METADATA] = next.embedMetadata
            p[Keys.DOWNLOAD_SUBTITLES] = next.downloadSubtitles
            p[Keys.SUBTITLE_LANG] = next.subtitleLang
            p[Keys.SPONSOR_BLOCK] = next.sponsorBlock
            p[Keys.USE_ARIA2C] = next.useAria2c
            p[Keys.AUTO_EXPORT] = next.autoExportMediaStore
            p[Keys.BIOMETRIC_LOCK] = next.biometricLock
            p[Keys.THEME_MODE] = next.themeMode.name
            p[Keys.DYNAMIC_COLOR] = next.dynamicColor
            p[Keys.CUSTOM_ARGS] = next.customYtDlpArgs
            p[Keys.COOKIES_PATH] = next.cookiesFilePath
            p[Keys.IG_USER_AGENT] = next.instagramUserAgent
            p[Keys.YTDLP_CHANNEL] = next.ytDlpChannel
            p[Keys.YTDLP_VERSION] = next.ytDlpVersion
        }
    }
}
