# ShareVault

Universal Android Link Downloader, Offline Vault & Background Audio Player (`com.sharevault.app`), powered by **`yt-dlp 2026.12.12` + `FFmpeg` + `aria2c`** + a **built-in Chromium WebView Instagram Extractor**.

## Latest Release — v3.0.2 (Chromium WebView Instagram Extractor + Seal Cookie Fix)

- **ARM64 (Recommended — most modern phones):** [Download ShareVault-v3.0.2-arm64-v8a.apk](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.2/releases/ShareVault-v3.0.2-arm64-v8a.apk) (72.6 MB, `versionCode 322`)
- **ARMv7 (Older 32-bit devices):** [Download ShareVault-v3.0.2-armeabi-v7a.apk](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.2/releases/ShareVault-v3.0.2-armeabi-v7a.apk) (65.8 MB, `versionCode 321`)
- **GitHub Raw Redirect (ARM64):** https://github.com/akashmadhu04/ShareVault/raw/v3.0.2/releases/ShareVault-v3.0.2-arm64-v8a.apk
- **Package:** `com.sharevault.app` • **Version:** `3.0.2` • **Android:** 8.0+ (API 26–35)
- **SHA-256 (arm64-v8a):** `f5ff44310a80f1e9265eca0fb6a7aca8bb4ba70caf2031ee0f15061a04a95a10`
- **SHA-256 (armeabi-v7a):** `6ba4681281ce68508642d07bc887fe6c9a283d45277142d8cd86acb1b162867f`

> Signed with the **same release keystore** as `v3.0.0` / `v3.0.1`, so `v3.0.2` installs cleanly right over them without losing your Vault, folders, or saved login.

### What's Fixed in v3.0.2
- **Built-in Chromium WebView Instagram Extractor (`InstagramWebViewExtractorDialog`):** Auto-opens whenever `yt-dlp` hits `429`/login/empty-media on an Instagram link (or via the **Browser Extract** button in the Share Sheet / Download screen). Uses real Chromium TLS, JS execution, and your live session cookies to bypass Python `urllib` blocks and Instagram's JS-only React embed page:
  - Runs an in-page `fetch('/api/v1/media/{pk}/info/')` with browser TLS + CSRF token for Reels, single Videos, Photos, and full **Carousels** (`carousel_media[]`)
  - Intercepts live progressive `.mp4` streams via `shouldInterceptRequest` and `performance.getEntriesByType('resource')`
  - Extracts high-res `<img>` photos and lets you sign in directly inside the same view if prompted
- **Seal's SQLite Cookie DB Reader (`InstagramCookieHelper`):** Reads `app_webview/Default/Cookies` directly (preserving real `host_key`, `path`, `is_secure`, and Chromium WebKit `expires_utc` converted to Unix seconds), falling back to `CookieManager.getCookie()` across all Instagram subdomains.
- **Clean Seal-matching `yt-dlp` flags & UA fix:** Removed global `--add-header X-IG-App-ID` and `--referer` leaks from `yt-dlp` calls and stripped the `; wv)` WebView marker from saved `User-Agent` strings.

## Previous Releases
- [ShareVault v3.0.1 (ARM64)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.1/releases/ShareVault-v3.0.1-arm64-v8a.apk)
- [ShareVault v3.0.0 (ARM64)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v3.0.0/releases/ShareVault-v3.0.0-arm64-v8a.apk)
- [ShareVault v2.0.0 (offline/direct only)](https://raw.githubusercontent.com/akashmadhu04/ShareVault/v2.0.0/ShareVault-v2.0-offline.apk)
