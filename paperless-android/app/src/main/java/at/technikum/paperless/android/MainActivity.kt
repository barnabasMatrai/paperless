package at.technikum.paperless.android

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.webkit.CookieManager
import android.webkit.JsResult
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import at.technikum.paperless.android.databinding.ActivityMainBinding

/**
 * Minimal smartphone client for Paperless.
 *
 * It does not re-implement anything: it embeds a full Android [WebView] that
 * displays the PaperlessWebUI served by the paperless-web container
 * (nginx on port 80), so everything possible in the browser is possible here.
 *
 * Target URL is BuildConfig.PAPERLESS_URL, default http://10.0.2.2 (Android
 * emulator -> host machine). For a real device set paperlessUrl in
 * gradle.properties / -PpaperlessUrl=http://<host-lan-ip> to a reachable
 * paperless-web address.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var webView: WebView

    /** Pending file-chooser callback (e.g. Paperless document upload `<input type=file>`). */
    private var filePathCallback: ValueCallback<Array<Uri>>? = null

    /** File chooser launched for `<input type="file">`. */
    private val fileChooserLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val callback = filePathCallback ?: return@registerForActivityResult
            filePathCallback = null
            val data: Intent? = result.data
            val clipData = data?.clipData
            val uris: Array<Uri>? = when {
                result.resultCode != RESULT_OK -> null
                clipData != null -> (0 until clipData.itemCount).map { clipData.getItemAt(it).uri }.toTypedArray()
                data?.data != null -> arrayOf(data.data!!)
                else -> null
            }
            callback.onReceiveValue(uris ?: emptyArray())
        }

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        webView = binding.webView

        // --- WebView configuration: behave like a full browser -----------------
        WebView.setWebContentsDebuggingEnabled(BuildConfig.DEBUG)
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true                 // localStorage / sessionStorage
            databaseEnabled = true
            javaScriptCanOpenWindowsAutomatically = true
            setSupportMultipleWindows(false)
            setSupportZoom(true)
            builtInZoomControls = true
            displayZoomControls = false
            useWideViewPort = true
            loadWithOverviewMode = true
            cacheMode = WebSettings.LOAD_DEFAULT
            mediaPlaybackRequiresUserGesture = false
            mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            allowFileAccess = true
            allowContentAccess = true
            defaultTextEncodingName = "UTF-8"
            // Let the SPA (Angular) read/write its own storage; no file:// access needed.
            allowFileAccessFromFileURLs = false
            allowUniversalAccessFromFileURLs = false
        }

        // Keep cookies (login session) working, incl. third-party.
        CookieManager.getInstance().apply {
            setAcceptCookie(true)
            setAcceptThirdPartyCookies(webView, true)
        }

        webView.webViewClient = PaperlessWebViewClient()
        webView.webChromeClient = PaperlessWebChromeClient()

        // Downloads (documents, exports) -> Android DownloadManager.
        webView.setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
            enqueueDownload(url, userAgent, contentDisposition, mimeType)
        }

        // Android back button navigates WebView history first.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (webView.canGoBack()) webView.goBack() else finish()
            }
        })

        // Pull to refresh.
        binding.swipeRefresh.setOnRefreshListener {
            webView.reload()
            binding.swipeRefresh.isRefreshing = false
        }

        if (savedInstanceState != null) {
            webView.restoreState(savedInstanceState)
        } else {
            webView.loadUrl(BuildConfig.PAPERLESS_URL)
        }
    }

    // ---- WebViewClient: keep http(s) inside the WebView, hand external schemes to Android ----
    private inner class PaperlessWebViewClient : WebViewClient() {
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
            val url = request.url.toString()
            return if (url.startsWith("http://") || url.startsWith("https://")) {
                false // let the WebView load it
            } else {
                // mailto:, tel:, intent:, market: ... open in the right Android app
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, request.url))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, url, Toast.LENGTH_SHORT).show()
                }
                true
            }
        }
    }

    // ---- WebChromeClient: file uploads + JS dialogs + progress ----
    private inner class PaperlessWebChromeClient : WebChromeClient() {

        /** `<input type="file">` support (Paperless document upload, etc.). */
        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams
        ): Boolean {
            // cancel any previous
            this@MainActivity.filePathCallback?.onReceiveValue(null)
            this@MainActivity.filePathCallback = filePathCallback

            val intent = try {
                fileChooserParams.createIntent()
            } catch (_: Exception) {
                Intent(Intent.ACTION_GET_CONTENT).apply { type = "*/*"; addCategory(Intent.CATEGORY_OPENABLE) }
            }
            intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (fileChooserParams.mode == FileChooserParams.MODE_OPEN_MULTIPLE) {
                intent.putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            return try {
                fileChooserLauncher.launch(intent)
                true
            } catch (_: Exception) {
                this@MainActivity.filePathCallback = null
                false
            }
        }

        override fun onJsAlert(view: WebView, url: String, message: String, result: JsResult): Boolean {
            AlertDialog.Builder(this@MainActivity)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
                .setOnCancelListener { result.cancel() }
                .show()
            return true
        }

        override fun onJsConfirm(view: WebView, url: String, message: String, result: JsResult): Boolean {
            AlertDialog.Builder(this@MainActivity)
                .setMessage(message)
                .setPositiveButton(android.R.string.ok) { _, _ -> result.confirm() }
                .setNegativeButton(android.R.string.cancel) { _, _ -> result.cancel() }
                .setOnCancelListener { result.cancel() }
                .show()
            return true
        }

        override fun onProgressChanged(view: WebView, newProgress: Int) {
            // no-op; SwipeRefresh handles refresh feedback
        }
    }

    // ---- Downloads ----
    private fun enqueueDownload(url: String, userAgent: String, contentDisposition: String, mimeType: String?) {
        try {
            val request = DownloadManager.Request(Uri.parse(url)).apply {
                setMimeType(mimeType)
                addRequestHeader("User-Agent", userAgent)
                // forward auth cookies for downloads from the Paperless backend
                CookieManager.getInstance().getCookie(url)?.let { addRequestHeader("Cookie", it) }
                setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                setDestinationInExternalPublicDir(
                    Environment.DIRECTORY_DOWNLOADS,
                    URLUtil.guessFileName(url, contentDisposition, mimeType)
                )
                setTitle(URLUtil.guessFileName(url, contentDisposition, mimeType))
            }
            val dm = getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
            dm.enqueue(request)
        } catch (_: Exception) {
            // fall back to opening in the browser
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
            } catch (_: Exception) { /* ignore */ }
        }
    }

    // ---- state ----
    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        webView.saveState(outState)
    }

    override fun onResume() {
        super.onResume()
        webView.onResume()
        CookieManager.getInstance().flush()
    }

    override fun onPause() {
        CookieManager.getInstance().flush()
        webView.onPause()
        super.onPause()
    }

    override fun onDestroy() {
        webView.destroy()
        super.onDestroy()
    }
}
