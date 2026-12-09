package com.zivett.app

import com.zivett.app.core.media.MediaImport
import com.zivett.app.core.media.PreparedMedia
import com.zivett.app.core.models.JobRecordMedia
import com.zivett.app.core.models.OwnJob
import com.zivett.app.core.models.OwnJobResponse
import com.zivett.app.core.models.ProCustomer
import com.zivett.app.core.models.ProJob
import com.zivett.app.core.models.ProJobResponse
import com.zivett.app.core.models.ProRequest
import com.zivett.app.core.network.ApiError
import com.zivett.app.core.network.JsonCoding
import com.zivett.app.core.network.PreviewApiClient
import com.zivett.app.features.company.OwnJobModel
import com.zivett.app.features.shared.RequestMediaLogic
import com.zivett.app.features.tools.ToolsFormat
import java.time.Instant
import com.zivett.app.features.tools.ProJobModel
import kotlinx.coroutines.test.runTest
import java.io.File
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

    private fun video(seconds: Int = 42): PreparedMedia.Video =
        PreparedMedia.Video(File.createTempFile("clip", ".mp4").apply { writeBytes(ByteArray(10)) }, byteArrayOf(1, 2), seconds)

    @Test fun ownJobPhotosCarryMediaAndOlderRowsReadAsPhotos() {
        val json = """{"id":7,"title":"Tank","status":"in_progress","photos":[
            {"id":1,"kind":"before","url":"https://x/1.jpg","thumb_url":"https://x/1t.jpg","mine":true},
            {"id":2,"kind":"after","media":"video","url":"https://x/2.mp4","thumb_url":null,"duration_seconds":75,"mine":false}
        ]}"""
        for (photos in listOf(JsonCoding.json.decodeFromString<ProJob>(json).photos, JsonCoding.json.decodeFromString<OwnJob>(json).photos)) {
            assertFalse(photos[0].isVideo)
            assertTrue(photos[1].isVideo)
            assertNull(photos[1].thumbUrl)
            assertEquals(75, photos[1].durationSeconds)
            // A poster-less video draws the charcoal tile, never the MP4 as an image.
            assertNull(photos[1].mediaItem().tileImage)
        }
    }

    @Test fun aVideoGoesUpWithItsPosterAndLength() {
        val photo = JobRecordMedia.form("before", PreparedMedia.Photo(byteArrayOf(9)))
        assertEquals(listOf("kind", "photo"), photo.fieldNames)

        val clip = JobRecordMedia.form("after", video(42))
        assertEquals(listOf("kind", "photo", "poster", "duration"), clip.fieldNames)
        val body = clip.body().decodeToString()
        assertTrue(body.contains("name=\"duration\"\r\n\r\n42\r\n"))
        assertTrue(body.contains("filename=\"video.mp4\"\r\nContent-Type: video/mp4"))
        assertTrue(body.contains("name=\"kind\"\r\n\r\nafter\r\n"))
    }

    @Test fun theRecordStaysOpenUntilCancelledAndToastsWhatWentOn() {
        assertTrue(JobRecordMedia.open("scheduled"))
        assertTrue(JobRecordMedia.open("in_progress"))
        assertTrue(JobRecordMedia.open("completed"))
        assertFalse(JobRecordMedia.open("cancelled"))

        assertEquals("Photo added.", JobRecordMedia.added(listOf(PreparedMedia.Photo(byteArrayOf(1)))))
        assertEquals("Video added.", JobRecordMedia.added(listOf(video())))
        assertEquals("2 photos and 1 video added.", JobRecordMedia.added(listOf(PreparedMedia.Photo(byteArrayOf(1)), PreparedMedia.Photo(byteArrayOf(2)), video())))
        assertEquals("1 photo and 2 videos", JobRecordMedia.count(1, 2))
    }

    @Test fun theOfficeUploadsOneFilePerRequestAndDropsTheExports() = runTest {
        val job = ProJob(id = 7, status = "in_progress")
        val client = PreviewApiClient(mapOf("api/company/business/jobs/7/photos" to ProJobResponse(job)))
        val model = ProJobModel(7, client)
        val clip = video()
        model.addMedia("before", MediaImport.Result(listOf(PreparedMedia.Photo(byteArrayOf(1)), clip), null))
        assertEquals(listOf("POST api/company/business/jobs/7/photos", "POST api/company/business/jobs/7/photos"), client.sent)
        assertEquals("1 photo and 1 video added.", model.toast)
        assertFalse(clip.file.exists())
        assertNull(model.busy)
    }

    @Test fun theCrewUploadsToTheirMountAndStopsAtARefusal() = runTest {
        val client = PreviewApiClient()
        client.errors["api/company/own-jobs/7/photos"] = ApiError.Server(422, "Each photo or video can be up to 50 MB.")
        val model = OwnJobModel(7, client)
        val clips = listOf(video(), video())
        model.addMedia("after", MediaImport.Result(clips, null))
        assertEquals(listOf("POST api/company/own-jobs/7/photos"), client.sent)
        assertTrue(model.toast!!.isNotBlank())
        assertTrue(clips.none { it.file.exists() })
        assertNull(model.uploading)
    }

    @Test fun aRefusedPickToastsTheNoticeAndSendsNothing() = runTest {
        val client = PreviewApiClient(mapOf("api/company/own-jobs/7/photos" to OwnJobResponse(OwnJob(id = 7))))
        val model = OwnJobModel(7, client)
        model.addMedia("before", MediaImport.Result(emptyList(), PreparedMedia.TOO_LONG))
        assertTrue(client.sent.isEmpty())
        assertEquals("Videos can be up to 3 minutes.", model.toast)
    }

    @Test fun ownJobsCarryWhatTheCustomerSentWithTheirRequest() {
        val json = """{"id":7,"request_media":[
            {"id":3,"media":"video","url":"https://x/3.mp4","thumb_url":"https://x/3.jpg","duration_seconds":12,"request_id":11,"requested_at":"2026-12-08T19:00:00.000000Z"},
            {"id":2,"media":"image","url":"https://x/2.jpg","thumb_url":"https://x/2t.jpg","request_id":11,"requested_at":"2026-12-08T19:00:00.000000Z"},
            {"id":1,"url":"https://x/1.jpg","request_id":9,"requested_at":"2026-11-30T19:00:00.000000Z"}
        ]}"""
        val office = JsonCoding.json.decodeFromString<ProJob>(json).requestMedia
        val crew = JsonCoding.json.decodeFromString<OwnJob>(json).requestMedia
        assertEquals(office, crew)
        assertEquals(3, office.size)
        assertTrue(office[0].isVideo)
        assertEquals(11, office[0].requestId)
        assertEquals(12, office[0].mediaItem().durationSeconds)
        assertFalse(office[2].isVideo)

        val latest = ToolsFormat.day(Instant.parse("2026-12-08T19:00:00Z"))
        assertEquals("2 photos and 1 video the customer sent with their request, the latest on $latest.", RequestMediaLogic.summary(office))
        assertEquals("1 photo the customer sent with their request.", RequestMediaLogic.summary(listOf(office[2].copy(requestedAt = null))))

        assertTrue(JsonCoding.json.decodeFromString<ProJob>("""{"id":7}""").requestMedia.isEmpty())
        assertTrue(JsonCoding.json.decodeFromString<OwnJob>("""{"id":7}""").requestMedia.isEmpty())
    }
}
