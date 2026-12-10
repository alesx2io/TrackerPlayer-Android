package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Add
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.MusicOff
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.compose.ui.layout.ContentScale
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.data.yetracker.YeAudioFile
import com.lostf1sh.pixelplayeross.data.yetracker.YeMediaFile
import com.lostf1sh.pixelplayeross.data.yetracker.YeMediaKind
import com.lostf1sh.pixelplayeross.data.yetracker.YeTrack
import com.lostf1sh.pixelplayeross.data.yetracker.externalLinks
import com.lostf1sh.pixelplayeross.data.yetracker.formatBytes
import com.lostf1sh.pixelplayeross.data.yetracker.originalLink

fun parseHexColor(hex: String?): Color? = hex?.let {
    runCatching { Color(android.graphics.Color.parseColor(it)) }.getOrNull()
}

@Composable
fun MetaPill(text: String, modifier: Modifier = Modifier, container: Color = MaterialTheme.colorScheme.surfaceContainerHighest) {
    Surface(color = container, shape = RoundedCornerShape(8.dp), modifier = modifier) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
            maxLines = 1,
        )
    }
}

/** Colore della pill qualità, come le celle colorate del foglio del tracker. */
@Composable
fun qualityContainer(quality: String?): Color {
    val scheme = MaterialTheme.colorScheme
    return when (quality?.lowercase()) {
        "lossless" -> scheme.primaryContainer
        "cd quality" -> scheme.secondaryContainer
        "high quality" -> scheme.tertiaryContainer
        "low quality", "recording" -> scheme.errorContainer
        else -> scheme.surfaceContainerHighest
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun TrackerLoading(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize(), contentAlignment = Alignment.Center) { LoadingIndicator() }
}

@Composable
fun TrackerError(message: String, onRetry: () -> Unit, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_load_failed), style = MaterialTheme.typography.titleMedium)
            Text(message, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            FilledTonalButton(onClick = onRetry) { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_retry)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
fun TrackerTrackRow(
    item: TrackerItem,
    isCurrent: Boolean,
    onPlay: () -> Unit,
    onPlayFile: (YeAudioFile) -> Unit,
    onOpenMedia: (YeMediaFile) -> Unit,
    modifier: Modifier = Modifier,
    eraLabel: String? = null,
    download: com.lostf1sh.pixelplayeross.data.offline.OfflineDownload? = null,
    onDownload: (() -> Unit)? = null,
    onAddToPlaylist: (() -> Unit)? = null,
) {
    val track = item.track
    var expanded by rememberSaveable(track.name.raw, track.links.firstOrNull()) { mutableStateOf(false) }
    val playable = item.song != null
    val firstVisual = item.media.firstOrNull { it.kind == YeMediaKind.VIDEO || it.kind == YeMediaKind.IMAGE }
    val scheme = MaterialTheme.colorScheme
    val container = if (isCurrent) scheme.secondaryContainer else Color.Transparent

    var menu by androidx.compose.runtime.remember { mutableStateOf(false) }
    val context = androidx.compose.ui.platform.LocalContext.current
    Column(
        modifier
            .padding(horizontal = 12.dp, vertical = 2.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(container),
    ) {
        // Pressione lunga: menu con riproduci, scarica, condividi e dettagli (come su iOS).
        Box {
            androidx.compose.material3.DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, shape = RoundedCornerShape(18.dp)) {
                if (playable) {
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_play)) },
                        leadingIcon = { Icon(Icons.Rounded.PlayArrow, null) },
                        onClick = { menu = false; onPlay() },
                    )
                    if (onAddToPlaylist != null) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_btn_add_playlist)) },
                            leadingIcon = { Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, null) },
                            onClick = { menu = false; onAddToPlaylist() },
                        )
                    }
                    if (onDownload != null && download?.status != com.lostf1sh.pixelplayeross.data.offline.OfflineDownloadStatus.COMPLETE) {
                        androidx.compose.material3.DropdownMenuItem(
                            text = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_download)) },
                            leadingIcon = { Icon(Icons.Rounded.Download, null) },
                            onClick = { menu = false; onDownload() },
                        )
                    }
                }
                firstVisual?.let { visual ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(androidx.compose.ui.res.stringResource(if (visual.kind == YeMediaKind.VIDEO) com.lostf1sh.pixelplayeross.R.string.ye_watch_video else com.lostf1sh.pixelplayeross.R.string.ye_show_images)) },
                        leadingIcon = { Icon(if (visual.kind == YeMediaKind.VIDEO) Icons.Rounded.Movie else Icons.Rounded.Image, null) },
                        onClick = { menu = false; onOpenMedia(visual) },
                    )
                }
                androidx.compose.material3.DropdownMenuItem(
                    text = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_version_info)) },
                    leadingIcon = { Icon(Icons.Rounded.ExpandMore, null) },
                    onClick = { menu = false; expanded = true },
                )
                (track.externalLinks().firstOrNull() ?: track.links.firstOrNull())?.let { link ->
                    androidx.compose.material3.DropdownMenuItem(
                        text = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_share_link)) },
                        leadingIcon = { Icon(Icons.AutoMirrored.Rounded.OpenInNew, null) },
                        onClick = {
                            menu = false
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(android.content.Intent.EXTRA_TEXT, "${track.name.title} — $link")
                            }
                            context.startActivity(android.content.Intent.createChooser(send, null))
                        },
                    )
                }
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .combinedClickable(
                    onLongClick = { menu = true },
                ) {
                    when {
                        playable -> onPlay()
                        firstVisual != null -> onOpenMedia(firstVisual)
                        else -> expanded = !expanded
                    }
                }
                .padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)).background(scheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                // Copertina dell'era sotto, copertina incorporata nel file sopra (se esiste).
                AsyncImage(
                    model = item.coverUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
                if (item.embeddedArt != null) {
                    AsyncImage(
                        model = item.embeddedArt,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                val badge = when {
                    isCurrent -> Icons.Rounded.GraphicEq
                    !playable && firstVisual?.kind == YeMediaKind.VIDEO -> Icons.Rounded.Movie
                    !playable && firstVisual?.kind == YeMediaKind.IMAGE -> Icons.Rounded.Image
                    !playable -> Icons.Rounded.MusicOff
                    else -> null
                }
                if (badge != null) {
                    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = if (isCurrent) 0.45f else 0.55f)), contentAlignment = Alignment.Center) {
                        Icon(badge, contentDescription = null, tint = if (isCurrent) scheme.primary else Color.White)
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    track.name.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                    color = if (isCurrent) scheme.onSecondaryContainer else if (playable) scheme.onSurface else scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val sub = listOfNotNull(eraLabel, track.name.credits.firstOrNull()).joinToString(" · ")
                if (sub.isNotEmpty()) {
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    track.quality?.let { MetaPill(it, container = qualityContainer(it)) }
                    (track.availableLength ?: track.releaseType)?.let { MetaPill(it) }
                    track.trackLength?.let { MetaPill(it) }
                    track.bpm?.let { MetaPill("$it BPM") }
                }
            }
            val showAddButton by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.rowAddButton.collectAsStateWithLifecycle()
            if (playable && onAddToPlaylist != null && showAddButton) {
                IconButton(onClick = onAddToPlaylist) {
                    Icon(
                        Icons.Rounded.Add,
                        contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_btn_add_playlist),
                        tint = scheme.onSurfaceVariant,
                    )
                }
            }
            if (playable && onDownload != null) DownloadButton(download, onDownload)
            IconButton(onClick = { expanded = !expanded }) {
                Icon(if (expanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_details))
            }
        }
        AnimatedVisibility(expanded, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            TrackerTrackDetails(track, item.files, item.media, onPlayFile, onOpenMedia)
        }
    }
}

