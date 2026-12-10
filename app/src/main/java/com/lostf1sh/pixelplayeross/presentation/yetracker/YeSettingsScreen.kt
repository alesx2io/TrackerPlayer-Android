package com.lostf1sh.pixelplayeross.presentation.yetracker

import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.clickable
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.ImageLoader
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.yetracker.YePlayerPrefs
import com.lostf1sh.pixelplayeross.data.yetracker.YeTrackerRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import javax.inject.Inject

/** Le cache di Ye Player, con la loro dimensione e lo svuotamento. */
@HiltViewModel
class YeCacheViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val repository: YeTrackerRepository,
    private val imageLoader: ImageLoader,
) : ViewModel() {
    enum class Kind { IMAGES, TRACKER_DATA, EMBEDDED_ART }

    suspend fun sizes(): Map<Kind, Long> = withContext(Dispatchers.IO) {
        mapOf(
            Kind.IMAGES to (imageLoader.diskCache?.size ?: dirSize(File(context.cacheDir, "image_cache"))),
            Kind.TRACKER_DATA to repository.httpCacheSize(),
            Kind.EMBEDDED_ART to dirSize(File(context.cacheDir, "ye_embedded_art")),
        )
    }

    suspend fun clear(kind: Kind) = withContext(Dispatchers.IO) {
        when (kind) {
            Kind.IMAGES -> { imageLoader.diskCache?.clear(); imageLoader.memoryCache?.clear() }
            Kind.TRACKER_DATA -> repository.clearHttpCache()
            Kind.EMBEDDED_ART -> File(context.cacheDir, "ye_embedded_art").listFiles()?.forEach { it.deleteRecursively() }
        }
    }

    private fun dirSize(dir: File): Long = dir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
}

