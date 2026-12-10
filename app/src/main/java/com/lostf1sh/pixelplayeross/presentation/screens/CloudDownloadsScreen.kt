package com.lostf1sh.pixelplayeross.presentation.screens

import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Search
import android.text.format.Formatter
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.material.icons.rounded.Add
import kotlinx.coroutines.launch
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Deselect
import androidx.compose.material.icons.rounded.Close
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SaveAlt
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.offline.OfflineDownload
import com.lostf1sh.pixelplayeross.data.offline.OfflineDownloadStatus
import com.lostf1sh.pixelplayeross.presentation.components.MiniPlayerHeight
import com.lostf1sh.pixelplayeross.presentation.viewmodel.CloudDownloadsViewModel

@Composable
fun CloudDownloadsScreen(
    onBack: () -> Unit,
    playerViewModel: com.lostf1sh.pixelplayeross.presentation.viewmodel.PlayerViewModel,
    viewModel: CloudDownloadsViewModel = hiltViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val exportFolder by viewModel.exportFolder.collectAsStateWithLifecycle(initialValue = null)
    val queueingAll by viewModel.queueingAll.collectAsStateWithLifecycle()
    val wifiOnly by viewModel.wifiOnly.collectAsStateWithLifecycle()
    val subfolders by viewModel.subfolders.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var confirmDownloadAll by rememberSaveable { mutableStateOf(false) }
    // Ye Player: selezione multipla (pressione lunga), eliminazione e aggiunta a playlist.
    var selectedIds by rememberSaveable { mutableStateOf(emptySet<String>()) }
    val selecting = selectedIds.isNotEmpty()
    var confirmDeleteSelected by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteAll by rememberSaveable { mutableStateOf(false) }
    var playlistSongs by androidx.compose.runtime.remember { mutableStateOf<List<com.lostf1sh.pixelplayeross.data.model.Song>?>(null) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val allDownloads = state.active + state.failed + state.completed
    // Se un download selezionato sparisce (eliminato altrove) esce dalla selezione.
    LaunchedEffect(allDownloads) {
        val ids = allDownloads.mapTo(HashSet()) { it.downloadId }
        if (selectedIds.any { it !in ids }) selectedIds = selectedIds.filterTo(HashSet()) { it in ids }
    }
    androidx.activity.compose.BackHandler(enabled = selecting) { selectedIds = emptySet() }
    val toggle: (OfflineDownload) -> Unit = { d ->
        selectedIds = if (d.downloadId in selectedIds) selectedIds - d.downloadId else selectedIds + d.downloadId
    }
    // Ye Player: ricerca tra i download.
    val yeSearchEnabled = com.lostf1sh.pixelplayeross.presentation.yetracker.rememberYeSearchEnabled(
        com.lostf1sh.pixelplayeross.presentation.yetracker.YeSearchPlace.DOWNLOADS
    )
    var yeSearching by rememberSaveable { mutableStateOf(false) }
    var yeQuery by rememberSaveable { mutableStateOf("") }
    val yeFilter: (List<OfflineDownload>) -> List<OfflineDownload> = { list ->
        if (yeSearching && yeQuery.isNotBlank()) list.filter {
            com.lostf1sh.pixelplayeross.presentation.yetracker.yeMatches(yeQuery, it.title, it.sourceUri.substringAfterLast('/'))
        } else list
    }
    val folderPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri?.let(viewModel::selectExportFolder)
    }
    LaunchedEffect(viewModel, context) {
        viewModel.feedback.collect { feedback ->
            val text = feedback.count?.let { context.getString(feedback.message, it) }
                ?: context.getString(feedback.message)
            Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
        }
    }

    if (confirmDownloadAll) {
        AlertDialog(
            onDismissRequest = { confirmDownloadAll = false },
            title = { Text(stringResource(R.string.cloud_download_all_title)) },
            text = { Text(stringResource(R.string.cloud_download_all_description)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDownloadAll = false
                    viewModel.downloadAll()
                }) { Text(stringResource(R.string.cloud_download_all_action)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmDownloadAll = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    if (confirmDeleteSelected || confirmDeleteAll) {
        val targets = if (confirmDeleteAll) allDownloads else allDownloads.filter { it.downloadId in selectedIds }
        val bytes = targets.sumOf { it.bytesDownloaded.coerceAtLeast(0L) }
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false; confirmDeleteAll = false },
            title = {
                Text(
                    if (confirmDeleteAll) stringResource(R.string.ye_downloads_delete_all_q)
                    else androidx.compose.ui.res.pluralStringResource(R.plurals.ye_downloads_delete_selected_q, targets.size, targets.size)
                )
            },
            text = {
                Text(
                    stringResource(
                        R.string.ye_downloads_delete_body,
                        androidx.compose.ui.res.pluralStringResource(R.plurals.ye_songs_count, targets.size, targets.size),
                        Formatter.formatShortFileSize(context, bytes),
                    )
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.removeMany(targets)
                    selectedIds = emptySet()
                    confirmDeleteSelected = false
                    confirmDeleteAll = false
                }) {
                    Text(
                        stringResource(if (confirmDeleteAll) R.string.ye_downloads_delete_all else R.string.ye_delete),
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteSelected = false; confirmDeleteAll = false }) {
                    Text(stringResource(android.R.string.cancel))
                }
            }
        )
    }

    playlistSongs?.let { songs ->
        val playlistViewModel: com.lostf1sh.pixelplayeross.presentation.viewmodel.PlaylistViewModel = hiltViewModel()
        val playlistState by playlistViewModel.uiState.collectAsStateWithLifecycle()
        com.lostf1sh.pixelplayeross.presentation.components.PlaylistBottomSheet(
            playlistUiState = playlistState,
            songs = kotlinx.collections.immutable.persistentListOf<com.lostf1sh.pixelplayeross.data.model.Song>().addAll(songs),
            onDismiss = { playlistSongs = null; selectedIds = emptySet() },
            bottomBarHeight = 0.dp,
            playerViewModel = playerViewModel,
            playlistViewModel = playlistViewModel,
        )
    }

    Scaffold(
        bottomBar = {
            androidx.compose.animation.AnimatedVisibility(
                visible = selecting,
                enter = androidx.compose.animation.slideInVertically { it } + androidx.compose.animation.fadeIn(),
                exit = androidx.compose.animation.slideOutVertically { it } + androidx.compose.animation.fadeOut(),
            ) {
                DownloadsSelectionBar(
                    modifier = Modifier.padding(bottom = MiniPlayerHeight + 8.dp),
                    onAddToPlaylist = {
                        val chosen = allDownloads.filter { it.downloadId in selectedIds }
                        scope.launch {
                            val songs = viewModel.songsFor(chosen)
                            if (songs.isEmpty()) {
                                Toast.makeText(context, context.getString(R.string.ye_downloads_no_library_songs), Toast.LENGTH_SHORT).show()
                            } else {
                                playlistSongs = songs
                            }
                        }
                    },
                    onDelete = { confirmDeleteSelected = true },
                )
            }
        },
        topBar = {
            if (selecting) {
                TopAppBar(
                    title = {
                        Text(
                            androidx.compose.ui.res.pluralStringResource(R.plurals.ye_selected_count, selectedIds.size, selectedIds.size),
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        FilledTonalIconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.ye_cancel_selection))
                        }
                    },
                    actions = {
                        val allSelected = selectedIds.size == allDownloads.size
                        IconButton(onClick = {
                            selectedIds = if (allSelected) emptySet() else allDownloads.mapTo(HashSet()) { it.downloadId }
                        }) {
                            Icon(
                                if (allSelected) Icons.Rounded.Deselect else Icons.Rounded.SelectAll,
                                contentDescription = stringResource(if (allSelected) R.string.ye_deselect_all else R.string.ye_select_all)
                            )
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                )
                return@Scaffold
            }
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.cloud_downloads_title),
                        fontWeight = FontWeight.Bold
                    )
                },
                navigationIcon = {
                    FilledTonalIconButton(
                        onClick = onBack,
                        colors = IconButtonDefaults.filledTonalIconButtonColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerHighest
                        )
                    ) {
                        Icon(
                            Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.auth_cd_back)
                        )
                    }
                },
                actions = {
                    if (yeSearchEnabled) {
                        androidx.compose.material3.IconButton(onClick = { yeSearching = !yeSearching; if (!yeSearching) yeQuery = "" }) {
                            Icon(androidx.compose.material.icons.Icons.Rounded.Search, contentDescription = stringResource(R.string.ye_search_songs))
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                )
            )
        }
    ) { scaffoldPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background),
            contentPadding = PaddingValues(
                start = 16.dp,
                top = scaffoldPadding.calculateTopPadding() + 12.dp,
                end = 16.dp,
                bottom = MiniPlayerHeight + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                com.lostf1sh.pixelplayeross.presentation.yetracker.YeFolderSearchField(
                    visible = yeSearching && yeSearchEnabled,
                    query = yeQuery,
                    onQueryChange = { yeQuery = it },
                    onClose = { yeSearching = false; yeQuery = "" },
                )
            }
            item {
                StorageSummaryCard(
                    usedBytes = state.usedBytes,
                    completedCount = state.completed.size,
                    totalCount = state.totalCount
                )
            }

            item {
                Button(
                    onClick = { confirmDownloadAll = true },
                    enabled = !queueingAll,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.Download, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        stringResource(
                            if (queueingAll) R.string.cloud_download_queueing
                            else R.string.cloud_download_all_action
                        )
                    )
                }
            }

            if (allDownloads.isNotEmpty()) {
                item {
                    androidx.compose.material3.FilledTonalButton(
                        onClick = { confirmDeleteAll = true },
                        modifier = Modifier.fillMaxWidth(),
                        colors = androidx.compose.material3.ButtonDefaults.filledTonalButtonColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(R.string.ye_downloads_delete_all))
                    }
                }
            }

            item {
                ExportFolderCard(
                    folderName = exportFolder?.name,
                    onChoose = { folderPicker.launch(exportFolder?.uri) },
                    onClear = viewModel::clearExportFolder
                )
            }

            item {
                YeDownloadOptionsCard(
                    wifiOnly = wifiOnly,
                    onWifiOnly = viewModel::setWifiOnly,
                    subfolders = subfolders,
                    onSubfolders = viewModel::setSubfolders,
                )
            }

            if (state.totalCount == 0) {
                item { DownloadsEmptyState() }
            }

            if (state.active.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(R.string.cloud_downloads_active_section),
                        count = state.active.size
                    )
                }
                items(yeFilter(state.active), key = OfflineDownload::downloadId) { download ->
                    DownloadItemCard(
                        download = download,
                        onRemove = { viewModel.remove(download) },
                        selecting = selecting,
                        selected = download.downloadId in selectedIds,
                        onToggleSelect = { toggle(download) },
                    )
                }
            }

            if (state.failed.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(R.string.cloud_downloads_failed_section),
                        count = state.failed.size
                    )
                }
                items(yeFilter(state.failed), key = OfflineDownload::downloadId) { download ->
                    DownloadItemCard(
                        download = download,
                        onRemove = { viewModel.remove(download) },
                        onRetry = { viewModel.retry(download) },
                        selecting = selecting,
                        selected = download.downloadId in selectedIds,
                        onToggleSelect = { toggle(download) },
                    )
                }
            }

            if (state.completed.isNotEmpty()) {
                item {
                    SectionHeader(
                        title = stringResource(R.string.cloud_downloads_completed_section),
                        count = state.completed.size
                )
                }
                items(yeFilter(state.completed), key = OfflineDownload::downloadId) { download ->
                    DownloadItemCard(
                        download = download,
                        onRemove = { viewModel.remove(download) },
                        onExport = if (exportFolder != null && download.localPath != null) {
                            { viewModel.export(download) }
                        } else null,
                        selecting = selecting,
                        selected = download.downloadId in selectedIds,
                        onToggleSelect = { toggle(download) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ExportFolderCard(
    folderName: String?,
    onChoose: () -> Unit,
    onClear: () -> Unit
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(
            modifier = Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text("Cartella dei download", style = MaterialTheme.typography.titleMedium)
            Text(
                "I brani di Ye Tracker vengono salvati qui con il nome usato dal tracker " +
                    "(es. \"⭐ Dream Come True.mp3\") e si riproducono dal file. Senza una cartella " +
                    "restano nella memoria privata dell'app.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (folderName != null) {
                Text(
                    "Cartella: $folderName",
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            OutlinedButton(onClick = onChoose) {
                Text(if (folderName == null) "Scegli cartella" else "Cambia cartella")
            }
            if (folderName != null) {
                TextButton(onClick = onClear) { Text("Usa la memoria dell'app") }
            }
        }
    }
}

@Composable
private fun YeDownloadOptionsCard(
    wifiOnly: Boolean,
    onWifiOnly: (Boolean) -> Unit,
    subfolders: Boolean,
    onSubfolders: (Boolean) -> Unit,
) {
    ElevatedCard(modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
        Column(Modifier.padding(vertical = 8.dp)) {
            Text(
                "Opzioni",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 12.dp, bottom = 4.dp)
            )
            androidx.compose.material3.ListItem(
                headlineContent = { Text("Solo con Wi-Fi") },
                supportingContent = { Text("I download partono solo su reti non a consumo") },
                trailingContent = { androidx.compose.material3.Switch(checked = wifiOnly, onCheckedChange = onWifiOnly) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
            )
            androidx.compose.material3.ListItem(
                headlineContent = { Text("Sottocartelle Sezione/Era") },
                supportingContent = { Text("Es. Best Of/Graduation/⭐ Brano.mp3; disattivato salva tutto nella cartella") },
                trailingContent = { androidx.compose.material3.Switch(checked = subfolders, onCheckedChange = onSubfolders) },
                colors = androidx.compose.material3.ListItemDefaults.colors(containerColor = Color.Transparent),
            )
        }
    }
}

@Composable
private fun StorageSummaryCard(usedBytes: Long, completedCount: Int, totalCount: Int) {
    val context = LocalContext.current
    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(28.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(56.dp)
                    .background(MaterialTheme.colorScheme.primary, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Storage,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onPrimary
                )
            }
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(R.string.cloud_downloads_storage_used),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = Formatter.formatShortFileSize(context, usedBytes),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = stringResource(
                        R.string.cloud_downloads_storage_summary,
                        completedCount,
                        totalCount
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.72f)
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int) {
    Text(
        text = stringResource(R.string.cloud_downloads_section_count, title, count),
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.padding(start = 8.dp, top = 8.dp)
    )
}

@Composable
private fun DownloadItemCard(
    download: OfflineDownload,
    onRemove: () -> Unit,
    onRetry: (() -> Unit)? = null,
    onExport: (() -> Unit)? = null,
    selecting: Boolean = false,
    selected: Boolean = false,
    onToggleSelect: () -> Unit = {},
) {
    val context = LocalContext.current
    val visual = download.status.visual()
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(22.dp))
            // Pressione lunga: inizia la selezione; durante la selezione un tocco aggiunge o toglie.
            .combinedClickable(
                onClick = { if (selecting) onToggleSelect() },
                onLongClick = {
                    haptic.performHapticFeedback(androidx.compose.ui.hapticfeedback.HapticFeedbackType.LongPress)
                    onToggleSelect()
                },
            ),
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (selected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
        )
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(visual.containerColor(), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                if (selecting) {
                    Icon(
                        imageVector = if (selected) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
                        contentDescription = null,
                        tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = null,
                        tint = visual.contentColor()
                    )
                }
            }
            Spacer(Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = download.title.ifBlank {
                        stringResource(R.string.cloud_downloads_unknown_track)
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (download.provider.equals("yetracker", ignoreCase = true)) "Ye Tracker"
                        else download.provider.replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = statusText(download, context),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (download.status == OfflineDownloadStatus.FAILED) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (download.status == OfflineDownloadStatus.DOWNLOADING) {
                    Spacer(Modifier.height(8.dp))
                    val progress = download.progress
                    if (progress != null) {
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
            if (selecting) return@Row
            onRetry?.let {
                IconButton(onClick = it) {
                    Icon(
                        Icons.Rounded.Refresh,
                        contentDescription = stringResource(R.string.cloud_download_retry),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }
            onExport?.let {
                IconButton(onClick = it) {
                    Icon(
                        Icons.Rounded.SaveAlt,
                        contentDescription = stringResource(R.string.cloud_download_export_copy)
                    )
                }
            }
            IconButton(onClick = onRemove) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.cloud_remove_download),
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}

/** Azioni sui download selezionati, sopra il mini player. */
@Composable
private fun DownloadsSelectionBar(onAddToPlaylist: () -> Unit, onDelete: () -> Unit, modifier: Modifier = Modifier) {
    androidx.compose.material3.Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp),
        shape = RoundedCornerShape(28.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
    ) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
            TextButton(onClick = onAddToPlaylist, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ye_btn_add_playlist), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            TextButton(onClick = onDelete, modifier = Modifier.weight(1f)) {
                Icon(Icons.Rounded.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.ye_delete), color = MaterialTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun DownloadsEmptyState() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 56.dp, horizontal = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(
            Icons.Rounded.Download,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(Modifier.height(16.dp))
        Text(
            stringResource(R.string.cloud_downloads_empty_title),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.cloud_downloads_empty_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private data class DownloadVisual(
    val icon: ImageVector,
    val containerColor: @Composable () -> Color,
    val contentColor: @Composable () -> Color
)

@Composable
private fun OfflineDownloadStatus.visual(): DownloadVisual = when (this) {
    OfflineDownloadStatus.COMPLETE -> DownloadVisual(
        Icons.Rounded.CheckCircle,
        { MaterialTheme.colorScheme.secondaryContainer },
        { MaterialTheme.colorScheme.onSecondaryContainer }
    )
    OfflineDownloadStatus.QUEUED -> DownloadVisual(
        Icons.Rounded.HourglassTop,
        { MaterialTheme.colorScheme.tertiaryContainer },
        { MaterialTheme.colorScheme.onTertiaryContainer }
    )
    OfflineDownloadStatus.DOWNLOADING -> DownloadVisual(
        Icons.Rounded.Download,
        { MaterialTheme.colorScheme.primaryContainer },
        { MaterialTheme.colorScheme.onPrimaryContainer }
    )
    OfflineDownloadStatus.FAILED -> DownloadVisual(
        Icons.Rounded.Error,
        { MaterialTheme.colorScheme.errorContainer },
        { MaterialTheme.colorScheme.onErrorContainer }
    )
}

@Composable
private fun statusText(download: OfflineDownload, context: android.content.Context): String =
    when (download.status) {
        OfflineDownloadStatus.COMPLETE -> context.getString(
            R.string.cloud_downloads_downloaded_size,
            Formatter.formatShortFileSize(context, download.bytesDownloaded)
        )
        OfflineDownloadStatus.QUEUED -> context.getString(R.string.cloud_download_queued)
        OfflineDownloadStatus.DOWNLOADING -> download.progress?.let {
            context.getString(R.string.cloud_download_progress, (it * 100).toInt())
        } ?: context.getString(R.string.cloud_downloading)
        OfflineDownloadStatus.FAILED -> download.errorMessage
            ?.takeIf(String::isNotBlank)
            ?: context.getString(R.string.cloud_downloads_failed_fallback)
    }
