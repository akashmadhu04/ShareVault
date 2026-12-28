# ShareVault

Universal Android Link Downloader, Offline Vault & Background Audio Player (`com.sharevault.app`), powered by **`yt-dlp 2026.12.12` + `FFmpeg` + `aria2c`** with **YMusic**-style quick audio download & background playback and enhanced **Instagram** support.

## Latest Release — v3.0.1 (Instagram Fix + `yt-dlp 2026.12.12`)

- **ARM64 (Recommended — most modern phones):** [Download ShareVault-v3.0.1-arm64-v8a.apk](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.1/releases/ShareVault-v3.0.1-arm64-v8a.apk) (72.6 MB, `versionCode 312`)
- **ARMv7 (Older 32-bit devices):** [Download ShareVault-v3.0.1-armeabi-v7a.apk](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.1/releases/ShareVault-v3.0.1-armeabi-v7a.apk) (65.7 MB, `versionCode 311`)
- **GitHub Raw Redirect (ARM64):** https://github.com/akashmadhu04/ShareVault/raw/v3.0.1/releases/ShareVault-v3.0.1-arm64-v8a.apk
- **Package:** `com.sharevault.app` • **Version:** `3.0.1` • **Android:** 8.0+ (API 26–35)
- **SHA-256 (arm64-v8a):** `3f2004cbafd025f7b40ccd80a655ed864f0bb114be1ee167840da2dfcef3f7f9`
- **SHA-256 (armeabi-v7a):** `9abbf9810cdfb37dfc157c43210a4cfe615dcedebd2c6e338e13c86dfd877c69`

> Signed with the **same release keystore** as `v3.0.0`, so `v3.0.1` installs cleanly right over `v3.0.0` without losing your Vault, folders, or saved login.

### What's Fixed in v3.0.1
- **Bundled `yt-dlp 2026.12.12`:** Replaced the outdated `2025.11.12` binary from `youtubedl-android:0.18.1` with `yt-dlp 2026.12.12` (SHA-256 verified) and added automatic on-disk upgrade for existing `v3.0.0` installs.
- **Forced `www.instagram.com` normalization:** Rewrites `m.instagram.com`, `instagr.am`, and bare `instagram.com` links to `www.instagram.com` so `yt-dlp`'s regex matches cleanly.
- **Hop-by-hop `/share/` redirect resolver:** Preserves Reel/Post shortcodes even when Instagram bounces `/share/reel/...` to `/accounts/login/?next=...`.
- **Direct authenticated Instagram API fallback (`/api/v1/media/{pk}/info/`):** Uses saved WebView cookies (`sessionid` + `csrftoken`), `X-IG-App-ID`, and matching WebView `User-Agent` to download Reels, Videos, Photos, and Carousels directly.
- **Multi-endpoint Embed fallback:** Checks `/reel/{code}/embed/captioned/`, `/p/{code}/embed/captioned/`, and `/p/{code}/embed/` with single- & double-escaped JSON parsing (`video_url`, `video_versions`, `<video src>`, `display_url`, `og:video`, `og:image`).
- **Cookie & UA consistency fixes:** `InstagramLoginDialog` now polls SPA cookies every 1.2s across all Instagram subdomains and stores the matching WebView `User-Agent`; **Retry** on both Download & Vault screens now passes cookies/UA/custom args; Worker falls back to `filesDir/cookies.txt` automatically.
- **Thumbnail-403 auto-retry & clearer errors:** Automatically retries `yt-dlp` without `--embed-thumbnail` if Instagram CDN returns 403 on cover art, uses Instagram-safe MP4 format selection (`best[ext=mp4]/...`), disables aria2c/SponsorBlock/subs on Instagram, and stops swallowing the clear login prompt.

## Previous Releases
- [ShareVault v3.0.0 (ARM64)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.0/releases/ShareVault-v3.0.0-arm64-v8a.apk)
- [ShareVault v2.0.0 (offline/direct only)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v2.0.0/ShareVault-v2.0-offline.apk)
