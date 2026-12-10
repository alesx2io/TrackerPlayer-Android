package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ViewList
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.yetracker.YeEra
import com.lostf1sh.pixelplayeross.data.yetracker.YeSectionKind
import com.lostf1sh.pixelplayeross.data.yetracker.YeSections
import com.lostf1sh.pixelplayeross.data.yetracker.YeSyncState
import com.lostf1sh.pixelplayeross.data.yetracker.YeTab
import com.lostf1sh.pixelplayeross.data.yetracker.statsSummary
import com.lostf1sh.pixelplayeross.data.yetracker.yeSectionFor
import com.lostf1sh.pixelplayeross.presentation.components.MiniPlayerHeight
import com.lostf1sh.pixelplayeross.presentation.components.getNavigationBarHeight
import com.lostf1sh.pixelplayeross.presentation.components.resolveNavBarOccupiedHeight
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen
import com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Spazio in fondo per non finire sotto barra di navigazione e mini player. */
@Composable
internal fun trackerBottomInset(playerViewModel: PlayerViewModel): Dp {
    val navBarCompactMode by playerViewModel.navBarCompactMode.collectAsStateWithLifecycle()
    val hasSong by remember(playerViewModel) {
        playerViewModel.stablePlayerState.map { it.currentSong != null }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    return resolveNavBarOccupiedHeight(getNavigationBarHeight(), navBarCompactMode) +
        (if (hasSong) MiniPlayerHeight else 0.dp) + 16.dp
}

@Composable
internal fun rememberCurrentSongId(playerViewModel: PlayerViewModel): String? {
    val id by remember(playerViewModel) {
        playerViewModel.stablePlayerState.map { it.currentSong?.id }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = playerViewModel.stablePlayerState.value.currentSong?.id)
    return id
}

/** Riga di brano collegata al player e al visualizzatore di video/immagini. */
@Composable
internal fun TrackerItemRow(
    item: TrackerItem,
    queue: List<Song>,
    queueName: String,
    tabKey: String,
    currentSongId: String?,
    viewModel: TrackerViewModel,
    playerViewModel: PlayerViewModel,
    eraLabel: String? = null,
    downloads: Map<String, com.lostf1sh.pixelplayeross.data.offline.OfflineDownload> = emptyMap(),
) {
    val context = LocalContext.current
    var addToPlaylist by remember { mutableStateOf(false) }
    if (addToPlaylist && item.song != null) {
        val playlistViewModel: com.lostf1sh.pixelplayeross.presentation.viewmodel.PlaylistViewModel = hiltViewModel()
        val playlistState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        com.lostf1sh.pixelplayeross.presentation.components.PlaylistBottomSheet(
            playlistUiState = playlistState,
            songs = kotlinx.collections.immutable.persistentListOf(item.song),
            onDismiss = { addToPlaylist = false },
            bottomBarHeight = 0.dp,
            playerViewModel = playerViewModel,
            playlistViewModel = playlistViewModel,
        )
    }
    TrackerTrackRow(
        download = item.song?.let { downloads[it.contentUriString] },
        onDownload = { item.song?.let { viewModel.download(listOf(it)) } },
        onAddToPlaylist = { addToPlaylist = true },
        item = item,
        isCurrent = item.song != null && item.song.id == currentSongId,
        eraLabel = eraLabel,
        onPlay = { item.song?.let { playerViewModel.playSongs(queue, it, queueName) } },
        onPlayFile = { file ->
            val song = viewModel.songForFile(tabKey, item, file)
            playerViewModel.playSongs(listOf(song), song, queueName)
        },
        onOpenMedia = { media -> YeMediaViewerActivity.open(context, media, item.track.name.title) },
    )
}

/** Mostra come toast i messaggi del ViewModel (es. "12 brani in download"). */
@Composable
internal fun TrackerMessages(viewModel: TrackerViewModel) {
    val context = LocalContext.current
    LaunchedEffect(viewModel) {
        viewModel.messages.collect { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_SHORT).show() }
    }
}

