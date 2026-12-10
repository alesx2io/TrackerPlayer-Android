package com.lostf1sh.pixelplayeross.presentation.yetracker

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.OptIn
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage

/**
 * Visualizzatore a schermo intero per i video e le immagini collegati ai brani del tracker.
 * Il video prende il focus audio, quindi la musica in riproduzione va in pausa da sola.
 */
class YeMediaViewerActivity : ComponentActivity() {

    /** In Picture-in-Picture si vede solo il video, senza barra e controlli. */
    private val inPip = androidx.compose.runtime.mutableStateOf(false)
    private var isVideo = false

    private fun pipParams() = android.app.PictureInPictureParams.Builder()
        .setAspectRatio(android.util.Rational(16, 9))
        .apply { if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) setAutoEnterEnabled(true) }
        .build()

    // Uscendo dall'app con un video aperto, il video continua in una finestrella (PiP).
    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (isVideo && android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.S) {
            runCatching { enterPictureInPictureMode(pipParams()) }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        inPip.value = isInPictureInPictureMode
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        com.lostf1sh.pixelplayeross.utils.YeFrameRate.apply(this)
        enableEdgeToEdge()
        val url = intent.getStringExtra(EXTRA_URL) ?: return finish()
        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        isVideo = intent.getBooleanExtra(EXTRA_IS_VIDEO, true)
        val isVideo = isVideo
        if (isVideo) runCatching { setPictureInPictureParams(pipParams()) }
        setContent {
            MaterialTheme(colorScheme = darkColorScheme()) {
                Box(Modifier.fillMaxSize().background(Color.Black)) {
                    if (isVideo) VideoPlayer(url, showControls = !inPip.value) else ZoomableImage(url)
                    if (!inPip.value) Row(
                        Modifier.fillMaxWidth().statusBarsPadding().padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        FilledTonalIconButton(onClick = ::finish) {
                            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_back))
                        }
                        Text(
                            title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        )
                        FilledTonalIconButton(onClick = { openInBrowser(this@YeMediaViewerActivity, url) }) {
                            Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_open_browser))
                        }
                    }
                }
            }
        }
    }

    companion object {
        private const val EXTRA_URL = "url"
        private const val EXTRA_TITLE = "title"
        private const val EXTRA_IS_VIDEO = "is_video"

        /** Apre video e immagini nell'app; gli altri file (zip, pdf...) nel browser. */
        fun open(context: Context, media: com.lostf1sh.pixelplayeross.data.yetracker.YeMediaFile, title: String) {
            when (media.kind) {
                com.lostf1sh.pixelplayeross.data.yetracker.YeMediaKind.VIDEO -> open(context, media.url, title, isVideo = true)
                com.lostf1sh.pixelplayeross.data.yetracker.YeMediaKind.IMAGE -> open(context, media.url, title, isVideo = false)
                else -> openInBrowser(context, media.url)
            }
        }

        fun open(context: Context, url: String, title: String, isVideo: Boolean) {
            context.startActivity(
                Intent(context, YeMediaViewerActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    .putExtra(EXTRA_URL, url)
                    .putExtra(EXTRA_TITLE, title)
                    .putExtra(EXTRA_IS_VIDEO, isVideo),
            )
        }

        fun openInBrowser(context: Context, url: String) {
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }
}

@OptIn(UnstableApi::class)
@Composable
internal fun VideoPlayer(url: String, showControls: Boolean = true) {
    val context = LocalContext.current
    val player = remember {
        ExoPlayer.Builder(context)
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(),
                /* handleAudioFocus = */ true,
            )
            .build().apply {
                setMediaItem(MediaItem.fromUri(url))
                prepare()
                playWhenReady = true
            }
    }
    DisposableEffect(Unit) { onDispose { player.release() } }
    AndroidView(
        factory = { ctx ->
            PlayerView(ctx).apply {
                this.player = player
                setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
                keepScreenOn = true
            }
        },
        update = { view -> view.useController = showControls },
        modifier = Modifier.fillMaxSize(),
    )
}

@Composable
private fun ZoomableImage(url: String) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offset by remember { mutableStateOf(Offset.Zero) }
    val state = rememberTransformableState { zoom, pan, _ ->
        scale = (scale * zoom).coerceIn(1f, 6f)
        offset = if (scale == 1f) Offset.Zero else offset + pan
    }
    AsyncImage(
        model = url,
        contentDescription = null,
        contentScale = ContentScale.Fit,
        modifier = Modifier
            .fillMaxSize()
            .transformable(state)
            .graphicsLayer(scaleX = scale, scaleY = scale, translationX = offset.x, translationY = offset.y),
    )
}
