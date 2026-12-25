package com.moonswell.app.ui.components

import android.annotation.SuppressLint
import android.graphics.Color as AndroidColor
import android.view.MotionEvent
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.moonswell.app.R
import com.moonswell.app.ui.i18n.tr

/**
 * Track B Sandboxed Offline Interactive Canvas (`moonswell-canvas`):
 * Renders open-ended Agent-authored HTML5 Canvas / SVG / JS interactive demos inside an air-gapped
 * WebView (`blockNetworkLoads = true`, `allowFileAccess = false`) injected with live Material 3
 * theme CSS variables, touch-scroll isolation, fullscreen modal, and source toggle.
 */
@Composable
fun GenerativeCanvasCard(
    rawHtml: String,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    var showSource by remember { mutableStateOf(false) }
    var showFullscreen by remember { mutableStateOf(false) }

    val wrappedDoc = remember(rawHtml, scheme.surface, scheme.primary, scheme.onSurface) {
        buildSandboxedCanvasDocument(rawHtml, scheme)
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(18.dp),
        color = scheme.surfaceContainerLow,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.45f)),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(scheme.surfaceContainerHigh.copy(alpha = 0.65f))
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.TouchApp,
                    contentDescription = null,
                    tint = scheme.primary,
                    modifier = Modifier.size(16.dp),
                )
                Text(
                    text = tr(R.string.genui_canvas_subtitle),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { showSource = !showSource },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Code,
                        contentDescription = tr(R.string.genui_view_source),
                        tint = if (showSource) scheme.primary else scheme.onSurfaceVariant,
                        modifier = Modifier.size(17.dp),
                    )
                }
                IconButton(
                    onClick = { showFullscreen = true },
                    modifier = Modifier.size(30.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Fullscreen,
                        contentDescription = tr(R.string.genui_fullscreen),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }

            if (showSource) {
                Text(
                    text = rawHtml,
                    style = MaterialTheme.typography.bodySmall,
                    fontFamily = FontFamily.Monospace,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(12.dp),
                )
            } else {
                SandboxedCanvasWebView(
                    htmlDocument = wrappedDoc,
                    bgArgb = scheme.surfaceContainerLow.toArgb(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(280.dp),
                )
            }
        }
    }

    if (showFullscreen) {
        Dialog(
            onDismissRequest = { showFullscreen = false },
            properties = DialogProperties(usePlatformDefaultWidth = false),
        ) {
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = scheme.surface,
            ) {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(scheme.surfaceContainer)
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tr(R.string.genui_fullscreen_demo),
                            style = MaterialTheme.typography.titleMedium,
                            color = scheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        IconButton(onClick = { showFullscreen = false }) {
                            Icon(Icons.Rounded.Close, contentDescription = tr(R.string.action_close), tint = scheme.onSurface)
                        }
                    }
                    SandboxedCanvasWebView(
                        htmlDocument = wrappedDoc,
                        bgArgb = scheme.surface.toArgb(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f),
                    )
                }
            }
        }
    }
}

@SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
@Composable
private fun SandboxedCanvasWebView(
    htmlDocument: String,
    bgArgb: Int,
    modifier: Modifier = Modifier,
) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                layoutParams = ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.MATCH_PARENT,
                )
                setBackgroundColor(bgArgb)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = false
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    blockNetworkImage = true
                    cacheMode = WebSettings.LOAD_NO_CACHE
                    useWideViewPort = true
                    loadWithOverviewMode = true
                }
                webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                        // Air-gapped: never navigate away from sandboxed local document
                        return true
                    }
                }
                setOnTouchListener { v, ev ->
                    if (ev.actionMasked == MotionEvent.ACTION_DOWN || ev.actionMasked == MotionEvent.ACTION_MOVE) {
                        v.parent?.requestDisallowInterceptTouchEvent(true)
                    }
                    false
                }
                tag = htmlDocument
                loadDataWithBaseURL(null, htmlDocument, "text/html", "UTF-8", null)
            }
        },
        update = { webView ->
            webView.setBackgroundColor(bgArgb)
            if (webView.tag != htmlDocument) {
                webView.tag = htmlDocument
                webView.loadDataWithBaseURL(null, htmlDocument, "text/html", "UTF-8", null)
            }
        },
    )
}

internal fun buildSandboxedCanvasDocument(rawHtml: String, scheme: ColorScheme): String {
    val bg = scheme.surfaceContainerLow.toCssHex()
    val surf = scheme.surfaceContainerHigh.toCssHex()
    val text = scheme.onSurface.toCssHex()
    val muted = scheme.onSurfaceVariant.toCssHex()
    val primary = scheme.primary.toCssHex()
    val secondary = scheme.tertiary.toCssHex()
    val border = scheme.outlineVariant.toCssHex()

    val themeHead = """
        <meta charset="utf-8" />
        <meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no" />
        <style>
          :root {
            --moonswell-bg: $bg;
            --moonswell-surface: $surf;
            --moonswell-text: $text;
            --moonswell-muted: $muted;
            --moonswell-primary: $primary;
            --moonswell-secondary: $secondary;
            --moonswell-border: $border;
            /* Theme variables referenced by previously saved canvases. */
            --mf-bg: var(--moonswell-bg);
            --mf-surface: var(--moonswell-surface);
            --mf-text: var(--moonswell-text);
            --mf-muted: var(--moonswell-muted);
            --mf-primary: var(--moonswell-primary);
            --mf-secondary: var(--moonswell-secondary);
            --mf-border: var(--moonswell-border);
          }
          * { box-sizing: border-box; -webkit-tap-highlight-color: transparent; }
          html, body {
            margin: 0; padding: 10px;
            width: 100%; min-height: 100%;
            background: var(--moonswell-bg);
            color: var(--moonswell-text);
            font-family: system-ui, -apple-system, sans-serif;
            overflow-x: hidden;
          }
          canvas, svg { max-width: 100%; display: block; }
          button {
            background: var(--moonswell-primary); color: #fff; border: none;
            border-radius: 10px; padding: 6px 12px; font-size: 13px; font-weight: 600;
          }
          input[type="range"] { accent-color: var(--moonswell-primary); }
        </style>
    """.trimIndent()

    val trimmed = rawHtml.trim()
    return if (trimmed.contains("<html", ignoreCase = true)) {
        if (trimmed.contains("</head>", ignoreCase = true)) {
            trimmed.replaceFirst(Regex("</head>", RegexOption.IGNORE_CASE), "$themeHead</head>")
        } else {
            "$themeHead$trimmed"
        }
    } else {
        "<!doctype html><html><head>$themeHead</head><body>$trimmed</body></html>"
    }
}

private fun Color.toCssHex(): String {
    val argb = toArgb()
    val r = AndroidColor.red(argb)
    val g = AndroidColor.green(argb)
    val b = AndroidColor.blue(argb)
    return String.format(java.util.Locale.US, "#%02X%02X%02X", r, g, b)
}
