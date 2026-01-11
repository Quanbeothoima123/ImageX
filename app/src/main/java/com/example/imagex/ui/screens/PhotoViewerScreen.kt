package com.example.imagex.ui.screens

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.consumePositionChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import com.example.imagex.ui.viewmodel.GalleryViewModel
import kotlin.math.max

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PhotoViewerScreen(
    bucketId: Long,
    folderName: String,
    startIndex: Int,
    onBack: (lastIndex: Int) -> Unit, // ✅ CHANGED
    onEdit: (index: Int) -> Unit
) {
    val vm: GalleryViewModel = viewModel()
    val state by vm.state.collectAsState()

    LaunchedEffect(bucketId) { vm.loadImages(bucketId) }
    val images = state.images

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { max(images.size, 1) }
    )

    var didScroll by remember(bucketId, folderName) { mutableStateOf(false) }
    LaunchedEffect(images.size, startIndex) {
        if (!didScroll && images.isNotEmpty()) {
            pagerState.scrollToPage(startIndex.coerceIn(0, images.lastIndex))
            didScroll = true
        }
    }

    val counterText = remember(pagerState.currentPage, images.size) {
        if (images.isEmpty()) "" else "${pagerState.currentPage + 1}/${images.size}"
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(modifier = Modifier.fillMaxSize()) {

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp)
                    .padding(top = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { onBack(pagerState.currentPage) }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "Back", tint = MaterialTheme.colorScheme.onBackground)
                }

                Column(Modifier.weight(1f)) {
                    Text(
                        text = folderName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onBackground,
                        maxLines = 1
                    )
                    if (counterText.isNotBlank()) {
                        Text(
                            text = counterText,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }

                IconButton(onClick = { onEdit(pagerState.currentPage) }, enabled = images.isNotEmpty()) {
                    Icon(Icons.Filled.Edit, contentDescription = "Edit", tint = MaterialTheme.colorScheme.onBackground)
                }
                IconButton(onClick = { /* lock later */ }) {
                    Icon(Icons.Filled.Lock, contentDescription = "Lock", tint = MaterialTheme.colorScheme.onBackground)
                }
            }

            when {
                state.isLoading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                state.error != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Error: ${state.error}", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                }
                images.isEmpty() -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No images.", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                }
                else -> {
                    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                        ZoomablePagerImage(imageUriString = images[page].uri.toString())
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePagerImage(
    imageUriString: String
) {
    var containerSize by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    val minScale = 1f
    val maxScale = 5f

    fun clampOffset(scale: Float, offset: Offset): Offset {
        if (containerSize.width == 0 || containerSize.height == 0) return Offset.Zero
        if (scale <= 1f) return Offset.Zero

        val extraX = (containerSize.width * (scale - 1f)) / 2f
        val extraY = (containerSize.height * (scale - 1f)) / 2f

        return Offset(
            x = offset.x.coerceIn(-extraX, extraX),
            y = offset.y.coerceIn(-extraY, extraY)
        )
    }

    val doubleTapTimeoutMs = 260L
    val doubleTapSlopPx = 40f

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onSizeChanged { containerSize = it }
            .pointerInput(Unit) {
                var lastTapTime = 0L
                var lastTapPos = Offset.Unspecified

                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val now = System.currentTimeMillis()

                    val isDoubleTap =
                        (now - lastTapTime) <= doubleTapTimeoutMs &&
                                lastTapPos != Offset.Unspecified &&
                                (down.position - lastTapPos).getDistance() <= doubleTapSlopPx

                    if (isDoubleTap) {
                        lastTapTime = 0L
                        lastTapPos = Offset.Unspecified

                        if (scale <= 1.01f) {
                            val targetScale = 2.5f
                            val dx = (down.position.x - containerSize.width / 2f)
                            val dy = (down.position.y - containerSize.height / 2f)
                            scale = targetScale
                            offset = clampOffset(scale, Offset(-dx, -dy))
                        } else {
                            scale = 1f
                            offset = Offset.Zero
                        }
                        down.consumePositionChange()
                        return@awaitEachGesture
                    } else {
                        lastTapTime = now
                        lastTapPos = down.position
                    }

                    while (true) {
                        val event = awaitPointerEvent()
                        val changes = event.changes
                        if (changes.all { !it.pressed }) break

                        val pressedCount = changes.count { it.pressed }

                        if (pressedCount >= 2) {
                            val zoom = event.calculateZoom()
                            val pan = event.calculatePan()
                            scale = (scale * zoom).coerceIn(minScale, maxScale)
                            offset = if (scale > 1f) clampOffset(scale, offset + pan) else Offset.Zero
                            changes.forEach { it.consumePositionChange() }
                        } else {
                            val c = changes.firstOrNull() ?: continue
                            val delta = c.position - c.previousPosition
                            if (scale > 1f && delta != Offset.Zero) {
                                offset = clampOffset(scale, offset + delta)
                                c.consumePositionChange()
                            } else if (scale <= 1f) {
                                offset = Offset.Zero
                            }
                        }
                    }

                    if (scale < 1.03f) {
                        scale = 1f
                        offset = Offset.Zero
                    } else {
                        offset = clampOffset(scale, offset)
                    }
                }
            },
        contentAlignment = Alignment.Center
    ) {
        AsyncImage(
            model = imageUriString,
            contentDescription = null,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offset.x,
                    translationY = offset.y
                ),
            contentScale = ContentScale.Fit
        )
    }
}
