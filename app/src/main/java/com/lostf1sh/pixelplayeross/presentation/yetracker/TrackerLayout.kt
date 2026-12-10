package com.lostf1sh.pixelplayeross.presentation.yetracker

import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.foundation.basicMarquee
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.yetracker.YeEra
import com.lostf1sh.pixelplayeross.data.yetracker.YeSection
import com.lostf1sh.pixelplayeross.data.yetracker.YeSectionKind
import com.lostf1sh.pixelplayeross.data.yetracker.statsSummary
import kotlinx.coroutines.launch
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import kotlin.math.roundToInt

/** Testo del conteggio di una sezione: brani, artwork, tracklist... */
@Composable
internal fun sectionCountText(section: YeSection, n: Int): String = when (section.kind) {
    YeSectionKind.TRACKS -> stringResource(R.string.ye_count_songs, n)
    else -> stringResource(R.string.ye_count_entries, n)
}

/**
 * Editor delle sezioni: il cerchio mostra o nasconde, la maniglia riordina trascinando
 * (come la modifica della Libreria di Apple Music). Vale per schede scorrevoli e menu.
 */
@Composable
internal fun SectionsEditor(
    sections: List<YeSection>,
    hidden: Set<String>,
    counts: Map<String, Int>,
    onMove: (String, String) -> Unit,
    onToggle: (String, Boolean) -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val view = LocalView.current
    val listState = rememberLazyListState()
    val state = rememberReorderableLazyListState(lazyListState = listState) { from, to ->
        onMove(from.key as String, to.key as String)
        view.performHapticFeedback(HapticFeedbackConstants.SEGMENT_FREQUENT_TICK)
    }
    val scheme = MaterialTheme.colorScheme
    LazyColumn(state = listState, modifier = modifier, contentPadding = PaddingValues(bottom = 24.dp)) {
        item(key = "hint") {
            Text(
                stringResource(R.string.ye_sections_edit_hint),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
            )
        }
        items(sections, key = { it.key }) { section ->
            ReorderableItem(state, key = section.key) { dragging ->
                val isHidden = section.key in hidden
                val elevation = if (dragging) 8.dp else 0.dp
                ListItem(
                    // Pressione lunga sulla riga o trascinamento della maniglia per riordinare.
                    modifier = Modifier
                        .padding(horizontal = 12.dp, vertical = 2.dp)
                        .shadow(elevation, RoundedCornerShape(20.dp))
                        .clip(RoundedCornerShape(20.dp))
                        .longPressDraggableHandle()
                        .clickable { onToggle(section.key, !isHidden) },
                    leadingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Icon(
                                if (isHidden) Icons.Rounded.RadioButtonUnchecked else Icons.Rounded.CheckCircle,
                                contentDescription = stringResource(if (isHidden) R.string.ye_hidden else R.string.ye_visible),
                                tint = if (isHidden) scheme.onSurfaceVariant else scheme.primary,
                            )
                            Text(section.emoji, style = MaterialTheme.typography.titleLarge)
                        }
                    },
                    headlineContent = {
                        Text(section.label, color = if (isHidden) scheme.onSurfaceVariant else scheme.onSurface)
                    },
                    supportingContent = counts[section.key]?.let { n -> { Text(sectionCountText(section, n)) } },
                    trailingContent = {
                        Box(Modifier.size(48.dp).draggableHandle(), contentAlignment = Alignment.Center) {
                            Icon(Icons.Rounded.DragHandle, contentDescription = stringResource(R.string.ye_reorder))
                        }
                    },
                    colors = ListItemDefaults.colors(
                        containerColor = if (dragging) scheme.surfaceContainerHigh else Color.Transparent,
                    ),
                )
            }
        }
        item(key = "reset") {
            TextButton(onClick = onReset, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                Text(stringResource(R.string.ye_sections_reset))
            }
        }
    }
}

