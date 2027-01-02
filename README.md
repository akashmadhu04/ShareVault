# ShareVault

Universal Android Link Downloader, Offline Vault & Background Audio Player (`com.sharevault.app`), powered by **`yt-dlp 2026.12.12` + `FFmpeg` + `aria2c`** + a **built-in Chromium WebView Instagram Extractor**.

## Latest Release — v3.0.3 (Instagram Cookie Persistence & Fresh Login Fix)

- **ARM64 (Recommended — most modern phones):** [Download ShareVault-v3.0.3-arm64-v8a.apk](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.3/releases/ShareVault-v3.0.3-arm64-v8a.apk) (72.6 MB, `versionCode 332`)
- **ARMv7 (Older 32-bit devices):** [Download ShareVault-v3.0.3-armeabi-v7a.apk](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.3/releases/ShareVault-v3.0.3-armeabi-v7a.apk) (65.8 MB, `versionCode 331`)
- **GitHub Raw Redirect (ARM64):** https://github.com/akashmadhu04/ShareVault/raw/v3.0.3/releases/ShareVault-v3.0.3-arm64-v8a.apk
- **Package:** `com.sharevault.app` • **Version:** `3.0.3` • **Android:** 8.0+ (API 26–35)
- **SHA-256 (arm64-v8a):** `d7a11086f953a9ee25e6aa9c6822f19473e8c0eee685af511489e1f16412e801`
- **SHA-256 (armeabi-v7a):** `03867e06faab56ea57a4ab6829b0af85046a0675863238d6d2bf42c685145f3c`
- **Signing cert SHA-256:** `417b807933c8275d169a928343f0b8248c57f7e8142363b2e6640db1f4a4b3be`

> **Upgrading from v3.0.2:** `v3.0.3` is signed with a **new release keystore** (the previous keystore was not stored in the repo or Drive). Export your Vault JSON backup from **Settings → Security & Backup**, uninstall `v3.0.2`, then install `v3.0.3` and import your backup.

### What's Fixed in v3.0.3
- **Isolated `yt-dlp` cookie snapshots:** Every `yt-dlp` metadata fetch and download now runs against a temporary copy of `cookies.txt` (deleted after the call), preventing `yt-dlp`/`InstagramIE` from clearing `sessionid` from your saved `cookies.txt` on transient login redirects or rate-limits and eliminating concurrent worker file races.
- **True WebView cookie clearing & Fresh Login button:** Clearing cookies in Settings now clears Chromium's `CookieManager` as well as `cookies.txt`. The Instagram login dialog now detects whether a session already existed and adds a **Fresh Login** button to clear old WebView cookies and sign in anew.
- **Safer Netscape cookie export & accurate status:** Preserves exact `host_key`/`include_subdomains`, skips expired cookies, writes `cookies.txt` atomically (refusing to overwrite an active session with a session-less snapshot), scopes `--user-agent` to Instagram only, and checks actual `sessionid` validity in Settings and error messages (pointing to **Browser Extract** instead of falsely asking you to sign in again when rate-limited).

## Previous Releases
- [ShareVault v3.0.2 (ARM64)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.2/releases/ShareVault-v3.0.2-arm64-v8a.apk)
- [ShareVault v3.0.1 (ARM64)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.1/releases/ShareVault-v3.0.1-arm64-v8a.apk)
- [ShareVault v3.0.0 (ARM64)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.0/releases/ShareVault-v3.0.0-arm64-v8a.apk)
- [ShareVault v2.0.0 (offline/direct only)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v2.0.0/ShareVault-v2.0-offline.apk)
