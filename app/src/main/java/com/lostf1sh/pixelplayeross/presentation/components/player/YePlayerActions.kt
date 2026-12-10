package com.lostf1sh.pixelplayeross.presentation.components.player

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.media3.common.Player
import com.lostf1sh.pixelplayeross.R
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.yetracker.YePlayerAction
import com.lostf1sh.pixelplayeross.presentation.components.LocalMaterialTheme
import com.lostf1sh.pixelplayeross.presentation.components.ToggleSegmentButton
import racra.compose.smooth_corner_rect_library.AbsoluteSmoothCornerShape

/**
 * Ye Player: i pulsanti del player, ognuno nella posizione scelta in Impostazioni (barra in alto,
 * fila in basso o nascosto), come su iOS. Le azioni arrivano dal player in [YePlayerActionHandlers].
 */
internal class YePlayerActionHandlers(
    val song: Song,
    val isTrackerSong: Boolean,
    val bluetoothName: String?,
    val isShuffleEnabled: () -> Boolean,
    val isShuffleTransitionInProgress: Boolean,
    val repeatMode: () -> Int,
    val isFavorite: () -> Boolean,
    val isQueueActive: Boolean,
    val isSpeedChanged: Boolean,
    val isTimerActive: Boolean,
    val onOutput: () -> Unit,
    val onQueue: () -> Unit,
    val onBookmark: () -> Unit,
    val onShuffle: () -> Unit,
    val onRepeat: () -> Unit,
    val onFavorite: () -> Unit,
    val onInfo: () -> Unit,
    val onSpeed: () -> Unit,
    val onTimer: () -> Unit,
    val onLyrics: () -> Unit,
    val onShare: () -> Unit,
    val onAddToPlaylist: () -> Unit,
    val onOpenSource: () -> Unit,
)

internal class YeActionUi(
    val icon: ImageVector,
    val label: String,
    val active: Boolean,
    val enabled: Boolean,
    val activeColor: Color,
    val activeContentColor: Color,
    val onClick: () -> Unit,
)

/** Come appare un'azione; null se non si applica al brano (es. Scarica per un file locale). */
@Composable
internal fun yeActionUi(action: YePlayerAction, h: YePlayerActionHandlers): YeActionUi? {
    val scheme = LocalMaterialTheme.current
    fun ui(icon: ImageVector, label: String, onClick: () -> Unit, active: Boolean = false, enabled: Boolean = true, tone: Int = 0) =
        YeActionUi(
            icon, label, active, enabled,
            activeColor = when (tone) { 1 -> scheme.secondaryFixed; 2 -> scheme.tertiaryFixed; else -> scheme.primaryFixed },
            activeContentColor = when (tone) { 1 -> scheme.onSecondaryFixed; 2 -> scheme.onTertiaryFixed; else -> scheme.onPrimaryFixed },
            onClick = onClick,
        )
    return when (action) {
        YePlayerAction.OUTPUT -> ui(
            if (h.bluetoothName != null) Icons.Rounded.Bluetooth else ImageVector.vectorResource(R.drawable.rounded_speaker_24),
            h.bluetoothName ?: stringResource(R.string.player_audio_output_title), h.onOutput,
        )
        YePlayerAction.QUEUE -> ui(ImageVector.vectorResource(R.drawable.rounded_queue_music_24), stringResource(R.string.presentation_batch_g_player_cd_queue), h.onQueue, active = h.isQueueActive)
        YePlayerAction.BOOKMARK -> ui(ImageVector.vectorResource(R.drawable.round_bookmark_24), stringResource(R.string.audio_bookmarks_cd_add), h.onBookmark)
        YePlayerAction.SHUFFLE -> ui(
            ImageVector.vectorResource(R.drawable.rounded_shuffle_24), stringResource(R.string.cd_shuffle), h.onShuffle,
            active = h.isShuffleEnabled(), enabled = !h.isShuffleTransitionInProgress,
        )
        YePlayerAction.REPEAT -> {
            val mode = h.repeatMode()
            ui(
                ImageVector.vectorResource(if (mode == Player.REPEAT_MODE_ONE) R.drawable.rounded_repeat_one_24 else R.drawable.rounded_repeat_24),
                stringResource(R.string.cd_repeat), h.onRepeat, active = mode != Player.REPEAT_MODE_OFF, tone = 1,
            )
        }
        YePlayerAction.FAVORITE -> {
            val fav = h.isFavorite()
            ui(
                ImageVector.vectorResource(if (fav) R.drawable.round_favorite_24 else R.drawable.rounded_favorite_24),
                stringResource(R.string.cd_favorite), h.onFavorite, active = fav, tone = 2,
            )
        }
        YePlayerAction.DOWNLOAD -> if (!h.isTrackerSong) null else {
            val downloadVm: com.lostf1sh.pixelplayeross.presentation.yetracker.YePlayerDownloadViewModel =
                androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel()
            val downloads by downloadVm.downloads.collectAsStateWithLifecycle()
            val state = downloads[h.song.contentUriString]?.status
            val done = state == com.lostf1sh.pixelplayeross.data.offline.OfflineDownloadStatus.COMPLETE
            ui(
                ImageVector.vectorResource(if (done) R.drawable.rounded_download_done_24 else R.drawable.rounded_download_24),
                stringResource(R.string.ye_download), { downloadVm.toggle(h.song) }, active = state != null,
            )
        }
        YePlayerAction.INFO -> if (!h.isTrackerSong) null else
            ui(ImageVector.vectorResource(R.drawable.rounded_info_24), stringResource(R.string.ye_version_info), h.onInfo)
        YePlayerAction.SPEED -> ui(Icons.Rounded.Speed, stringResource(R.string.ye_btn_speed), h.onSpeed, active = h.isSpeedChanged)
        YePlayerAction.TIMER -> ui(ImageVector.vectorResource(R.drawable.rounded_timer_24), stringResource(R.string.ye_btn_timer), h.onTimer, active = h.isTimerActive, tone = 1)
        YePlayerAction.LYRICS -> ui(ImageVector.vectorResource(R.drawable.rounded_lyrics_24), stringResource(R.string.ye_btn_lyrics), h.onLyrics)
        YePlayerAction.SHARE -> ui(Icons.Rounded.Share, stringResource(R.string.ye_btn_share), h.onShare)
        YePlayerAction.PLAYLIST -> ui(Icons.Rounded.Add, stringResource(R.string.ye_btn_add_playlist), h.onAddToPlaylist)
        YePlayerAction.SOURCE -> if (com.lostf1sh.pixelplayeross.data.yetracker.yeOriginalLink(h.song.contentUriString) == null) null else
            ui(Icons.AutoMirrored.Rounded.OpenInNew, stringResource(R.string.ye_btn_open_source), h.onOpenSource)
    }
}

