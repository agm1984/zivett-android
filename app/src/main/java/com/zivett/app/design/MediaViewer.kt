package com.zivett.app.design

import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil3.compose.AsyncImage
import com.zivett.app.core.media.MediaItem
import com.zivett.app.core.media.MediaLayout
import com.zivett.app.debugLocalUrl

/// A square (or `modifier`-sized) tile for one photo or video: the
/// thumbnail, or for a video its poster (charcoal when it has none) with
/// a centred white play disc and its length bottom-left on a dark pill.
@Composable
fun MediaTile(
    item: MediaItem,
    modifier: Modifier = Modifier,
    size: Dp? = 90.dp,
    radius: Dp = 8.dp,
    onClick: (() -> Unit)? = null,
    onRemove: (() -> Unit)? = null,
    removeLabel: String = "Remove",
    /// What to draw instead of `tileImage` (a picked file's bytes, or the
    /// full photo for a bubble's lone item).
    image: Any? = item.tileImage,
) {
    val colors = ZTheme.colors
    val shape = RoundedCornerShape(radius)
    Box(
        modifier = modifier
            .then(if (size != null) Modifier.size(size) else Modifier)
            .clip(shape)
            .background(if (item.isVideo && image == null) ZColors.mediaTile else colors.surfaceSunken)
            .then(if (onClick != null) Modifier.clickable(onClickLabel = if (item.isVideo) "Play video" else "Open photo", onClick = onClick) else Modifier),
    ) {
        if (image != null) AsyncImage(model = image, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        if (item.isVideo) {
            PlayDisc(Modifier.align(Alignment.Center), small = (size ?: 90.dp) < 72.dp)
            MediaLayout.duration(item.durationSeconds)?.let { length ->
                Text(
                    length, style = ZType.label, color = Color.White,
                    modifier = Modifier.align(Alignment.BottomStart).padding(5.dp)
                        .clip(RoundedCornerShape(6.dp)).background(ZColors.mediaPill).padding(horizontal = 5.dp, vertical = 1.dp),
                )
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove, modifier = Modifier.align(Alignment.TopEnd).size(28.dp)) {
                Icon(Icons.Filled.Cancel, contentDescription = removeLabel, tint = Color.White.copy(alpha = 0.92f))
            }
        }
    }
}

@Composable
private fun PlayDisc(modifier: Modifier = Modifier, small: Boolean = false) {
    Box(
        modifier = modifier.size(if (small) 26.dp else 40.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.92f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.PlayArrow, contentDescription = null, tint = ZColors.fixedNavyDeep, modifier = Modifier.size(if (small) 18.dp else 26.dp))
    }
}

/// THE full-screen viewer (web `RpLightbox`, iOS `MediaViewer`): a
/// near-black scrim, close top-right, "2 of 5" and the caption at the
/// foot, swipe between the items of one set. Photos pinch and
/// double-tap to zoom; a video plays with its controls, sound on, as
/// soon as its page is the one showing, and pauses when paged away.
@Composable
fun MediaViewer(items: List<MediaItem>, startIndex: Int, onDismiss: () -> Unit) {
    if (items.isEmpty()) return
    val pager = rememberPagerState(initialPage = startIndex.coerceIn(0, items.size - 1)) { items.size }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(ZColors.mediaScrim)) {
            HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { items[it].key }) { page ->
                val item = items[page]
                if (item.isVideo) VideoPage(item, playing = pager.settledPage == page)
                else ZoomableImage(item.url)
            }
            IconButton(onClick = onDismiss, modifier = Modifier.align(Alignment.TopEnd).statusBarsPadding().padding(ZSpacing.sm)) {
                Icon(Icons.Filled.Close, contentDescription = "Close", tint = Color.White)
            }
            val caption = items[pager.currentPage].caption
            if (items.size > 1 || caption != null) {
                Column(
                    modifier = Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().padding(ZSpacing.md),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (items.size > 1) Text("${pager.currentPage + 1} of ${items.size}", style = ZType.label, color = Color.White)
                    caption?.let { Text(it, style = ZType.caption, color = Color.White.copy(alpha = 0.8f), textAlign = TextAlign.Center) }
                }
            }
        }
    }
}

/// Pinch and double-tap zoom. Single-finger drags at 1× are left for the
/// pager (so swiping still pages); once zoomed, drags pan the photo.
@Composable
private fun ZoomableImage(url: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    var bounds by remember { mutableStateOf(IntSize.Zero) }

    fun clamp(value: Offset, at: Float): Offset {
        val maxX = bounds.width * (at - 1f) / 2f
        val maxY = bounds.height * (at - 1f) / 2f
        return Offset(value.x.coerceIn(-maxX, maxX), value.y.coerceIn(-maxY, maxY))
    }

    AsyncImage(
        model = url, contentDescription = null, contentScale = ContentScale.Fit,
        modifier = Modifier.fillMaxSize()
            .onSizeChanged { bounds = it }
            .pointerInput(Unit) {
                detectTapGestures(onDoubleTap = { tap ->
                    if (scale > 1f) { scale = 1f; offset = Offset.Zero } else {
                        val target = 2.5f
                        val center = Offset(bounds.width / 2f, bounds.height / 2f)
                        scale = target
                        offset = clamp((center - tap) * (target - 1f), target)
                    }
                })
            }
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false)
                    do {
                        val event = awaitPointerEvent()
                        if (event.changes.size > 1 || scale > 1f) {
                            scale = (scale * event.calculateZoom()).coerceIn(1f, 5f)
                            offset = if (scale > 1f) clamp(offset + event.calculatePan(), scale) else Offset.Zero
                            event.changes.forEach { if (it.positionChanged()) it.consume() }
                        }
                    } while (event.changes.any { it.pressed })
                }
            }
            .graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y },
    )
}

@OptIn(UnstableApi::class)
@Composable
private fun VideoPage(item: MediaItem, playing: Boolean) {
    val context = LocalContext.current
    if (!playing) {
        // Off-screen pages hold no player: just the poster and the disc.
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            item.thumbUrl?.let { AsyncImage(model = it, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
            PlayDisc()
        }
        return
    }
    val player = remember(item.key) {
        ExoPlayer.Builder(context).build().apply {
            setMediaItem(androidx.media3.common.MediaItem.fromUri(debugLocalUrl(context, item.url)))
            playWhenReady = true
            prepare()
        }
    }
    DisposableEffect(player) { onDispose { player.release() } }
    AndroidView(
        factory = { viewContext ->
            PlayerView(viewContext).apply {
                this.player = player
                useController = true
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
            }
        },
        update = { it.player = player },
        onRelease = { it.player = null },
        modifier = Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(bottom = 36.dp),
    )
}
