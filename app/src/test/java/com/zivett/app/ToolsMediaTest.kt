package com.zivett.app

import com.zivett.app.core.models.ProCustomer
import com.zivett.app.core.models.ProRequest
import com.zivett.app.core.network.JsonCoding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/// Business tools media (docs/mobile-api.md "Business tools: request
/// media and own-job videos", 2026-12-08).
class ToolsMediaTest {
    @Test fun requestRowsCarryTheirPhotosAndVideos() {
        val request = JsonCoding.json.decodeFromString<ProRequest>(
            """{"id":4,"name":"Sam","media":[
                {"id":1,"media":"image","url":"https://x/1.jpg","thumb_url":"https://x/1t.jpg","mime":"image/jpeg","width":1600,"height":1200,"duration_seconds":null,"size_bytes":2048},
                {"id":2,"media":"video","url":"https://x/2.mp4","thumb_url":null,"mime":"video/mp4","duration_seconds":42}
            ]}""",
        )
        assertEquals(2, request.media.size)
        assertFalse(request.media[0].isVideo)
        assertTrue(request.media[1].isVideo)
        assertNull(request.media[1].thumbUrl)
        assertEquals(42, request.media[1].durationSeconds)

        val older = JsonCoding.json.decodeFromString<ProRequest>("""{"id":5,"name":"Ann"}""")
        assertTrue(older.media.isEmpty())
    }

    @Test fun customerHistoryRequestsCarryMedia() {
        val item = JsonCoding.json.decodeFromString<ProCustomer.RequestItem>(
            """{"id":3,"message":"Leak","media":[{"id":9,"url":"https://x/9.jpg"}]}""",
        )
        assertEquals(1, item.media.size)
        // A row from before media types reads as a photo.
        assertFalse(item.media[0].isVideo)
        assertTrue(JsonCoding.json.decodeFromString<ProCustomer.RequestItem>("""{"id":3}""").media.isEmpty())
    }
}