/** Scarica tutti i brani riproducibili; sopra i 30 chiede conferma. */
@Composable
internal fun DownloadAllButton(songs: List<Song>, label: String, viewModel: TrackerViewModel) {
    var confirm by remember { mutableStateOf(false) }
    FilledTonalIconButton(
        onClick = { if (songs.size > 30) confirm = true else viewModel.download(songs) },
        enabled = songs.isNotEmpty(),
    ) { Icon(Icons.Rounded.Download, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_download_all)) }
    if (confirm) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_download_q, label)) },
            text = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_download_all_desc, songs.size)) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { confirm = false; viewModel.download(songs) }) { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_download)) }
            },
            dismissButton = { androidx.compose.material3.TextButton(onClick = { confirm = false }) { Text(androidx.compose.ui.res.stringResource(android.R.string.cancel)) } },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackerScreen(
    navController: NavController,
    playerViewModel: PlayerViewModel,
    viewModel: TrackerViewModel = hiltViewModel(),
) {
    val selected by viewModel.selected.collectAsStateWithLifecycle()
    val tabs by viewModel.tabs.collectAsStateWithLifecycle()
    val refreshing by viewModel.refreshing.collectAsStateWithLifecycle()
    val manifest by viewModel.manifest.collectAsStateWithLifecycle()
    val syncState by viewModel.syncState.collectAsStateWithLifecycle()
    val viewModes by viewModel.viewModes.collectAsStateWithLifecycle()
    val currentSongId = rememberCurrentSongId(playerViewModel)
    val bottomInset = trackerBottomInset(playerViewModel)
    val viewMode = viewModes[selected] ?: TrackerViewMode.ALBUM
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val extras by viewModel.extras.collectAsStateWithLifecycle()
    val visibleSections by viewModel.visibleSections.collectAsStateWithLifecycle()
    val orderedSections by viewModel.orderedSections.collectAsStateWithLifecycle()
    val hiddenSections by viewModel.hiddenSections.collectAsStateWithLifecycle()
    val gridColumns by viewModel.gridColumns.collectAsStateWithLifecycle()
    TrackerMessages(viewModel)

    var searching by rememberSaveable { mutableStateOf(false) }
    var query by rememberSaveable { mutableStateOf("") }
    // La ricerca scorre migliaia di brani: aspetta che l'utente smetta di scrivere.
    var debouncedQuery by remember { mutableStateOf(query) }
    LaunchedEffect(query) {
        if (query.isNotBlank()) kotlinx.coroutines.delay(250)
        debouncedQuery = query
    }

    val compactSections by viewModel.compactSections.collectAsStateWithLifecycle()
    val sectionScope = rememberCoroutineScope()
    // Sezione chiesta da un'altra schermata (Cerca → Sezioni del Tracker).
    val pendingSection by YeTrackerNav.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingSection) {
        pendingSection?.let { viewModel.select(it); YeTrackerNav.pending.value = null }
    }
    val trackerContext = androidx.compose.ui.platform.LocalContext.current
    remember { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.load(trackerContext) }
    val hiddenHeader by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.hiddenHeader.collectAsStateWithLifecycle()
    var showSectionSheet by remember { mutableStateOf(false) }
    var editSections by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
        TrackerHeader(
            lastUpdated = manifest?.lastUpdated,
            syncState = syncState,
            searching = searching,
            viewMode = viewMode,
            showViewToggle = yeSectionFor(selected).kind == YeSectionKind.TRACKS,
            onToggleView = { viewModel.toggleViewMode(selected) },
            onToggleSearch = { searching = !searching; if (!searching) query = "" },
            onRefresh = viewModel::refresh,
            hiddenButtons = hiddenHeader,
            options = {
                val showToggle = yeSectionFor(selected).kind == YeSectionKind.TRACKS
                TrackerOptionsMenu(
                    columns = gridColumns,
                    onColumns = viewModel::setGridColumns,
                    compact = compactSections,
                    onCompact = viewModel::setCompactSections,
                    onEditSections = { editSections = true; showSectionSheet = true },
                    onSearch = if ("search" in hiddenHeader) ({ searching = !searching; if (!searching) query = "" }) else null,
                    onRefresh = if ("refresh" in hiddenHeader) viewModel::refresh else null,
                    onToggleView = if ("view" in hiddenHeader && showToggle) ({ viewModel.toggleViewMode(selected) }) else null,
                    toggleViewLabel = androidx.compose.ui.res.stringResource(
                        if (viewMode == TrackerViewMode.ALBUM) com.lostf1sh.pixelplayeross.R.string.ye_show_list else com.lostf1sh.pixelplayeross.R.string.ye_show_albums
                    ),
                )
            },
        )
        AnimatedVisibility(searching) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_search_in, yeSectionFor(selected).label)) },
                singleLine = true,
                shape = RoundedCornerShape(28.dp),
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }
        val counts = manifest?.tabs?.mapValues { it.value.count } ?: emptyMap()
        SectionSelector(
            sections = visibleSections,
            selected = selected,
            counts = counts,
            compact = compactSections,
            onSelect = viewModel::select,
            onOpenSheet = { showSectionSheet = true },
            onEdit = { editSections = true; showSectionSheet = true },
            onShowTabs = { viewModel.setCompactSections(false) },
        )
        if (showSectionSheet) {
            SectionSheet(
                sections = visibleSections,
                selected = selected,
                counts = counts,
                compact = compactSections,
                onCompactChange = viewModel::setCompactSections,
                onSelect = { viewModel.select(it); showSectionSheet = false },
                onDismiss = { showSectionSheet = false; editSections = false },
                editing = editSections,
                onEditingChange = { editSections = it },
                editor = {
                    SectionsEditor(
                        sections = orderedSections,
                        hidden = hiddenSections,
                        counts = counts,
                        onMove = viewModel::moveSection,
                        onToggle = viewModel::setSectionHidden,
                        onReset = viewModel::resetSections,
                    )
                },
            )
        }

        AnimatedContent(
            targetState = selected to viewMode,
            label = "trackerSection",
            modifier = Modifier.weight(1f),
            // Dissolvenza semplice: niente ingrandimento né animazione della dimensione, che
            // ridisegnavano due griglie intere a ogni fotogramma durante il cambio di sezione.
            transitionSpec = {
                androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(200, delayMillis = 40)) togetherWith
                    androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(120)) using
                    androidx.compose.animation.SizeTransform(clip = false) { _, _ -> androidx.compose.animation.core.snap() }
            },
        ) { (key, mode) ->
            val kind = yeSectionFor(key).kind
            if (kind != YeSectionKind.TRACKS) {
                when (val extra = extras[key]) {
                    null, ExtraLoad.Loading -> TrackerLoading()
                    is ExtraLoad.Error -> TrackerError(extra.message, onRetry = { viewModel.retry(key) })
                    is ExtraLoad.Ready -> TrackerExtraSection(kind, extra.data, debouncedQuery, bottomInset)
                }
                return@AnimatedContent
            }
            // Dal caricamento alla griglia con una dissolvenza (prima compariva di colpo).
            AnimatedContent(
                targetState = tabs[key],
                contentKey = { it?.let { state -> state::class } },
                transitionSpec = {
                    androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)) togetherWith
                        androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(90))
                },
                label = "trackerLoad",
            ) { load ->
            when (load) {
                null, TabLoad.Loading -> TrackerLoading()
                is TabLoad.Error -> TrackerError(load.message, onRetry = { viewModel.retry(key) })
                is TabLoad.Ready -> PullToRefreshBox(
                    isRefreshing = refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    val eras = remember(load.tab) { viewModel.erasFor(key, load.tab) }
                    when {
                        debouncedQuery.isNotBlank() -> SearchResults(viewModel, playerViewModel, key, load.tab, debouncedQuery, currentSongId, bottomInset, downloads)
                        mode == TrackerViewMode.LIST -> SectionList(viewModel, playerViewModel, key, load.tab, eras, currentSongId, bottomInset, downloads)
                        else -> {
                            // Riproduci/Casuale per tutta la sezione: la coda si prepara fuori dal
                            // thread principale (Unreleased ha migliaia di brani).
                            val label = yeSectionFor(key).label
                            val playSection: (Boolean) -> Unit = { shuffle ->
                                sectionScope.launch {
                                    val queue = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                                        eras.flatMap { era -> viewModel.itemsFor(key, load.tab, era).mapNotNull { it.song } }
                                    }
                                    if (queue.isEmpty()) return@launch
                                    if (shuffle) playerViewModel.playSongsShuffled(queue, label)
                                    else playerViewModel.playSongs(queue, queue.first(), label)
                                }
                            }
                            EraSquareGrid(
                                eras, gridColumns, bottomInset,
                                onPlay = { playSection(false) },
                                onShuffle = { playSection(true) },
                            ) { index ->
                                navController.navigate(Screen.TrackerEra.createRoute(key, index))
                            }
                        }
                    }
                }
            }
            }
        }
    }
}

