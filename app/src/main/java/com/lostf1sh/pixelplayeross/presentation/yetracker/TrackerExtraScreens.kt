package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.data.yetracker.YeArtEntry
import com.lostf1sh.pixelplayeross.data.yetracker.YeGroupBuyEntry
import com.lostf1sh.pixelplayeross.data.yetracker.YeMediaFile
import com.lostf1sh.pixelplayeross.data.yetracker.YeMediaKind
import com.lostf1sh.pixelplayeross.data.yetracker.YeNoteSegment
import com.lostf1sh.pixelplayeross.data.yetracker.YeSampleEntry
import com.lostf1sh.pixelplayeross.data.yetracker.YeSectionKind
import com.lostf1sh.pixelplayeross.data.yetracker.YeSectionTab
import com.lostf1sh.pixelplayeross.data.yetracker.YeTracklistEntry
import com.lostf1sh.pixelplayeross.data.yetracker.externalLinksOf
import com.lostf1sh.pixelplayeross.data.yetracker.formatBytes
import com.lostf1sh.pixelplayeross.data.yetracker.mediaFilesOf

/** Contenuto di una sezione senza brani, in base al tipo. */
@Suppress("UNCHECKED_CAST")
@Composable
fun TrackerExtraSection(kind: YeSectionKind, tab: YeSectionTab<*>, query: String, bottomInset: Dp) {
    when (kind) {
        YeSectionKind.ART -> ArtSection(tab as YeSectionTab<YeArtEntry>, query, bottomInset)
        YeSectionKind.TRACKLISTS -> TracklistsSection(tab as YeSectionTab<YeTracklistEntry>, query, bottomInset)
        YeSectionKind.GROUPBUYS -> GroupbuysSection(tab as YeSectionTab<YeGroupBuyEntry>, query, bottomInset)
        YeSectionKind.SAMPLES -> SamplesSection(tab as YeSectionTab<YeSampleEntry>, query, bottomInset)
        YeSectionKind.TRACKS -> Unit
    }
}

private fun String?.matches(q: String) = this?.lowercase()?.contains(q) == true

/** Raggruppa per era mantenendo l'ordine del tracker (le sezioni extra arrivano come un unico gruppo). */
private fun <T> groupedByEra(tab: YeSectionTab<T>, era: (T) -> String?, keep: (T) -> Boolean): List<Pair<String, List<T>>> =
    if (tab.eras.size > 1) {
        tab.eras.map { g -> (g.name + (g.description.takeIf { it.isNotBlank() }?.let { " · $it" } ?: "")) to g.tracks.filter(keep) }
            .filter { it.second.isNotEmpty() }
    } else {
        tab.eras.flatMap { it.tracks }.filter(keep).groupBy { era(it) ?: "Altro" }.toList()
    }

@Composable
private fun GroupHeader(title: String, count: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Text("$count", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun EmptyResults() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_no_results)) }
}

/** Testo con i colori del foglio del tracker e i link cliccabili; colori scuriti sui temi chiari. */
@Composable
private fun segmentsText(segments: List<YeNoteSegment>?, fallback: String): AnnotatedString {
    val scheme = MaterialTheme.colorScheme
    val lightTheme = scheme.surface.luminance() > 0.5f
    if (segments.isNullOrEmpty()) return AnnotatedString(fallback)
    val linkStyle = TextLinkStyles(SpanStyle(color = scheme.primary, textDecoration = TextDecoration.Underline))
    return buildAnnotatedString {
        segments.forEach { seg ->
            val color = parseHexColor(seg.color)?.let { if (lightTheme) lerp(it, Color.Black, 0.45f) else it }
            when {
                seg.href != null -> withLink(LinkAnnotation.Url(seg.href, linkStyle)) { append(seg.text) }
                color != null -> withStyle(SpanStyle(color = color, fontWeight = FontWeight.Medium)) { append(seg.text) }
                else -> append(seg.text)
            }
        }
    }
}

