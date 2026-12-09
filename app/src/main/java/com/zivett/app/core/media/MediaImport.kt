package com.zivett.app.core.media

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.effect.Presentation
import androidx.media3.transformer.Composition
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.InAppMp4Muxer
import androidx.media3.transformer.Transformer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException
import kotlin.math.roundToInt

/// Picker / camera → upload items (the iOS `MediaImport` twin). Photos
/// take the existing bounded-JPEG path; videos are exported to H.264 MP4
/// (long side ≤ 1280, every metadata entry dropped, location included)
/// with a poster still from ~0.1 s in and the length in whole seconds,
/// because the server has no transcoder. A clip over 3 minutes, or still
/// over 50 MB after export, is refused with the contract's sentences.
object MediaImport {
    class Result(val items: List<PreparedMedia>, val notice: String?)

    private class Refused(message: String) : Exception(message)

    fun isVideo(context: Context, uri: Uri): Boolean =
        context.contentResolver.getType(uri)?.startsWith("video/") == true ||
            uri.lastPathSegment?.substringAfterLast('.', "")?.lowercase() in setOf("mp4", "mov", "m4v", "webm", "3gp")

    suspend fun prepare(context: Context, uris: List<Uri>, maxPhotoDimension: Int = 1600): Result {
        val items = mutableListOf<PreparedMedia>()
        var notice: String? = null
        for (uri in uris) {
            try {
                if (isVideo(context, uri)) {
                    items += exportVideo(context, uri)
                } else {
                    withContext(Dispatchers.IO) { runCatching { PhotoImport.encode(context, uri, maxPhotoDimension) }.getOrNull() }
                        ?.let { items += PreparedMedia.Photo(it) }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Refused) {
                notice = e.message
            } catch (_: Exception) {
                notice = "Could not read that video. Try another one."
            }
        }
        return Result(items, notice)
    }

    @OptIn(UnstableApi::class)
    private suspend fun exportVideo(context: Context, uri: Uri): PreparedMedia.Video {
        val (durationMs, width, height) = withContext(Dispatchers.IO) {
            MediaMetadataRetriever().useRetriever { retriever ->
                retriever.setDataSource(context, uri)
                Triple(
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull(),
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0,
                    retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0,
                )
            }
        }
        val seconds = durationMs?.let { (it / 1000.0).roundToInt() }
        if (seconds != null && seconds > PreparedMedia.MAX_VIDEO_SECONDS) throw Refused(PreparedMedia.TOO_LONG)

        val folder = File(context.cacheDir, "media").apply { mkdirs() }
        val out = File(folder, "video-${UUID.randomUUID()}.mp4")

        // Scale by the SHORT side: orientation-agnostic, so a rotated
        // portrait clip lands at 720×1280 without guessing its rotation.
        val effects = MediaLayout.exportSize(width, height)?.let { (w, h) ->
            Effects(emptyList(), listOf(Presentation.createForShortSide(minOf(w, h))))
        } ?: Effects.EMPTY
        val edited = EditedMediaItem.Builder(androidx.media3.common.MediaItem.fromUri(uri)).setEffects(effects).build()

        // Transformer runs on a Looper thread: the main one.
        withContext(Dispatchers.Main) {
            suspendCancellableCoroutine { continuation ->
                val transformer = Transformer.Builder(context)
                    .setVideoMimeType(MimeTypes.VIDEO_H264)
                    .setAudioMimeType(MimeTypes.AUDIO_AAC)
                    // Location, capture time, device tags: none of it leaves the phone.
                    .setMuxerFactory(InAppMp4Muxer.Factory { entries -> entries.clear() }.setAttemptStreamableOutputEnabled(true))
                    .addListener(object : Transformer.Listener {
                        override fun onCompleted(composition: Composition, exportResult: ExportResult) {
                            if (continuation.isActive) continuation.resume(Unit)
                        }

                        override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                            if (continuation.isActive) continuation.resumeWithException(exportException)
                        }
                    })
                    .build()
                continuation.invokeOnCancellation {
                    transformer.cancel()
                    out.delete()
                }
                transformer.start(edited, out.path)
            }
        }

        if (out.length() > PreparedMedia.MAX_BYTES) {
            out.delete()
            throw Refused(PreparedMedia.TOO_LARGE)
        }

        val poster = withContext(Dispatchers.IO) { runCatching { posterFrame(out) }.getOrNull() }
        return PreparedMedia.Video(out, poster, seconds)
    }

    /// A JPEG still from ~0.1 s in (the first frame when that fails).
    private fun posterFrame(file: File): ByteArray? = MediaMetadataRetriever().useRetriever { retriever ->
        retriever.setDataSource(file.path)
        val frame = retriever.getFrameAtTime(100_000, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: retriever.frameAtTime ?: return@useRetriever null
        val out = ByteArrayOutputStream()
        frame.compress(Bitmap.CompressFormat.JPEG, 85, out)
        frame.recycle()
        out.toByteArray()
    }

    /// Camera captures land here (the FileProvider's `shared/` folder).
    fun captureFile(context: Context, extension: String): File =
        File(File(context.cacheDir, "shared").apply { mkdirs() }, "capture-${UUID.randomUUID()}.$extension")

    /// Exported videos are temporary: delete them once sent (or dropped).
    fun discard(items: List<PreparedMedia>) {
        items.forEach { if (it is PreparedMedia.Video) it.file.delete() }
    }

    private inline fun <T> MediaMetadataRetriever.useRetriever(block: (MediaMetadataRetriever) -> T): T =
        try { block(this) } finally { runCatching { release() } }
}
