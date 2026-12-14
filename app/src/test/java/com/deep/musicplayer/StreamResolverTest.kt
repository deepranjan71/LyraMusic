package com.deep.musicplayer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StreamResolverTest {
    @Test
    fun mediaHeadersMatchAndroidVrUrlIdentity() {
        val headers = StreamResolver.mediaHeadersForUrl(
            "https://rr.googlevideo.com/videoplayback?c=ANDROID_VR&cver=1.65.10"
        )

        assertEquals(
            "com.google.android.apps.youtube.vr.oculus/1.65.10 " +
                "(Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip",
            headers["User-Agent"]
        )
        assertEquals(1, headers.size)
    }

    @Test
    fun webRemixMediaHeadersIncludeOriginAndReferer() {
        val headers = StreamResolver.mediaHeadersForUrl(
            "https://rr.googlevideo.com/videoplayback?c=WEB_REMIX&cver=1.20260707.12.00"
        )

        assertTrue(headers["User-Agent"]?.contains("Chrome/128.0.0.0") == true)
        assertEquals("https://music.youtube.com", headers["Origin"])
        assertEquals("https://music.youtube.com/", headers["Referer"])
    }

    @Test
    fun urlsWithoutClientIdentityUseThePlaybackUserAgent() {
        val headers = StreamResolver.mediaHeadersForUrl("https://example.com/audio?expire=123")

        assertTrue(headers["User-Agent"]?.contains("Chrome/128.0.0.0") == true)
    }
}