/** File e link di una voce: video/immagini/audio nel visualizzatore, il resto nel browser. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MediaAndLinks(media: List<YeMediaFile>, links: List<String>, title: String) {
    val context = LocalContext.current
    if (media.isEmpty() && links.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        media.forEach { file ->
            val (icon, label) = when (file.kind) {
                YeMediaKind.VIDEO -> Icons.Rounded.Movie to "Video"
                YeMediaKind.IMAGE -> Icons.Rounded.Image to "Immagine"
                YeMediaKind.AUDIO -> Icons.Rounded.GraphicEq to "Audio"
                YeMediaKind.OTHER -> Icons.AutoMirrored.Rounded.OpenInNew to file.mime.substringAfter('/').uppercase()
            }
            Surface(
                onClick = {
                    when (file.kind) {
                        YeMediaKind.AUDIO -> YeMediaViewerActivity.open(context, file.url, title, isVideo = true)
                        else -> YeMediaViewerActivity.open(context, file, title)
                    }
                },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.secondaryContainer,
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, null, modifier = Modifier.size(16.dp))
                    Text("  $label · ${formatBytes(file.size)}", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        links.forEach { link ->
            Surface(
                onClick = { YeMediaViewerActivity.openInBrowser(context, link) },
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
            ) {
                Row(Modifier.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, null, modifier = Modifier.size(16.dp))
                    Text(
                        "  " + link.removePrefix("https://").removePrefix("http://").removePrefix("www.").substringBefore('/'),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// Art: griglia per era + galleria a schermo intero
// ------------------------------------------------------------------------------------------
@Composable
private fun ArtSection(tab: YeSectionTab<YeArtEntry>, query: String, bottomInset: Dp) {
    val context = LocalContext.current
    val q = query.trim().lowercase()
    val groups = remember(tab, q) {
        groupedByEra(tab, { it.era }) { e ->
            q.isEmpty() || e.name.matches(q) || e.era.matches(q) || e.designer.matches(q) || e.notes.matches(q) || e.projectType.matches(q)
        }
    }
    // Un'unica galleria per tutta la sezione (filtrata), così si scorre da un artwork all'altro.
    val entries = remember(groups) { groups.flatMap { it.second } }
    val gallery = remember(entries, tab) {
        entries.map { e ->
            val media = mediaFilesOf(e.links, tab.files)
            YeGalleryItem(
                imageUrl = e.image ?: media.firstOrNull { it.kind == YeMediaKind.IMAGE }?.url,
                videoUrl = media.firstOrNull { it.kind == YeMediaKind.VIDEO }?.url,
                title = e.name.ifBlank { "Senza titolo" },
                subtitle = listOfNotNull(
                    e.era,
                    e.designer?.takeIf { it.isNotBlank() && it != "Unknown" }?.let { "di $it" },
                    e.artType, e.projectType, e.use,
                ).joinToString(" · "),
                notes = e.notes,
                link = externalLinksOf(e.links).firstOrNull(),
            )
        }
    }
    if (entries.isEmpty()) return EmptyResults()
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 112.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = bottomInset),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        var offset = 0
        groups.forEach { (era, list) ->
            val start = offset
            item(key = "h-$era-$start", span = { GridItemSpan(maxLineSpan) }) { GroupHeader(era, list.size) }
            items(list.indices.toList(), key = { "a-${start + it}" }) { i ->
                val index = start + i
                ArtTile(gallery[index]) { YeGalleryActivity.open(context, gallery, index) }
            }
            offset += list.size
        }
    }
}

@Composable
private fun ArtTile(item: YeGalleryItem, onClick: () -> Unit) {
    Box(
        Modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (item.imageUrl != null) {
            AsyncImage(item.imageUrl, item.title, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        } else {
            Text(
                item.title,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 4,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(8.dp),
            )
        }
        if (item.videoUrl != null) {
            Icon(
                Icons.Rounded.PlayCircle, "Video",
                tint = Color.White,
                modifier = Modifier.align(Alignment.BottomEnd).padding(6.dp).size(26.dp)
                    .background(Color.Black.copy(alpha = 0.45f), RoundedCornerShape(50)),
            )
        }
    }
}

// ------------------------------------------------------------------------------------------
// Tracklists
// ------------------------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TracklistsSection(tab: YeSectionTab<YeTracklistEntry>, query: String, bottomInset: Dp) {
    val context = LocalContext.current
    val q = query.trim().lowercase()
    val groups = remember(tab, q) {
        groupedByEra(tab, { it.era }) { e -> q.isEmpty() || e.name.matches(q) || e.tracklist.matches(q) || e.era.matches(q) }
    }
    if (groups.isEmpty()) return EmptyResults()
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset)) {
        groups.forEach { (era, list) ->
            item(key = "h-$era") { GroupHeader(era, list.size) }
            items(list.size, key = { "t-$era-$it" }, contentType = { "tracklist" }) { i ->
                val e = list[i]
                var expanded by rememberSaveable("tl-$era-$i") { mutableStateOf(false) }
                ExtraCard(onClick = { expanded = !expanded }) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(e.name.lines().first(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                            e.name.lines().drop(1).joinToString(" ").takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                e.dateMade?.let { MetaPill(it) }
                                e.quality?.takeIf { it.isNotBlank() }?.let { MetaPill(it, container = qualityContainer(it)) }
                                e.source?.takeIf { it.isNotBlank() }?.let { MetaPill(it) }
                            }
                        }
                        if (e.image != null) {
                            AsyncImage(
                                e.image, e.name,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.size(76.dp).clip(RoundedCornerShape(16.dp))
                                    .clickable {
                                        YeGalleryActivity.open(
                                            context,
                                            listOf(YeGalleryItem(e.image, title = e.name.lines().first(), subtitle = e.era, notes = e.tracklist)),
                                            0,
                                        )
                                    },
                            )
                        }
                    }
                    Text(
                        segmentsText(e.tracklistSegments, e.tracklist),
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = if (expanded) Int.MAX_VALUE else 8,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.animateContentSize(),
                    )
                    if (expanded) MediaAndLinks(mediaFilesOf(e.links, tab.files), externalLinksOf(e.links), e.name)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// Groupbuys
// ------------------------------------------------------------------------------------------
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupbuysSection(tab: YeSectionTab<YeGroupBuyEntry>, query: String, bottomInset: Dp) {
    val q = query.trim().lowercase()
    val groups = remember(tab, q) {
        groupedByEra(tab, { it.year }) { e -> q.isEmpty() || e.name.raw.matches(q) || e.notes.matches(q) || e.era.matches(q) }
    }
    if (groups.isEmpty()) return EmptyResults()
    val scheme = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset)) {
        groups.forEach { (year, list) ->
            item(key = "h-$year") { GroupHeader(year, list.size) }
            items(list.size, key = { "g-$year-$it" }, contentType = { "groupbuy" }) { i ->
                val e = list[i]
                var expanded by rememberSaveable("gb-$year-$i") { mutableStateOf(false) }
                ExtraCard(onClick = { expanded = !expanded }) {
                    Text(e.name.title.ifBlank { e.name.raw }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    e.era?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        e.price?.let { MetaPill(it, container = scheme.primaryContainer) }
                        e.finished?.let {
                            MetaPill(
                                it,
                                container = when (it.lowercase()) {
                                    "finished", "leaked", "completed" -> scheme.tertiaryContainer
                                    "failed", "scam", "cancelled" -> scheme.errorContainer
                                    else -> scheme.secondaryContainer
                                },
                            )
                        }
                        e.gbType?.let { MetaPill(it) }
                        listOfNotNull(e.startDate, e.endDate).takeIf { it.isNotEmpty() }?.let { MetaPill(it.joinToString(" → ")) }
                    }
                    if (e.notes.isNotBlank()) {
                        Text(
                            segmentsText(e.notesSegments, e.notes),
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (expanded) Int.MAX_VALUE else 4,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.animateContentSize(),
                        )
                    }
                    MediaAndLinks(mediaFilesOf(e.links, tab.files), externalLinksOf(e.links), e.name.title)
                }
            }
        }
    }
}

// ------------------------------------------------------------------------------------------
// Samples
// ------------------------------------------------------------------------------------------
@Composable
private fun SamplesSection(tab: YeSectionTab<YeSampleEntry>, query: String, bottomInset: Dp) {
    val context = LocalContext.current
    val q = query.trim().lowercase()
    val groups = remember(tab, q) {
        groupedByEra(tab, { it.era }) { e -> q.isEmpty() || e.name.raw.matches(q) || e.era.matches(q) || e.sources.any { it.source.matches(q) } }
    }
    if (groups.isEmpty()) return EmptyResults()
    val scheme = MaterialTheme.colorScheme
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset)) {
        groups.forEach { (era, list) ->
            item(key = "h-$era") { GroupHeader(era, list.size) }
            items(list.size, key = { "s-$era-$it" }, contentType = { "sample" }) { i ->
                val e = list[i]
                ExtraCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            e.name.title.ifBlank { e.name.raw },
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f),
                        )
                        e.status?.let {
                            MetaPill(it, container = if (it.equals("Released", true)) scheme.tertiaryContainer else scheme.secondaryContainer)
                        }
                    }
                    e.sources.forEach { src ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .then(if (src.link != null) Modifier.clickable { YeMediaViewerActivity.openInBrowser(context, src.link) } else Modifier)
                                .padding(vertical = 6.dp, horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                if (src.link != null) Icons.AutoMirrored.Rounded.OpenInNew else Icons.Rounded.GraphicEq,
                                null,
                                tint = if (src.link != null) scheme.primary else scheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(src.source, style = MaterialTheme.typography.bodyMedium)
                                src.type?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ExtraCard(onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp, vertical = 4.dp)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
    }
}