/** Impostazioni di Ye Player: tracker, player, spazio e cache (come la versione iOS). */
@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun YeSettingsScreen(onBack: () -> Unit) {
    val tracker: TrackerViewModel = hiltViewModel()
    val cache: YeCacheViewModel = hiltViewModel()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val columns by tracker.gridColumns.collectAsStateWithLifecycle()
    val immersive by tracker.eraImmersive.collectAsStateWithLifecycle()
    val compact by tracker.compactSections.collectAsStateWithLifecycle()
    val ordered by tracker.orderedSections.collectAsStateWithLifecycle()
    val hidden by tracker.hiddenSections.collectAsStateWithLifecycle()
    val manifest by tracker.manifest.collectAsStateWithLifecycle()
    remember { YePlayerPrefs.load(context) }
    val quality by YePlayerPrefs.quality.collectAsStateWithLifecycle()
    remember { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.load(context) }
    val seed by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.seed.collectAsStateWithLifecycle()
    val hiddenTabs by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.hiddenTabs.collectAsStateWithLifecycle()
    var editSections by remember { mutableStateOf(false) }
    var sizes by remember { mutableStateOf<Map<YeCacheViewModel.Kind, Long>>(emptyMap()) }
    var refreshTick by remember { mutableIntStateOf(0) }
    var confirmClearAll by remember { mutableStateOf(false) }
    LaunchedEffect(refreshTick) { sizes = cache.sizes() }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        topBar = {
            LargeTopAppBar(
                title = { Text(stringResource(R.string.ye_settings_title)) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.ye_back)) } },
                scrollBehavior = scrollBehavior,
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(top = padding.calculateTopPadding(), bottom = 120.dp)) {
            item { GroupTitle(R.string.ye_settings_language) }
            item { LanguagePicker() }
            item { GroupTitle(R.string.ye_settings_discord) }
            item { YeDiscordSettings() }
            item { GroupTitle(R.string.ye_settings_smoothness) }
            item { RefreshRatePicker() }
            // Ricerca dentro album, playlist, preferiti e download: si può nascondere in ognuno.
            item { GroupTitle(R.string.ye_settings_search) }
            items(
                listOf(
                    YeSearchPlace.ERA to R.string.ye_search_in_era,
                    YeSearchPlace.PLAYLIST to R.string.ye_search_in_playlist,
                    YeSearchPlace.FAVORITES to R.string.ye_search_in_favorites,
                    YeSearchPlace.DOWNLOADS to R.string.ye_search_in_downloads,
                )
            ) { (place, label) ->
                val hiddenSearch by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.hiddenSearch.collectAsStateWithLifecycle()
                val shown = place.key !in hiddenSearch
                SettingRow(
                    title = stringResource(label),
                    subtitle = stringResource(R.string.ye_search_in_desc),
                    onClick = { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setSearchHidden(context, place.key, shown) },
                    trailing = { Switch(checked = shown, onCheckedChange = { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setSearchHidden(context, place.key, !it) }) },
                )
            }
            item { GroupTitle(R.string.ye_settings_tracker) }
            item {
                SettingRow(
                    title = stringResource(R.string.ye_sections_edit),
                    subtitle = stringResource(R.string.ye_sections_visible_count, ordered.size - hidden.size, ordered.size),
                    onClick = { editSections = true },
                    trailing = { Icon(Icons.Rounded.ChevronRight, null) },
                )
            }
            item {
                Column(Modifier.padding(horizontal = 24.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.ye_covers_per_row), style = MaterialTheme.typography.bodyLarge)
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        (1..5).forEach { n ->
                            SegmentedButton(
                                selected = columns == n,
                                onClick = { tracker.setGridColumns(n) },
                                shape = SegmentedButtonDefaults.itemShape(index = n - 1, count = 5),
                            ) { Text("$n") }
                        }
                    }
                }
            }
            item {
                val captions by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.eraCaptions.collectAsStateWithLifecycle()
                SettingRow(
                    title = stringResource(R.string.ye_era_captions),
                    subtitle = stringResource(R.string.ye_era_captions_desc),
                    onClick = { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setEraCaptions(context, !captions) },
                    trailing = { Switch(checked = captions, onCheckedChange = { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setEraCaptions(context, it) }) },
                )
            }
            item {
                val addButton by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.rowAddButton.collectAsStateWithLifecycle()
                SettingRow(
                    title = stringResource(R.string.ye_row_add_button),
                    subtitle = stringResource(R.string.ye_row_add_button_desc),
                    onClick = { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setRowAddButton(context, !addButton) },
                    trailing = { Switch(checked = addButton, onCheckedChange = { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setRowAddButton(context, it) }) },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.ye_era_style_immersive),
                    subtitle = stringResource(R.string.ye_era_style_desc),
                    onClick = { tracker.setEraImmersive(!immersive) },
                    trailing = { Switch(checked = immersive, onCheckedChange = tracker::setEraImmersive) },
                )
            }
            item {
                SettingRow(
                    title = stringResource(R.string.ye_sections_compact),
                    subtitle = stringResource(R.string.ye_sections_compact_desc),
                    onClick = { tracker.setCompactSections(!compact) },
                    trailing = { Switch(checked = compact, onCheckedChange = tracker::setCompactSections) },
                )
            }
            // Pulsanti in alto nel Tracker: quelli nascosti restano nel menu ⋮.
            items(listOf("view" to R.string.ye_header_view, "search" to R.string.search, "refresh" to R.string.ye_refresh)) { (key, label) ->
                val hiddenHeader by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.hiddenHeader.collectAsStateWithLifecycle()
                val shown = key !in hiddenHeader
                SettingRow(
                    title = stringResource(R.string.ye_header_button, stringResource(label)),
                    subtitle = stringResource(R.string.ye_header_button_desc),
                    onClick = { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setHeaderHidden(context, key, shown) },
                    trailing = { Switch(checked = shown, onCheckedChange = { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setHeaderHidden(context, key, !it) }) },
                )
            }

            item {
                Text(
                    stringResource(R.string.ye_settings_moved_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }

            item { GroupTitle(R.string.ye_settings_storage) }
            val labels = mapOf(
                YeCacheViewModel.Kind.IMAGES to (R.string.ye_cache_images to R.string.ye_cache_images_desc),
                YeCacheViewModel.Kind.TRACKER_DATA to (R.string.ye_cache_tracker to R.string.ye_cache_tracker_desc),
                YeCacheViewModel.Kind.EMBEDDED_ART to (R.string.ye_cache_embedded to R.string.ye_cache_embedded_desc),
            )
            YeCacheViewModel.Kind.entries.forEach { kind ->
                item(key = kind.name) {
                    val (title, desc) = labels.getValue(kind)
                    SettingRow(
                        title = stringResource(title),
                        subtitle = stringResource(desc),
                        onClick = {},
                        trailing = {
                            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                                Text(Formatter.formatShortFileSize(context, sizes[kind] ?: 0), style = MaterialTheme.typography.labelLarge)
                                TextButton(onClick = { scope.launch { cache.clear(kind); refreshTick++ } }) {
                                    Text(stringResource(R.string.ye_clear))
                                }
                            }
                        },
                    )
                }
            }
            item {
                SettingRow(
                    title = stringResource(R.string.ye_cache_clear_all),
                    subtitle = stringResource(R.string.ye_cache_total, Formatter.formatShortFileSize(context, sizes.values.sum())),
                    onClick = { confirmClearAll = true },
                    titleColor = MaterialTheme.colorScheme.error,
                )
            }
            item {
                Text(
                    stringResource(R.string.ye_cache_footer),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
                )
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text(stringResource(R.string.ye_cache_clear_all_q)) },
            text = { Text(stringResource(R.string.ye_cache_footer)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false
                    scope.launch { YeCacheViewModel.Kind.entries.forEach { cache.clear(it) }; refreshTick++ }
                }) { Text(stringResource(R.string.ye_clear)) }
            },
            dismissButton = { TextButton(onClick = { confirmClearAll = false }) { Text(stringResource(android.R.string.cancel)) } },
        )
    }

    if (editSections) {
        // Come il foglio delle sezioni del Tracker: senza maniglia, frequenza dello schermo al massimo
        // e altezza fissa, così l'elenco non si rimisura mentre il pannello sale (era il motivo degli
        // scatti all'apertura).
        ModalBottomSheet(
            onDismissRequest = { editSections = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            dragHandle = null,
        ) {
            com.lostf1sh.pixelplayeross.utils.YeMatchAppRefreshRate()
            Text(
                stringResource(R.string.ye_sections_edit),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 20.dp, bottom = 4.dp),
            )
            val listHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.72f).dp
            SectionsEditor(
                sections = ordered,
                hidden = hidden,
                counts = manifest?.tabs?.mapValues { it.value.count } ?: emptyMap(),
                onMove = tracker::moveSection,
                onToggle = tracker::setSectionHidden,
                onReset = tracker::resetSections,
                modifier = Modifier.fillMaxWidth().height(listHeight),
            )
        }
    }
}

