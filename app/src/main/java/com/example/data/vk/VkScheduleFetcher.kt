package com.example.data.vk

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.Charset
import java.util.Locale

private const val TAG = "VkScheduleFetcher"
private const val MAX_REDIRECTS = 6
private const val CONNECT_TIMEOUT_MS = 15_000
private const val READ_TIMEOUT_MS = 20_000
private const val MAX_BITMAP_SIDE_PX = 1800
private const val MIN_PHOTO_SIDE_PX = 200
private const val MAX_CANDIDATES = 10

const val DEFAULT_VK_MOSQUE_URL = "https://m.vk.ru/mechetlangepas"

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

    suspend fun fetchWallPhotoCandidates(
        communityUrl: String = DEFAULT_VK_MOSQUE_URL
    ): VkFetchResult = withContext(Dispatchers.IO) {
        val normalizedUrl = normalizeVkUrl(communityUrl)
        try {
            val response = fetchHtmlWithRedirects(normalizedUrl)
            if (response.finalUrl.contains("/login", ignoreCase = true) ||
                response.finalUrl.contains("act=security_check", ignoreCase = true)
            ) {
                return@withContext VkFetchResult.Error(
                    message = "ВКонтакте потребовал вход в аккаунт для просмотра стены $normalizedUrl. Откройте страницу в браузере, сохраните фото и загрузите его кнопкой «По фото».",
                    normalizedUrl = normalizedUrl
                )
            }
            if (response.statusCode !in 200..299 || response.body.isBlank()) {
                return@withContext VkFetchResult.Error(
                    message = "Не удалось загрузить страницу ВКонтакте (код ${response.statusCode}). Проверьте интернет или откройте страницу в браузере.",
                    normalizedUrl = normalizedUrl
                )
            }

            val candidates = extractPhotoCandidatesFromHtml(response.body)
            if (candidates.isEmpty()) {
                return@withContext VkFetchResult.Error(
                    message = "На странице $normalizedUrl не найдено открытых фото в постах (возможно, ВК ограничил выдачу без входа). Сохраните фото из браузера и выберите его через «По фото».",
                    normalizedUrl = normalizedUrl
                )
            }

            VkFetchResult.Success(candidates = candidates, normalizedUrl = normalizedUrl)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to fetch VK community page: $normalizedUrl", e)
            VkFetchResult.Error(
                message = "Ошибка подключения к ВКонтакте: ${e.localizedMessage ?: "проверьте интернет"}",
                normalizedUrl = normalizedUrl
            )
        }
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
        val postBlocks = splitWallPostBlocks(html)
        val rawCandidates = mutableListOf<VkPostPhotoCandidate>()

        postBlocks.forEachIndexed { index, block ->
            val postId = extractPostId(block) ?: "post_$index"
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

        // Deduplicate by base URL path while keeping first/highest-res occurrence
        val seenKeys = mutableSetOf<String>()
        val deduped = mutableListOf<VkPostPhotoCandidate>()
        for (candidate in rawCandidates) {
            val key = canonicalPhotoKey(candidate.imageUrl)
            if (seenKeys.add(key)) {
                deduped.add(candidate)
            }
        }

        // Prioritize posts with prayer-schedule keywords while preserving wall recency within tiers
        return deduped
            .withIndex()
            .sortedWith(
                compareByDescending<IndexedValue<VkPostPhotoCandidate>> { it.value.keywordScore > 0 }
                    .thenByDescending { it.value.keywordScore }
                    .thenBy { it.index }
            )
            .map { it.value }
            .take(MAX_CANDIDATES)
    }

    private fun splitWallPostBlocks(html: String): List<String> {
        val markerRegex = Regex("""<div[^>]+class="[^"]*(?:wall_item|post\s+all|wi_body)[^"]*"[^>]*>""", RegexOption.IGNORE_CASE)
        val matches = markerRegex.findAll(html).toList()
        if (matches.isEmpty()) {
            return listOf(html)
        }
        val blocks = mutableListOf<String>()
        for (i in matches.indices) {
            val start = matches[i].range.first
            val end = if (i + 1 < matches.size) matches[i + 1].range.first else html.length
            blocks.add(html.substring(start, end))
        }
        return blocks
    }

    private fun extractPostId(block: String): String? {
        Regex("""(?:data-post-id|href)="[^"]*(wall-\d+_\d+)""").find(block)?.let {
            return it.groupValues[1]
        }
        Regex("""id="(wall-\d+_\d+)"""").find(block)?.let {
            return it.groupValues[1]
        }
        return null
    }

    private fun extractPostDate(block: String): String {
        val dateMatch = Regex("""class="[^"]*wi_date[^"]*"[^>]*>(.*?)</a>""", RegexOption.DOT_MATCHES_ALL)
            .find(block)
            ?: Regex("""class="[^"]*rel_date[^"]*"[^>]*>(.*?)</span>""", RegexOption.DOT_MATCHES_ALL)
                .find(block)
        return dateMatch?.groupValues?.get(1)?.let(::stripHtml) ?: ""
    }

    private fun extractPostText(block: String): String {
        val textMatch = Regex("""class="[^"]*(?:pi_text|wall_post_text)[^"]*"[^>]*>(.*?)</div>""", RegexOption.DOT_MATCHES_ALL)
            .find(block)
        val raw = textMatch?.groupValues?.get(1) ?: return ""
        return stripHtml(raw).take(220)
    }

    private fun extractImageUrlsFromBlock(block: String): List<String> {
        val urls = mutableListOf<String>()

        // 1. High-res data-src_big="URL|width|height"
        Regex("""data-src_big="([^"|]+)""").findAll(block).forEach {
            normalizeImageUrl(it.groupValues[1])?.let(urls::add)
        }

        // 2. Embedded JSON photo sizes (prefer largest w/z/y/x)
        Regex(""""(?:w_src|z_src|y_src|x_src|url)"\s*:\s*"((?:https?:)?\\/\\/[^"]*(?:userapi|vkuserphoto|vk\.ru)[^"]*)"""")
            .findAll(block)
            .forEach {
                normalizeImageUrl(it.groupValues[1])?.let(urls::add)
            }

        // 3. CSS background-image: url(...)
        Regex("""background-image\s*:\s*url\(\s*['"]?([^'")]+)['"]?\s*\)""", RegexOption.IGNORE_CASE)
            .findAll(block)
            .forEach {
                normalizeImageUrl(it.groupValues[1])?.let(urls::add)
            }

        // 4. Standard <img> tags
        Regex("""<img[^>]+(?:data-src|src)\s*=\s*['"]([^'"]+)['"]""", RegexOption.IGNORE_CASE)
            .findAll(block)
            .forEach {
                normalizeImageUrl(it.groupValues[1])?.let(urls::add)
            }

        return urls
    }

    private fun normalizeImageUrl(raw: String): String? {
        var url = raw.trim()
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
        // Skip avatars, UI icons, emojis, stickers, SVGs, tiny squares
        val isVkMediaHost = low.contains("userapi.com") ||
            low.contains("vkuserphoto") ||
            low.contains("vk-cdn") ||
            low.contains("sun")
        if (!isVkMediaHost) return null
        if (low.contains("ava=1") ||
            low.contains("camera_") ||
            low.contains("deactivated") ||
            low.contains("/images/") ||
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
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
                )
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
                setRequestProperty(
                    "User-Agent",
                    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/128.0.0.0 Mobile Safari/537.36"
                )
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
