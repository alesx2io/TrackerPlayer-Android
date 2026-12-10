package com.lostf1sh.pixelplayeross.presentation.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SmartButton
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.SwipeLeft
import androidx.compose.material.icons.rounded.SwipeUp
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.Title
import androidx.compose.material.icons.rounded.VerticalAlignBottom
import androidx.compose.material.icons.rounded.VerticalAlignTop
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import com.lostf1sh.pixelplayeross.data.yetracker.YeButtonPlace
import com.lostf1sh.pixelplayeross.data.yetracker.YePlayerAction
import com.lostf1sh.pixelplayeross.data.yetracker.YeProgressStyle
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tab
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs
import com.lostf1sh.pixelplayeross.data.yetracker.YePlayerPrefs
import com.lostf1sh.pixelplayeross.presentation.navigation.Screen

/*
 * Ye Player: opzioni aggiunte alle sezioni di PixelPlayer invece di duplicarle altrove.
 * Colore scelto → Aspetto/Tema globale; dati della qualità e pulsanti → In riproduzione;
 * schede nascoste → Barra di navigazione.
 */

@Composable
private fun leading(icon: ImageVector): @Composable () -> Unit = {
    Icon(icon, null, tint = MaterialTheme.colorScheme.secondary)
}

/** Colore dell'app scelto dall'utente (Material You genera la tavolozza). */
@Composable
fun YeAppColorSettingItem(onColorPicked: () -> Unit = {}) {
    val context = LocalContext.current
    remember { YeAppearancePrefs.load(context) }
    val seed by YeAppearancePrefs.seed.collectAsStateWithLifecycle()
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
        Column(Modifier.padding(top = 14.dp, bottom = 8.dp)) {
            Text(
                stringResource(R.string.ye_settings_color),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 24.dp),
            )
            // Come su iOS: scegliendo un colore si passa a "colore scelto da te" e i colori del brano si spengono.
            com.lostf1sh.pixelplayeross.presentation.yetracker.AppColorPicker(seed) {
                YeAppearancePrefs.setSeed(context, it)
                if (it != null) onColorPicked()
            }
        }
    }
}

/** Dati della qualità mostrati sulla barra di avanzamento (sotto "Info sul file audio"). */
@Composable
fun YeQualityFieldItems(enabled: Boolean) {
    val context = LocalContext.current
    remember { YePlayerPrefs.load(context) }
    val q by YePlayerPrefs.quality.collectAsStateWithLifecycle()
    SwitchSettingItem(
        title = stringResource(R.string.ye_quality_format), subtitle = stringResource(R.string.ye_quality_field_desc),
        checked = q.format, enabled = enabled, leadingIcon = leading(Icons.Rounded.GraphicEq),
        onCheckedChange = { YePlayerPrefs.setQuality(context, q.copy(format = it)) },
    )
    SwitchSettingItem(
        title = stringResource(R.string.ye_quality_rate), subtitle = stringResource(R.string.ye_quality_field_desc),
        checked = q.sampleRate, enabled = enabled, leadingIcon = leading(Icons.Rounded.GraphicEq),
        onCheckedChange = { YePlayerPrefs.setQuality(context, q.copy(sampleRate = it)) },
    )
    SwitchSettingItem(
        title = stringResource(R.string.ye_quality_kbps), subtitle = stringResource(R.string.ye_quality_field_desc),
        checked = q.bitrate, enabled = enabled, leadingIcon = leading(Icons.Rounded.Speed),
        onCheckedChange = { YePlayerPrefs.setQuality(context, q.copy(bitrate = it)) },
    )
    SwitchSettingItem(
        title = stringResource(R.string.ye_quality_bits), subtitle = stringResource(R.string.ye_quality_bits_desc),
        checked = q.bitDepth, enabled = enabled, leadingIcon = leading(Icons.Rounded.GraphicEq),
        onCheckedChange = { YePlayerPrefs.setQuality(context, q.copy(bitDepth = it)) },
    )
}

/**
 * Pulsanti del player (posizione e ordine), stile della barra di avanzamento e gesti: tutto quello
 * che su iOS si personalizza nel player.
 */
