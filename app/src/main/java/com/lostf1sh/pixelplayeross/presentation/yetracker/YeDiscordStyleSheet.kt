package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Album
import androidx.compose.material3.AssistChip
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordButton
import com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordPresence
import com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordStyle
import com.lostf1sh.pixelplayeross.data.yetracker.YeDiscordStylePrefs
import com.lostf1sh.pixelplayeross.data.yetracker.YeSectionKind
import com.lostf1sh.pixelplayeross.data.yetracker.YeSections

/**
 * Personalizzazione di "In ascolto su Ye Player": anteprima com'è su Discord, testi con i
 * segnaposto da toccare, copertina e tempo, due pulsanti, sezioni da non mostrare.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun YeDiscordStyleSheet(onDismiss: () -> Unit) {
    val context = LocalContext.current
    remember { YeDiscordStylePrefs.load(context) }
    val style by YeDiscordStylePrefs.style.collectAsStateWithLifecycle()
    val set: (YeDiscordStyle) -> Unit = { YeDiscordStylePrefs.set(context, it) }
    // Anteprima con il brano in riproduzione, o un esempio.
    val sample = remember {
        YeDiscordPresence.currentTrack() ?: YeDiscordPresence.Track(
            id = "", title = "Ayyyyyy [V1]", artist = "Kanye West", album = "808s & Heartbreak",
            section = "Unreleased", coverUrl = null, durationMs = 206_000, positionMs = 62_000, playing = true,
        )
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        dragHandle = null,
    ) {
        com.lostf1sh.pixelplayeross.utils.YeMatchAppRefreshRate()
        // Altezza fissa (il pannello non cambia altezza mentre sale) ed elenco lazy: al primo
        // fotogramma si costruisce solo ciò che si vede, così l'apertura resta a 120 fps.
        val sheetHeight = (androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.86f).dp
        androidx.compose.foundation.lazy.LazyColumn(
            Modifier.fillMaxWidth().height(sheetHeight),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "title") {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.ye_discord_style_title), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
                    TextButton(onClick = { set(YeDiscordStyle()) }) { Text(stringResource(R.string.ye_reset)) }
                }
            }
            item(key = "preview") { DiscordPreview(style, sample) }

            item(key = "texts") { SectionLabel(R.string.ye_discord_style_texts) }
            item(key = "line1") { TemplateField(R.string.ye_discord_line1, style.line1) { set(style.copy(line1 = it)) } }
            item(key = "line2") { TemplateField(R.string.ye_discord_line2, style.line2) { set(style.copy(line2 = it)) } }
            item(key = "cover") { TemplateField(R.string.ye_discord_cover_text, style.coverText) { set(style.copy(coverText = it)) } }

            item(key = "show") { SectionLabel(R.string.ye_discord_style_show) }
            item(key = "show_cover") { SwitchRow(R.string.ye_discord_show_cover, style.showCover) { set(style.copy(showCover = it)) } }
            item(key = "show_time") { SwitchRow(R.string.ye_discord_show_time, style.showTime) { set(style.copy(showTime = it)) } }

            item(key = "buttons") { SectionLabel(R.string.ye_discord_style_buttons) }
            item(key = "button1") {
                ButtonEditor(
                    R.string.ye_discord_button1, style.button1, style.button1Label, style.button1Url,
                    onKind = { set(style.copy(button1 = it)) },
                    onLabel = { set(style.copy(button1Label = it)) },
                    onUrl = { set(style.copy(button1Url = it)) },
                )
            }
            item(key = "button2") {
                ButtonEditor(
                    R.string.ye_discord_button2, style.button2, style.button2Label, style.button2Url,
                    onKind = { set(style.copy(button2 = it)) },
                    onLabel = { set(style.copy(button2Label = it)) },
                    onUrl = { set(style.copy(button2Url = it)) },
                )
            }
            item(key = "buttons_note") {
                Text(stringResource(R.string.ye_discord_buttons_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }

            item(key = "private") { SectionLabel(R.string.ye_discord_style_private) }
            item(key = "private_desc") {
                Text(stringResource(R.string.ye_discord_private_desc), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item(key = "private_chips") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    YeSections.filter { it.kind == YeSectionKind.TRACKS }.forEach { section ->
                        val hidden = section.label in style.hiddenSections
                        FilterChip(
                            selected = hidden,
                            onClick = {
                                set(style.copy(hiddenSections = if (hidden) style.hiddenSections - section.label else style.hiddenSections + section.label))
                            },
                            label = { Text("${section.emoji} ${section.label}") },
                        )
                    }
                }
            }
        }
    }
}

/** Com'è la scheda dello stato su Discord (tema scuro di Discord). */
@Composable
private fun DiscordPreview(style: YeDiscordStyle, track: YeDiscordPresence.Track) {
    val line1 = style.render(style.line1, track)
    val line2 = style.render(style.line2, track)
    val coverText = style.render(style.coverText, track)
    val buttons = style.buttons()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF232428)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text(stringResource(R.string.ye_discord_preview_header), color = Color(0xFFB5BAC1), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (style.showCover) {
                Box(Modifier.size(64.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF3F4147)), contentAlignment = Alignment.Center) {
                    if (track.coverUrl != null) {
                        AsyncImage(track.coverUrl, null, contentScale = ContentScale.Crop, modifier = Modifier.size(64.dp))
                    } else {
                        Icon(Icons.Rounded.Album, null, tint = Color(0xFFB5BAC1))
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Ye Player", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                if (line1.isNotBlank()) Text(line1, color = Color(0xFFDBDEE1), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (line2.isNotBlank()) Text(line2, color = Color(0xFFB5BAC1), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (style.showCover && coverText.isNotBlank()) {
                    Text(stringResource(R.string.ye_discord_preview_cover_hint, coverText), color = Color(0xFF949BA4), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        if (style.showTime && track.durationMs > 0) {
            val fraction = (track.positionMs.toFloat() / track.durationMs).coerceIn(0f, 1f)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(formatTime(track.positionMs), color = Color(0xFFB5BAC1), fontSize = 11.sp)
                Box(Modifier.weight(1f).height(4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF4E5058))) {
                    Box(Modifier.fillMaxWidth(fraction).height(4.dp).background(Color.White))
                }
                Text(formatTime(track.durationMs), color = Color(0xFFB5BAC1), fontSize = 11.sp)
            }
        }
        buttons.forEach { (label, _) ->
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color(0xFF4E5058)).padding(vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
        }
    }
}

