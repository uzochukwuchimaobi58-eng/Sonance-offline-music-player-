package com.sonance.musicplayer.ui.screens

import android.net.http.SslError
import android.webkit.SslErrorHandler
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.sonance.musicplayer.model.ThemeConfig
import com.sonance.musicplayer.ui.components.AdMobBanner

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WebBrowserDialog(
    isOpen: Boolean,
    onClose: () -> Unit,
    theme: ThemeConfig,
    isPro: Boolean = false,
    admobEnabled: Boolean = true,
    onOpenProUpgrade: () -> Unit = {}
) {
    if (!isOpen) return

    var webViewInstance by remember { mutableStateOf<WebView?>(null) }
    var sslWarningMessage by remember { mutableStateOf<String?>(null) }

    ModalBottomSheet(
        onDismissRequest = onClose,
        containerColor = theme.bgCanvas,
        modifier = Modifier
            .fillMaxSize()
            .testTag("web_browser_dialog")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .navigationBarsPadding()
                .imePadding()
        ) {
            // Header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Language,
                        contentDescription = null,
                        tint = theme.accentColor,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Web Music Browser",
                        color = theme.textPrimary,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row {
                    IconButton(onClick = {
                        if (webViewInstance?.canGoBack() == true) {
                            sslWarningMessage = null
                            webViewInstance?.goBack()
                        }
                    }) {
                        Icon(
                            imageVector = Icons.Default.ArrowBack,
                            contentDescription = "Back",
                            tint = theme.textPrimary
                        )
                    }

                    IconButton(onClick = onClose) {
                        Icon(
                            imageVector = Icons.Default.Close,
                            contentDescription = "Close",
                            tint = theme.textPrimary
                        )
                    }
                }
            }

            sslWarningMessage?.let { msg ->
                Surface(
                    color = Color(0xFF7F1D1D).copy(alpha = 0.85f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                ) {
                    Text(
                        text = msg,
                        color = Color.White,
                        fontSize = 12.sp,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                    )
                }
            }

            // Webview
            AndroidView(
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                        webViewClient = object : WebViewClient() {
                            override fun onReceivedSslError(
                                view: WebView?,
                                handler: SslErrorHandler?,
                                error: SslError?
                            ) {
                                // Enforce strict TLS validation per Play security standards
                                handler?.cancel()
                                sslWarningMessage = "Secure HTTPS connection could not be verified. Check device date/time or network."
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    sslWarningMessage = "Unable to load page (${error?.description ?: "Network error"})."
                                }
                            }

                            override fun onPageFinished(view: WebView?, url: String?) {
                                super.onPageFinished(view, url)
                                if (url != null && url.startsWith("https://")) {
                                    sslWarningMessage = null
                                }
                            }
                        }
                        loadUrl("https://duckduckgo.com/?q=royalty+free+music")
                        webViewInstance = this
                    }
                },
                onRelease = { webView ->
                    webViewInstance = null
                    try {
                        webView.stopLoading()
                        webView.removeAllViews()
                        webView.destroy()
                    } catch (_: Throwable) {}
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            )

            AdMobBanner(
                isPro = isPro,
                admobEnabled = admobEnabled,
                onOpenProUpgrade = onOpenProUpgrade,
                theme = theme
            )
        }
    }
}