@Composable
fun YePlayerButtonItems() {
    val context = LocalContext.current
    remember { YePlayerPrefs.load(context) }
    val layout by YePlayerPrefs.layout.collectAsStateWithLifecycle()
    val style by YePlayerPrefs.progressStyle.collectAsStateWithLifecycle()
    val behavior by YePlayerPrefs.behavior.collectAsStateWithLifecycle()
    var showEditor by remember { mutableStateOf(false) }
    val summary = buildString {
        append(stringResource(R.string.ye_place_top)).append(": ").append(layout.top.size)
        append(" · ").append(stringResource(R.string.ye_place_bottom)).append(": ").append(layout.bottom.size)
    }
    SettingsItem(
        title = stringResource(R.string.ye_player_buttons_title),
        subtitle = summary,
        leadingIcon = leading(Icons.Rounded.SmartButton),
        trailingIcon = { Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) },
        onClick = { showEditor = true },
    )
    if (showEditor) YePlayerButtonsSheet(onDismiss = { showEditor = false })

    // Stile della barra di avanzamento.
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))) {
        Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(stringResource(R.string.ye_progress_style), style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 24.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                YeProgressStyle.entries.forEach { option ->
                    FilterChip(
                        selected = style == option,
                        onClick = { YePlayerPrefs.setProgressStyle(context, option) },
                        label = { Text(stringResource(progressStyleLabel(option))) },
                    )
                }
            }
        }
    }
    SwitchSettingItem(
        stringResource(R.string.ye_cover_swipe), stringResource(R.string.ye_cover_swipe_desc), behavior.coverSwipe,
        { YePlayerPrefs.setBehavior(context, behavior.copy(coverSwipe = it)) }, leading(Icons.Rounded.SwipeLeft),
    )
    SwitchSettingItem(
        stringResource(R.string.ye_scroll_info), stringResource(R.string.ye_scroll_info_desc), behavior.scrollToInfo,
        { YePlayerPrefs.setBehavior(context, behavior.copy(scrollToInfo = it)) }, leading(Icons.Rounded.SwipeUp),
    )
    SwitchSettingItem(
        stringResource(R.string.ye_show_player_title), stringResource(R.string.ye_show_player_title_desc), behavior.showTitle,
        { YePlayerPrefs.setBehavior(context, behavior.copy(showTitle = it)) }, leading(Icons.Rounded.Title),
    )
}

private fun progressStyleLabel(style: YeProgressStyle) = when (style) {
    YeProgressStyle.WAVE -> R.string.ye_progress_wave
    YeProgressStyle.BIG_WAVE -> R.string.ye_progress_big_wave
    YeProgressStyle.FLAT -> R.string.ye_progress_flat
    YeProgressStyle.THICK -> R.string.ye_progress_thick
    YeProgressStyle.THIN -> R.string.ye_progress_thin
}

internal fun playerActionLabel(action: YePlayerAction) = when (action) {
    YePlayerAction.OUTPUT -> R.string.ye_btn_output
    YePlayerAction.QUEUE -> R.string.ye_btn_queue
    YePlayerAction.BOOKMARK -> R.string.ye_btn_bookmark
    YePlayerAction.SHUFFLE -> R.string.ye_btn_shuffle
    YePlayerAction.REPEAT -> R.string.ye_btn_repeat
    YePlayerAction.FAVORITE -> R.string.ye_btn_favorite
    YePlayerAction.DOWNLOAD -> R.string.ye_download
    YePlayerAction.INFO -> R.string.ye_version_info
    YePlayerAction.SPEED -> R.string.ye_btn_speed
    YePlayerAction.TIMER -> R.string.ye_btn_timer
    YePlayerAction.LYRICS -> R.string.ye_btn_lyrics
    YePlayerAction.SHARE -> R.string.ye_btn_share
    YePlayerAction.PLAYLIST -> R.string.ye_btn_add_playlist
    YePlayerAction.SOURCE -> R.string.ye_btn_open_source
}

internal fun playerActionIcon(action: YePlayerAction): ImageVector = when (action) {
    YePlayerAction.OUTPUT -> Icons.Rounded.Speaker
    YePlayerAction.QUEUE -> Icons.AutoMirrored.Rounded.QueueMusic
    YePlayerAction.BOOKMARK -> Icons.Rounded.Bookmark
    YePlayerAction.SHUFFLE -> Icons.Rounded.Shuffle
    YePlayerAction.REPEAT -> Icons.Rounded.Repeat
    YePlayerAction.FAVORITE -> Icons.Rounded.Favorite
    YePlayerAction.DOWNLOAD -> Icons.Rounded.Download
    YePlayerAction.INFO -> Icons.Rounded.Info
    YePlayerAction.SPEED -> Icons.Rounded.Speed
    YePlayerAction.TIMER -> Icons.Rounded.Timer
    YePlayerAction.LYRICS -> Icons.Rounded.Lyrics
    YePlayerAction.SHARE -> Icons.Rounded.Share
    YePlayerAction.PLAYLIST -> Icons.Rounded.Add
    YePlayerAction.SOURCE -> Icons.AutoMirrored.Rounded.OpenInNew
}

