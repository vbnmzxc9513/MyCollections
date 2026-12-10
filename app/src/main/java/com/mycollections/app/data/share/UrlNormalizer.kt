package com.mycollections.app.data.share

import com.mycollections.app.data.model.Platform
import java.net.URI
import java.net.URLDecoder
import java.nio.charset.StandardCharsets

object UrlNormalizer {

    private val URL_REGEX = Regex(
        """https?://[^\s<>"'「」『』【】（）()，。！？；：、\u3000-\u303F\u4E00-\u9FFF\uFF00-\uFFEF]+""",
        RegexOption.IGNORE_CASE
    )

    private val TRACKING_QUERY_PARAMS = setOf(
        "fbclid",
        "igshid",
        "igsh",
        "mibextid",
        "ref",
        "refsrc",
        "ref_src",
        "share_id",
        "rdid",
        "sfnsn",
        "s",
        "si",
        "r",
        "paipv",
        "eav",
        "_rdr",
        "xmt",
        "slof",
        "hl",
        "locale"
    )

    private val SHORT_HOSTS = setOf(
        "fb.watch",
        "fb.me",
        "instagr.am",
        "t.co",
        "bit.ly",
        "tinyurl.com",
        "l.facebook.com",
        "lm.facebook.com",
        "l.instagram.com"
    )

    private val RESERVED_PATH_SEGMENTS = setOf(
        "p", "reel", "reels", "tv", "stories", "explore", "share", "shares",
        "watch", "photo", "photo.php", "permalink.php", "story.php", "groups",
        "events", "marketplace", "posts", "videos", "hashtag", "search", "login",
        "accounts", "direct", "t"
    )

