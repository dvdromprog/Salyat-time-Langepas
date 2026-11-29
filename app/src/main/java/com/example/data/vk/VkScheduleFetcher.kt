package com.example.data.vk

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONTokener
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.util.Locale
import kotlin.coroutines.resume

private const val TAG = "VkScheduleFetcher"
private const val MAX_REDIRECTS = 6
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 20_000
private const val MAX_BITMAP_SIDE_PX = 1800
private const val MIN_PHOTO_SIDE_PX = 180
private const val MAX_CANDIDATES = 14
private const val WEBVIEW_TIMEOUT_MS = 22_000L

const val DEFAULT_VK_MOSQUE_URL = "https://m.vk.ru/mechetlangepas"
private const val MOBILE_CHROME_UA =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"

data class VkPostPhotoCandidate(
    val imageUrl: String,
    val postId: String,
    val postDate: String,
    val postText: String,
    val keywordScore: Int
)

sealed interface VkFetchResult {
    data class Success(
        val candidates: List<VkPostPhotoCandidate>,
        val normalizedUrl: String
    ) : VkFetchResult

    data class Error(
        val message: String,
        val normalizedUrl: String
    ) : VkFetchResult
}

object VkScheduleFetcher {

    private val scheduleKeywords = listOf(
        "расписан", "намаз", "молитв", "фаджр", "зухр", "аср", "магриб", "иша",
        "время", "времена", "салят", "салават", "иртә", "өйлә", "икенде", "ахшам", "ястү",
        "январ", "феврал", "март", "апрел", "май", "мая", "июн", "июл", "август",
        "сентябр", "октябр", "ноябр", "декабр", "рамадан", "рамазан", "шавваль"
    )

    private val jsDomExtractorScript = """
        (function() {
            try {
                var results = [];
                var seen = {};
                function addCandidate(url, el, w, h) {
                    if (!url || typeof url !== 'string') return;
                    url = url.trim();
                    if (url.indexOf('//') === 0) url = 'https:' + url;
                    if (url.indexOf('http://') !== 0 && url.indexOf('https://') !== 0) return;
                    if (seen[url]) return;
                    seen[url] = true;
                    var postEl = el ? el.closest('[data-post-id], article, .wall_item, .wall_post, .post, [id^="wall-"], [data-testid="post"]') : null;
                    var postId = '';
                    var postText = '';
                    var postDate = '';
                    if (postEl) {
                        postId = postEl.getAttribute('data-post-id') || postEl.id || '';
                        if (!postId) {
                            var wallLink = postEl.querySelector('a[href*="wall-"]');
                            if (wallLink) {
                                var m = (wallLink.getAttribute('href') || '').match(/wall-\d+_\d+/);
                                if (m) postId = m[0];
                            }
                        }
                        var textEl = postEl.querySelector('.pi_text, .wall_post_text, .PostTextMore, [data-testid="post-text"]');
                        postText = (textEl ? textEl.innerText : postEl.innerText || '').replace(/\s+/g, ' ').trim().slice(0, 240);
                        var dateEl = postEl.querySelector('.wi_date, .rel_date, .PostHeaderSubtitle, time');
                        postDate = dateEl ? (dateEl.innerText || '').trim().slice(0, 48) : '';
                    } else if (el && el.alt) {
                        postText = String(el.alt).slice(0, 180);
                    }
                    results.push({
                        url: url,
                        postId: postId,
                        postDate: postDate,
                        postText: postText,
                        width: w || 0,
                        height: h || 0
                    });
                }

                var imgs = document.querySelectorAll('img');
                for (var i = 0; i < imgs.length; i++) {
                    var img = imgs[i];
                    var rect = img.getBoundingClientRect ? img.getBoundingClientRect() : {width: 0, height: 0};
                    var w = img.naturalWidth || Math.round(rect.width || 0);
                    var h = img.naturalHeight || Math.round(rect.height || 0);
                    if ((w > 0 && w < 90) && (h > 0 && h < 90)) continue;
                    var srcSet = img.getAttribute('srcset') || img.getAttribute('data-srcset') || '';
                    if (srcSet) {
                        var parts = srcSet.split(',');
                        var bestUrl = '';
                        var bestW = -1;
                        for (var k = 0; k < parts.length; k++) {
                            var seg = parts[k].trim().split(/\s+/);
                            if (seg[0]) {
                                var desc = parseInt((seg[1] || '0').replace(/[^\d]/g, ''), 10) || 0;
                                if (!bestUrl || desc >= bestW) {
                                    bestUrl = seg[0];
                                    bestW = desc;
                                }
                            }
                        }
                        if (bestUrl) addCandidate(bestUrl, img, w, h);
                    }
                    addCandidate(img.currentSrc || img.src || img.getAttribute('data-src'), img, w, h);
                }

                var styled = document.querySelectorAll('[data-src_big], [style*="background-image"]');
                for (var j = 0; j < styled.length; j++) {
                    var node = styled[j];
                    var big = node.getAttribute('data-src_big');
                    if (big) {
                        addCandidate(big.split('|')[0], node, 600, 600);
                    }
                    var bg = '';
                    try {
                        bg = (node.style && node.style.backgroundImage) || window.getComputedStyle(node).backgroundImage || '';
                    } catch (e) {}
                    if (bg && bg.indexOf('url(') !== -1) {
                        var mBg = bg.match(/url\(\s*["']?([^"')]+)["']?\s*\)/i);
                        if (mBg && mBg[1]) {
                            var r = node.getBoundingClientRect ? node.getBoundingClientRect() : {width: 0, height: 0};
                            addCandidate(mBg[1], node, Math.round(r.width || 0), Math.round(r.height || 0));
                        }
                    }
                }

                return JSON.stringify(results);
            } catch (err) {
                return '[]';
            }
        })();
    """.trimIndent()