private fun formatTime(ms: Long): String {
    val s = ms / 1000
    return "%d:%02d".format(s / 60, s % 60)
}

@Composable
private fun SectionLabel(res: Int) {
    Text(stringResource(res), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun SwitchRow(res: Int, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(res), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Campo di testo con i segnaposto da toccare (si aggiungono in fondo). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TemplateField(label: Int, value: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        OutlinedTextField(
            value = value,
            onValueChange = { onChange(it.take(120)) },
            label = { Text(stringResource(label)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(
                "{title}" to R.string.ye_discord_ph_title,
                "{artist}" to R.string.ye_discord_ph_artist,
                "{era}" to R.string.ye_discord_ph_era,
                "{section}" to R.string.ye_discord_ph_section,
            ).forEach { (token, name) ->
                AssistChip(
                    onClick = { onChange(if (value.isBlank()) token else "$value · $token") },
                    label = { Text("+ " + stringResource(name)) },
                )
            }
            if (value.isNotEmpty()) {
                AssistChip(onClick = { onChange("") }, label = { Text(stringResource(R.string.ye_discord_clear)) })
            }
        }
    }
}

@Composable
private fun ButtonEditor(
    title: Int,
    kind: YeDiscordButton,
    label: String,
    url: String,
    onKind: (YeDiscordButton) -> Unit,
    onLabel: (String) -> Unit,
    onUrl: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(stringResource(title), style = MaterialTheme.typography.bodyLarge)
        val options = listOf(
            YeDiscordButton.NONE to R.string.ye_discord_button_none,
            YeDiscordButton.TRACKER to R.string.ye_discord_button_tracker,
            YeDiscordButton.CUSTOM to R.string.ye_discord_button_custom,
        )
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            options.forEachIndexed { i, (option, res) ->
                SegmentedButton(
                    selected = kind == option,
                    onClick = { onKind(option) },
                    shape = SegmentedButtonDefaults.itemShape(index = i, count = options.size),
                    icon = {},
                ) { Text(stringResource(res), maxLines = 1) }
            }
        }
        if (kind == YeDiscordButton.CUSTOM) {
            OutlinedTextField(
                value = label, onValueChange = { onLabel(it.take(32)) },
                label = { Text(stringResource(R.string.ye_discord_button_label)) },
                singleLine = true, modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = url, onValueChange = { onUrl(it.take(300)) },
                label = { Text(stringResource(R.string.ye_discord_button_url)) },
                placeholder = { Text("https://") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.width(0.dp))
    }
}
