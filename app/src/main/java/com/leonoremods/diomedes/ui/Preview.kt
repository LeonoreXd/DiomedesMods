package com.leonoremods.diomedes.ui

import android.annotation.SuppressLint
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import java.io.ByteArrayInputStream

private const val ROOT = "https://preview.diomedes.local/"

/** Picks the page to open from a set of files; null when there is no HTML. */
internal fun htmlEntry(files: Map<String, String>): String? =
    files.keys.filter { it.lowercase().endsWith(".html") }
        .minByOrNull { (if (it.substringAfterLast('/').equals("index.html", true)) 0 else 1000) + it.length }

/** Serves the files from memory. The page gets no file access and no bridge into the app. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun PreviewDialog(files: Map<String, String>, onClose: () -> Unit) {
    val entry = htmlEntry(files) ?: return
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = Color(0xFF101015)) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("PREVIEW · $entry", modifier = Modifier.weight(1f), color = Color.White)
                    TextButton(onClick = onClose) { Text("TUTUP", color = Color(0xFFFF354B)) }
                }
                AndroidView(modifier = Modifier.fillMaxWidth().weight(1f), factory = { context ->
                    WebView(context).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = false
                        settings.allowContentAccess = false
                        webViewClient = object : WebViewClient() {
                            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                                val url = request.url.toString()
                                if (!url.startsWith(ROOT)) return null
                                val path = request.url.path.orEmpty().trimStart('/')
                                val mime = when (path.substringAfterLast('.').lowercase()) {
                                    "html" -> "text/html"
                                    "css" -> "text/css"
                                    "js", "mjs" -> "text/javascript"
                                    "json" -> "application/json"
                                    "svg" -> "image/svg+xml"
                                    else -> "text/plain"
                                }
                                val body = files[path].orEmpty().toByteArray()
                                return WebResourceResponse(mime, "utf-8", ByteArrayInputStream(body))
                            }
                        }
                        loadUrl(ROOT + entry)
                    }
                }, onRelease = { it.destroy() })
            }
        }
    }
}