/** Pannello per scegliere dove sta ogni pulsante (in alto, in basso, nascosto) e in che ordine. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun YePlayerButtonsSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val view = LocalView.current
    val layout by YePlayerPrefs.layout.collectAsStateWithLifecycle()
    val scheme = MaterialTheme.colorScheme
    val listState = rememberLazyListState()
    val reorder = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        val order = YePlayerPrefs.layout.value.order
        val fromIndex = order.indexOfFirst { it.key == from.key }
        val toIndex = order.indexOfFirst { it.key == to.key }
        YePlayerPrefs.move(context, fromIndex, toIndex)
        view.performHapticFeedback(android.view.HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
    ) {
        com.lostf1sh.pixelplayeross.utils.YeMatchAppRefreshRate()
        Row(Modifier.fillMaxWidth().padding(start = 24.dp, end = 12.dp, top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.ye_player_buttons_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            TextButton(onClick = { YePlayerPrefs.resetLayout(context) }) { Text(stringResource(R.string.ye_reset)) }
        }
        Text(
            stringResource(R.string.ye_player_buttons_desc),
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 6.dp),
        )
        LazyColumn(state = listState, contentPadding = PaddingValues(bottom = 32.dp), modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            items(layout.order, key = { it.key }) { action ->
                ReorderableItem(reorder, key = action.key) { dragging ->
                    val place = layout.place(action)
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(if (dragging) scheme.surfaceContainerHigh else Color.Transparent)
                            .longPressDraggableHandle()
                            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(playerActionIcon(action), null, tint = if (place == YeButtonPlace.HIDDEN) scheme.onSurfaceVariant else scheme.primary)
                        Text(
                            stringResource(playerActionLabel(action)),
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (place == YeButtonPlace.HIDDEN) scheme.onSurfaceVariant else scheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.weight(1f),
                        )
                        SingleChoiceSegmentedButtonRow {
                            val options = listOf(
                                YeButtonPlace.TOP to Icons.Rounded.VerticalAlignTop,
                                YeButtonPlace.BOTTOM to Icons.Rounded.VerticalAlignBottom,
                                YeButtonPlace.HIDDEN to Icons.Rounded.VisibilityOff,
                            )
                            val labels = listOf(R.string.ye_place_top, R.string.ye_place_bottom, R.string.ye_hidden)
                            options.forEachIndexed { i, (option, icon) ->
                                SegmentedButton(
                                    selected = place == option,
                                    onClick = { YePlayerPrefs.setPlace(context, action, option) },
                                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                                    icon = {},
                                    modifier = Modifier.width(52.dp),
                                ) { Icon(icon, contentDescription = stringResource(labels[i]), modifier = Modifier.size(18.dp)) }
                            }
                        }
                        Box(Modifier.size(40.dp).draggableHandle(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.DragHandle, contentDescription = stringResource(R.string.ye_reorder), tint = scheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

/** Schede della barra in basso da mostrare (il Tracker resta sempre). */
@Composable
fun YeNavTabItems() {
    val context = LocalContext.current
    remember { YeAppearancePrefs.load(context) }
    val hidden by YeAppearancePrefs.hiddenTabs.collectAsStateWithLifecycle()
    listOf(
        Screen.Home.route to R.string.tab_home,
        Screen.Search.route to R.string.search,
        Screen.Library.route to R.string.tab_library,
    ).forEach { (route, label) ->
        SwitchSettingItem(
            title = stringResource(R.string.ye_show_tab, stringResource(label)),
            subtitle = stringResource(R.string.ye_show_tab_desc),
            checked = route !in hidden,
            onCheckedChange = { YeAppearancePrefs.setTabHidden(context, route, !it) },
            leadingIcon = leading(Icons.Rounded.Tab),
        )
    }
}
