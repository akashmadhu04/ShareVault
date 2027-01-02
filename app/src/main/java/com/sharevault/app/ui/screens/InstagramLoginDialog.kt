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

/**
 * In-app WebView login for Instagram using Seal's SQLite cookie DB reader
 * (InstagramCookieHelper) and stripped non-WebView User-Agent.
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
    var hadExistingSession by remember {
        mutableStateOf(!InstagramCookieHelper.readSessionIdFromWebView().isNullOrBlank())
    }
    var savedOnce by remember { mutableStateOf(false) }
    var clearingSession by remember { mutableStateOf(false) }
    var capturedUserAgent by remember { mutableStateOf("") }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var webViewRef by remember { mutableStateOf<WebView?>(null) }

    fun saveNow(): Boolean {
        val (path, hasSession) = InstagramCookieHelper.exportCookiesToFile(context)
        if (!hasSession || path.isBlank()) {
            errorMsg = "Sign in to Instagram first so your session cookie is saved."
            return false
        }
        savedOnce = true
        onCookiesSaved(path, InstagramCookieHelper.cleanUserAgent(capturedUserAgent))
        return true
    }

    fun startFreshLogin() {
        clearingSession = true
        sessionDetected = false
        hadExistingSession = false
        savedOnce = false
        errorMsg = null
        InstagramCookieHelper.clearInstagramCookies(context) {
            webViewRef?.post {
                clearingSession = false
                webViewRef?.clearCache(true)
                webViewRef?.loadUrl("https://www.instagram.com/accounts/login/")
            } ?: run {
                clearingSession = false
            }
        }
    }

    LaunchedEffect(clearingSession) {
        if (clearingSession) return@LaunchedEffect
        while (!sessionDetected) {
            delay(1200L)
            if (!clearingSession && !InstagramCookieHelper.readSessionIdFromWebView().isNullOrBlank()) {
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
                        onClick = { if (saveNow()) onDismiss() },
                        enabled = sessionDetected && !clearingSession,
                        modifier = Modifier.padding(end = 8.dp),
                    ) {
                        if (sessionDetected) {
                            Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                        }
                        Text(if (savedOnce) "Done" else "Save Login")
                    }
                }

                if (progress in 1..99 || clearingSession) {
                    LinearProgressIndicator(progress = { if (clearingSession) 0f else progress / 100f }, modifier = Modifier.fillMaxWidth())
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
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                if (hadExistingSession) {
                                    "Existing session found. Tap \"Save Login\" to refresh it, or \"Fresh Login\" to sign in again."
                                } else {
                                    "New Instagram session detected! Tap \"Save Login\" above to save it locally."
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(Modifier.width(8.dp))
                            androidx.compose.material3.TextButton(
                                onClick = { startFreshLogin() },
                                enabled = !clearingSession,
                            ) {
                                Text("Fresh Login")
                            }
                        }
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
                            settings.userAgentString = InstagramCookieHelper.cleanUserAgent(settings.userAgentString)
                            capturedUserAgent = settings.userAgentString
                            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    progress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    if (!clearingSession && !InstagramCookieHelper.readSessionIdFromWebView().isNullOrBlank()) {
                                        sessionDetected = true
                                        errorMsg = null
                                    }
                                }
                            }
                            webViewRef = this
                            loadUrl("https://www.instagram.com/accounts/login/")
                        }
                    },
                )
            }
        }
    }
}
