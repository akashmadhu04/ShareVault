package com.sharevault.app.engine

enum class DownloadMode { VIDEO, AUDIO, CUSTOM, DIRECT }

data class MediaFormatOption(
    val formatId: String,
    val ext: String,
    val label: String,
    val resolution: String = "",
    val vcodec: String = "",
    val acodec: String = "",
    val fps: Int = 0,
    val tbrKbps: Double = 0.0,
    val filesizeBytes: Long = 0L,
    val isAudioOnly: Boolean = false,
    val isVideoOnly: Boolean = false,
    val hasBoth: Boolean = false,
)

data class PlaylistEntry(
    val id: String,
    val title: String,
    val url: String,
    val uploader: String = "",
    val durationSec: Long = 0L,
    val thumbnailUrl: String = "",
)

data class ExtractedMediaInfo(
    val url: String,
    val title: String,
    val uploader: String = "",
    val platform: String = "Web",
    val description: String = "",
    val durationSec: Long = 0L,
    val thumbnailUrl: String = "",
    val isPlaylist: Boolean = false,
    val isDirectFile: Boolean = false,
    val directMimeType: String = "",
    val directFileSizeBytes: Long = 0L,
    val formats: List<MediaFormatOption> = emptyList(),
    val playlistEntries: List<PlaylistEntry> = emptyList(),
)

data class DownloadRequestOptions(
    val mode: DownloadMode = DownloadMode.VIDEO,
    val videoMaxHeight: Int? = 1080, // null = best available
    val audioFormat: String = "mp3",  // mp3, m4a, opus, flac
    val audioBitrateKbps: Int = 192,
    val customFormatSelector: String? = null,
    val formatLabel: String = "",
    val embedThumbnail: Boolean = true,
    val embedMetadata: Boolean = true,
    val downloadSubtitles: Boolean = false,
    val subtitleLang: String = "en",
    val sponsorBlock: Boolean = false,
    val useAria2c: Boolean = false,
    val exportToMediaStore: Boolean = true,
    val folderId: Long? = null,
    val extraTagsCsv: String = "",
    val customArgs: String = "",
    val cookiesFilePath: String = "",
    val instagramUserAgent: String = "",
    val expectedTitle: String? = null,
    val expectedUploader: String? = null,
    val expectedThumbnailUrl: String? = null,
    val expectedDurationMs: Long = 0L,
    val isPlaylistSingleItem: Boolean = false,
)

data class EngineStatus(
    val ytDlpReady: Boolean = false,
    val ffmpegReady: Boolean = false,
    val aria2cReady: Boolean = false,
    val ytDlpVersion: String = "",
    val initError: String? = null,
)