/** Fila di schede scorrevoli oppure selettore compatto con la sezione corrente. */
@Composable
private fun SectionSelector(
    sections: List<com.lostf1sh.pixelplayeross.data.yetracker.YeSection>,
    selected: String,
    counts: Map<String, Int>,
    compact: Boolean,
    onSelect: (String) -> Unit,
    onOpenSheet: () -> Unit,
    onEdit: () -> Unit = onOpenSheet,
    onShowTabs: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    if (compact) {
        val section = yeSectionFor(selected)
        // Menu a tendina che si apre dal pulsante stesso (prima era un pannello dal basso).
        var menuOpen by remember { mutableStateOf(false) }
        Box {
        Surface(
            onClick = { menuOpen = true },
            shape = RoundedCornerShape(20.dp),
            color = scheme.primaryContainer,
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
        ) {
            Row(Modifier.padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${section.emoji}  ${section.label}", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = scheme.onPrimaryContainer)
                counts[section.key]?.let {
                    Text("  · $it", style = MaterialTheme.typography.titleMedium, color = scheme.onPrimaryContainer.copy(alpha = 0.7f))
                }
                Icon(Icons.Rounded.ArrowDropDown, androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_change_section), tint = scheme.onPrimaryContainer, modifier = Modifier.padding(start = 6.dp))
            }
        }
        androidx.compose.material3.DropdownMenu(
            expanded = menuOpen,
            onDismissRequest = { menuOpen = false },
            shape = RoundedCornerShape(20.dp),
            offset = androidx.compose.ui.unit.DpOffset(20.dp, 4.dp),
            modifier = Modifier.heightIn(max = 520.dp),
        ) {
            com.lostf1sh.pixelplayeross.utils.YeMatchAppRefreshRate()
            sections.forEach { item ->
                val isSelected = item.key == selected
                androidx.compose.material3.DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(item.label, fontWeight = if (isSelected) FontWeight.Bold else null)
                            counts[item.key]?.let {
                                Text("  $it", style = MaterialTheme.typography.labelMedium, color = scheme.onSurfaceVariant)
                            }
                        }
                    },
                    leadingIcon = { Text(item.emoji, style = MaterialTheme.typography.titleMedium) },
                    trailingIcon = if (isSelected) ({ Icon(Icons.Rounded.Check, null, tint = scheme.primary) }) else null,
                    onClick = {
                        menuOpen = false
                        if (!isSelected) onSelect(item.key)
                    },
                )
            }
            androidx.compose.material3.HorizontalDivider(Modifier.padding(vertical = 6.dp))
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_sections_edit)) },
                onClick = { menuOpen = false; onEdit() },
            )
            androidx.compose.material3.DropdownMenuItem(
                text = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_sections_tabs)) },
                onClick = { menuOpen = false; onShowTabs() },
            )
        }
        }
        return
    }
    val chipsState = rememberLazyListState()
    LaunchedEffect(selected) {
        val index = sections.indexOfFirst { it.key == selected }.coerceAtLeast(0)
        chipsState.animateScrollToItem((index - 1).coerceAtLeast(0))
    }
    LazyRow(
        state = chipsState,
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        items(sections, key = { it.key }) { section ->
            val count = counts[section.key]
            FilterChip(
                selected = section.key == selected,
                onClick = { onSelect(section.key) },
                label = { Text(if (count != null) "${section.emoji}  ${section.label} · $count" else "${section.emoji}  ${section.label}") },
                shape = RoundedCornerShape(16.dp),
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = scheme.primaryContainer,
                    selectedLabelColor = scheme.onPrimaryContainer,
                ),
            )
        }
        item(key = "all") {
            FilledTonalIconButton(onClick = onOpenSheet) { Icon(Icons.Rounded.Apps, androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_all_sections)) }
        }
    }
}

