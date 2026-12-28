# ShareVault

Universal Android Link Downloader, Offline Vault & Background Audio Player (`com.sharevault.app`), powered by the same `yt-dlp` + `FFmpeg` + `aria2c` engine as **Seal** with **YMusic**-style quick audio download & background playback and enhanced **Instagram** support.

## Latest Release — v3.0.0

- **ARM64 (Recommended — most modern phones):** [Download ShareVault-v3.0.0-arm64-v8a.apk](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.0/releases/ShareVault-v3.0.0-arm64-v8a.apk) (72.7 MB, `versionCode 302`)
- **ARMv7 (Older 32-bit devices):** [Download ShareVault-v3.0.0-armeabi-v7a.apk](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.0/releases/ShareVault-v3.0.0-armeabi-v7a.apk) (65.8 MB, `versionCode 301`)
- **GitHub Raw Redirect (ARM64):** https://github.com/akashmadhu04/ShareVault/raw/v3.0.0/releases/ShareVault-v3.0.0-arm64-v8a.apk
- **Package:** `com.sharevault.app` • **Version:** `3.0.0` • **Android:** 8.0+ (API 26–35)
- **SHA-256 (arm64-v8a):** `e88d160c1507af4a5954e9995a0b4454a2da685634b7d07995b22a604075d535`
- **SHA-256 (armeabi-v7a):** `6205935cb448e3456511706062a0da16237d99f5dc62144da10ebd6b96576992`

> Upgrading from v2.0.0: v3.0.0 is signed with a dedicated ShareVault release keystore rather than the Android debug key, so uninstall v2.0.0 before installing v3.0.0.

## Key Features (v3.0.0)

### Seal-style Universal Link Downloader
- Built on `io.github.junkfood02.youtubedl-android:0.18.1` (`yt-dlp` + `FFmpeg` + `aria2c`)
- Downloads from **1,000+ sites** (YouTube, YouTube Music, Instagram, TikTok, X/Twitter, Reddit, SoundCloud, Facebook, Vimeo, Twitch, Pinterest, Dailymotion, Bilibili, etc.) plus direct media/PDF/image links and HTML `og:video` fallback
- **Fetch & Choose Formats** sheet with thumbnail, uploader, duration, resolution presets (`Best`, `4K`, `1080p`, `720p`, `480p`, `360p`), audio presets (`MP3 320/192/128 kbps`, `M4A`, `Opus`, `FLAC`), and expandable raw `format_id` picker
- **Playlist support** (`--flat-playlist`) with checkboxes to bulk-download as MP3 or Video
- Embedded thumbnail & metadata, subtitles, SponsorBlock, optional `aria2c` acceleration, custom CLI flags, and in-app **Stable / Nightly** `yt-dlp` updater
- Translucent **Android Share Sheet** popup when sharing from any app

### Enhanced Instagram Support
- Automatic URL normalization (strips `?igsh=`, `?igshid=`, `utm_*` tracking params; normalizes `/reels/` → `/reel/`)
- Resolves Instagram mobile share redirect URLs (`/share/reel/...`, `/share/p/...`) automatically
- Proper **carousel / multi-slide** extraction keeping real slide URLs & thumbnails
- **`/embed/captioned/` fallback** for single-photo posts and rate-limited public Reels
- **In-app Instagram Login (WebView → local Netscape `cookies.txt`)** in **Settings → Cookies** and inline on login/rate-limit errors — enables Stories, private accounts, and bypassing rate limits (cookies stay strictly local on device)
- Dedicated **Reel / Post** quick button in the Share Sheet overlay when sharing from Instagram

### YMusic-style Audio-First Experience
- One-tap **Quick MP3** / **Quick Video** buttons
- Dedicated **Music** tab playing offline audio **and** saved videos in background audio-only mode
- `Media3` `MediaSessionService` with lockscreen & notification controls, persistent mini-player bar, shuffle, repeat, playback speed (`0.75x`–`2.0x`), and sleep timer
- Fullscreen in-app video player with **Audio Only** switch

### ShareVault Offline Vault & Organization
- Offline Library with search, type/folder filters, list/grid toggle, sorting, favorites, archive, and contextual actions
- Folders, tags, starter & custom **Auto-Rules** (auto-sort by platform/domain/type)
- Optional auto-export to device **Music / Movies / Pictures / Downloads/ShareVault** via MediaStore
- Biometric / device lock and JSON backup export/import
- Storage breakdown and temp cache cleaner

## Previous Release
- [ShareVault v2.0.0 (offline/direct only)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v2.0.0/ShareVault-v2.0-offline.apk)
