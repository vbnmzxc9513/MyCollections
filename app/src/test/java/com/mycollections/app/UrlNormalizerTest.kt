package com.mycollections.app

import com.mycollections.app.data.model.Platform
import com.mycollections.app.data.share.UrlNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UrlNormalizerTest {

    @Test
    fun extractsFirstUrlFromMetaShareText() {
        val shared = "快看這篇羽球殺球教學！https://www.instagram.com/reel/C8xYz123/?igsh=abc123。超實用"
        assertEquals(
            "https://www.instagram.com/reel/C8xYz123/?igsh=abc123",
            UrlNormalizer.extractFirstUrl(shared)
        )
    }

    @Test
    fun canonicalizesAndStripsTrackingParams() {
        val raw = "http://m.facebook.com/story.php?story_fbid=12345&id=67890&fbclid=IwAR123&utm_source=fb&mibextid=xyz"
        assertEquals(
            "https://www.facebook.com/story.php?story_fbid=12345&id=67890",
            UrlNormalizer.canonicalizeUrl(raw)
        )
    }

    @Test
    fun unwrapsFacebookLinkShim() {
        val raw = "https://l.facebook.com/l.php?u=https%3A%2F%2Fwww.instagram.com%2Fp%2FABC123%2F%3Figsh%3D999&h=AT0xyz"
        assertEquals(
            "https://www.instagram.com/p/ABC123",
            UrlNormalizer.canonicalizeUrl(raw)
        )
    }

    @Test
    fun threadsNetAndThreadsComHaveIdenticalDedupeKey() {
        val netUrl = "https://www.threads.net/@coach_chen/post/D12345/?xmt=AQGz"
        val comUrl = "https://threads.com/@coach_chen/post/D12345"
        assertEquals(
            UrlNormalizer.dedupeKey(netUrl),
            UrlNormalizer.dedupeKey(comUrl)
        )
    }

    @Test
    fun detectsAllThreePlatforms() {
        assertEquals(Platform.FACEBOOK, UrlNormalizer.detectPlatform("https://fb.watch/abc123/"))
        assertEquals(Platform.FACEBOOK, UrlNormalizer.detectPlatform("https://www.facebook.com/share/p/123/"))
        assertEquals(Platform.INSTAGRAM, UrlNormalizer.detectPlatform("https://www.instagram.com/p/XYZ/"))
        assertEquals(Platform.INSTAGRAM, UrlNormalizer.detectPlatform("https://instagr.am/p/XYZ/"))
        assertEquals(Platform.THREADS, UrlNormalizer.detectPlatform("https://www.threads.net/@user/post/123"))
        assertEquals(Platform.THREADS, UrlNormalizer.detectPlatform("https://www.threads.com/@user/post/123"))
        assertNull(UrlNormalizer.detectPlatform("https://example.com/article"))
    }

    @Test
    fun identifiesShortAndShareLinks() {
        assertTrue(UrlNormalizer.isShortOrShareLink("https://fb.watch/xyz/"))
        assertTrue(UrlNormalizer.isShortOrShareLink("https://www.facebook.com/share/p/1A2B3C/"))
        assertTrue(UrlNormalizer.isShortOrShareLink("https://instagr.am/p/abc/"))
        assertFalse(UrlNormalizer.isShortOrShareLink("https://www.instagram.com/p/C8xYz123/"))
    }

    @Test
    fun extractsUsernameFromSocialUrls() {
        assertEquals(
            "badminton_pro",
            UrlNormalizer.extractUsernameFromUrl("https://www.threads.net/@badminton_pro/post/C999", Platform.THREADS)
        )
        assertEquals(
            "fukuoka_eats",
            UrlNormalizer.extractUsernameFromUrl("https://www.instagram.com/fukuoka_eats/reel/C888/", Platform.INSTAGRAM)
        )
        assertEquals(
            "",
            UrlNormalizer.extractUsernameFromUrl("https://www.instagram.com/reel/C888/", Platform.INSTAGRAM)
        )
    }
}
