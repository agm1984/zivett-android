package com.zivett.app.features.shared

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.zivett.app.core.media.MediaItem
import com.zivett.app.core.media.mediaItem
import com.zivett.app.core.models.JobArea
import com.zivett.app.core.models.Message
import com.zivett.app.core.network.ApiClient
import com.zivett.app.design.ZCaption
import com.zivett.app.design.ZCard
import com.zivett.app.design.ZHeadline
import com.zivett.app.design.ZTextTone
import com.zivett.app.features.company.Dates
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/// The job page's "From messages" section (web `ThreadMediaCard.vue`):
/// every photo and video in the job's thread, newest first, each
/// captioned "Shared by {sender} · {date}" for the viewer.
object ThreadMedia {
    fun caption(message: Message): String {
        val who = if (message.mine) "you" else message.sender.ifBlank { "someone" }
        val stamp = message.createdAt?.let { " · ${Dates.monthDay(it)}, ${Dates.time(it)}" }.orEmpty()
        return "Shared by $who$stamp"
    }

    fun items(messages: List<Message>): List<MediaItem> =
        messages.asReversed().flatMap { message -> message.attachments.map { it.mediaItem(caption(message)) } }

    /// "2 photos and a video shared in this job's conversation, newest first."
    fun summary(items: List<MediaItem>, noun: String = "job"): String {
        val videos = items.count { it.isVideo }
        val photos = items.size - videos
        val parts = listOfNotNull(
            photos.takeIf { it > 0 }?.let { "$it ${if (it == 1) "photo" else "photos"}" },
            videos.takeIf { it > 0 }?.let { "$it ${if (it == 1) "video" else "videos"}" },
        )
        return "${parts.joinToString(" and ")} shared in this $noun's conversation, newest first."
    }
}

/// Reads the job's thread for its media with `?peek=1`, so opening the
/// job page never marks the other side's messages read (only the thread
/// screen does). No thread yet, or no access: nothing to show.
class ThreadMediaModel(private val jobId: Int, private val client: ApiClient, private val area: JobArea) {
    var items by mutableStateOf<List<MediaItem>>(emptyList())
        private set

    suspend fun load() {
        items = try {
            ThreadMedia.items(client.send(area.peekConversation(jobId)).conversation.messages)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            items
        }
    }
}

/// Hidden while empty. `enabled` = the thread exists (a pro is assigned).
/// Thread links expire after 6 hours, so it re-reads on every resume.
@Composable
fun FromMessagesSection(jobId: Int, client: ApiClient, area: JobArea, enabled: Boolean, refreshKey: Any? = null) {
    if (!enabled) return
    val model = remember(jobId, area) { ThreadMediaModel(jobId, client, area) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(model, refreshKey) { model.load() }
    var resumed by remember { mutableStateOf(false) }
    LifecycleResumeEffect(model) {
        if (resumed) scope.launch { model.load() }
        resumed = true
        onPauseOrDispose { }
    }
    val items = model.items
    if (items.isEmpty()) return
    ZCard {
        ZHeadline("From messages")
        ZCaption(ThreadMedia.summary(items, area.noun), tone = ZTextTone.SOFT)
        MediaGrid(items)
    }
}