/** Elenco delle sezioni visibili; "Modifica" apre l'editor per nasconderle e riordinarle. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SectionSheet(
    sections: List<com.lostf1sh.pixelplayeross.data.yetracker.YeSection>,
    selected: String,
    counts: Map<String, Int>,
    compact: Boolean,
    onCompactChange: (Boolean) -> Unit,
    onSelect: (String) -> Unit,
    onDismiss: () -> Unit,
    editing: Boolean,
    onEditingChange: (Boolean) -> Unit,
    editor: @Composable () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val sheetScope = rememberCoroutineScope()
    // Prima si chiude il pannello, poi si cambia sezione: costruire la nuova griglia mentre il
    // pannello scende faceva saltare dei fotogrammi proprio durante l'animazione.
    val selectAfterClose: (String) -> Unit = { key ->
        if (key == selected) {
            sheetScope.launch { sheetState.hide() }.invokeOnCompletion { onDismiss() }
        } else {
            sheetScope.launch { sheetState.hide() }.invokeOnCompletion { onSelect(key) }
        }
    }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        // Niente maniglia: tenendola premuta compariva l'etichetta "Drag handle" con l'evidenziazione.
        dragHandle = null,
    ) {
        androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
        com.lostf1sh.pixelplayeross.utils.YeMatchAppRefreshRate()
        Row(
            Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_sections),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.TextButton(onClick = { onEditingChange(!editing) }) {
                Text(
                    androidx.compose.ui.res.stringResource(
                        if (editing) com.lostf1sh.pixelplayeross.R.string.ye_done else com.lostf1sh.pixelplayeross.R.string.ye_edit,
                    ),
                    fontWeight = if (editing) FontWeight.Bold else null,
                )
            }
        }
        // Altezza fissa: prima il pannello cambiava altezza mentre saliva (l'elenco si misurava
        // durante l'animazione), così si fermava un attimo e poi ripartiva per gli ultimi pixel.
        val listHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.72f).dp
        AnimatedContent(targetState = editing, label = "sectionsEdit", modifier = Modifier.fillMaxWidth().height(listHeight)) { isEditing ->
            if (isEditing) {
                editor()
                return@AnimatedContent
            }
            LazyColumn(contentPadding = PaddingValues(bottom = 24.dp)) {
                val groups = listOf(
                    com.lostf1sh.pixelplayeross.R.string.ye_group_songs to sections.filter { it.kind == YeSectionKind.TRACKS },
                    com.lostf1sh.pixelplayeross.R.string.ye_group_archive to sections.filter { it.kind != YeSectionKind.TRACKS },
                ).filter { it.second.isNotEmpty() }
                groups.forEach { (title, groupSections) ->
                    item(key = "t-$title") {
                        Text(
                            androidx.compose.ui.res.stringResource(title),
                            style = MaterialTheme.typography.labelLarge,
                            color = scheme.primary,
                            modifier = Modifier.padding(start = 24.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                    items(groupSections, key = { it.key }) { section ->
                        val isSelected = section.key == selected
                        androidx.compose.material3.ListItem(
                            modifier = Modifier
                                .padding(horizontal = 12.dp)
                                .clip(RoundedCornerShape(20.dp))
                                .clickable { selectAfterClose(section.key) },
                            leadingContent = { Text(section.emoji, style = MaterialTheme.typography.titleLarge) },
                            headlineContent = { Text(section.label, fontWeight = if (isSelected) FontWeight.Bold else null) },
                            supportingContent = counts[section.key]?.let { n -> { Text(sectionCountText(section, n)) } },
                            trailingContent = if (isSelected) ({ Icon(Icons.Rounded.Check, null, tint = scheme.primary) }) else null,
                            colors = androidx.compose.material3.ListItemDefaults.colors(
                                containerColor = if (isSelected) scheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent,
                            ),
                        )
                    }
                }
                item(key = "style") {
                    androidx.compose.material3.HorizontalDivider(Modifier.padding(horizontal = 24.dp, vertical = 12.dp))
                    androidx.compose.material3.ListItem(
                        modifier = Modifier.padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).clickable { onCompactChange(!compact) },
                        headlineContent = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_sections_compact)) },
                        supportingContent = { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_sections_compact_desc)) },
                        trailingContent = { androidx.compose.material3.Switch(checked = compact, onCheckedChange = onCompactChange) },
                        colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = androidx.compose.ui.graphics.Color.Transparent),
                    )
                }
            }
        }
    }
}

@Composable
private fun TrackerHeader(
    lastUpdated: String?,
    syncState: YeSyncState,
    searching: Boolean,
    viewMode: TrackerViewMode,
    showViewToggle: Boolean,
    onToggleView: () -> Unit,
    onToggleSearch: () -> Unit,
    onRefresh: () -> Unit,
    hiddenButtons: Set<String> = emptySet(),
    options: @Composable () -> Unit = {},
) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 20.dp, end = 12.dp, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text("Ye Tracker", style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.Bold)
            val status = when (syncState) {
                is YeSyncState.Syncing -> androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_syncing, syncState.section, syncState.index + 1, syncState.total)
                is YeSyncState.Failed -> androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_sync_failed)
                else -> lastUpdated?.let { androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_updated_at, it.replace('T', ' ').removeSuffix("Z").dropLast(3)) }
            }
            status?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (showViewToggle && "view" !in hiddenButtons) {
            FilledTonalIconButton(onClick = onToggleView) {
                Icon(
                    if (viewMode == TrackerViewMode.ALBUM) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView,
                    contentDescription = androidx.compose.ui.res.stringResource(if (viewMode == TrackerViewMode.ALBUM) com.lostf1sh.pixelplayeross.R.string.ye_show_list else com.lostf1sh.pixelplayeross.R.string.ye_show_albums),
                )
            }
        }
        // Con la ricerca aperta il pulsante resta, per poterla chiudere.
        if ("search" !in hiddenButtons || searching) FilledTonalIconButton(onClick = onToggleSearch) {
            Icon(if (searching) Icons.Rounded.Close else Icons.Rounded.Search, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.search))
        }
        if ("refresh" !in hiddenButtons) FilledTonalIconButton(onClick = onRefresh) { Icon(Icons.Rounded.Refresh, contentDescription = androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_refresh)) }
        options()
    }
}

@Composable
private fun EraGrid(eras: List<YeEra>, bottomInset: Dp, onEra: (Int) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 160.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = bottomInset),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Text(
                "${eras.size} ere · ${eras.sumOf { it.tracks.size }} brani",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        itemsIndexed(eras, key = { i, e -> "$i-${e.name}" }) { index, era ->
            EraCard(era, onClick = { onEra(index) })
        }
    }
}

@Composable
private fun EraCard(era: YeEra, onClick: () -> Unit) {
    val eraColor = parseHexColor(era.color) ?: MaterialTheme.colorScheme.secondaryContainer
    val textColor = parseHexColor(era.textColor) ?: MaterialTheme.colorScheme.onSecondaryContainer
    Surface(onClick = onClick, shape = RoundedCornerShape(28.dp), color = eraColor) {
        Box(Modifier.fillMaxWidth().aspectRatio(0.82f)) {
            Text(
                era.name.take(2).uppercase(),
                style = MaterialTheme.typography.displayMedium,
                color = textColor,
                modifier = Modifier.align(Alignment.Center),
            )
            AsyncImage(
                model = era.coverArt,
                contentDescription = era.name,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .background(Brush.verticalGradient(listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f))))
                    .padding(start = 14.dp, end = 14.dp, top = 36.dp, bottom = 14.dp),
            ) {
                Column {
                    Text(era.name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    val stats = statsSummary(era.statsRaw, max = 2).ifEmpty { "${era.tracks.size} brani" }
                    Text(stats, style = MaterialTheme.typography.labelSmall, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** Modalità elenco: tutti i brani della sezione, uno dopo l'altro, con le ere come separatori. */
