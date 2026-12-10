package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.offline.CloudOfflineRepository
import com.lostf1sh.pixelplayeross.data.offline.OfflineDownload
import com.lostf1sh.pixelplayeross.data.yetracker.YeDownloadStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Il pulsante Scarica del player: stato e azioni sul brano in riproduzione. */
@HiltViewModel
class YePlayerDownloadViewModel @Inject constructor(
    private val offline: CloudOfflineRepository,
    private val store: YeDownloadStore,
) : ViewModel() {
    val downloads: StateFlow<Map<String, OfflineDownload>> = offline.observeAll()
        .map { list -> list.associateBy { it.sourceUri } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    fun toggle(song: Song) {
        viewModelScope.launch {
            val current = downloads.value[song.contentUriString]
            if (current != null) {
                offline.remove(song)
            } else {
                store.rememberOrigin(listOf(song))
                runCatching { offline.enqueueAll(listOf(song)) }
            }
        }
    }
}
