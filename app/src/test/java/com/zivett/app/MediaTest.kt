package com.zivett.app

import com.zivett.app.core.media.MediaAttachment
import com.zivett.app.core.media.MediaItem
import com.zivett.app.core.media.MediaLayout
import com.zivett.app.core.media.PreparedMedia
import com.zivett.app.core.models.Conversation
import com.zivett.app.core.models.ConversationResponse
import com.zivett.app.core.models.JobArea
import com.zivett.app.core.models.JobPhoto
import com.zivett.app.core.models.Message
import com.zivett.app.core.models.MessageResponse
import com.zivett.app.core.models.MessageSend
import com.zivett.app.core.network.ApiError
import com.zivett.app.core.network.JsonCoding
import com.zivett.app.core.network.MultipartForm
import com.zivett.app.core.network.PreviewApiClient
import com.zivett.app.core.network.ValidationErrors
import com.zivett.app.features.customer.book.ServerBookingDraft
import com.zivett.app.features.customer.messages.ConversationModel
import com.zivett.app.features.shared.ThreadMedia
import com.zivett.app.features.shared.ThreadMediaModel
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

/// Photos and videos (docs/mobile-api.md "Photos and videos: threads and
/// job photos", 2026-12-08): the one media shape, the upload fields, the
/// composer's rules and the job page's "From messages" list.
class MediaTest {
    private fun video(seconds: Int = 42): PreparedMedia.Video =
        PreparedMedia.Video(File.createTempFile("clip", ".mp4").apply { writeBytes(ByteArray(10)) }, byteArrayOf(1, 2), seconds)

    @Test fun durationsReadLikeTheWeb() {
        assertEquals("0:42", MediaLayout.duration(42))
        assertEquals("3:05", MediaLayout.duration(185))
        assertEquals("1:02:10", MediaLayout.duration(3730))
        assertNull(MediaLayout.duration(null))
    }

    @Test fun aLoneBubbleItemKeepsItsShapeWithinBounds() {
        assertEquals(4f / 3f, MediaLayout.aspect(null, null), 0.001f)
        assertEquals(16f / 9f, MediaLayout.aspect(4000, 1000), 0.001f)
        assertEquals(3f / 4f, MediaLayout.aspect(1000, 4000), 0.001f)
        assertEquals(1f, MediaLayout.aspect(500, 500), 0.001f)
    }

    @Test fun exportsCapTheLongSideAndNeverUpscale() {
        assertEquals(1280 to 720, MediaLayout.exportSize(1920, 1080))
        assertEquals(720 to 1280, MediaLayout.exportSize(2160, 3840))
        assertNull(MediaLayout.exportSize(1280, 720))
        assertNull(MediaLayout.exportSize(640, 480))
    }

    @Test fun uploadsKeyPostersAndDurationsByPosition() {
        val form = MultipartForm()
        PreparedMedia.append(form, "attachments", listOf(PreparedMedia.Photo(byteArrayOf(9)), video(42)))
        assertEquals(listOf("attachments[0]", "attachments[1]", "posters[1]", "durations[1]"), form.fieldNames)
        assertTrue(form.streams)
        val body = form.body().decodeToString()
        assertTrue(body.contains("name=\"durations[1]\"\r\n\r\n42\r\n"))
        assertTrue(body.contains("filename=\"video-1.mp4\"\r\nContent-Type: video/mp4"))
        assertEquals(form.body().size.toLong(), form.contentLength())
    }

    @Test fun wordsAloneStayJsonAndFilesGoMultipart() {
        val plain = MessageSend.request("api/customer/jobs/5/conversation/messages", "Hi", emptyList())
        assertEquals("{\"body\":\"Hi\"}", plain.body?.decodeToString())
        assertNull(plain.form)

        val media = MessageSend.request("api/customer/jobs/5/conversation/messages", "", listOf(video()))
        assertNotNull(media.form)
        assertFalse("body" in media.form!!.fieldNames)
        assertTrue(media.contentType.startsWith("multipart/form-data"))
    }