@Composable
private fun SectionList(
    viewModel: TrackerViewModel,
    playerViewModel: PlayerViewModel,
    tabKey: String,
    tab: YeTab,
    eras: List<YeEra>,
    currentSongId: String?,
    bottomInset: Dp,
    downloads: Map<String, com.lostf1sh.pixelplayeross.data.offline.OfflineDownload>,
) {
    val label = yeSectionFor(tabKey).label
    val groups = remember(tab, eras) { eras.map { era -> era to viewModel.itemsFor(tabKey, tab, era) } }
    val queue = remember(groups) { groups.flatMap { (_, items) -> items.mapNotNull { it.song } } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset)) {
        item(key = "actions") {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Button(
                    onClick = { queue.firstOrNull()?.let { playerViewModel.playSongs(queue, it, label) } },
                    enabled = queue.isNotEmpty(),
                    shape = RoundedCornerShape(18.dp),
                ) { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_play)) }
                FilledTonalButton(
                    onClick = { if (queue.isNotEmpty()) playerViewModel.playSongsShuffled(queue, label) },
                    enabled = queue.isNotEmpty(),
                    shape = RoundedCornerShape(18.dp),
                ) { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_shuffle)) }
                DownloadAllButton(queue, label, viewModel)
                Text(
                    androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_songs_playable, groups.sumOf { it.second.size }, queue.size),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                )
            }
        }
        groups.forEachIndexed { g, (era, items) ->
            item(key = "era-$g", contentType = "era") { EraListHeader(era) }
            var lastSub: String? = null
            items.forEachIndexed { i, item ->
                val sub = item.track.subsection
                if (sub != null && sub != lastSub) {
                    item(key = "sub-$g-$i", contentType = "sub") {
                        Text(
                            sub,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(start = 24.dp, top = 8.dp, bottom = 2.dp),
                        )
                    }
                }
                lastSub = sub
                item(key = "t-$g-$i", contentType = "track") {
                    TrackerItemRow(item, queue, label, tabKey, currentSongId, viewModel, playerViewModel, downloads = downloads)
                }
            }
        }
    }
}