/** I pulsanti tondi della barra in alto del player. */
@Composable
internal fun YeTopBarActions(actions: List<YePlayerAction>, h: YePlayerActionHandlers, accent: Color, onAccent: Color) {
    Row(
        modifier = Modifier.padding(end = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        actions.forEach { action ->
            val ui = yeActionUi(action, h) ?: return@forEach
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(if (ui.active) accent.copy(alpha = 0.9f) else onAccent.copy(alpha = 0.7f))
                    .clickable(enabled = ui.enabled, onClick = ui.onClick),
                contentAlignment = Alignment.Center,
            ) {
                Icon(ui.icon, contentDescription = ui.label, tint = if (ui.active) onAccent else accent)
            }
        }
    }
}

/** La fila di pulsanti sotto i controlli (stesso stile della fila di PixelPlayer). */
@Composable
internal fun YeBottomActionRow(actions: List<YePlayerAction>, h: YePlayerActionHandlers, modifier: Modifier = Modifier) {
    val items = actions.mapNotNull { action -> yeActionUi(action, h) }
    if (items.isEmpty()) return
    val rowCorners = 60.dp
    val shape = remember {
        AbsoluteSmoothCornerShape(
            cornerRadiusBL = rowCorners, smoothnessAsPercentTR = 60,
            cornerRadiusBR = rowCorners, smoothnessAsPercentBL = 60,
            cornerRadiusTL = rowCorners, smoothnessAsPercentBR = 60,
            cornerRadiusTR = rowCorners, smoothnessAsPercentTL = 60,
        )
    }
    val scheme = LocalMaterialTheme.current
    val inactiveBg = scheme.onSurface.copy(alpha = 0.07f)
    Box(modifier = modifier.background(scheme.surfaceContainerLowest.copy(alpha = 0.7f), shape)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(6.dp).clip(shape),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items.forEach { ui ->
                ToggleSegmentButton(
                    modifier = Modifier.weight(1f),
                    active = ui.active,
                    enabled = ui.enabled,
                    activeColor = ui.activeColor,
                    activeCornerRadius = rowCorners,
                    activeContentColor = ui.activeContentColor,
                    inactiveColor = inactiveBg,
                    inactiveContentColor = scheme.onSurface,
                    onClick = ui.onClick,
                    imageVector = ui.icon,
                    contentDesc = ui.label,
                )
            }
        }
    }
}

/** Condivide il brano: il link al file per i brani del tracker, altrimenti titolo e artista. */
internal fun shareSong(context: android.content.Context, song: Song) {
    // Per i brani del tracker si condivide la pagina del file originale, non il link diretto all'audio.
    val link = com.lostf1sh.pixelplayeross.data.yetracker.yeOriginalLink(song.contentUriString)
        ?: song.contentUriString.takeIf { it.startsWith("http") }
    val text = buildString {
        append(song.title)
        if (song.displayArtist.isNotBlank()) append(" — ").append(song.displayArtist)
        if (link != null) append("\n").append(link)
    }
    val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(android.content.Intent.EXTRA_TEXT, text)
    }
    context.startActivity(android.content.Intent.createChooser(intent, null).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK))
}

/** Apre nel browser la pagina del file originale sul tracker. */
internal fun openSongSource(context: android.content.Context, song: Song) {
    val link = com.lostf1sh.pixelplayeross.data.yetracker.yeOriginalLink(song.contentUriString) ?: return
    runCatching {
        context.startActivity(
            android.content.Intent(android.content.Intent.ACTION_VIEW, android.net.Uri.parse(link))
                .addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}