    @Test fun mediaDecodesEverywhereAndOldRowsReadAsPhotos() {
        val response = JsonCoding.json.decodeFromString<MessageResponse>(
            """{"message":{"id":3,"sender_id":2,"sender":"Mike R.","body":"","mine":false,"attachments":[""" +
                """{"id":11,"media":"video","url":"https://x/v.mp4","thumb_url":null,"mime":"video/mp4","width":null,"height":null,"duration_seconds":42,"size_bytes":1200}]}}""",
        )
        val attachment = response.message.attachments.single()
        assertTrue(attachment.isVideo)
        assertNull(attachment.thumbUrl)
        assertEquals(42, attachment.durationSeconds)

        val old = JsonCoding.json.decodeFromString<JobPhoto>("""{"id":1,"kind":"issue","url":"https://x/a.jpg","thumb_url":"https://x/a-thumb.jpg"}""")
        assertFalse(old.isVideo)
        assertEquals("https://x/a-thumb.jpg", old.mediaItem().tileImage)

        val clip = JsonCoding.json.decodeFromString<JobPhoto>("""{"id":2,"kind":"after","url":"https://x/b.mp4","media":"video","thumb_url":null,"duration_seconds":9}""")
        assertTrue(clip.isVideo)
        // A poster-less video draws the charcoal tile, never the video URL.
        assertNull(clip.mediaItem().tileImage)

        val draft = JsonCoding.json.decodeFromString<ServerBookingDraft.Photo>("""{"id":4,"media":"video","url":"https://x/c.mp4","thumb_url":"https://x/c-poster.jpg","duration_seconds":5}""")
        assertTrue(draft.mediaItem().isVideo)
    }

    @Test fun theJumboRuleNeedsNoFiles() {
        val attachment = MediaAttachment(id = 1, url = "https://x/a.jpg")
        assertTrue(Message(id = 1, senderId = 1, sender = "A", body = "👍").isJumboEmoji)
        assertFalse(Message(id = 1, senderId = 1, sender = "A", body = "👍", attachments = listOf(attachment)).isJumboEmoji)
    }

    @Test fun theComposerSendsFilesWithoutWordsAndCapsAtSix() = runTest {
        val client = PreviewApiClient(mapOf(
            "api/customer/jobs/5/conversation/messages" to MessageResponse(Message(id = 9, senderId = 1, sender = "Ana", mine = true, attachments = listOf(MediaAttachment(id = 1, url = "u")))),
        ))
        val model = ConversationModel(5, client)
        assertFalse(model.canSend)

        val clips = List(7) { video() }
        model.attach(clips)
        assertEquals(6, model.pending.size)
        assertEquals("Send up to 6 photos or videos at a time.", model.error)
        assertFalse(clips.last().file.exists())
        assertTrue(model.canSend)

        model.send()
        assertTrue(model.pending.isEmpty())
        assertTrue(clips.first().file.exists().not())
        assertEquals(1, model.state.value?.size)
        val form = client.requests.single().form!!
        assertEquals("attachments[0]", form.fieldNames.first())
    }

    @Test fun aRefusedFileShowsTheServersSentence() = runTest {
        val client = PreviewApiClient()
        client.errors["api/customer/jobs/5/conversation/messages"] = ApiError.Validation(
            ValidationErrors("Invalid.", mapOf("attachments.0" to listOf("Each photo or video can be up to 50 MB."))),
        )
        val model = ConversationModel(5, client)
        model.attach(listOf(video()))
        model.send()
        assertEquals("Each photo or video can be up to 50 MB.", model.error)
        assertEquals(1, model.pending.size)
    }

    @Test fun fromMessagesListsNewestFirstWithWhoSharedIt() {
        val at = Instant.parse("2026-12-08T20:05:00Z")
        val messages = listOf(
            Message(id = 1, senderId = 2, sender = "Mike R.", createdAt = at, attachments = listOf(MediaAttachment(id = 10, url = "a"), MediaAttachment(id = 11, url = "b", media = MediaItem.VIDEO))),
            Message(id = 2, senderId = 1, sender = "Ana", body = "Here", mine = true, createdAt = at, attachments = listOf(MediaAttachment(id = 12, url = "c"))),
            Message(id = 3, senderId = 2, sender = "Mike R.", body = "Thanks"),
        )
        val items = ThreadMedia.items(messages)
        assertEquals(listOf("attachment-12", "attachment-10", "attachment-11"), items.map { it.key })
        assertTrue(items.first().caption!!.startsWith("Shared by you · Dec 8, "))
        assertTrue(items.last().caption!!.startsWith("Shared by Mike R. · "))
        assertEquals("2 photos and 1 video shared in this job's conversation, newest first.", ThreadMedia.summary(items))
    }

    @Test fun fromMessagesPeeksWhileTheThreadScreenReads() = runTest {
        val thread = ConversationResponse(Conversation(id = 7, messages = listOf(
            Message(id = 1, senderId = 2, sender = "Mike R.", attachments = listOf(MediaAttachment(id = 10, url = "a"))),
        )))
        for ((area, path) in listOf(
            JobArea.customer to "api/customer/jobs/5/conversation",
            JobArea.business to "api/business/requests/5/conversation",
            JobArea.companyThread to "api/company/jobs/5/conversation",
        )) {
            val client = PreviewApiClient(mapOf(path to thread))
            val media = ThreadMediaModel(5, client, area)
            media.load()
            assertEquals(1, media.items.size)
            assertEquals(listOf("peek" to "1"), client.requests.single().query)

            ConversationModel(5, client, area).load()
            assertTrue(client.requests.last().query.isEmpty())
        }
    }
}
