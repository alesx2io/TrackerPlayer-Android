package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.offline.OfflineDownloadStatus
import com.lostf1sh.pixelplayeross.data.yetracker.YeSections
import com.lostf1sh.pixelplayeross.data.yetracker.YeSongFilter
import com.lostf1sh.pixelplayeross.data.yetracker.YeSongTag
import com.lostf1sh.pixelplayeross.data.yetracker.YeSongTags

/** Quello che serve per applicare un [YeSongFilter]: brani scaricati e tipo/qualità per id. */
@Immutable
class YeSongFilterData(val downloadedUris: Set<String>, val tags: Map<Long, YeSongTag>) {
    fun apply(filter: YeSongFilter, songs: List<Song>): List<Song> =
        if (!filter.isActive) songs else songs.filter { filter.matches(it, downloadedUris, tags) }

    fun matches(filter: YeSongFilter, song: Song): Boolean =
        !filter.isActive || filter.matches(song, downloadedUris, tags)
}

@Composable
fun rememberYeSongFilterData(): YeSongFilterData {
    val context = LocalContext.current
    remember { YeSongTags.load(context.applicationContext) }
    val downloadVm: YePlayerDownloadViewModel = hiltViewModel()
    val downloads by downloadVm.downloads.collectAsStateWithLifecycle()
    val tags by YeSongTags.tags.collectAsStateWithLifecycle()
    val downloaded = remember(downloads) {
        downloads.values.filter { it.status == OfflineDownloadStatus.COMPLETE }.mapTo(HashSet()) { it.sourceUri }
    }
    return remember(downloaded, tags) { YeSongFilterData(downloaded, tags) }
}

/**
 * Filtri dei brani in due file scorrevoli: Scaricati e sezioni del tracker, poi tipo e qualità
 * (quest'ultima solo dopo una sincronizzazione, che salva quei dati). Usati in Cerca e quando si
 * aggiungono brani a una playlist.
 */
@Composable
fun YeSongFilterChips(
    filter: YeSongFilter,
    onFilterChange: (YeSongFilter) -> Unit,
    data: YeSongFilterData,
    modifier: Modifier = Modifier,
    horizontalPadding: Dp = 8.dp,
) {
    val types = remember(data.tags) { YeSongFilter.typesIn(data.tags) }
    val qualities = remember(data.tags) { YeSongFilter.qualitiesIn(data.tags) }
    val sections = remember { YeSections.filter { it.kind == com.lostf1sh.pixelplayeross.data.yetracker.YeSectionKind.TRACKS } }
    val padding = PaddingValues(horizontal = horizontalPadding)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        LazyRow(contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            item(key = "downloaded") {
                FilterChip(
                    selected = filter.downloaded,
                    onClick = { onFilterChange(filter.copy(downloaded = !filter.downloaded)) },
                    label = { Text(stringResource(R.string.ye_filter_downloaded)) },
                    leadingIcon = { Icon(if (filter.downloaded) Icons.Rounded.Check else Icons.Rounded.DownloadDone, contentDescription = null) },
                )
            }
            items(sections, key = { "s-${it.key}" }) { section ->
                val selected = section.label in filter.sections
                FilterChip(
                    selected = selected,
                    onClick = { onFilterChange(filter.toggleSection(section.label)) },
                    label = { Text("${section.emoji} ${section.label}") },
                )
            }
        }
        if (types.isNotEmpty() || qualities.isNotEmpty()) {
            LazyRow(contentPadding = padding, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(types, key = { "t-$it" }) { type ->
                    val selected = type in filter.types
                    FilterChip(
                        selected = selected,
                        onClick = { onFilterChange(filter.toggleType(type)) },
                        label = { Text(type) },
                        leadingIcon = if (selected) ({ Icon(Icons.Rounded.Check, contentDescription = null) }) else null,
                    )
                }
                items(qualities, key = { "q-$it" }) { quality ->
                    val selected = quality in filter.qualities
                    FilterChip(
                        selected = selected,
                        onClick = { onFilterChange(filter.toggleQuality(quality)) },
                        label = { Text(quality) },
                        leadingIcon = if (selected) ({ Icon(Icons.Rounded.Check, contentDescription = null) }) else null,
                    )
                }
            }
        }
    }
}
