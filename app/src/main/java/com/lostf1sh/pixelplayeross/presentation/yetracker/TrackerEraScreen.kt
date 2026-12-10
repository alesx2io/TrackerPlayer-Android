package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.material.icons.rounded.Search
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.data.yetracker.YeEra
import com.lostf1sh.pixelplayeross.data.yetracker.statsSummary
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel

@Composable
fun TrackerEraScreen(
    tabKey: String,
    eraIndex: Int,
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: TrackerViewModel = hiltViewModel(),
) {
    LaunchedEffect(tabKey) { viewModel.load(tabKey) }
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val currentSongId = rememberCurrentSongId(playerViewModel)
    val bottomInset = trackerBottomInset(playerViewModel)
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val immersive by viewModel.eraImmersive.collectAsStateWithLifecycle()
    TrackerMessages(viewModel)

    when (val load = tabs[tabKey]) {
        null, TabLoad.Loading -> TrackerLoading()
        is TabLoad.Error -> TrackerError(load.message, onRetry = { viewModel.retry(tabKey) })
        is TabLoad.Ready -> {
            val eras = remember(load.tab) { viewModel.erasFor(tabKey, load.tab) }
            val era = eras.getOrNull(eraIndex)
            if (era == null) {
                TrackerError(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_era_not_found), onRetry = { navController.popBackStack() })
                return
            }
            val items = remember(load.tab, era) { viewModel.itemsFor(tabKey, load.tab, era) }
            val queue = remember(items) { items.mapNotNull { it.song } }
            val listState = rememberLazyListState()
            // Ye Player: ricerca dei brani dentro l'era (nome, titoli alternativi, crediti, note).
            val searchEnabled = rememberYeSearchEnabled(YeSearchPlace.ERA)
            var searching by rememberSaveable(tabKey, eraIndex) { mutableStateOf(false) }
            var query by rememberSaveable(tabKey, eraIndex) { mutableStateOf("") }
            val shownItems = remember(items, query, searching) {
                if (!searching || query.isBlank()) items
                else items.filter { item ->
                    val n = item.track.name
                    yeMatches(query, n.raw, n.title, n.altTitles.joinToString(" "), n.credits.joinToString(" "), item.track.notes, item.track.era)
                }
            }

            val eraColor = parseHexColor(era.color) ?: MaterialTheme.colorScheme.secondaryContainer
            // Aprendo la ricerca la pagina scorre fino al campo, che resta in alto sopra la tastiera;
            // anche scrivendo si torna lì, così i risultati partono subito sotto.
            val density = androidx.compose.ui.platform.LocalDensity.current
            // Il campo si ferma subito sotto la barra di stato (la pagina va da bordo a bordo).
            val topGap = androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(density) + with(density) { 8.dp.roundToPx() }
            LaunchedEffect(searching) { if (searching) listState.animateScrollToItem(1, -topGap) }
            LaunchedEffect(query) { if (searching && listState.firstVisibleItemIndex > 1) listState.scrollToItem(1, -topGap) }

            // Immersiva: i colori della copertina riempiono la pagina; classica: velo del colore dell'era.
            val page: @Composable (@Composable () -> Unit) -> Unit = { body ->
                if (immersive) ImmersiveCoverBackground(era.coverArt, eraColor) { body() }
                else Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) { body() }
            }
            page {
            LazyColumn(
                state = listState,
                // Con la tastiera aperta la lista si accorcia: si può scorrere fino all'ultimo risultato.
                modifier = Modifier.fillMaxSize().imePadding(),
                // Spazio sotto per poter portare il campo di ricerca in alto anche con pochi risultati.
                contentPadding = PaddingValues(bottom = if (searching) maxOf(bottomInset, 640.dp) else bottomInset),
            ) {
                item(key = "header") {
                    EraHeader(
                        era = era,
                        playableCount = queue.size,
                        onBack = { navController.popBackStack() },
                        onPlay = { queue.firstOrNull()?.let { playerViewModel.playSongs(queue, it, era.name) } },
                        onShuffle = { if (queue.isNotEmpty()) playerViewModel.playSongsShuffled(queue, era.name) },
                        downloadButton = { DownloadAllButton(queue, era.name, viewModel) },
                        immersive = immersive,
                        onToggleStyle = { viewModel.setEraImmersive(!immersive) },
                        onSearch = if (searchEnabled) ({ searching = !searching; if (!searching) query = "" }) else null,
                    )
                }
                item(key = "search") {
                    YeFolderSearchField(
                        visible = searching && searchEnabled,
                        query = query,
                        onQueryChange = { query = it },
                        onClose = { searching = false; query = "" },
                    )
                }
                if (searching && query.isNotBlank() && shownItems.isEmpty()) {
                    item(key = "empty") {
                        Text(
                            androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_no_results),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(24.dp),
                        )
                    }
                }
                var lastSubsection: String? = null
                shownItems.forEachIndexed { i, item ->
                    val sub = item.track.subsection
                    if (sub != null && sub != lastSubsection) {
                        item(key = "sub-$i") {
                            Text(
                                sub,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 6.dp),
                            )
                        }
                    }
                    lastSubsection = sub
                    item(key = "t-$i", contentType = "track") {
                        TrackerItemRow(
                            item = item,
                            queue = queue,
                            queueName = era.name,
                            tabKey = tabKey,
                            currentSongId = currentSongId,
                            viewModel = viewModel,
                            playerViewModel = playerViewModel,
                            eraLabel = item.track.era?.takeIf { it != era.name },
                            downloads = downloads,
                        )
                    }
                }
            }
            }
        }
    }
}

