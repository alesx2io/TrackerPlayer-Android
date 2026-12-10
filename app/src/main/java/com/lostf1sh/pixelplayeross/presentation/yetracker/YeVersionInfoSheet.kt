package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.yetracker.YeEra
import com.lostf1sh.pixelplayeross.data.yetracker.YeMediaKind
import com.lostf1sh.pixelplayeross.data.yetracker.YeTab
import com.lostf1sh.pixelplayeross.data.yetracker.YeTrack
import com.lostf1sh.pixelplayeross.data.yetracker.YeTrackerRepository
import com.lostf1sh.pixelplayeross.data.yetracker.audioFiles
import com.lostf1sh.pixelplayeross.data.yetracker.mediaFiles
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

@HiltViewModel
class YeVersionInfoViewModel @Inject constructor(val repository: YeTrackerRepository) : ViewModel()

/**
 * Le informazioni della versione in riproduzione (descrizione, date, file, video, link), aperte
 * dal pulsante Info del player. Equivale alla parte sotto il player della versione iOS.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun YeVersionInfoSheet(song: Song, onPlaySong: (Song) -> Unit, onDismiss: () -> Unit) {
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), dragHandle = null) {
        androidx.compose.foundation.layout.Spacer(Modifier.size(20.dp))
        com.lostf1sh.pixelplayeross.utils.YeMatchAppRefreshRate()
        YeVersionInfoContent(
            song = song,
            onPlaySong = onPlaySong,
            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp).verticalScroll(rememberScrollState()).padding(bottom = 32.dp),
        )
    }
}

/**
 * Le informazioni della versione (descrizione, date, file, video, link): nel pannello del pulsante
 * Info oppure sotto il player, scorrendo la pagina verso l'alto come su iOS.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun YeVersionInfoContent(song: Song, onPlaySong: (Song) -> Unit, modifier: Modifier = Modifier) {
    val viewModel: YeVersionInfoViewModel = hiltViewModel()
    val context = LocalContext.current
    var info by remember(song.id) { mutableStateOf<Triple<YeTrack, YeEra, YeTab>?>(null) }
    var loading by remember(song.id) { mutableStateOf(true) }
    LaunchedEffect(song.id) {
        info = viewModel.repository.versionFor(song)
        loading = false
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            Modifier.padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            AsyncImage(
                song.albumArtUriString, null, contentScale = ContentScale.Crop,
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(14.dp)),
            )
            Column(Modifier.weight(1f)) {
                Text(info?.first?.name?.title ?: song.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                info?.first?.name?.credits?.takeIf { it.isNotEmpty() }?.let {
                    Text(it.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(song.album, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        val current = info
        when {
            current != null -> {
                val (track, _, tab) = current
                FlowRow(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    track.quality?.let { MetaPill(it, container = qualityContainer(it)) }
                    (track.availableLength ?: track.releaseType)?.let { MetaPill(it) }
                    track.trackLength?.let { MetaPill(it) }
                    track.bpm?.let { MetaPill("$it BPM") }
                }
                Box(Modifier.padding(start = 0.dp)) {
                    TrackerTrackDetails(
                        track = track,
                        files = track.audioFiles(tab.files),
                        media = track.mediaFiles(tab.files).filter { it.kind != YeMediaKind.AUDIO },
                        onPlayFile = { file ->
                            onPlaySong(viewModel.repository.toSong(track, current.second.name, current.second.coverArt, com.lostf1sh.pixelplayeross.utils.GenreParser.split(song.genre).firstOrNull().orEmpty(), file))
                        },
                        onOpenMedia = { media -> YeMediaViewerActivity.open(context, media, track.name.title) },
                        startPadding = 20.dp,
                    )
                }
            }
            loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { TrackerLoading(Modifier.size(64.dp)) }
            else -> Text(
                stringResource(R.string.ye_no_version_info),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
    }
}