@Composable
private fun GroupTitle(res: Int) {
    Text(
        stringResource(res),
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 24.dp, top = 20.dp, bottom = 6.dp),
    )
}

@Composable
private fun SettingRow(
    title: String,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp).fillMaxWidth(),
    ) {
        ListItem(
            modifier = Modifier.clickable(onClick = onClick),
            headlineContent = { Text(title, color = titleColor) },
            supportingContent = subtitle?.let { { Text(it) } },
            trailingContent = trailing,
            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        )
    }
}


/** Colore dell'app: colori di sistema, colori predefiniti o una tinta scelta con il cursore. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun AppColorPicker(seed: Int?, onSeed: (Int?) -> Unit) {
    val presets = listOf(0xFFB11491, 0xFFE74C3C, 0xFFF39C12, 0xFFF5C518, 0xFF27AE60, 0xFF1ABC9C, 0xFF3498DB, 0xFF5856D6, 0xFF9B59B6, 0xFFA2845E)
        .map { it.toInt() }
    var hue by remember(seed) {
        mutableStateOf(seed?.let { val hsv = FloatArray(3); android.graphics.Color.colorToHSV(it, hsv); hsv[0] } ?: 300f)
    }
    Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Colori di sistema (Material You dallo sfondo del telefono).
            Surface(
                onClick = { onSeed(null) },
                shape = androidx.compose.foundation.shape.CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                border = if (seed == null) androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.primary) else null,
                modifier = Modifier.size(44.dp),
            ) {
                androidx.compose.foundation.layout.Box(contentAlignment = androidx.compose.ui.Alignment.Center) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = stringResource(R.string.ye_color_system), modifier = Modifier.size(20.dp))
                }
            }
            presets.forEach { argb ->
                Surface(
                    onClick = { onSeed(argb) },
                    shape = androidx.compose.foundation.shape.CircleShape,
                    color = Color(argb),
                    border = if (seed == argb) androidx.compose.foundation.BorderStroke(3.dp, MaterialTheme.colorScheme.onSurface) else null,
                    modifier = Modifier.size(44.dp),
                ) {}
            }
        }
        Text(stringResource(R.string.ye_color_custom), style = MaterialTheme.typography.bodyMedium)
        // Cursore della tinta: un arcobaleno su cui scegliere qualsiasi colore.
        androidx.compose.foundation.layout.Box(
            Modifier.fillMaxWidth().height(36.dp).clip(RoundedCornerShape(18.dp))
                .background(androidx.compose.ui.graphics.Brush.horizontalGradient((0..6).map { Color.hsv(it * 60f % 360f, 0.75f, 0.85f) })),
        ) {
            androidx.compose.material3.Slider(
                value = hue,
                onValueChange = { hue = it },
                onValueChangeFinished = { onSeed(android.graphics.Color.HSVToColor(floatArrayOf(hue, 0.75f, 0.85f))) },
                valueRange = 0f..359f,
                colors = androidx.compose.material3.SliderDefaults.colors(
                    thumbColor = Color.hsv(hue, 0.75f, 0.85f),
                    activeTrackColor = Color.Transparent,
                    inactiveTrackColor = Color.Transparent,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Text(
            stringResource(R.string.ye_color_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}


/** Lingua dell'app: quella del telefono, italiano o inglese (le altre sono in Aspetto). */
/** Frequenza dello schermo: la massima (es. 120 Hz) per animazioni fluide, o 60 Hz per la batteria. */
@Composable
private fun RefreshRatePicker() {
    val context = LocalContext.current
    val high by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.highRefresh.collectAsStateWithLifecycle()
    val maxHz = remember {
        val display = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) context.display
        else @Suppress("DEPRECATION") (context.getSystemService(android.view.WindowManager::class.java))?.defaultDisplay
        (display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 60f).let { kotlin.math.round(it).toInt() }
    }
    val options = listOf(true to "$maxHz Hz", false to "60 Hz")
    Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (value, label) ->
                SegmentedButton(
                    selected = high == value,
                    onClick = {
                        com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.setHighRefresh(context, value)
                        var c: android.content.Context? = context
                        while (c is android.content.ContextWrapper && c !is android.app.Activity) c = c.baseContext
                        (c as? android.app.Activity)?.let { com.lostf1sh.pixelplayeross.utils.YeFrameRate.apply(it) }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                ) { Text(label, maxLines = 1) }
            }
        }
        Text(stringResource(R.string.ye_refresh_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LanguagePicker() {
    val context = LocalContext.current
    // La lingua può essere scelta qui (preferenza dell'app) o nelle impostazioni di Android
    // (lingua per app): si legge da entrambe, così il segno di spunta è sempre quello giusto.
    val current = remember {
        com.lostf1sh.pixelplayeross.utils.AppLocaleManager.currentLanguageTag(context).ifEmpty {
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                context.getSystemService(android.app.LocaleManager::class.java)
                    ?.applicationLocales?.get(0)?.language.orEmpty()
            } else ""
        }
    }
    val options = listOf("" to R.string.ye_language_system, "it" to R.string.ye_language_it, "en" to R.string.ye_language_en)
    Column(Modifier.padding(horizontal = 24.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { index, (tag, label) ->
                SegmentedButton(
                    selected = current == tag || (tag == "" && current !in setOf("it", "en")),
                    onClick = {
                        if (tag != current) {
                            com.lostf1sh.pixelplayeross.utils.AppLocaleManager.applyLanguage(context, tag)
                            (context as? android.app.Activity)?.recreate()
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(index = index, count = options.size),
                ) { Text(stringResource(label), maxLines = 1) }
            }
        }
        Text(stringResource(R.string.ye_language_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}


/**
 * Stato di Discord ("In ascolto su Ye Player") con il metodo ufficiale: "Collega Discord" apre il
 * dialogo "Autorizza" nell'app di Discord; poi interruttore, stato della connessione, uscita.
 */
@Composable
private fun YeDiscordSettings() {
    val context = LocalContext.current
    remember { com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence.init(context) }
    val presence = com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence
    val enabled by presence.enabled.collectAsStateWithLifecycle()
    val username by presence.username.collectAsStateWithLifecycle()
    val state by presence.state.collectAsStateWithLifecycle()

    if (!presence.isConfigured) {
        SettingRow(
            title = stringResource(R.string.ye_discord_connect),
            subtitle = stringResource(R.string.ye_discord_not_configured),
            onClick = {},
        )
        return
    }
    var showStyle by remember { mutableStateOf(false) }
    SettingRow(
        title = stringResource(R.string.ye_discord_style_title),
        subtitle = stringResource(R.string.ye_discord_style_desc),
        onClick = { showStyle = true },
    )
    if (showStyle) YeDiscordStyleSheet(onDismiss = { showStyle = false })
    if (username == null) {
        SettingRow(
            title = stringResource(R.string.ye_discord_connect),
            subtitle = stringResource(
                if (state == com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence.State.AUTHORIZING) R.string.ye_discord_authorizing
                else R.string.ye_discord_connect_desc
            ),
            onClick = { presence.startLogin(context) },
        )
        return
    }
    val status = when (state) {
        com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence.State.CONNECTED -> R.string.ye_discord_state_connected
        com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence.State.CONNECTING -> R.string.ye_discord_state_connecting
        com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence.State.EXPIRED -> R.string.ye_discord_state_invalid
        com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence.State.ERROR -> R.string.ye_discord_state_error
        com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence.State.OFF -> R.string.ye_discord_state_off
        else -> R.string.ye_discord_state_idle
    }
    SettingRow(
        title = stringResource(R.string.ye_discord_show),
        subtitle = stringResource(R.string.ye_discord_account, username ?: "") + " · " + stringResource(status),
        onClick = { presence.setEnabled(!enabled) },
        trailing = { androidx.compose.material3.Switch(checked = enabled, onCheckedChange = presence::setEnabled) },
    )
    if (state == com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence.State.EXPIRED) {
        SettingRow(
            title = stringResource(R.string.ye_discord_reconnect),
            onClick = { presence.startLogin(context) },
        )
    }
    SettingRow(
        title = stringResource(R.string.ye_discord_logout),
        onClick = { presence.logout() },
        titleColor = MaterialTheme.colorScheme.error,
    )
}