/** Stato del download di un brano: scarica, avanzamento, scaricato o errore (riprova). */
@Composable
fun DownloadButton(download: com.lostf1sh.pixelplayeross.data.offline.OfflineDownload?, onDownload: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    when (download?.status) {
        com.lostf1sh.pixelplayeross.data.offline.OfflineDownloadStatus.COMPLETE ->
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                Icon(Icons.Rounded.DownloadDone, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_downloaded), tint = scheme.primary)
            }
        com.lostf1sh.pixelplayeross.data.offline.OfflineDownloadStatus.QUEUED,
        com.lostf1sh.pixelplayeross.data.offline.OfflineDownloadStatus.DOWNLOADING ->
            Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                val progress = download.progress
                if (progress != null && progress > 0f) {
                    androidx.compose.material3.CircularProgressIndicator(progress = { progress }, modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                } else {
                    androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                }
            }
        com.lostf1sh.pixelplayeross.data.offline.OfflineDownloadStatus.FAILED ->
            IconButton(onClick = onDownload) {
                Icon(Icons.Rounded.ErrorOutline, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_download_failed), tint = scheme.error)
            }
        else -> IconButton(onClick = onDownload) {
            Icon(Icons.Rounded.Download, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_download), tint = scheme.onSurfaceVariant)
        }
    }
}

