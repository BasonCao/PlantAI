package com.basoncao.plantai.ui.components

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import coil.request.ImageRequest

/** One photo shown in the in-app viewer, with its licence attribution. */
data class ViewerPhoto(
    val imageUrl: String,
    val attribution: String,
    val sourceLabel: String,
    val sourceUrl: String?
)

/**
 * Image request for remote species photos. Wikimedia (upload.wikimedia.org)
 * rejects generic HTTP clients without a descriptive User-Agent, which left
 * the Commons hero blank while iNaturalist photos loaded fine, so every
 * remote species photo goes through this request builder.
 */
fun plantImageRequest(context: Context, url: String): ImageRequest =
    ImageRequest.Builder(context)
        .data(url)
        .setHeader(
            "User-Agent",
            "PlantAI/1.0 (https://github.com/BasonCao/PlantAI) Android"
        )
        .crossfade(true)
        .build()

/**
 * Full-screen in-app photo viewer: swipe between photos, pinch or
 * double-tap to zoom, attribution + licence always visible, optional
 * button to the original observation/file page. Back closes the viewer
 * first, never the detail screen behind it.
 */
@Composable
fun PhotoViewerDialog(
    photos: List<ViewerPhoto>,
    initialIndex: Int,
    onDismiss: () -> Unit
) {
    if (photos.isEmpty()) return
    val context = LocalContext.current
    val pagerState = rememberPagerState(
        initialPage = initialIndex.coerceIn(0, photos.lastIndex),
        pageCount = { photos.size }
    )
    // Scale of the settled/current page only. Adjacent pages composed by
    // the pager must not disable paging, so ZoomablePhoto reports its
    // scale only while it is the current page (see below).
    var currentPageScale by remember { mutableFloatStateOf(1f) }
    LaunchedEffect(pagerState.currentPage) {
        // A newly shown photo always starts unzoomed; the page itself
        // also resets when it stops being current.
        currentPageScale = 1f
    }
    BackHandler { onDismiss() }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            Modifier.fillMaxSize().background(Color.Black)
        ) {
            HorizontalPager(
                state = pagerState,
                modifier = Modifier.fillMaxSize(),
                // At 1x the pager owns one-finger horizontal swipes and
                // follows the finger. Once the current photo is zoomed,
                // paging is locked so one-finger drags pan the photo.
                userScrollEnabled = currentPageScale <= 1f,
                key = { page -> "$page-${photos[page].imageUrl}" }
            ) { page ->
                ZoomablePhoto(
                    photo = photos[page],
                    isCurrentPage = page == pagerState.currentPage,
                    onScaleChanged = { reportedScale ->
                        if (page == pagerState.currentPage) {
                            currentPageScale = reportedScale
                        }
                    },
                    modifier = Modifier.fillMaxSize()
                )
            }
            Row(
                Modifier.fillMaxWidth().align(Alignment.TopCenter)
                    .padding(16.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "${pagerState.currentPage + 1} / ${photos.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
                Surface(shape = CircleShape, color = Color.White.copy(alpha = 0.16f)) {
                    IconButton(onClick = onDismiss) {
                        Icon(
                            Icons.Outlined.Close,
                            contentDescription = "Đóng trình xem ảnh",
                            tint = Color.White
                        )
                    }
                }
            }
            val current = photos[pagerState.currentPage]
            Column(
                Modifier.fillMaxWidth().align(Alignment.BottomCenter)
                    .background(Color.Black.copy(alpha = 0.55f))
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text(
                    current.attribution,
                    color = Color.White,
                    style = MaterialTheme.typography.bodySmall
                )
                if (current.sourceUrl != null) {
                    Text(
                        "Xem nguồn gốc trên ${current.sourceLabel}",
                        color = Color(0xFF9BD8AE),
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.clickable {
                            openExternalUrl(context, current.sourceUrl)
                        }
                    )
                }
            }
        }
    }
}

// transformable's canPan arbitration parameter is still experimental
// in Compose Foundation; opt in at this composable only, the sole
// call site, rather than for the whole file/app.
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ZoomablePhoto(
    photo: ViewerPhoto,
    isCurrentPage: Boolean,
    onScaleChanged: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var scale by remember(photo.imageUrl) { mutableFloatStateOf(1f) }
    var offset by remember(photo.imageUrl) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) {
            // Leaving a photo discards its zoom, so coming back (or
            // moving on to another photo) always starts again at 1x.
            scale = 1f
            offset = Offset.Zero
        }
    }
    LaunchedEffect(scale, isCurrentPage) {
        if (isCurrentPage) onScaleChanged(scale)
    }
    val transformState = rememberTransformableState { zoomChange, panChange, _ ->
        val newScale = (scale * zoomChange).coerceIn(1f, 5f)
        scale = newScale
        offset = if (newScale > 1f) offset + panChange else Offset.Zero
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        SubcomposeAsyncImage(
            model = plantImageRequest(context, photo.imageUrl),
            contentDescription = photo.attribution,
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                )
                // canPan is the Compose-supported arbitration with a
                // scrollable parent: at 1x transformable must not start
                // (and consume) a one-finger pan, leaving the swipe to
                // HorizontalPager; pinch zoom still starts here. Above
                // 1x transformable owns one-finger drags to pan.
                .transformable(
                    state = transformState,
                    canPan = { scale > 1f }
                )
                .pointerInput(photo.imageUrl) {
                    detectTapGestures(
                        onDoubleTap = {
                            if (scale > 1f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                },
            loading = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(
                        Modifier.size(32.dp),
                        color = Color.White
                    )
                }
            },
            error = {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(
                        "Không tải được ảnh này. Kiểm tra kết nối rồi thử lại.",
                        color = Color.White,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
        )
    }
}
