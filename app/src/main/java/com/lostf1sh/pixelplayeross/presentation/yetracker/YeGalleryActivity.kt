package com.lostf1sh.pixelplayeross.presentation.yetracker

import android.content.Context
import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage

/** Un elemento della galleria: un'immagine (con eventuale video collegato) o un video. */
@Immutable
data class YeGalleryItem(
    val imageUrl: String?,
    val videoUrl: String? = null,
    val title: String,
    val subtitle: String? = null,
    val notes: String? = null,
    val link: String? = null,
)

/**
 * Galleria a schermo intero per Art (e per le immagini di Tracklists): scorrimento tra gli
 * elementi, zoom con due dita o doppio tocco, video riprodotti nella pagina, info in basso.
 */
class YeGalleryActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.lostf1sh.pixelplayeross.utils.YeFrameRate.apply(this)
        enableEdgeToEdge()
        val items = pending
        if (items.isEmpty()) return finish()
        val start = intent.getIntExtra(EXTRA_START, 0).coerceIn(0, items.lastIndex)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) { Gallery(items, start, onClose = ::finish) }
        }
    }

    companion object {
        private const val EXTRA_START = "start"

        /** Gli elementi passano in memoria: per Art sono centinaia, troppi per un Intent. */
        private var pending: List<YeGalleryItem> = emptyList()

        fun open(context: Context, items: List<YeGalleryItem>, startIndex: Int) {
            if (items.isEmpty()) return
            pending = items
            context.startActivity(Intent(context, YeGalleryActivity::class.java).putExtra(EXTRA_START, startIndex))
        }
    }
}

@Composable
private fun Gallery(items: List<YeGalleryItem>, start: Int, onClose: () -> Unit) {
    val pager = rememberPagerState(initialPage = start) { items.size }
    var chrome by remember { mutableStateOf(true) }
    var zoomed by remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        HorizontalPager(
            state = pager,
            userScrollEnabled = !zoomed,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { page ->
            val item = items[page]
            val isCurrent = pager.currentPage == page
            when {
                item.imageUrl == null && item.videoUrl != null && isCurrent -> VideoPlayer(item.videoUrl)
                item.imageUrl == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Rounded.PlayCircle, null, tint = Color.White, modifier = Modifier.size(72.dp))
                }
                else -> ZoomablePage(
                    url = item.imageUrl,
                    active = isCurrent,
                    onZoomChange = { if (isCurrent) zoomed = it },
                    onTap = { chrome = !chrome },
                )
            }
        }

        val item = items[pager.currentPage]
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.TopCenter)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Black.copy(alpha = 0.7f), Color.Transparent)))
                    .statusBarsPadding()
                    .padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                FilledTonalIconButton(onClick = onClose) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Chiudi") }
                Text(
                    "${pager.currentPage + 1} / ${items.size}",
                    color = Color.White,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                )
                val link = item.link ?: item.videoUrl ?: item.imageUrl
                if (link != null) {
                    FilledTonalIconButton(onClick = { YeMediaViewerActivity.openInBrowser(context, link) }) {
                        Icon(Icons.AutoMirrored.Rounded.OpenInNew, androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_open_browser))
                    }
                }
            }
        }
        AnimatedVisibility(chrome, enter = fadeIn(), exit = fadeOut(), modifier = Modifier.align(Alignment.BottomCenter)) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))))
                    .navigationBarsPadding()
                    .padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(item.title, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                item.subtitle?.let { Text(it, color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.bodyMedium) }
                item.notes?.takeIf { it.isNotBlank() }?.let {
                    Text(it, color = Color.White.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                if (item.imageUrl != null && item.videoUrl != null) {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = { YeMediaViewerActivity.open(context, item.videoUrl, item.title, isVideo = true) },
                        modifier = Modifier.padding(top = 6.dp),
                    ) {
                        Icon(Icons.Rounded.PlayCircle, null)
                        Text("  " + androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_watch_video))
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomablePage(url: String, active: Boolean, onZoomChange: (Boolean) -> Unit, onTap: () -> Unit) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    if (!active && scale != 1f) { scale = 1f; offset = Offset.Zero }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale == 1f) Offset.Zero else offset + pan * scale
        onZoomChange(scale > 1.01f)
    }
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(url) {
                detectTapGestures(
                    onTap = { onTap() },
                    onDoubleTap = { tap ->
                        if (scale > 1.01f) {
                            scale = 1f; offset = Offset.Zero
                        } else {
                            scale = 2.5f
                            offset = (Offset(size.width / 2f, size.height / 2f) - tap) * 1.5f
                        }
                        onZoomChange(scale > 1.01f)
                    },
                )
            }
            .transformable(state, canPan = { scale > 1.01f })
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
    )
}