@Composable
internal fun TrackerTrackDetails(
    track: YeTrack,
    files: List<YeAudioFile>,
    media: List<YeMediaFile>,
    onPlayFile: (YeAudioFile) -> Unit,
    onOpenMedia: (YeMediaFile) -> Unit,
    startPadding: androidx.compose.ui.unit.Dp = 68.dp,
) {
    val uriHandler = LocalUriHandler.current
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(start = startPadding, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (track.name.altTitles.isNotEmpty()) {
            Text(track.name.altTitles.joinToString(" "), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        val notes = notesText(track, scheme.primary)
        if (notes.isNotEmpty()) Text(notes, style = MaterialTheme.typography.bodyMedium)

        val dates = listOfNotNull(
            track.fileDate?.let { androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_file_date, it) },
            track.leakDate?.let { androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_leak_date, it) },
            track.releaseDate?.let { androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_release_date, it) },
            track.streaming?.let { "Streaming: $it" },
        )
        if (dates.isNotEmpty()) Text(dates.joinToString(" · "), style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
        track.ogFilename?.let { Text("OG: $it", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant) }

        files.forEach { file ->
            // Toccando il file si apre la sua pagina originale nel browser; il pulsante a destra lo
            // riproduce (utile quando un brano ha più versioni).
            val link = track.links.firstOrNull { it.contains("imgur.gg/f/${file.id}") }
                ?.takeIf { it.startsWith("http") } ?: file.originalLink
            Surface(
                onClick = { runCatching { uriHandler.openUri(link) } },
                shape = RoundedCornerShape(16.dp),
                color = scheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_btn_open_source), tint = scheme.primary)
                    Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                        Text(file.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text("${formatBytes(file.size)} · ${file.mime.substringAfter('/')}", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                    androidx.compose.material3.FilledIconButton(onClick = { onPlayFile(file) }) {
                        Icon(Icons.Rounded.PlayArrow, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_play))
                    }
                }
            }
        }
        media.forEach { file ->
            Surface(
                onClick = { onOpenMedia(file) },
                shape = RoundedCornerShape(16.dp),
                color = scheme.surfaceContainer,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Icon(
                        when (file.kind) {
                            YeMediaKind.VIDEO -> Icons.Rounded.Movie
                            YeMediaKind.IMAGE -> Icons.Rounded.Image
                            else -> Icons.AutoMirrored.Rounded.OpenInNew
                        },
                        contentDescription = null,
                        tint = scheme.tertiary,
                    )
                    Column(Modifier.weight(1f)) {
                        Text(file.fileName, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        val kind = when (file.kind) {
                            YeMediaKind.VIDEO -> "Video"
                            YeMediaKind.IMAGE -> androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_image)
                            else -> file.mime.substringAfter('/')
                        }
                        Text("$kind · ${formatBytes(file.size)}", style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        track.externalLinks().forEach { link ->
            TextButton(onClick = { runCatching { uriHandler.openUri(link) } }) {
                Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("  " + link.removePrefix("https://").removePrefix("http://").removePrefix("www.").take(46), maxLines = 1)
            }
        }
    }
}

private fun notesText(track: YeTrack, linkColor: Color): AnnotatedString {
    val segments = track.notesSegments ?: return AnnotatedString(track.notes)
    val style = TextLinkStyles(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline))
    return buildAnnotatedString {
        segments.forEach { seg ->
            val href = seg.href
            if (href != null) withLink(LinkAnnotation.Url(href, style)) { append(seg.text) } else append(seg.text)
        }
    }
}
