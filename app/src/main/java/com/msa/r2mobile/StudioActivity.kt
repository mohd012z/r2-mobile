package com.msa.r2mobile

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.webkit.*
import android.widget.Button
import android.widget.LinearLayout
import androidx.activity.ComponentActivity
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.json.JSONObject
import org.json.JSONArray

/** Offline frontend preview. Native console remains a separate activity. */
class StudioActivity : ComponentActivity() {
    private lateinit var web: WebView
    private val memoryWorker = DeadlineWorker()
    private var bridgeGeneration = 0
    private val runtimeGateway by lazy { Gateway(RuntimeCore(filesDir)) }
    private fun installNativeBridge() {
        if (!WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) return
        WebViewCompat.addWebMessageListener(web, "MsaNative", setOf("https://studio.invalid")) { _, message, sourceOrigin, isMainFrame, reply ->
            if (!isMainFrame || sourceOrigin.scheme != "https" || sourceOrigin.host != "studio.invalid" || sourceOrigin.port !in listOf(-1,443) || !visible) return@addWebMessageListener
            val raw = message.data ?: return@addWebMessageListener
            if (raw.length > 4096) { reply.postMessage("""{"id":null,"error":"Request too large"}"""); return@addWebMessageListener }
            val generation = bridgeGeneration
            val requestId = runCatching { (JSONObject(raw).opt("id") as? String)?.takeIf { Regex("[A-Za-z0-9_-]{1,80}").matches(it) } }.getOrNull()
            val handler = android.os.Handler(android.os.Looper.getMainLooper())
            var terminal = false // accessed only on main looper
            fun finish(payload: String) {
                if (terminal) return
                terminal = true
                if (visible && generation == bridgeGeneration && !isDestroyed) reply.postMessage(payload)
            }
            val timeout = Runnable { finish(JSONObject().put("id", requestId ?: JSONObject.NULL).put("error", "Native deadline exceeded").toString()) }
            handler.postDelayed(timeout, 5000L)
            try {
                memoryWorker.submit(5000) {
                    val result = try {
                        val request = JSONObject(raw)
                        require(request.keys().asSequence().all { it in setOf("id","tool","query","arguments") })
                        val id = request.get("id") as? String ?: error("Invalid id")
                        require(Regex("[A-Za-z0-9_-]{1,80}").matches(id))
                        val data: Any = when(request.get("tool") as? String ?: error("Invalid tool")) {
                            "memory.search" -> MemoryStore(applicationContext).use { store ->
                                require(!request.has("arguments"))
                                JSONArray().apply { store.search(request.get("query") as? String ?: error("Invalid query")).forEach { n ->
                                    put(JSONObject().put("id",n.id).put("title",n.title).put("note",n.note).put("revision",n.revision).put("evidence",n.evidence).put("created",n.created))
                                } }
                            }
                            "activity.current" -> {
                                require(!request.has("query") && (!request.has("arguments") || request.getJSONObject("arguments").length() == 0))
                                JSONObject().put("activity","StudioActivity").put("scope","own-app").put("scheduler","bounded deadline worker")
                            }
                            "device.telemetry" -> {
                                require(!request.has("query") && (!request.has("arguments") || request.getJSONObject("arguments").length() == 0))
                                val s = AndroidPerformanceProbe(applicationContext).sample(true)
                                JSONObject().put("availableMiB",s.availableMiB).put("battery",s.battery ?: JSONObject.NULL).put("mode",PerformancePolicy.decide(s).mode)
                            }
                            "native.capabilities", "artifact.inspect", "model.inspect", "codec.base64", "vector.compare", "auto.plan", "icon.generate", "toolchain.inspect", "metadata.inspect", "reverse.inspect", "hermes.inspect" -> {
                                require(!request.has("query"))
                                val args = if (request.has("arguments")) request.getJSONObject("arguments") else JSONObject()
                                val values = args.keys().asSequence().associateWith { args.get(it) as? String ?: error("Invalid argument") }
                                val response = runtimeGateway.call(id, request.getString("tool"), values)
                                require(response.error == null)
                                JSONObject(response.result ?: emptyMap<String,Any>())
                            }
                            else -> error("Unsupported tool")
                        }
                        JSONObject().put("id",id).put("result",data).toString()
                    } catch(e: Exception) { JSONObject().put("id", runCatching { (JSONObject(raw).opt("id") as? String)?.takeIf { Regex("[A-Za-z0-9_-]{1,80}").matches(it) } }.getOrNull() ?: JSONObject.NULL).put("error","Invalid request or native operation failed").toString() }
                    runOnUiThread { handler.removeCallbacks(timeout); finish(result) }
                }
             } catch(e: java.util.concurrent.RejectedExecutionException) {
                val id = runCatching { (JSONObject(raw).opt("id") as? String)?.takeIf { Regex("[A-Za-z0-9_-]{1,80}").matches(it) } }.getOrNull()
                handler.removeCallbacks(timeout)
                finish(JSONObject().put("id", id ?: JSONObject.NULL).put("error","Native queue busy").toString())
            }
        }
    }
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
                val engineVersion = runCatching { RadareProbe.version(engine, cacheDir) }.getOrElse { "Unavailable: " + it.javaClass.simpleName }
                "RAM available: ${sample.availableMiB} MiB\nBattery: ${sample.battery ?: "unknown"}\nThermal: ${sample.thermal ?: "unknown"}\nPolicy: ${plan.mode}\nHeavy work recommended: ${plan.allowHeavy}\nR2 executable present: ${engine.isFile && engine.canExecute()}\nEngine version probe: $engineVersion\nNative MCP transport: not connected."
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
        bridgeGeneration++
        memoryWorker.cancelAll()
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
                    return WebResourceResponse("text/html", "UTF-8", assets.open("msa_re_studio_v51.html"))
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
        installNativeBridge()
        web.loadUrl(origin)
    }
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == 1901) {
            val uris = if (resultCode == Activity.RESULT_OK) {
                data?.clipData?.let { clip -> Array(minOf(clip.itemCount, 200)) { clip.getItemAt(it).uri } }
                    ?: data?.data?.let { arrayOf(it) }
            } else null
            chooser?.onReceiveValue(uris?.filter { it.scheme == "content" }?.take(200)?.toTypedArray()?.takeIf { it.isNotEmpty() })
            chooser = null
        }
    }
    override fun onDestroy() {
        memoryWorker.close()
        statusWorker.shutdownNow()
        chooser?.onReceiveValue(null)
        chooser = null
        web.stopLoading()
        (web.parent as? android.view.ViewGroup)?.removeView(web)
        web.destroy()
        super.onDestroy()
    }
}