@Composable
private fun EraListHeader(era: YeEra) {
    val eraColor = parseHexColor(era.color) ?: MaterialTheme.colorScheme.secondaryContainer
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(16.dp)).background(eraColor)) {
            AsyncImage(era.coverArt, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column {
            Text(era.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_count_songs, era.tracks.size), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun SearchResults(
    viewModel: TrackerViewModel,
    playerViewModel: PlayerViewModel,
    tabKey: String,
    tab: YeTab,
    query: String,
    currentSongId: String?,
    bottomInset: Dp,
    downloads: Map<String, com.lostf1sh.pixelplayeross.data.offline.OfflineDownload>,
) {
    val results = remember(tab, query) { viewModel.search(tabKey, tab, query) }
    if (results.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_no_results)) }
        return
    }
    val queue = remember(results) { results.mapNotNull { it.song } }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = bottomInset)) {
        item {
            Text(androidx.compose.ui.res.stringResource(com.lostf1sh.pixelplayeross.R.string.ye_results, results.size), style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        }
        items(results.size, contentType = { "track" }) { i ->
            val item = results[i]
            TrackerItemRow(item, queue, "Ricerca: $query", tabKey, currentSongId, viewModel, playerViewModel, eraLabel = item.era.name, downloads = downloads)
        }
    }
}
