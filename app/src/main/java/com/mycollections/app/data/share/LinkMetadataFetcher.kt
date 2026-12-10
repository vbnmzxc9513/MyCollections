package com.mycollections.app.data.share

import com.mycollections.app.data.model.Platform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.util.concurrent.TimeUnit

data class FetchedLinkMetadata(
    val canonicalUrl: String,
    val platform: Platform?,
    val title: String = "",
    val authorName: String = "",
    val authorUsername: String = "",
    val thumbnailUrl: String = "",
    val metadataFetched: Boolean = false
)

/**
 * Resolves short-link redirects to canonical URLs and fetches best-effort Open Graph / HTML metadata.
 * Never throws: if a platform blocks scraping or device is offline, returns graceful fallback metadata.
 */
class LinkMetadataFetcher(
    private val httpClient: OkHttpClient = defaultClient()
) {
    suspend fun fetch(rawUrl: String, sharedSubject: String? = null, sharedText: String? = null): FetchedLinkMetadata =
        withContext(Dispatchers.IO) {
            val initialCanonical = UrlNormalizer.canonicalizeUrl(rawUrl)
            var resolvedUrl = initialCanonical
            var htmlBody: String? = null

            runCatching {
                val request = Request.Builder()
                    .url(initialCanonical)
                    .header(
                        "User-Agent",
                        "Mozilla/5.0 (Linux; Android 15; SM-S938B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
                    )
                    .header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
                    .header("Accept-Language", "zh-TW,zh;q=0.9,en-US;q=0.8,en;q=0.7")
                    .get()
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val finalUrl = response.request.url.toString()
                    if (finalUrl.isNotBlank() && !isLoginRedirect(finalUrl)) {
                        resolvedUrl = UrlNormalizer.canonicalizeUrl(finalUrl)
                    }
                    val contentType = response.header("Content-Type").orEmpty().lowercase()
                    if (response.isSuccessful && contentType.contains("html")) {
                        // Read up to 256KB to capture <head> Open Graph tags without wasting memory
                        val source = response.body?.source()
                        if (source != null) {
                            source.request(262_144L)
                            htmlBody = source.buffer.clone().readUtf8()
                        }
                    }
                }
            }

            val ogUrl = htmlBody?.let { extractMetaContent(it, "og:url") }
            val canonicalLink = htmlBody?.let { extractCanonicalLink(it) }
            val bestCandidateUrl = listOfNotNull(ogUrl, canonicalLink)
                .firstOrNull { candidate ->
                    UrlNormalizer.isValidHttpUrl(candidate) &&
                        !isLoginRedirect(candidate) &&
                        UrlNormalizer.detectPlatform(candidate) != null
                }

            if (bestCandidateUrl != null && UrlNormalizer.isShortOrShareLink(resolvedUrl)) {
                resolvedUrl = UrlNormalizer.canonicalizeUrl(bestCandidateUrl)
            } else if (bestCandidateUrl != null && !isGenericHomeUrl(bestCandidateUrl)) {
                resolvedUrl = UrlNormalizer.canonicalizeUrl(bestCandidateUrl)
            }

            val platform = UrlNormalizer.detectPlatform(resolvedUrl)
                ?: UrlNormalizer.detectPlatform(initialCanonical)

            var ogTitle = htmlBody?.let { extractMetaContent(it, "og:title") }.orEmpty()
            val ogDesc = htmlBody?.let { extractMetaContent(it, "og:description") }.orEmpty()
            val ogImage = htmlBody?.let { extractMetaContent(it, "og:image") }.orEmpty()
            val htmlTitle = htmlBody?.let { extractHtmlTitle(it) }.orEmpty()

            // Discard generic login-wall titles
            if (isGenericPlatformTitle(ogTitle)) ogTitle = ""
            val cleanHtmlTitle = if (isGenericPlatformTitle(htmlTitle)) "" else htmlTitle

            var authorName = ""
            var authorUsername = UrlNormalizer.extractUsernameFromUrl(resolvedUrl, platform)
            var finalTitle = ogTitle.ifBlank { cleanHtmlTitle }

            // Parse common Instagram/Threads/Facebook OG title patterns:
            // e.g. "Author Name (@user) on Threads: \"Post text\"" or "Author on Instagram: \"Caption\""
            parseSocialTitle(finalTitle)?.let { parsed ->
                if (parsed.authorName.isNotBlank()) authorName = parsed.authorName
                if (parsed.authorUsername.isNotBlank() && authorUsername.isBlank()) {
                    authorUsername = parsed.authorUsername
                }
                if (parsed.postTitle.isNotBlank()) {
                    finalTitle = parsed.postTitle
                }
            }

            if (finalTitle.isBlank() && ogDesc.isNotBlank() && !isGenericPlatformTitle(ogDesc)) {
                finalTitle = ogDesc.take(160)
            }

            // Fallback to shared subject / non-URL portion of shared text
            if (finalTitle.isBlank()) {
                val nonUrlShared = extractFallbackText(sharedSubject, sharedText)
                if (nonUrlShared.isNotBlank()) {
                    finalTitle = nonUrlShared.take(160)
                }
            }

            val fetchedAny = ogTitle.isNotBlank() || ogDesc.isNotBlank() || ogImage.isNotBlank()

            FetchedLinkMetadata(
                canonicalUrl = resolvedUrl,
                platform = platform,
                title = decodeHtmlEntities(finalTitle).trim(),
                authorName = decodeHtmlEntities(authorName).trim(),
                authorUsername = authorUsername.removePrefix("@").trim(),
                thumbnailUrl = decodeHtmlEntities(ogImage).trim(),
                metadataFetched = fetchedAny
            )
        }

    private data class ParsedSocialTitle(
        val authorName: String,
        val authorUsername: String,
        val postTitle: String
    )

    private fun parseSocialTitle(rawTitle: String): ParsedSocialTitle? {
        if (rawTitle.isBlank()) return null

        // Pattern: "Name (@handle) on Threads: \"...\"" or "Name (@handle) • Instagram"
        val threadsRegex = Regex("""^(.+?)\s*\(@([A-Za-z0-9._]+)\)\s*(?:on\s+(?:Threads|Instagram)|[•·\-|])\s*(.*)$""", RegexOption.IGNORE_CASE)
        threadsRegex.find(rawTitle)?.let { match ->
            val name = match.groupValues[1].trim()
            val handle = match.groupValues[2].trim()
            val rest = match.groupValues[3].trim().removePrefix(":").trim().trim('"', '“', '”', '「', '」')
            return ParsedSocialTitle(name, handle, rest)
        }

        // Pattern: "Name on Instagram: \"...\""
        val igRegex = Regex("""^(.+?)\s+on\s+(?:Instagram|Facebook|Threads)\s*:\s*(.+)$""", RegexOption.IGNORE_CASE)
        igRegex.find(rawTitle)?.let { match ->
            val name = match.groupValues[1].trim()
            val rest = match.groupValues[2].trim().trim('"', '“', '”', '「', '」')
            return ParsedSocialTitle(name, "", rest)
        }

        // Pattern: "Name - Post Title | Facebook"
        val fbRegex = Regex("""^(.+?)\s*[-–|]\s*(.+?)\s*\|\s*Facebook$""", RegexOption.IGNORE_CASE)
        fbRegex.find(rawTitle)?.let { match ->
            val name = match.groupValues[1].trim()
            val rest = match.groupValues[2].trim()
            if (name.length <= 40) {
                return ParsedSocialTitle(name, "", rest)
            }
        }

        return null
    }

    private fun extractFallbackText(subject: String?, sharedText: String?): String {
        if (!subject.isNullOrBlank() && !subject.startsWith("http")) {
            return subject.trim()
        }
        if (sharedText.isNullOrBlank()) return ""
        val withoutUrls = sharedText.replace(Regex("""https?://\S+"""), "").trim()
        return withoutUrls.replace(Regex("""\s+"""), " ")
    }

    private fun isLoginRedirect(url: String): Boolean {
        val lower = url.lowercase()
        return lower.contains("/login") ||
            lower.contains("accounts/login") ||
            lower.contains("checkpoint")
    }

    private fun isGenericHomeUrl(url: String): Boolean {
        val cleaned = url.trimEnd('/').lowercase()
        return cleaned in setOf(
            "https://www.facebook.com",
            "https://facebook.com",
            "https://www.instagram.com",
            "https://instagram.com",
            "https://www.threads.net",
            "https://www.threads.com"
        )
    }

    private fun isGenericPlatformTitle(title: String): Boolean {
        val lower = title.trim().lowercase()
        return lower.isBlank() ||
            lower == "facebook" ||
            lower == "instagram" ||
            lower == "threads" ||
            lower.startsWith("log in") ||
            lower.startsWith("login") ||
            lower.contains("登入") ||
            lower.contains("log into facebook") ||
            lower.contains("page not found")
    }

    private fun extractMetaContent(html: String, propertyName: String): String? {
        val escaped = Regex.escape(propertyName)
        val pattern1 = Regex(
            """<meta[^>]+(?:property|name)\s*=\s*["']$escaped["'][^>]+content\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        pattern1.find(html)?.groupValues?.getOrNull(1)?.let { return it }

        val pattern2 = Regex(
            """<meta[^>]+content\s*=\s*["']([^"']+)["'][^>]+(?:property|name)\s*=\s*["']$escaped["']""",
            RegexOption.IGNORE_CASE
        )
        return pattern2.find(html)?.groupValues?.getOrNull(1)
    }

    private fun extractCanonicalLink(html: String): String? {
        val pattern = Regex(
            """<link[^>]+rel\s*=\s*["']canonical["'][^>]+href\s*=\s*["']([^"']+)["']""",
            RegexOption.IGNORE_CASE
        )
        return pattern.find(html)?.groupValues?.getOrNull(1)
    }

    private fun extractHtmlTitle(html: String): String? {
        val pattern = Regex("""<title[^>]*>(.*?)</title>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        return pattern.find(html)?.groupValues?.getOrNull(1)?.trim()
    }

    private fun decodeHtmlEntities(input: String): String {
        return input
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&#x27;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&nbsp;", " ")
            .replace(Regex("""&#(\d+);""")) { m ->
                m.groupValues[1].toIntOrNull()?.toChar()?.toString() ?: m.value
            }
            .replace(Regex("""&#x([0-9a-fA-F]+);""")) { m ->
                m.groupValues[1].toIntOrNull(16)?.toChar()?.toString() ?: m.value
            }
    }

    companion object {
        fun defaultClient(): OkHttpClient = OkHttpClient.Builder()
            .followRedirects(true)
            .followSslRedirects(true)
            .connectTimeout(6, TimeUnit.SECONDS)
            .readTimeout(6, TimeUnit.SECONDS)
            .callTimeout(8, TimeUnit.SECONDS)
            .build()
    }
}
