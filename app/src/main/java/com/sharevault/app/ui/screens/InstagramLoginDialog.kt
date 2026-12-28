package com.sharevault.app.ui.screens

import android.annotation.SuppressLint
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Button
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
import kotlinx.coroutines.delay
import java.io.File

/**
 * In-app WebView login for Instagram that polls cookies across all Instagram subdomains
 * (since Instagram login is a React SPA that doesn't always fire onPageFinished after auth),
 * exports Netscape cookies.txt AND the matching WebView User-Agent locally on device.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun InstagramLoginDialog(
    onDismiss: () -> Unit,
    onCookiesSaved: (cookiesFilePath: String, userAgent: String) -> Unit,
) {
    val context = LocalContext.current
    var progress by remember { mutableIntStateOf(0) }
    var sessionDetected by remember { mutableStateOf(false) }
    var savedOnce by remember { mutableStateOf(false) }
    var capturedUserAgent by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    fun collectInstagramCookies(): LinkedHashMap<String, String> {
        val cm = CookieManager.getInstance()
        cm.flush()
        val domains = listOf(
            "https://www.instagram.com",
            "https://instagram.com",
            "https://i.instagram.com",
            "https://m.instagram.com",
        )
        val merged = LinkedHashMap<String, String>()
        domains.forEach { d ->
            cm.getCookie(d).orEmpty().split(';').forEach { part ->
                val idx = part.indexOf('=')
                if (idx > 0) {
                    val k = part.substring(0, idx).trim()
                    val v = part.substring(idx + 1).trim()
                    if (k.isNotBlank() && v.isNotBlank()) merged[k] = v
                }
            }
        }
        return merged
    }

    fun exportCookies(): Boolean {
        return runCatching {
            val merged = collectInstagramCookies()
            if (!merged.containsKey("sessionid")) {
                errorMsg = "Sign in to Instagram first so your session is active."
                return false
            }
            val expiry = (System.currentTimeMillis() / 1000L) + 60L * 60L * 24L * 180L
            val sb = StringBuilder()
            sb.appendLine("# Netscape HTTP Cookie File")
            sb.appendLine("# Generated locally by ShareVault")
            merged.forEach { (name, value) ->
                sb.appendLine(".instagram.com\tTRUE\t/\tTRUE\t$expiry\t$name\t$value")
            }
            val outFile = File(context.filesDir, "cookies.txt")
            outFile.writeText(sb.toString())
            savedOnce = true
            onCookiesSaved(outFile.absolutePath, capturedUserAgent)
            true
        }.getOrElse {
            errorMsg = "Failed to export cookies: ${it.message}"
            false
        }
    }

    // Poll every 1.2s because Instagram login completes via SPA XHR without a full page reload
    LaunchedEffect(Unit) {
        while (!sessionDetected) {
            delay(1200L)
            val cookies = collectInstagramCookies()
            if (cookies.containsKey("sessionid")) {
                sessionDetected = true
                errorMsg = null
            }
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Rounded.Close, "Close")
                        }
                        Column {
                            Text("Sign in to Instagram", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Rounded.Lock, null, modifier = Modifier.size(12.dp), tint = MaterialTheme.colorScheme.primary)
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    "Cookies stay strictly local on this device",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }

                    Button(
                        onClick = {
                            if (exportCookies()) onDismiss()
                        },
                        enabled = sessionDetected,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        if (sessionDetected) {
                            Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(if (savedOnce) "Done" else "Save Login")
                    }
                }

                if (progress in 1..99) {
                    LinearProgressIndicator(progress = { progress / 100f }, modifier = Modifier.fillMaxWidth())
                }

                errorMsg?.let {
                    Text(
                        it,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }

                if (sessionDetected) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Instagram session detected! Tap \"Save Login\" above to enable Reels, Carousels, Stories & private posts.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }

                Spacer(Modifier.height(2.dp))

                AndroidView(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    factory = { ctx ->
                        CookieManager.getInstance().setAcceptCookie(true)
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            capturedUserAgent = settings.userAgentString
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (collectInstagramCookies().containsKey("sessionid")) {
                                        sessionDetected = true
                                        errorMsg = null
                                    }
                                }
                            }
                            loadUrl("https://www.instagram.com/accounts/login/")
                        }
                    },
                )
            }
        }
    }
}
