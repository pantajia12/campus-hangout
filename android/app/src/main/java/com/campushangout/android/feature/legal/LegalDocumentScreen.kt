package com.campushangout.android.feature.legal

import android.content.ActivityNotFoundException
import android.content.Intent
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.campushangout.android.R
import com.campushangout.android.designsystem.component.ChButton
import com.campushangout.android.designsystem.component.ChLoading
import com.campushangout.android.designsystem.component.ChStatusPage
import com.campushangout.android.designsystem.component.ChTopAppBar
import com.campushangout.android.ui.LocalAppContainer

/**
 * The terms and the privacy policy. The server publishes them (web pages under /legal), so the app and
 * the web show the same text. Routes carry the [name] as a string.
 */
enum class LegalDocument(val path: String, @param:StringRes val title: Int) {
    TERMS("legal/terms.html", R.string.legal_terms),
    PRIVACY("legal/privacy.html", R.string.legal_privacy),
}

/** Shows one legal document from the current server. Links to other sites open in the browser. */
@Composable
fun LegalDocumentScreen(document: LegalDocument, onBack: () -> Unit) {
    val serverUrl by LocalAppContainer.current.sessionManager.serverUrl.collectAsStateWithLifecycle()
    val url = serverUrl.trimEnd('/') + "/" + document.path
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    var attempt by remember { mutableIntStateOf(0) }

    Scaffold(
        topBar = { ChTopAppBar(title = stringResource(document.title), onBack = onBack) },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            if (failed) {
                ChStatusPage(
                    standalone = false,
                    title = stringResource(R.string.legal_load_error_title),
                    body = stringResource(R.string.legal_load_error_body),
                ) {
                    ChButton(text = stringResource(R.string.action_retry), onClick = {
                        failed = false
                        loading = true
                        attempt++
                    })
                }
            } else {
                key(url, attempt) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { context ->
                            WebView(context).apply {
                                // Plain documents: no scripts, no file access.
                                settings.javaScriptEnabled = false
                                settings.allowFileAccess = false
                                webViewClient = object : WebViewClient() {
                                    override fun onPageFinished(view: WebView?, finishedUrl: String?) {
                                        loading = false
                                    }

                                    override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                        if (request?.isForMainFrame == true) failed = true
                                    }

                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                                        val target = request?.url ?: return false
                                        if (target.path.orEmpty().startsWith("/legal/")) return false
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, target).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                        } catch (_: ActivityNotFoundException) {
                                            // No app can open it (for example mailto: without a mail app).
                                        }
                                        return true
                                    }
                                }
                                loadUrl(url)
                            }
                        },
                    )
                }
                if (loading) ChLoading()
            }
        }
    }
}