@Composable
private fun EraHeader(
    era: YeEra,
    playableCount: Int,
    onBack: () -> Unit,
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    downloadButton: @Composable () -> Unit,
    immersive: Boolean = false,
    onToggleStyle: () -> Unit = {},
    onSearch: (() -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val eraColor = parseHexColor(era.color) ?: scheme.secondaryContainer
    var expanded by rememberSaveable(era.name) { mutableStateOf(false) }

    Box(
        Modifier
            .fillMaxWidth()
            .then(if (immersive) Modifier else Modifier.background(Brush.verticalGradient(listOf(eraColor.copy(alpha = 0.55f), scheme.surface)))),
    ) {
        Column(
            Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                val buttonColors = if (immersive) {
                    IconButtonDefaults.filledTonalIconButtonColors(containerColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.28f), contentColor = androidx.compose.ui.graphics.Color.White)
                } else {
                    IconButtonDefaults.filledTonalIconButtonColors(containerColor = scheme.surfaceContainerHigh.copy(alpha = 0.8f))
                }
                FilledTonalIconButton(
                    onClick = onBack,
                    colors = buttonColors,
                ) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_back)) }
                Spacer(Modifier.weight(1f))
                onSearch?.let {
                    FilledTonalIconButton(onClick = it, colors = buttonColors) {
                        Icon(androidx.compose.material.icons.Icons.Rounded.Search, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_search_songs))
                    }
                }
                // Stile della pagina: immersiva (colori della copertina) o classica.
                FilledTonalIconButton(
                    onClick = onToggleStyle,
                    colors = buttonColors,
                ) {
                    Icon(
                        androidx.compose.material.icons.Icons.Rounded.Palette,
                        contentDescription = androidx.compose.ui.res.stringResource(
                            if (immersive) com.lostf1sh.pixelplayeross.R.string.ye_era_style_classic else com.lostf1sh.pixelplayeross.R.string.ye_era_style_immersive,
                        ),
                    )
                }
            }
            Box(
                Modifier
                    .padding(top = 8.dp)
                    .widthIn(max = 280.dp)
                    .fillMaxWidth(0.72f)
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(36.dp))
                    .background(eraColor),
            ) {
                AsyncImage(era.coverArt, era.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            }
            Spacer(Modifier.height(18.dp))
            Text(era.name, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 16.dp))
            era.aka.forEach {
                Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center, modifier = Modifier.padding(horizontal = 24.dp))
            }
            Spacer(Modifier.height(6.dp))
            Text(
                androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_songs_playable, era.tracks.size, playableCount),
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurfaceVariant,
            )
            statsSummary(era.statsRaw, max = 6).takeIf { it.isNotEmpty() }?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = onPlay,
                    enabled = playableCount > 0,
                    modifier = Modifier.height(56.dp),
                    shape = RoundedCornerShape(20.dp),
                    contentPadding = ButtonDefaults.ContentPadding,
                ) {
                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_play), style = MaterialTheme.typography.titleMedium)
                }
                FilledTonalButton(
                    onClick = onShuffle,
                    enabled = playableCount > 0,
                    modifier = Modifier.height(56.dp),
                    shape = RoundedCornerShape(20.dp),
                ) {
                    Icon(Icons.Rounded.Shuffle, null, modifier = Modifier.size(24.dp))
                    Spacer(Modifier.size(8.dp))
                    Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_shuffle), style = MaterialTheme.typography.titleMedium)
                }
                Box(Modifier.height(56.dp), contentAlignment = Alignment.Center) { downloadButton() }
            }
            if (era.description.isNotBlank() || era.timeline.isNotBlank()) {
                Surface(
                    onClick = { expanded = !expanded },
                    color = scheme.surfaceContainer,
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth().padding(top = 18.dp, bottom = 8.dp),
                ) {
                    Column(Modifier.padding(18.dp).animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            era.description,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (expanded) Int.MAX_VALUE else 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (expanded && era.timeline.isNotBlank()) {
                            Text("Timeline", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(era.timeline, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
