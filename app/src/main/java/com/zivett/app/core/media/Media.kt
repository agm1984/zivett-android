package com.zivett.app.core.media

import com.zivett.app.core.network.MultipartForm
import kotlinx.serialization.Serializable
import java.io.File
import kotlin.math.roundToInt

/// One photo or video in a thread (`MessageAttachments::payload`). The
/// URLs are EXPIRING links (6 h): never keep one past the thread's next
/// fetch. `thumb_url` is the photo's thumbnail or the video's poster,
/// null for a video sent without one.
@Serializable
data class MediaAttachment(
    val id: Int,
    val media: String = MediaItem.IMAGE,
    val url: String,
    val thumbUrl: String? = null,
    val mime: String? = null,
    val width: Int? = null,
    val height: Int? = null,
    val durationSeconds: Int? = null,
    val sizeBytes: Long? = null,
) {
    val isVideo: Boolean get() = media == MediaItem.VIDEO
}

/// What the tiles and the viewer draw: one shape for job photos, draft
/// photos and thread attachments (docs/mobile-api.md "Photos and videos").
data class MediaItem(
    val key: String,
    val url: String,
    val thumbUrl: String? = null,
    val isVideo: Boolean = false,
    val durationSeconds: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    /// The viewer's line under "2 of 5" ("Shared by Mike R. · Dec 8").
    val caption: String? = null,
) {
    /// What a square tile shows: a photo's thumbnail, a video's poster,
    /// or nothing (a poster-less video draws the charcoal tile).
    val tileImage: String? get() = if (isVideo) thumbUrl else thumbUrl ?: url

    companion object {
        const val IMAGE = "image"
        const val VIDEO = "video"
    }
}

fun MediaAttachment.mediaItem(caption: String? = null) =
    MediaItem("attachment-$id", url, thumbUrl, isVideo, durationSeconds, width, height, caption)

/// Pure layout + wording rules, shared by every surface (and tested).
object MediaLayout {
    /// "0:42", "3:05", "1:02:10" (web `formatDuration`).
    fun duration(seconds: Int?): String? {
        if (seconds == null || seconds < 0) return null
        val h = seconds / 3600
        val m = (seconds % 3600) / 60
        val s = (seconds % 60).toString().padStart(2, '0')
        return if (h > 0) "$h:${m.toString().padStart(2, '0')}:$s" else "$m:$s"
    }

    /// A lone item in a bubble keeps its shape, clamped 3:4 to 16:9;
    /// an unknown shape is 4:3. Width over height.
    fun aspect(width: Int?, height: Int?): Float {
        if (width == null || height == null || width <= 0 || height <= 0) return 4f / 3f
        return (width.toFloat() / height).coerceIn(3f / 4f, 16f / 9f)
    }

    /// The bubble's single item is up to 240 wide; a tall one is capped
    /// by height so it never fills the screen.
    const val SINGLE_MAX_WIDTH = 240
    const val GRID_TILE = 120

    /// Output size for a video export: long side at most `maxLong`, never
    /// upscaled, even numbers (H.264 encoders want them). Null = keep.
    fun exportSize(width: Int, height: Int, maxLong: Int = 1280): Pair<Int, Int>? {
        val long = maxOf(width, height)
        if (width <= 0 || height <= 0 || long <= maxLong) return null
        val scale = maxLong.toFloat() / long
        fun even(v: Float) = ((v / 2f).roundToInt() * 2).coerceAtLeast(2)
        return even(width * scale) to even(height * scale)
    }
}

/// A picked file, ready to upload: a bounded JPEG, or an exported MP4 on
/// disk with its poster still and length.
sealed interface PreparedMedia {
    class Photo(val jpeg: ByteArray) : PreparedMedia
    class Video(val file: File, val poster: ByteArray?, val durationSeconds: Int?) : PreparedMedia

    val isVideo: Boolean get() = this is Video

    companion object {
        /// The server's per-file cap (`config('ratedpro.photos.max_kb')`).
        const val MAX_BYTES: Long = 50L * 1024 * 1024
        const val MAX_VIDEO_SECONDS = 180
        const val TOO_LONG = "Videos can be up to 3 minutes."
        const val TOO_LARGE = "That video is too large to send."

        /// Files in `field[i]` plus each video's `posters[i]` and
        /// `durations[i]`, keyed by the file's position (web `appendMedia`).
        fun append(form: MultipartForm, field: String, items: List<PreparedMedia>) {
            items.forEachIndexed { i, item ->
                when (item) {
                    is Photo -> form.addFile("$field[$i]", "photo-$i.jpg", "image/jpeg", item.jpeg)
                    is Video -> {
                        form.addFile("$field[$i]", "video-$i.mp4", "video/mp4", item.file)
                        item.poster?.let { form.addFile("posters[$i]", "poster-$i.jpg", "image/jpeg", it) }
                        item.durationSeconds?.let { form.addField("durations[$i]", it.toString()) }
                    }
                }
            }
        }
    }
}