    /**
     * Extracts the first HTTP/HTTPS URL from shared text (e.g. Android ACTION_SEND EXTRA_TEXT).
     */
    fun extractFirstUrl(text: String?): String? {
        if (text.isNullOrBlank()) return null
        val match = URL_REGEX.find(text) ?: return null
        return match.value.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '。', '，', '！', '？')
    }

    /**
     * Unwraps link shims, strips tracking parameters, normalizes scheme and mobile subdomains.
     */
    fun canonicalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return ""

        val withScheme = if (!trimmed.startsWith("http://", ignoreCase = true) &&
            !trimmed.startsWith("https://", ignoreCase = true)
        ) {
            "https://$trimmed"
        } else {
            trimmed
        }

        val parsed = runCatching { URI(withScheme) }.getOrNull() ?: return trimmed
        val rawHost = parsed.host?.lowercase() ?: return trimmed

        // Unwrap Facebook / Instagram redirect shims like l.facebook.com/l.php?u=...
        if ((rawHost == "l.facebook.com" || rawHost == "lm.facebook.com" || rawHost == "l.instagram.com") &&
            !parsed.rawQuery.isNullOrBlank()
        ) {
            val unwrapped = parseQueryParams(parsed.rawQuery)
                .firstOrNull { it.first == "u" }
                ?.second
            if (!unwrapped.isNullOrBlank()) {
                return canonicalizeUrl(unwrapped)
            }
        }

        val normalizedHost = when (rawHost) {
            "m.facebook.com", "mobile.facebook.com", "web.facebook.com", "touch.facebook.com", "facebook.com" ->
                "www.facebook.com"
            "m.instagram.com", "instagram.com" ->
                "www.instagram.com"
            "threads.net" ->
                "www.threads.net"
            "threads.com" ->
                "www.threads.com"
            else -> rawHost
        }

        val rawPath = parsed.rawPath.orEmpty()
        val cleanedPath = when {
            rawPath.isEmpty() -> ""
            rawPath == "/" -> ""
            else -> rawPath.trimEnd('/')
        }

        val keptParams = parseQueryParams(parsed.rawQuery)
            .filterNot { (key, _) ->
                val lower = key.lowercase()
                lower.startsWith("utm_") || lower in TRACKING_QUERY_PARAMS
            }

        val queryString = if (keptParams.isEmpty()) {
            ""
        } else {
            "?" + keptParams.joinToString("&") { (k, v) ->
                if (v.isEmpty()) k else "$k=$v"
            }
        }

        val portPart = if (parsed.port != -1 && parsed.port != 80 && parsed.port != 443) {
            ":${parsed.port}"
        } else {
            ""
        }

        return "https://$normalizedHost$portPart$cleanedPath$queryString"
    }

    /**
     * Produces a canonical deduplication key so equivalent URLs (e.g. threads.net vs threads.com,
     * trailing slashes, tracking parameters, http vs https) always match as duplicates.
     */
    fun dedupeKey(rawUrl: String): String {
        val canonical = canonicalizeUrl(rawUrl)
        val parsed = runCatching { URI(canonical) }.getOrNull() ?: return canonical.lowercase()
        val host = parsed.host?.lowercase()?.let { h ->
            when (h) {
                "www.threads.com", "threads.com" -> "www.threads.net"
                else -> h
            }
        } ?: return canonical.lowercase()

        val path = parsed.rawPath.orEmpty().trimEnd('/')
        val query = parsed.rawQuery?.takeIf { it.isNotBlank() }?.let { "?$it" } ?: ""
        return "https://$host$path$query"
    }

    fun detectPlatform(rawUrl: String): Platform? {
        val canonical = canonicalizeUrl(rawUrl)
        val host = runCatching { URI(canonical).host?.lowercase() }.getOrNull() ?: return null
        return when {
            host == "facebook.com" || host.endsWith(".facebook.com") ||
                host == "fb.com" || host.endsWith(".fb.com") ||
                host == "fb.watch" || host == "fb.me" -> Platform.FACEBOOK

            host == "instagram.com" || host.endsWith(".instagram.com") ||
                host == "instagr.am" -> Platform.INSTAGRAM

            host == "threads.net" || host.endsWith(".threads.net") ||
                host == "threads.com" || host.endsWith(".threads.com") -> Platform.THREADS

            else -> null
        }
    }

    fun isShortOrShareLink(rawUrl: String): Boolean {
        val parsed = runCatching { URI(rawUrl.trim()) }.getOrNull() ?: return false
        val host = parsed.host?.lowercase() ?: return false
        val path = parsed.rawPath.orEmpty().lowercase()
        if (host in SHORT_HOSTS) return true
        if ((host.endsWith("facebook.com") || host == "fb.com") &&
            (path.startsWith("/share/") || path.startsWith("/watch"))
        ) {
            return true
        }
        if (host.endsWith("instagram.com") && path.startsWith("/share/")) {
            return true
        }
        return false
    }

    fun isValidHttpUrl(rawUrl: String): Boolean {
        val trimmed = rawUrl.trim()
        if (trimmed.isBlank()) return false
        val parsed = runCatching { URI(trimmed) }.getOrNull() ?: return false
        val scheme = parsed.scheme?.lowercase()
        val host = parsed.host
        return (scheme == "http" || scheme == "https") && !host.isNullOrBlank() && host.contains('.')
    }

    fun extractUsernameFromUrl(rawUrl: String, platform: Platform?): String {
        val canonical = canonicalizeUrl(rawUrl)
        val parsed = runCatching { URI(canonical) }.getOrNull() ?: return ""
        val segments = parsed.path.orEmpty()
            .split('/')
            .filter { it.isNotBlank() }

        if (segments.isEmpty()) return ""

        return when (platform) {
            Platform.THREADS -> {
                val first = segments.first()
                if (first.startsWith("@")) first.removePrefix("@") else ""
            }
            Platform.INSTAGRAM -> {
                val first = segments.first().lowercase()
                if (first !in RESERVED_PATH_SEGMENTS && segments.size >= 2 &&
                    segments[1].lowercase() in setOf("p", "reel", "reels", "tv")
                ) {
                    segments.first()
                } else {
                    ""
                }
            }
            Platform.FACEBOOK -> {
                val first = segments.first().lowercase()
                if (first !in RESERVED_PATH_SEGMENTS && first != "profile.php") {
                    segments.first()
                } else {
                    ""
                }
            }
            null -> ""
        }
    }

    private fun parseQueryParams(rawQuery: String?): List<Pair<String, String>> {
        if (rawQuery.isNullOrBlank()) return emptyList()
        return rawQuery.split('&')
            .filter { it.isNotBlank() }
            .map { pair ->
                val idx = pair.indexOf('=')
                if (idx == -1) {
                    pair to ""
                } else {
                    val key = pair.substring(0, idx)
                    val rawVal = pair.substring(idx + 1)
                    val decoded = runCatching {
                        URLDecoder.decode(rawVal, StandardCharsets.UTF_8.name())
                    }.getOrDefault(rawVal)
                    key to decoded
                }
            }
    }
}