    fun normalizeVkUrl(rawInput: String): String {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return DEFAULT_VK_MOSQUE_URL
        if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            return trimmed
                .replace("http://", "https://")
                .replace("https://vk.com/", "https://m.vk.ru/")
                .replace("https://vk.ru/", "https://m.vk.ru/")
                .replace("https://m.vk.com/", "https://m.vk.ru/")
        }
        val cleanedSlug = trimmed
            .removePrefix("@")
            .removePrefix("vk.com/")
            .removePrefix("vk.ru/")
            .removePrefix("m.vk.com/")
            .removePrefix("m.vk.ru/")
            .trim('/')
        return if (cleanedSlug.isBlank()) DEFAULT_VK_MOSQUE_URL else "https://m.vk.ru/$cleanedSlug"
    }

    internal fun buildWallRequestUrls(normalizedUrl: String): List<String> {
        val clean = normalizedUrl.trimEnd('/')
        val urls = mutableListOf<String>()
        if (!clean.contains("?")) {
            urls.add("$clean?own=1")
        }
        urls.add(clean)
        return urls.distinct()
    }

    private fun buildExtendedMirrorUrls(normalizedUrl: String): List<String> {
        val base = buildWallRequestUrls(normalizedUrl).toMutableList()
        val slug = normalizedUrl.removePrefix("https://m.vk.ru/")
            .removePrefix("https://m.vk.com/")
            .removePrefix("https://vk.ru/")
            .removePrefix("https://vk.com/")
            .trim('/')
        if (slug.isNotBlank() && !slug.contains("/")) {
            base.add("https://vk.com/$slug?own=1")
            base.add("https://m.vk.com/$slug?own=1")
        }
        return base.distinct()
    }

    suspend fun fetchWallPhotoCandidates(
        communityUrl: String = DEFAULT_VK_MOSQUE_URL,
        context: Context? = null
    ): VkFetchResult = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeVkUrl(communityUrl)
        try {
            val urlsToTry = buildExtendedMirrorUrls(normalizedUrl)
            var lastStatus = 0
            var redirectedToLogin = false
            var discoveredOwnerId: String? = null

            for (targetUrl in urlsToTry) {
                val response = fetchHtmlWithRedirects(targetUrl)
                lastStatus = response.statusCode
                if (isLoginGateUrl(response.finalUrl)) {
                    redirectedToLogin = true
                    continue
                }
                if (response.statusCode in 200..299 && response.body.isNotBlank()) {
                    if (discoveredOwnerId == null) {
                        discoveredOwnerId = extractOwnerGroupId(response.body)
                    }
                    val candidates = extractPhotoCandidatesFromHtml(response.body)
                    if (candidates.isNotEmpty()) {
                        return@withContext VkFetchResult.Success(
                            candidates = candidates,
                            normalizedUrl = normalizedUrl
                        )
                    }
                }
            }

            if (discoveredOwnerId != null) {
                val directUrls = listOf(
                    "https://m.vk.ru/wall-$discoveredOwnerId?own=1",
                    "https://m.vk.ru/photos-$discoveredOwnerId"
                )
                for (directUrl in directUrls) {
                    val response = fetchHtmlWithRedirects(directUrl)
                    lastStatus = response.statusCode
                    if (isLoginGateUrl(response.finalUrl)) {
                        redirectedToLogin = true
                    } else if (response.statusCode in 200..299 && response.body.isNotBlank()) {
                        val candidates = extractPhotoCandidatesFromHtml(response.body)
                        if (candidates.isNotEmpty()) {
                            return@withContext VkFetchResult.Success(
                                candidates = candidates,
                                normalizedUrl = normalizedUrl
                            )
                        }
                    }
                }
            }

            // Modern VK pages often render wall entries ("записи на стене") via client-side JS + cookies.
            if (context != null) {
                val webViewUrls = buildList {
                    val clean = normalizedUrl.trimEnd('/')
                    if (!clean.contains("?")) add("$clean?own=1")
                    add(clean)
                    val slug = clean.substringAfterLast('/')
                    if (slug.isNotBlank()) {
                        add("https://vk.com/$slug?own=1")
                    }
                }.distinct()

                for (webUrl in webViewUrls) {
                    val rendered = loadRenderedWallWithWebView(context, webUrl)
                    if (rendered != null) {
                        if (isLoginGateUrl(rendered.finalUrl)) {
                            redirectedToLogin = true
                        }
                        val combined = mergeCandidateLists(
                            rendered.domCandidates,
                            extractPhotoCandidatesFromHtml(rendered.html)
                        )
                        if (combined.isNotEmpty()) {
                            return@withContext VkFetchResult.Success(
                                candidates = combined,
                                normalizedUrl = normalizedUrl
                            )
                        }
                    }
                }
            }

            if (redirectedToLogin) {
                return@withContext VkFetchResult.Error(
                    message = "ВКонтакте запросил вход в аккаунт для просмотра стены $normalizedUrl. Нажмите «Открыть ВК в приложении», войдите и нажмите «Считать фото со стены».",
                    normalizedUrl = normalizedUrl
                )
            }
            if (lastStatus !in 200..299 && lastStatus != 0) {
                return@withContext VkFetchResult.Error(
                    message = "Не удалось загрузить стену ВКонтакте (код $lastStatus). Откройте страницу в приложении или проверьте интернет.",
                    normalizedUrl = normalizedUrl
                )
            }

            VkFetchResult.Error(
                message = "Не удалось автоматически получить фото со стены $normalizedUrl (ВК мог скрыть ленту без входа). Нажмите «Открыть ВК в приложении», прокрутите стену до расписания и нажмите «Считать фото со стены».",
                normalizedUrl = normalizedUrl
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch VK community wall: $normalizedUrl", e)
            VkFetchResult.Error(
                message = "Ошибка подключения к ВКонтакте: ${e.localizedMessage ?: "проверьте интернет"}",
                normalizedUrl = normalizedUrl
            )
        }
    }

    suspend fun extractCandidatesFromLiveWebView(webView: WebView): List<VkPostPhotoCandidate> =
        withContext(Dispatchers.Main) {
            runCatching {
                val domJson = evalJsString(webView, jsDomExtractorScript)
                val html = evalJsString(
                    webView,
                    "(function(){return document.documentElement ? document.documentElement.outerHTML : '';})();"
                )
                val domCandidates = parseJsDomCandidates(domJson)
                val htmlCandidates = extractPhotoCandidatesFromHtml(html)
                mergeCandidateLists(domCandidates, htmlCandidates)
            }.getOrDefault(emptyList())
        }

    private data class RenderedWebPage(
        val finalUrl: String,
        val html: String,
        val domCandidates: List<VkPostPhotoCandidate>
    )

    private fun isLoginGateUrl(url: String): Boolean {
        return url.contains("/login", ignoreCase = true) ||
            url.contains("act=security_check", ignoreCase = true) ||
            url.contains("id.vk.", ignoreCase = true)
    }

    private fun extractOwnerGroupId(html: String): String? {
        Regex("""wall-(\d+)_\d+""").find(html)?.let { return it.groupValues[1] }
        Regex("""(?:club|public)(\d+)""").find(html)?.let { return it.groupValues[1] }
        Regex(""""(?:group_id|owner_id)"\s*:\s*-?(\d{5,})""").find(html)?.let { return it.groupValues[1] }
        return null
    }

    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun loadRenderedWallWithWebView(
        context: Context,
        url: String
    ): RenderedWebPage? = withTimeoutOrNull(WEBVIEW_TIMEOUT_MS) {
        withContext(Dispatchers.Main) {
            runCatching {
                val appCtx = context.applicationContext ?: context
                val cookieManager = CookieManager.getInstance()
                cookieManager.setAcceptCookie(true)

                val webView = WebView(appCtx)
                cookieManager.setAcceptThirdPartyCookies(webView, true)

                try {
                    webView.settings.apply {
                        javaScriptEnabled = true
                        domStorageEnabled = true
                        loadsImagesAutomatically = true
                        blockNetworkImage = false
                        userAgentString = MOBILE_CHROME_UA
                        cacheMode = WebSettings.LOAD_DEFAULT
                    }

                    var lastLoadedUrl = url
                    var mainFrameFailed = false

                    val firstFinished = suspendCancellableCoroutine<Boolean> { cont ->
                        var resumed = false
                        fun complete(ok: Boolean) {
                            if (!resumed && cont.isActive) {
                                resumed = true
                                cont.resume(ok)
                            }
                        }

                        webView.webViewClient = object : WebViewClient() {
                            override fun onPageFinished(view: WebView?, loadedUrl: String?) {
                                if (!loadedUrl.isNullOrBlank()) {
                                    lastLoadedUrl = loadedUrl
                                }
                                complete(true)
                            }

                            override fun onReceivedError(
                                view: WebView?,
                                request: WebResourceRequest?,
                                error: WebResourceError?
                            ) {
                                if (request?.isForMainFrame == true) {
                                    mainFrameFailed = true
                                    complete(false)
                                }
                            }
                        }
                        cont.invokeOnCancellation { webView.stopLoading() }
                        webView.loadUrl(url)
                    }

                    if (!firstFinished && mainFrameFailed) {
                        return@runCatching null
                    }

                    // Poll DOM up to ~10 seconds so JS challenges, redirects, and lazy-loaded wall images finish hydrating.
                    var bestDomCandidates = emptyList<VkPostPhotoCandidate>()
                    var bestHtml = ""
                    for (attempt in 0 until 14) {
                        delay(if (attempt == 0) 1400L else 650L)
                        val curUrl = webView.url ?: lastLoadedUrl
                        lastLoadedUrl = curUrl

                        // Scroll progressively to trigger lazy image hydration on wall posts
                        webView.evaluateJavascript("window.scrollBy(0, 700);", null)

                        val domJson = evalJsString(webView, jsDomExtractorScript)
                        val domList = parseJsDomCandidates(domJson)
                        if (domList.size > bestDomCandidates.size) {
                            bestDomCandidates = domList
                        }

                        val readyState = evalJsString(webView, "document.readyState")
                        if (bestDomCandidates.size >= 3 && readyState == "complete" && attempt >= 2) {
                            break
                        }
                        if (isLoginGateUrl(curUrl) && attempt >= 4) {
                            // Give silent auth ~3 seconds to bounce back; if still on login gate, break
                            break
                        }
                    }

                    bestHtml = evalJsString(
                        webView,
                        "(function(){return document.documentElement ? document.documentElement.outerHTML : '';})();"
                    )
                    cookieManager.flush()
                    RenderedWebPage(
                        finalUrl = webView.url ?: lastLoadedUrl,
                        html = bestHtml,
                        domCandidates = bestDomCandidates
                    )
                } finally {
                    webView.stopLoading()
                    webView.destroy()
                }
            }.onFailure { err ->
                Log.w(TAG, "WebView fallback failed for $url", err)
            }.getOrNull()
        }
    }

    private suspend fun evalJsString(webView: WebView, script: String): String {
        val raw = suspendCancellableCoroutine<String?> { cont ->
            webView.evaluateJavascript(script) { value ->
                if (cont.isActive) cont.resume(value)
            }
        } ?: return ""
        return runCatching { JSONTokener(raw).nextValue() as? String }.getOrNull().orEmpty()
    }

    private fun parseJsDomCandidates(rawJson: String): List<VkPostPhotoCandidate> {
        if (rawJson.isBlank() || rawJson == "[]") return emptyList()
        return runCatching {
            val arr = JSONArray(rawJson)
            val list = mutableListOf<VkPostPhotoCandidate>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val url = normalizeImageUrl(obj.optString("url")) ?: continue
                val w = obj.optInt("width", 0)
                val h = obj.optInt("height", 0)
                if (w in 1 until 90 && h in 1 until 90) continue
                val postText = obj.optString("postText").trim()
                val postDate = obj.optString("postDate").trim()
                val postId = obj.optString("postId").ifBlank { "wall_dom_$i" }
                list.add(
                    VkPostPhotoCandidate(
                        imageUrl = url,
                        postId = postId,
                        postDate = postDate,
                        postText = postText,
                        keywordScore = scorePostText(postText)
                    )
                )
            }
            list
        }.getOrDefault(emptyList())
    }

    private fun mergeCandidateLists(
        primary: List<VkPostPhotoCandidate>,
        secondary: List<VkPostPhotoCandidate>
    ): List<VkPostPhotoCandidate> {
        val merged = mutableListOf<VkPostPhotoCandidate>()
        val seenKeys = mutableSetOf<String>()
        for (item in primary + secondary) {
            val key = canonicalPhotoKey(item.imageUrl)
            if (seenKeys.add(key)) {
                merged.add(item)
            }
        }
        return merged
            .withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<VkPostPhotoCandidate>> { it.value.keywordScore > 0 }
                    .thenByDescending { it.value.keywordScore }
                    .thenBy { it.index }
            )
            .map { it.value }
            .take(MAX_CANDIDATES)
    }

    suspend fun downloadCandidateBitmap(imageUrl: String): Bitmap? = withContext(Dispatchers.IO) {
        try {
            val bytes = fetchBytesWithRedirects(imageUrl, referer = "https://m.vk.ru/") ?: return@withContext null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            val w = bounds.outWidth
            val h = bounds.outHeight
            if (w < MIN_PHOTO_SIDE_PX || h < MIN_PHOTO_SIDE_PX) {
                return@withContext null
            }
            var sampleSize = 1
            while ((w / sampleSize) > MAX_BITMAP_SIDE_PX || (h / sampleSize) > MAX_BITMAP_SIDE_PX) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
        } catch (e: Exception) {
            Log.w(TAG, "Failed to decode VK photo $imageUrl", e)
            null
        }
    }

    internal fun extractPhotoCandidatesFromHtml(html: String): List<VkPostPhotoCandidate> {
        if (html.isBlank()) return emptyList()
        val postBlocks = splitWallPostBlocks(html)
        val rawCandidates = mutableListOf<VkPostPhotoCandidate>()

        postBlocks.forEachIndexed { index, block ->
            val postId = extractPostId(block) ?: "wall_entry_$index"
            val postDate = extractPostDate(block)
            val postText = extractPostText(block)
            val score = scorePostText(postText)
            val urls = extractImageUrlsFromBlock(block)
            urls.forEach { url ->
                rawCandidates.add(
                    VkPostPhotoCandidate(
                        imageUrl = url,
                        postId = postId,
                        postDate = postDate,
                        postText = postText,
                        keywordScore = score
                    )
                )
            }
        }

        return mergeCandidateLists(rawCandidates, emptyList())
    }

    private fun splitWallPostBlocks(html: String): List<String> {
        val outerContainerRegex = Regex(
            """<(?:div|article)[^>]+(?:class="[^"]*\b(?:wall_item|wall_post|post)\b[^"]*"|data-post-id="wall-|data-testid="post")[^>]*>""",
            RegexOption.IGNORE_CASE
        )
        val containerMatches = outerContainerRegex.findAll(html).toList()
        if (containerMatches.isNotEmpty()) {
            val blocks = mutableListOf<String>()
            for (i in containerMatches.indices) {
                val start = containerMatches[i].range.first
                val end = if (i + 1 < containerMatches.size) containerMatches[i + 1].range.first else html.length
                blocks.add(html.substring(start, end))
            }
            return blocks
        }

        val wallAnchorRegex = Regex("""wall-\d+_\d+""")
        val seenIds = mutableSetOf<String>()
        val uniqueAnchors = mutableListOf<MatchResult>()
        for (match in wallAnchorRegex.findAll(html)) {
            if (seenIds.add(match.value)) {
                uniqueAnchors.add(match)
            }
        }
        if (uniqueAnchors.isNotEmpty()) {
            val blocks = mutableListOf<String>()
            for (i in uniqueAnchors.indices) {
                val start = (uniqueAnchors[i].range.first - 300).coerceAtLeast(0)
                val nextStart = if (i + 1 < uniqueAnchors.size) {
                    (uniqueAnchors[i + 1].range.first - 300).coerceAtLeast(start + 1)
                } else {
                    html.length
                }
                blocks.add(html.substring(start, nextStart))
            }
            return blocks
        }

        return listOf(html)
    }

    private fun extractPostId(block: String): String? {
        Regex("""(?:data-post-id|href|id)="[^"]*(wall-\d+_\d+)""").find(block)?.let {
            return it.groupValues[1]
        }
        Regex("""(wall-\d+_\d+)""").find(block)?.let {
            return it.groupValues[1]
        }
        return null
    }

    private fun extractPostDate(block: String): String {
        val dateMatch = Regex("""class="[^"]*(?:wi_date|PostHeaderSubtitle)[^"]*"[^>]*>(.*?)</(?:a|span|div)>""", RegexOption.DOT_MATCHES_ALL)
            .find(block)
            ?: Regex("""class="[^"]*rel_date[^"]*"[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
                .find(block)
        return dateMatch?.groupValues?.get(1)?.let(::stripHtml) ?: ""
    }

    private fun extractPostText(block: String): String {
        val textMatch = Regex(
            """class="[^"]*(?:pi_text|wall_post_text|PostTextMore|vkitTextClamp)[^"]*"[^>]*>(.*?)</div>""",
            RegexOption.DOT_MATCHES_ALL
        ).find(block)
        if (textMatch != null) {
            val cleaned = stripHtml(textMatch.groupValues[1]).take(240)
            if (cleaned.isNotBlank()) return cleaned
        }
        val altMatch = Regex("""alt="([^"]{6,200})"""").find(block)
        if (altMatch != null) {
            return stripHtml(altMatch.groupValues[1]).take(200)
        }
        return stripHtml(block).take(220)
    }

    private fun extractImageUrlsFromBlock(block: String): List<String> {
        val urls = mutableListOf<String>()

        Regex("""data-src_big="([^"|]+)""").findAll(block).forEach {
            normalizeImageUrl(it.groupValues[1])?.let(urls::add)
        }

        Regex("""(?:data-srcset|srcset)\s*=\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
            .findAll(block)
            .forEach { match ->
                pickBestSrcsetUrl(match.groupValues[1])?.let { candidate ->
                    normalizeImageUrl(candidate)?.let(urls::add)
                }
            }

        Regex(""""(?:orig_url|w_src|z_src|y_src|x_src|base_url|url|src)"\s*:\s*"((?:https?:)?(?:\\\\/|/){2}[^"]+)"""")
            .findAll(block)
            .forEach {
                normalizeImageUrl(it.groupValues[1])?.let(urls::add)
            }

        Regex("""background-image\s*:\s*url\(\s*['"]?([^'")]+)['"]?\s*\)""", RegexOption.IGNORE_CASE)
            .findAll(block)
            .forEach {
                normalizeImageUrl(it.groupValues[1])?.let(urls::add)
            }

        Regex("""<img[^>]+(?:data-src|src)\s*=\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
            .findAll(block)
            .forEach {
                normalizeImageUrl(it.groupValues[1])?.let(urls::add)
            }

        return urls
    }

    private fun pickBestSrcsetUrl(srcset: String): String? {
        var bestUrl: String? = null
        var bestScore = -1
        srcset.split(',').forEach { entry ->
            val parts = entry.trim().split(Regex("""\s+"""))
            val url = parts.firstOrNull()?.trim().orEmpty()
            if (url.isNotEmpty()) {
                val descriptor = parts.getOrNull(1).orEmpty().lowercase(Locale.ROOT)
                val numeric = descriptor.removeSuffix("w").removeSuffix("x").toFloatOrNull()?.toInt() ?: 0
                if (bestUrl == null || numeric >= bestScore) {
                    bestUrl = url
                    bestScore = numeric
                }
            }
        }
        return bestUrl
    }

    private fun normalizeImageUrl(raw: String): String? {
        var url = raw.trim()
            .replace("\\u002F", "/")
            .replace("\\u0026", "&")
            .replace("\\/", "/")
            .replace("&amp;", "&")
            .replace("&quot;", "")
        if (url.startsWith("//")) {
            url = "https:$url"
        }
        if (!url.startsWith("https://") && !url.startsWith("http://")) {
            return null
        }
        val low = url.lowercase(Locale.ROOT)
        val isVkMediaHost = low.contains("userapi.com") ||
            low.contains("vkuserphoto") ||
            low.contains("vkusercdn") ||
            low.contains("vk-cdn") ||
            low.contains("mycdn.me") ||
            low.contains("vk.me") ||
            low.contains("okcdn.ru") ||
            low.contains("sun")
        if (!isVkMediaHost) return null
        if (low.contains("ava=1") ||
            low.contains("camera_") ||
            low.contains("deactivated") ||
            low.contains("vk.com/images/") ||
            low.contains("vk.ru/images/") ||
            low.contains("/emoji/") ||
            low.contains("sticker") ||
            low.contains(".svg") ||
            low.contains("size=50x50") ||
            low.contains("size=100x100") ||
            low.contains("crop=1")
        ) {
            return null
        }
        return url
    }

    private fun canonicalPhotoKey(url: String): String {
        val noQuery = url.substringBefore('?')
        return noQuery.substringAfterLast('/')
            .ifBlank { noQuery }
    }

    private fun scorePostText(text: String): Int {
        if (text.isBlank()) return 0
        val low = text.lowercase(Locale.ROOT)
        var score = 0
        scheduleKeywords.forEach { kw ->
            if (low.contains(kw)) score += 1
        }
        return score
    }

    private fun stripHtml(raw: String): String {
        return raw
            .replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""<[^>]+>"""), " ")
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }

    private data class HttpTextResponse(
        val statusCode: Int,
        val finalUrl: String,
        val body: String
    )

    private fun fetchHtmlWithRedirects(startUrl: String): HttpTextResponse {
        val cookies = mutableMapOf<String, String>()
        var currentUrl = startUrl
        var redirects = 0

        while (redirects < MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("User-Agent", MOBILE_CHROME_UA)
                setRequestProperty("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                setRequestProperty("Accept-Language", "ru-RU,ru;q=0.9,en-US;q=0.8")
                if (cookies.isNotEmpty()) {
                    setRequestProperty("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
                }
            }

            try {
                val status = conn.responseCode
                conn.headerFields["Set-Cookie"]?.forEach { cookieHeader ->
                    val pair = cookieHeader.substringBefore(';').split('=', limit = 2)
                    if (pair.size == 2) {
                        cookies[pair[0].trim()] = pair[1].trim()
                    }
                }

                if (status in 300..399) {
                    val location = conn.getHeaderField("Location") ?: break
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }

                val charsetName = conn.contentType
                    ?.let { Regex("""charset=([^\s;]+)""", RegexOption.IGNORE_CASE).find(it)?.groupValues?.get(1) }
                    ?: "UTF-8"
                val charset = runCatching { Charset.forName(charsetName) }.getOrDefault(Charsets.UTF_8)
                val stream = if (status in 200..299) conn.inputStream else conn.errorStream
                val body = stream?.bufferedReader(charset)?.use { it.readText() }.orEmpty()
                return HttpTextResponse(status, currentUrl, body)
            } finally {
                conn.disconnect()
            }
        }
        return HttpTextResponse(310, currentUrl, "")
    }

    private fun fetchBytesWithRedirects(startUrl: String, referer: String): ByteArray? {
        var currentUrl = startUrl
        var redirects = 0

        while (redirects < MAX_REDIRECTS) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Referer", referer)
                setRequestProperty("User-Agent", MOBILE_CHROME_UA)
            }

            try {
                val status = conn.responseCode
                if (status in 300..399) {
                    val location = conn.getHeaderField("Location") ?: return null
                    currentUrl = URL(URL(currentUrl), location).toString()
                    redirects++
                    continue
                }
                if (status !in 200..299) return null
                return readBytesBounded(conn.inputStream, maxBytes = 12 * 1024 * 1024)
            } finally {
                conn.disconnect()
            }
        }
        return null
    }

    private fun readBytesBounded(input: InputStream, maxBytes: Int): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        input.use { stream ->
            while (true) {
                val read = stream.read(buf)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buf, 0, read)
            }
        }
        return out.toByteArray()
    }
}
