package com.example.musicroom

import com.example.musicroom.core.realtime.realtimeUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.junit.Assert.assertEquals
import org.junit.Test

class RealtimeUrlTest {
    @Test
    fun socketUsesTheConfiguredOriginAndOnlyTheRootRealtimePath() {
        val base = "https://example.test:8443/api/v1/?debug=true#fragment".toHttpUrl()
        assertEquals("https://example.test:8443/realtime", realtimeUrl(base).toString())
        assertEquals("http://[::1]:3000/realtime", realtimeUrl("http://[::1]:3000/".toHttpUrl()).toString())
    }
}