/** Menu "⋮" del Tracker: copertine per riga e selettore delle sezioni. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TrackerOptionsMenu(
    columns: Int,
    onColumns: (Int) -> Unit,
    compact: Boolean,
    onCompact: (Boolean) -> Unit,
    onEditSections: () -> Unit,
    // Azioni dei pulsanti nascosti dall'intestazione: compaiono qui (null = pulsante visibile).
    onSearch: (() -> Unit)? = null,
    onRefresh: (() -> Unit)? = null,
    onToggleView: (() -> Unit)? = null,
    toggleViewLabel: String? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilledTonalIconButton(onClick = { open = true }) {
            Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(R.string.ye_options))
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }, shape = RoundedCornerShape(20.dp)) {
            onSearch?.let { DropdownMenuItem(text = { Text(stringResource(R.string.search)) }, onClick = { it(); open = false }) }
            onRefresh?.let { DropdownMenuItem(text = { Text(stringResource(R.string.ye_refresh)) }, onClick = { it(); open = false }) }
            if (onToggleView != null && toggleViewLabel != null) {
                DropdownMenuItem(text = { Text(toggleViewLabel) }, onClick = { onToggleView(); open = false })
            }
            if (onSearch != null || onRefresh != null || onToggleView != null) HorizontalDivider(Modifier.padding(vertical = 8.dp))
            Text(
                stringResource(R.string.ye_covers_per_row),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            // Una fila di numeri nel menu stesso, senza sottomenu.
            SingleChoiceSegmentedButtonRow(Modifier.padding(horizontal = 12.dp).width(260.dp)) {
                (1..5).forEach { n ->
                    SegmentedButton(
                        selected = columns == n,
                        onClick = { onColumns(n) },
                        shape = SegmentedButtonDefaults.itemShape(index = n - 1, count = 5),
                        icon = {},
                    ) { Text("$n") }
                }
            }
            HorizontalDivider(Modifier.padding(vertical = 8.dp))
            DropdownMenuItem(
                text = { Text(stringResource(if (compact) R.string.ye_sections_tabs else R.string.ye_sections_compact)) },
                onClick = { onCompact(!compact); open = false },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.ye_sections_edit)) },
                onClick = { onEditSections(); open = false },
            )
        }
    }
}

/**
 * Griglia delle ere: copertine quadrate con angoli arrotondati e titolo sotto, da 1 a 5 per riga.
 * Con molte colonne niente ombre: si scorre a 60 fps anche con tante copertine a schermo.
 */
@Composable
internal fun EraSquareGrid(
    eras: List<YeEra>,
    columns: Int,
    bottomInset: Dp,
    onPlay: (() -> Unit)? = null,
    onShuffle: (() -> Unit)? = null,
    onEra: (Int) -> Unit,
) {
    val gridState = rememberLazyGridState()
    val context = androidx.compose.ui.platform.LocalContext.current
    remember { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.load(context) }
    val showCaptions by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.eraCaptions.collectAsStateWithLifecycle()
    // Le didascalie troppo lunghe scorrono solo a griglia ferma (e si fermano appena si scorre).
    val scrolling = gridState.isScrollInProgress
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            state = gridState,
            columns = GridCells.Fixed(columns),
            // Margini uguali ai due lati (la barra delle ere sta nel margine destro, sopra il bordo).
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = bottomInset),
            horizontalArrangement = Arrangement.spacedBy(if (columns >= 4) 10.dp else 14.dp),
            verticalArrangement = Arrangement.spacedBy(if (columns >= 4) 14.dp else 18.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "count") {
                // Conteggio e, a destra, Riproduci e Casuale per tutta la sezione.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        stringResource(R.string.ye_eras_songs, eras.size, eras.sumOf { it.tracks.size }),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (onPlay != null) {
                        androidx.compose.material3.FilledIconButton(onClick = onPlay) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(R.string.ye_play_all))
                        }
                    }
                    if (onShuffle != null) {
                        FilledTonalIconButton(onClick = onShuffle) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = stringResource(R.string.ye_shuffle_all))
                        }
                    }
                }
            }
            itemsIndexed(eras, key = { i, e -> "$i-${e.name}" }, contentType = { _, _ -> "era" }) { index, era ->
                EraSquareCard(era, columns, showCaption = showCaptions, animateCaption = !scrolling, onClick = { onEra(index) })
            }
        }
        if (eras.size > 6) {
            EraScrubber(
                eras = eras,
                gridState = gridState,
                columns = columns,
                modifier = Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(top = 8.dp, bottom = bottomInset),
            )
        }
    }
}

