package com.shrey.reelvault.fetch

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.util.Log
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.json.JSONTokener
import java.io.ByteArrayInputStream
import kotlin.coroutines.resume

/** What the public reel page tells a logged-out visitor. Every field may be missing. */
data class ReelMeta(
    val fromPageData: Boolean,
    val username: String?,
    val fullName: String?,
    val profilePicUrl: String?,
    val caption: String?,
    val videoUrl: String?,
    val thumbnailUrl: String?,
    val width: Int?,
    val height: Int?,
    val durationSec: Double?,
    val audioTitle: String?,
    val audioArtist: String?,
    val audioId: String?,
    val postedAtSec: Long?,
)

sealed interface ExtractOutcome {
    data class Found(val meta: ReelMeta) : ExtractOutcome
    /** Login wall, private account, removed reel: retrying won't help. */
    data class NotPublic(val why: String) : ExtractOutcome
    /** Offline, timeout, page error: worth retrying later. */
    data class Transient(val why: String) : ExtractOutcome
}

/**
 * Loads the reel's public page in an off-screen WebView, exactly as a browser
 * with no Instagram login would, and reads the data that page embeds for
 * logged-out visitors. No credentials, no private API, no spoofed user agent.
 */
class ReelExtractor(private val context: Context) {
    private val script: String by lazy {
        context.assets.open("extract.js").bufferedReader().use { it.readText() }
    }
    // One page at a time: each WebView is a full browser tab.
    private val lock = Mutex()

    /**
     * Same as Chrome's "Desktop site" toggle: this WebView's own Chrome version,
     * with the desktop Linux platform Chrome itself sends in that mode. Instagram's
     * mobile page loads reel data through its private API after load; the desktop
     * page embeds the public data in the HTML, which is all we read.
     */
    val userAgent: String by lazy { desktopSiteUserAgent(WebSettings.getDefaultUserAgent(context)) }

    suspend fun extract(shortcode: String, timeoutMs: Long = 25_000): ExtractOutcome = lock.withLock {
        withContext(Dispatchers.Main) { runPage(shortcode, timeoutMs) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun runPage(shortcode: String, timeoutMs: Long): ExtractOutcome {
        val web = WebView(context.applicationContext)
        var mainFrameError: String? = null
        var blockedMedia = 0
        try {
            web.settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                // We only need the page's data, not its pictures or a playing video.
                blockNetworkImage = true
                mediaPlaybackRequiresUserGesture = true
                userAgentString = userAgent
            }
            CookieManager.getInstance().setAcceptThirdPartyCookies(web, false)
            web.webViewClient = object : WebViewClient() {
                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {}

                // The reel page starts its own video player. It must never make a sound
                // (it would play over Instagram) or spend data on a second copy of the
                // video, so every media request is answered with an empty response. The
                // data we read is in the page HTML, not in these requests.
                override fun shouldInterceptRequest(view: WebView?, request: WebResourceRequest?): WebResourceResponse? {
                    val url = request?.url ?: return null
                    if (!isMediaRequest(url.host, url.path)) return null
                    blockedMedia++
                    return WebResourceResponse("text/plain", "utf-8", 204, "No Content", emptyMap(), ByteArrayInputStream(ByteArray(0)))
                }
                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                    if (request?.isForMainFrame == true) mainFrameError = error?.description?.toString() ?: "page error"
                }
            }
            // Give the page a phone-sized viewport even though it's never on screen.
            web.measure(
                View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            )
            web.layout(0, 0, 1080, 1920)
            web.loadUrl("https://www.instagram.com/reel/$shortcode/")

            val started = System.currentTimeMillis()
            var ogOnly: ReelMeta? = null
            while (System.currentTimeMillis() - started < timeoutMs) {
                delay(800)
                mainFrameError?.let { return ExtractOutcome.Transient(it) }
                val url = web.url.orEmpty()
                if ("/accounts/login" in url || "/challenge" in url) {
                    return ExtractOutcome.NotPublic("Instagram asked for a login (private or restricted reel).")
                }
                val meta = evaluate(web, shortcode) ?: continue
                if (meta.fromPageData) return ExtractOutcome.Found(meta)
                ogOnly = meta
                // Give the full page data more time, then settle for the preview tags.
                if (System.currentTimeMillis() - started > 15_000) break
            }
            return ogOnly?.let { ExtractOutcome.Found(it) }
                ?: ExtractOutcome.Transient("Timed out reading the reel page.")
        } finally {
            Log.d(TAG, "extract done, blocked $blockedMedia media requests")
            web.stopLoading()
            web.destroy()
        }
    }

    private suspend fun evaluate(web: WebView, shortcode: String): ReelMeta? =
        suspendCancellableCoroutine { cont ->
            // Belt and braces next to the request blocking: silence any media element.
            val call = "$SILENCE_MEDIA;($script)(${JSONObject.quote(shortcode)})"
            web.evaluateJavascript(call) { raw -> cont.resume(parse(raw)) }
        }

    companion object {
        private const val TAG = "ReelVault"
        private const val SILENCE_MEDIA =
            "document.querySelectorAll('video,audio').forEach(function(m){try{m.muted=true;m.volume=0;m.pause();}catch(e){}})"

        private val mediaExt = Regex("""\.(mp4|m4a|m4v|webm|mp3|aac|ts|m3u8|mpd)$""", RegexOption.IGNORE_CASE)

        /** Video/audio files from Instagram's CDNs; page scripts and data still load. */
        fun isMediaRequest(host: String?, path: String?): Boolean {
            val h = host?.lowercase() ?: return false
            if (!(h.endsWith("fbcdn.net") || h.endsWith("cdninstagram.com"))) return false
            return mediaExt.containsMatchIn(path.orEmpty())
        }

        fun desktopSiteUserAgent(mobile: String): String {
            val chrome = Regex("""Chrome/([\d.]+)""").find(mobile)?.groupValues?.get(1) ?: "130.0.0.0"
            return "Mozilla/5.0 (X11; Linux x86_64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/$chrome Safari/537.36"
        }

        /** evaluateJavascript hands back the JS value JSON-encoded: our string, quoted. */
        fun parse(raw: String?): ReelMeta? {
            if (raw.isNullOrBlank() || raw == "null") return null
            val json = runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull() ?: return null
            val o = runCatching { JSONObject(json) }.getOrNull() ?: return null
            fun s(k: String) = o.optString(k).takeIf { o.has(k) && !o.isNull(k) && it.isNotBlank() }
            fun i(k: String) = if (o.has(k) && !o.isNull(k)) o.optInt(k) else null
            return ReelMeta(
                fromPageData = o.optString("source") == "json",
                username = s("username"),
                fullName = s("fullName"),
                profilePicUrl = s("profilePicUrl"),
                caption = s("caption"),
                videoUrl = s("videoUrl"),
                thumbnailUrl = s("thumbnailUrl"),
                width = i("width"),
                height = i("height"),
                durationSec = if (o.has("durationSec") && !o.isNull("durationSec")) o.optDouble("durationSec") else null,
                audioTitle = s("audioTitle"),
                audioArtist = s("audioArtist"),
                audioId = s("audioId"),
                postedAtSec = if (o.has("takenAt") && !o.isNull("takenAt")) o.optLong("takenAt") else null,
            )
        }
    }
}
