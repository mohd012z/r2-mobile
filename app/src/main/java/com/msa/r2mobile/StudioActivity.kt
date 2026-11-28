package com.msa.r2mobile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.*
import android.widget.Button
import android.widget.LinearLayout
import androidx.activity.ComponentActivity

/** Offline frontend preview. Native console remains a separate activity. */
class StudioActivity : ComponentActivity() {
    private lateinit var web: WebView
    private val statusWorker = java.util.concurrent.Executors.newSingleThreadExecutor()
    private var statusTask: java.util.concurrent.Future<*>? = null
    private var statusGeneration = 0
    private var visible = false
    private lateinit var statusButton: Button

    private fun inspectCapabilities() {
        if (!visible || statusTask?.isDone == false) return
        val generation = ++statusGeneration
        statusButton.isEnabled = false
        statusTask = statusWorker.submit {
            val report = try {
                val sample = AndroidPerformanceProbe(applicationContext).sample(true)
                val plan = PerformancePolicy.decide(sample)
                val engine = java.io.File(applicationInfo.nativeLibraryDir, "libr2.so")
                "RAM available: ${sample.availableMiB} MiB\nBattery: ${sample.battery ?: "unknown"}\nThermal: ${sample.thermal ?: "unknown"}\nPolicy: ${plan.mode}\nHeavy work recommended: ${plan.allowHeavy}\nR2 executable present: ${engine.isFile && engine.canExecute()}\nEngine execution not tested.\nNative MCP transport: not connected."
            } catch (e: Exception) {
                "Capability probe failed: ${e.javaClass.simpleName}"
            }
            runOnUiThread {
                if (visible && generation == statusGeneration && !isFinishing && !isDestroyed) {
                    statusButton.isEnabled = true
                    android.app.AlertDialog.Builder(this).setTitle("Native capability probe")
                        .setMessage(report).setPositiveButton("OK", null).show()
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        visible = true
        statusButton.isEnabled = true
    }

    override fun onStop() {
        visible = false
        statusGeneration++
        statusTask?.cancel(true)
        statusTask = null
        super.onStop()
    }
    private var chooser: ValueCallback<Array<Uri>>? = null
    private val origin = "https://studio.invalid/"
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(Button(this).apply {
            text = "Native R2 console"
            setOnClickListener { startActivity(Intent(this@StudioActivity, MainActivity::class.java)) }
        })
        statusButton = Button(this).apply {
            text = "Native capability check"
            setOnClickListener { inspectCapabilities() }
        }
        root.addView(statusButton)
        web = WebView(this)
        web.settings.apply {
            javaScriptEnabled = true
            // Permit user-selected content URIs from the Storage Access Framework.
            domStorageEnabled = false
            allowFileAccess = false
            allowContentAccess = true
            javaScriptCanOpenWindowsAutomatically = false
            setSupportMultipleWindows(false)
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        web.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
            override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
                if (request.url.toString() == origin && request.method == "GET") {
                    return WebResourceResponse("text/html", "UTF-8", assets.open("msa_re_studio_v42.html"))
                }
                return WebResourceResponse("text/plain", "UTF-8", 403, "Blocked", emptyMap(), java.io.ByteArrayInputStream(ByteArray(0)))
            }
        }
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                chooser?.onReceiveValue(null)
                chooser = callback
                return try {
                    startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                        addCategory(Intent.CATEGORY_OPENABLE)
                        type = "*/*"
                        putExtra(Intent.EXTRA_ALLOW_MULTIPLE, params.mode == FileChooserParams.MODE_OPEN_MULTIPLE)
                    }, 1901)
                    true
                } catch (e: android.content.ActivityNotFoundException) {
                    chooser?.onReceiveValue(null)
                    chooser = null
                    true
                }
            }
        }
        root.addView(web, LinearLayout.LayoutParams(-1, 0, 1f))
        setContentView(root)
        web.loadUrl(origin)
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1901) {
            val uris = if (resultCode == Activity.RESULT_OK) {
                data?.clipData?.let { clip -> Array(clip.itemCount) { clip.getItemAt(it).uri } }
                    ?: data?.data?.let { arrayOf(it) }
            } else null
            chooser?.onReceiveValue(uris?.filter { it.scheme == "content" }?.toTypedArray())
            chooser = null
        }
    }
    override fun onDestroy() {
        statusWorker.shutdownNow()
        chooser?.onReceiveValue(null)
        chooser = null
        web.stopLoading()
        (web.parent as? android.view.ViewGroup)?.removeView(web)
        web.destroy()
        super.onDestroy()
    }
}