@Composable
private fun EraSquareCard(
    era: YeEra,
    columns: Int,
    showCaption: Boolean = true,
    animateCaption: Boolean = true,
    onClick: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val radius = when (columns) { 1 -> 28.dp; 2 -> 22.dp; 3 -> 16.dp; 4 -> 12.dp; else -> 10.dp }
    // Calcoli fatti una volta per era, non a ogni ricomposizione durante lo scorrimento.
    val eraColor = remember(era.color, scheme.secondaryContainer) { parseHexColor(era.color) ?: scheme.secondaryContainer }
    val textColor = remember(era.textColor, scheme.onSecondaryContainer) { parseHexColor(era.textColor) ?: scheme.onSecondaryContainer }
    val shape = remember(radius) { RoundedCornerShape(radius) }
    Column(
        // Niente ritaglio sulla colonna: tagliava la prima lettera della riga sotto il titolo.
        Modifier.clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(if (columns >= 4) 4.dp else 6.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .then(if (columns <= 2) Modifier.shadow(6.dp, shape) else Modifier)
                .clip(shape)
                .background(eraColor),
        ) {
            Text(
                era.name.take(2).uppercase(),
                style = if (columns >= 4) MaterialTheme.typography.titleMedium else MaterialTheme.typography.displaySmall,
                color = textColor,
                modifier = Modifier.align(Alignment.Center),
            )
            AsyncImage(model = era.coverArt, contentDescription = era.name, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
        Column(Modifier.padding(horizontal = 2.dp)) {
            Text(
                era.name,
                style = when {
                    columns >= 4 -> MaterialTheme.typography.labelMedium
                    columns == 1 -> MaterialTheme.typography.titleLarge
                    else -> MaterialTheme.typography.titleSmall
                },
                fontWeight = FontWeight.SemiBold,
                maxLines = if (columns >= 4) 1 else 2,
                overflow = TextOverflow.Ellipsis,
            )
            if (columns <= 3 && showCaption) {
                // Tutte le informazioni (non solo le prime due): se non ci stanno, a griglia ferma
                // la riga scorre piano per leggerle senza aprire l'era.
                val summary = remember(era.statsRaw) { statsSummary(era.statsRaw, max = 6) }
                val stats = summary.ifEmpty { stringResource(R.string.ye_count_songs, era.tracks.size) }
                Text(
                    stats,
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = if (animateCaption) TextOverflow.Clip else TextOverflow.Ellipsis,
                    modifier = if (animateCaption) {
                        Modifier.basicMarquee(
                            iterations = Int.MAX_VALUE,
                            initialDelayMillis = 1_500,
                            repeatDelayMillis = 2_000,
                            velocity = 28.dp,
                        )
                    } else Modifier,
                )
            }
        }
    }
}

/**
 * Barra di scorrimento veloce sul bordo destro: si tiene premuta e si trascina per saltare da
 * un'era all'altra, con un'etichetta con copertina e nome. Ha una sua area di tocco, così non
 * finisce sulle copertine, e legge la posizione solo lei (la griglia non si ridisegna).
 */
@Composable
private fun EraScrubber(eras: List<YeEra>, gridState: LazyGridState, columns: Int, modifier: Modifier = Modifier) {
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    var dragging by remember { mutableStateOf(false) }
    var dragY by remember { androidx.compose.runtime.mutableFloatStateOf(0f) }
    var current by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    BoxWithConstraints(modifier.width(20.dp)) {
        val heightPx = with(density) { maxHeight.toPx() }
        val thumbPx = with(density) { 44.dp.toPx() }
        // Posizione della maniglia in pixel: altezza della riga misurata sulle copertine visibili
        // (l'intestazione con il conteggio ha un'altezza a parte), così scorre continua e senza scatti.
        fun scrollFraction(): Float {
            val info = gridState.layoutInfo
            val visible = info.visibleItemsInfo
            if (visible.isEmpty()) return 0f
            val spacing = info.mainAxisItemSpacing
            val header = visible.firstOrNull { it.index == 0 }
            val cards = visible.filter { it.index > 0 }
            val rowHeight = (cards.maxOfOrNull { it.size.height } ?: return 0f) + spacing
            val headerHeight = (header?.size?.height ?: with(density) { 24.dp.roundToPx() }) + spacing
            val rows = (info.totalItemsCount - 1 + columns - 1) / columns
            val first = visible.first()
            val firstTop = if (first.index == 0) 0 else headerHeight + ((first.index - 1) / columns) * rowHeight
            val scrolled = firstTop - first.offset.y + info.beforeContentPadding
            val content = headerHeight + rows * rowHeight + info.beforeContentPadding + info.afterContentPadding
            val scrollable = (content - info.viewportSize.height).coerceAtLeast(1)
            return (scrolled.toFloat() / scrollable).coerceIn(0f, 1f)
        }
        val active = dragging || gridState.isScrollInProgress
        val alpha by animateFloatAsState(if (active) 1f else 0.45f, label = "scrubber")
        val thumbColor = MaterialTheme.colorScheme.primary
        Box(
            Modifier
                .fillMaxSize()
                .pointerInput(eras) {
                    detectVerticalDragGestures(
                        onDragStart = { offset -> dragging = true; dragY = offset.y },
                        onDragEnd = { dragging = false },
                        onDragCancel = { dragging = false },
                    ) { change, _ ->
                        dragY = change.position.y.coerceIn(0f, heightPx)
                        val index = ((dragY / heightPx) * eras.size).toInt().coerceIn(0, eras.size - 1)
                        if (index != current) {
                            current = index
                            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                            scope.launch { gridState.scrollToItem(index + 1) }
                        }
                    }
                },
        ) {
            // Disegnata nella fase di disegno, dopo che la griglia ha già fatto lo scorrimento del
            // fotogramma: prima la posizione veniva calcolata nel layout e restava indietro di un
            // fotogramma, come se inseguisse lo scorrimento.
            val widthIdle = with(density) { 4.dp.toPx() }
            val widthDrag = with(density) { 6.dp.toPx() }
            val endPad = with(density) { 4.dp.toPx() }
            Box(
                Modifier.fillMaxSize().drawBehind {
                    val w = if (dragging) widthDrag else widthIdle
                    val y = (if (dragging) dragY - thumbPx / 2 else scrollFraction() * (heightPx - thumbPx))
                        .coerceIn(0f, heightPx - thumbPx)
                    drawRoundRect(
                        thumbColor.copy(alpha = alpha),
                        topLeft = androidx.compose.ui.geometry.Offset(size.width - endPad - w, y),
                        size = androidx.compose.ui.geometry.Size(w, thumbPx),
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w / 2),
                    )
                },
            )
        }
        AnimatedVisibility(
            visible = dragging,
            enter = fadeIn() + scaleIn(initialScale = 0.9f),
            exit = fadeOut() + scaleOut(targetScale = 0.9f),
            modifier = Modifier
                .offset { IntOffset(-with(density) { 220.dp.toPx() }.roundToInt(), (dragY - with(density) { 24.dp.toPx() }).coerceIn(0f, heightPx).roundToInt()) },
        ) {
            val era = eras.getOrNull(current)
            if (era != null) {
                Surface(shape = RoundedCornerShape(16.dp), tonalElevation = 6.dp, shadowElevation = 8.dp, modifier = Modifier.width(200.dp)) {
                    Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(parseHexColor(era.color) ?: MaterialTheme.colorScheme.secondaryContainer)) {
                            AsyncImage(era.coverArt, null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                        }
                        Text(era.name, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
    }
}
