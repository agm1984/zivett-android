package com.zivett.app.features.shared

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.zivett.app.core.media.MediaImport
import com.zivett.app.core.media.PreparedMedia
import com.zivett.app.core.models.JobPhoto
import com.zivett.app.core.models.JobRecordMedia
import com.zivett.app.core.models.RequestMedia
import com.zivett.app.features.tools.ToolsFormat
import com.zivett.app.design.ZBodyStrong
import com.zivett.app.design.ZButton
import com.zivett.app.design.ZButtonStyle
import com.zivett.app.design.ZCaption
import com.zivett.app.design.ZCard
import com.zivett.app.design.ZHeadline
import com.zivett.app.design.ZTextTone

/// Uploads picked files to an own job's record one at a time (the server
/// takes ONE `photo` per request) and always deletes the exported videos
/// after. `send` returns false once a file failed (its model toasts why),
/// which stops the rest. Shared by the office and the crew models.
object RecordMediaUpload {
    suspend fun run(items: List<PreparedMedia>, notice: String?, toast: (String) -> Unit, send: suspend (PreparedMedia) -> Boolean) {
        try {
            if (items.isEmpty()) {
                notice?.let(toast)
                return
            }
            for (item in items) if (!send(item)) return
            toast(notice ?: JobRecordMedia.added(items))
        } finally {
            MediaImport.discard(items)
        }
    }
}

/// An own job's photos and videos (web `JobRecordCard.vue`): Before and
/// After, each with "Add photos or videos" (library, or on phones Take
/// photo / Record video) while the job isn't cancelled, then any others.
/// `uploading` is the kind being uploaded, if any.
@Composable
fun RecordMediaCard(
    photos: List<JobPhoto>,
    open: Boolean,
    uploading: String?,
    onAdd: suspend (kind: String, result: MediaImport.Result) -> Unit,
    onDelete: ((JobPhoto) -> Unit)?,
) {
    var kind by remember { mutableStateOf(JobRecordMedia.BEFORE) }
    var menuFor by remember { mutableStateOf<String?>(null) }
    val picker = rememberMediaPicker(maxItems = 8) { result -> onAdd(kind, result) }

    ZCard {
        ZHeadline("Photos and videos")
        ZCaption("Taken before, during and after the work. They stay with the job, so you can show what was done if anyone asks later.", tone = ZTextTone.SOFT)
        val groups = listOf(
            Triple(JobRecordMedia.BEFORE, "Before", "How you found it, before starting."),
            Triple(JobRecordMedia.AFTER, "After", "The finished work."),
        )
        for ((key, label, hint) in groups) {
            val group = photos.filter { it.kind == key }
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                ZBodyStrong(label, Modifier.weight(1f))
                if (open) Box {
                    ZButton(
                        "Add photos or videos", style = ZButtonStyle.OUTLINE, compact = true, fullWidth = false,
                        loading = uploading == key || (picker.preparing && kind == key), enabled = uploading == null && !picker.preparing,
                    ) { kind = key; menuFor = key }
                    MediaSourceMenu(expanded = menuFor == key, onDismiss = { menuFor = null }, picker = picker)
                }
            }
            if (group.isEmpty()) ZCaption(hint)
            else PhotoGrid(group, onDelete = onDelete, thumbSize = 80.dp)
            if (picker.preparing && kind == key) ZCaption("Getting your video ready…")
            else if (uploading == key) ZCaption("Uploading…")
        }
        val others = photos.filter { it.kind != JobRecordMedia.BEFORE && it.kind != JobRecordMedia.AFTER }
        if (others.isNotEmpty()) {
            Spacer(Modifier.padding(top = 4.dp))
            ZBodyStrong("Other photos and videos")
            PhotoGrid(others, onDelete = onDelete, thumbSize = 80.dp)
        }
    }
}

/// "2 photos and 1 video the customer sent with their request, the latest
/// on Dec 8, 2026." (web `RequestMediaCard.vue`). Items come newest first.
object RequestMediaLogic {
    fun summary(items: List<RequestMedia>): String {
        val videos = items.count { it.isVideo }
        val latest = items.firstOrNull()?.requestedAt?.let { ", the latest on ${ToolsFormat.day(it)}" }.orEmpty()
        return "${JobRecordMedia.count(items.size - videos, videos)} the customer sent with their request$latest."
    }
}

/// An own job's "From their request": hidden while empty, read-only.
@Composable
fun FromTheirRequestCard(items: List<RequestMedia>) {
    if (items.isEmpty()) return
    ZCard {
        ZHeadline("From their request")
        ZCaption(RequestMediaLogic.summary(items), tone = ZTextTone.SOFT)
        MediaGrid(items.map { it.mediaItem() }, thumbSize = 80.dp)
    }
}
