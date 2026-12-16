package co.ke.paabet.android

import android.annotation.SuppressLint
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.SafeBrowsingResponse
import android.webkit.SslErrorHandler
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback

/**
 * PAABET Android shell.
 *
 * The production website is the source of truth for game rules, round state,
 * betting, wallet, fairness and responsible-play flows. Rendering that same
 * first-party client avoids maintaining a second, divergent implementation
 * of a real-money game in the Android app.
 */
class MainActivity : ComponentActivity() {
    private lateinit var root: FrameLayout
    private lateinit var webView: WebView
    private lateinit var progress: ProgressBar
    private lateinit var offline: TextView

    private val homeUrl = "https://www.paabet.co.ke/"
    private val trustedHosts = setOf("paabet.co.ke", "www.paabet.co.ke")

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(5, 8, 9)
        window.navigationBarColor = Color.rgb(5, 8, 9)
        window.decorView.systemUiVisibility = 0

        CookieManager.getInstance().setAcceptCookie(true)

        root = FrameLayout(this).apply {
            setBackgroundColor(Color.rgb(5, 8, 9))
        }
        webView = WebView(this)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            progress = 0
            progressTintList = android.content.res.ColorStateList.valueOf(Color.rgb(185, 255, 35))
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(Color.DKGRAY)
        }
        offline = TextView(this).apply {
            text = "PAABET could not connect. Check your internet connection and tap to retry."
            setTextColor(Color.WHITE)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(5, 8, 9))
            visibility = View.GONE
            setOnClickListener { visibility = View.GONE; webView.reload() }
        }

        root.addView(webView, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        root.addView(progress, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(3), Gravity.TOP
        ))
        root.addView(offline, FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT
        ))
        setContentView(root)

        webView.apply {
            setBackgroundColor(Color.rgb(5, 8, 9))
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                databaseEnabled = true
                loadWithOverviewMode = true
                useWideViewPort = true
                builtInZoomControls = false
                displayZoomControls = false
                setSupportZoom(false)
                cacheMode = WebSettings.LOAD_DEFAULT
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                allowFileAccess = false
                allowContentAccess = false
                javaScriptCanOpenWindowsAutomatically = false
                setSupportMultipleWindows(false)
                mediaPlaybackRequiresUserGesture = true
                userAgentString = "$userAgentString PAABET-Android"
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, false)
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    val scheme = uri.scheme?.lowercase()
                    if (scheme != "https" && scheme != "http") return true
                    val host = uri.host?.lowercase() ?: return true
                    if (host in trustedHosts) return false
                    runCatching { startActivity(Intent(Intent.ACTION_VIEW, uri)) }
                        .onFailure { Toast.makeText(this@MainActivity, "No app can open this link", Toast.LENGTH_SHORT).show() }
                    return true
                }

                override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                    offline.visibility = View.GONE
                    this@MainActivity.progress.visibility = View.VISIBLE
                    this@MainActivity.progress.progress = 5
                }

                override fun onPageFinished(view: WebView, url: String?) {
                    // Keep the site's login/register dialog fully inside the
                    // usable phone viewport, including when the soft keyboard opens.
                    view.evaluateJavascript("""
                        (function() {
                          var id = 'paabet-android-viewport-fix';
                          var style = document.getElementById(id);
                          if (!style) {
                            style = document.createElement('style');
                            style.id = id;
                            document.head.appendChild(style);
                          }
                          style.textContent = [
                            'dialog[open] {',
                            '  box-sizing: border-box !important;',
                            '  width: min(480px, calc(100vw - 28px)) !important;',
                            '  max-width: calc(100vw - 28px) !important;',
                            '  max-height: calc(100vh - 40px) !important;',
                            '  max-height: calc(100dvh - 40px) !important;',
                            '  overflow-x: hidden !important;',
                            '  overflow-y: auto !important;',
                            '  overscroll-behavior: contain;',
                            '}',
                            '@media (max-width: 600px) {',
                            '  dialog[open] {',
                            '    top: 50% !important;',
                            '    left: 14px !important;',
                            '    right: 14px !important;',
                            '    margin: 0 auto !important;',
                            '    transform: translateY(-50%) !important;',
                            '    padding: 0 16px 18px !important;',
                            '    border-radius: 18px !important;',
                            '  }',
                            '  dialog[open] .dlg-head { padding-top: 12px; }',
                            '}'
                          ].join('\\n');
                        })();
                    """.trimIndent(), null)
                    this@MainActivity.progress.progress = 100
                    this@MainActivity.progress.postDelayed({ this@MainActivity.progress.visibility = View.GONE }, 180)
                    CookieManager.getInstance().flush()
                }

                @Suppress("DEPRECATION")
                override fun onReceivedError(view: WebView, errorCode: Int, description: String?, failingUrl: String?) {
                    if (failingUrl == null || failingUrl == view.url) showOffline()
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (request.isForMainFrame) showOffline()
                }

                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: android.net.http.SslError) {
                    handler.cancel()
                    showOffline()
                }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onProgressChanged(view: WebView, newProgress: Int) {
                    this@MainActivity.progress.progress = newProgress
                    this@MainActivity.progress.visibility = if (newProgress >= 100) View.GONE else View.VISIBLE
                }
            }
            if (savedInstanceState == null) loadUrl(homeUrl) else restoreState(savedInstanceState)
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else {
                    webView.loadUrl(homeUrl)
                }
            }
        })
    }

    private fun showOffline() {
        this@MainActivity.progress.visibility = View.GONE
        offline.visibility = View.VISIBLE
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    override fun onSaveInstanceState(outState: Bundle) {
        webView.saveState(outState)
        super.onSaveInstanceState(outState)
    }

    override fun onResume() {
        super.onResume()
        if (::webView.isInitialized) webView.onResume()
    }

    override fun onPause() {
        if (::webView.isInitialized) webView.onPause()
        CookieManager.getInstance().flush()
        super.onPause()
    }

    override fun onDestroy() {
        if (::webView.isInitialized) {
            root.removeView(webView)
            webView.stopLoading()
            webView.destroy()
        }
        super.onDestroy()
    }
}
