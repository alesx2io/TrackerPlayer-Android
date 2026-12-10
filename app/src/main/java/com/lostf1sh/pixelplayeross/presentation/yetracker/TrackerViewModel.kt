package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.data.yetracker.YeAudioFile
import com.lostf1sh.pixelplayeross.data.yetracker.YeEra
import com.lostf1sh.pixelplayeross.data.yetracker.YeManifest
import com.lostf1sh.pixelplayeross.data.yetracker.YeSyncState
import com.lostf1sh.pixelplayeross.data.yetracker.YeTab
import com.lostf1sh.pixelplayeross.data.yetracker.YeTrack
import com.lostf1sh.pixelplayeross.data.yetracker.YeTrackerRepository
import com.lostf1sh.pixelplayeross.data.yetracker.YeEmbeddedArt
import com.lostf1sh.pixelplayeross.data.yetracker.YeSectionKind
import kotlinx.coroutines.flow.first
import com.lostf1sh.pixelplayeross.data.yetracker.YeSectionTab
import com.lostf1sh.pixelplayeross.data.yetracker.YeSections
import com.lostf1sh.pixelplayeross.data.yetracker.YeMediaFile
import com.lostf1sh.pixelplayeross.data.yetracker.YeMediaKind
import com.lostf1sh.pixelplayeross.data.yetracker.audioFiles
import com.lostf1sh.pixelplayeross.data.yetracker.mediaFiles
import com.lostf1sh.pixelplayeross.data.yetracker.yeSectionFor
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.combine
import com.lostf1sh.pixelplayeross.data.yetracker.YeSection
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@Immutable
sealed interface TabLoad {
    data object Loading : TabLoad
    data class Ready(val tab: YeTab) : TabLoad
    data class Error(val message: String) : TabLoad
}

/** Un brano del tracker con il suo primo file riproducibile già convertito in [Song]. */
@Immutable
data class TrackerItem(
    val track: YeTrack,
    val era: YeEra,
    val song: Song?,
    val files: List<YeAudioFile>,
    /** Video, immagini e altri file non audio collegati al brano. */
    val media: List<YeMediaFile>,
    /** Copertina incorporata nel file audio, se c'è. */
    val embeddedArt: YeEmbeddedArt?,
    /** Copertina dell'era, usata quando il file non ne ha una propria. */
    val coverUrl: String?,
)

enum class TrackerViewMode { ALBUM, LIST }

/** Stato di caricamento delle sezioni senza brani (Art, Tracklists, Groupbuys, Samples). */
@Immutable
sealed interface ExtraLoad {
    data object Loading : ExtraLoad
    data class Ready(val data: YeSectionTab<*>) : ExtraLoad
    data class Error(val message: String) : ExtraLoad
}

@HiltViewModel
class TrackerViewModel @Inject constructor(
    @dagger.hilt.android.qualifiers.ApplicationContext private val appContext: android.content.Context,
    private val repository: YeTrackerRepository,
    private val offlineRepository: com.lostf1sh.pixelplayeross.data.offline.CloudOfflineRepository,
    private val downloadStore: com.lostf1sh.pixelplayeross.data.yetracker.YeDownloadStore,
) : ViewModel() {

    /** Stato dei download per URI del brano (in coda, in corso, completato, fallito). */
    val downloads: StateFlow<Map<String, com.lostf1sh.pixelplayeross.data.offline.OfflineDownload>> =
        offlineRepository.observeAll()
            .map { list -> list.associateBy { it.sourceUri } }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val messages: SharedFlow<String> = _messages.asSharedFlow()

    /** Scarica uno o più brani (singolo, era intera o sezione intera). */
    fun download(songs: List<Song>) {
        if (songs.isEmpty()) return
        viewModelScope.launch {
            downloadStore.rememberOrigin(songs)
            val queued = runCatching { offlineRepository.enqueueAll(songs) }
            _messages.tryEmit(
                queued.fold(
                    onSuccess = { n ->
                        when {
                            n == 0 -> appContext.getString(com.lostf1sh.pixelplayeross.R.string.ye_dl_already)
                            else -> appContext.resources.getQuantityString(com.lostf1sh.pixelplayeross.R.plurals.ye_dl_queued, n, n)
                        }
                    },
                    onFailure = { appContext.getString(com.lostf1sh.pixelplayeross.R.string.ye_dl_failed_msg, it.message ?: "") },
                ),
            )
        }
    }

    fun removeDownload(song: Song) {
        viewModelScope.launch { offlineRepository.remove(song) }
    }

    private val _selected = MutableStateFlow("main")
    val selected: StateFlow<String> = _selected.asStateFlow()

    private val _tabs = MutableStateFlow<Map<String, TabLoad>>(emptyMap())
    val tabs: StateFlow<Map<String, TabLoad>> = _tabs.asStateFlow()

    private val _refreshing = MutableStateFlow(false)
    val refreshing: StateFlow<Boolean> = _refreshing.asStateFlow()

    private val _manifest = MutableStateFlow<YeManifest?>(null)
    val manifest: StateFlow<YeManifest?> = _manifest.asStateFlow()

    val syncState: StateFlow<YeSyncState> = repository.syncState

    private val _viewModes = MutableStateFlow(
        YeSections.associate { section ->
            section.key to if (repository.viewMode(section.key) == YeTrackerRepository.VIEW_LIST) TrackerViewMode.LIST else TrackerViewMode.ALBUM
        },
    )
    val viewModes: StateFlow<Map<String, TrackerViewMode>> = _viewModes.asStateFlow()

    /** true = selettore compatto (sezione corrente + elenco), false = schede scorrevoli. */
    val compactSections: StateFlow<Boolean> = repository.compactSectionsFlow

    fun setCompactSections(value: Boolean) {
        repository.setCompactSections(value)
    }

    // --- Sezioni: ordine e visibilità scelti dall'utente ---

    // Stato condiviso nel repository: una modifica dalle Impostazioni si vede subito nel Tracker.
    private val _sectionOrder = repository.sectionOrderFlow
    private val _hiddenSections = repository.hiddenSectionsFlow
    val hiddenSections: StateFlow<Set<String>> = _hiddenSections

    /** Tutte le sezioni nell'ordine scelto (quelle nuove in fondo). */
    val orderedSections: StateFlow<List<YeSection>> = _sectionOrder
        .map { order -> orderedSectionsFor(order) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, orderedSectionsFor(_sectionOrder.value))

    /** Le sezioni da mostrare nelle schede e nel menu. */
    val visibleSections: StateFlow<List<YeSection>> = combine(orderedSections, _hiddenSections) { ordered, hidden ->
        ordered.filter { it.key !in hidden }.ifEmpty { listOf(YeSections.first()) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, YeSections.filter { it.key !in _hiddenSections.value })

    private fun orderedSectionsFor(order: List<String>): List<YeSection> {
        val byKey = YeSections.associateBy { it.key }
        return order.mapNotNull { byKey[it] } + YeSections.filter { it.key !in order }
    }

    fun moveSection(fromKey: String, toKey: String) {
        val keys = orderedSections.value.map { it.key }.toMutableList()
        val from = keys.indexOf(fromKey)
        val to = keys.indexOf(toKey)
        if (from < 0 || to < 0) return
        keys.add(to, keys.removeAt(from))
        repository.setSectionOrder(keys)
    }

    fun setSectionHidden(key: String, hidden: Boolean) {
        val next = if (hidden) _hiddenSections.value + key else _hiddenSections.value - key
        // Almeno una sezione resta visibile.
        if (next.size >= YeSections.size) return
        repository.setHiddenSections(next)
        if (hidden && _selected.value == key) {
            visibleSections.value.firstOrNull { it.key != key }?.let { select(it.key) }
        }
    }

    fun resetSections() {
        repository.setSectionOrder(emptyList())
        repository.setHiddenSections(emptySet())
    }

    // --- Griglia e pagina dell'era ---

    /** Copertine per riga nella griglia delle ere (1...5). */
    val gridColumns: StateFlow<Int> = repository.gridColumnsFlow
    fun setGridColumns(value: Int) {
        repository.setGridColumns(value)
    }

    /** true = i colori della copertina riempiono la pagina dell'era (come Apple Music). */
    val eraImmersive: StateFlow<Boolean> = repository.eraImmersiveFlow
    fun setEraImmersive(value: Boolean) {
        repository.setEraImmersive(value)
    }

    fun viewMode(key: String): TrackerViewMode = _viewModes.value[key] ?: TrackerViewMode.ALBUM

    fun toggleViewMode(key: String) {
        val next = if (viewMode(key) == TrackerViewMode.ALBUM) TrackerViewMode.LIST else TrackerViewMode.ALBUM
        repository.setViewMode(key, if (next == TrackerViewMode.LIST) YeTrackerRepository.VIEW_LIST else YeTrackerRepository.VIEW_ALBUM)
        _viewModes.update { it + (key to next) }
    }

    private val erasCache = HashMap<String, Pair<YeTab, List<YeEra>>>()

    /**
     * Le ere da mostrare per una sezione. Le sezioni trasversali (Best Of, Grails, Recent...)
     * arrivano dal tracker come un'unica "era": le raggruppiamo per era d'origine, prendendo
     * copertina, colore e descrizione dall'era vera, così si sfogliano come Unreleased.
     */
    fun erasFor(tabKey: String, tab: YeTab): List<YeEra> {
        erasCache[tabKey]?.let { (cachedTab, eras) -> if (cachedTab === tab) return eras }
        val eras = if (tab.eras.size == 1 && tab.eras.first().tracks.any { it.era != null }) {
            val single = tab.eras.first()
            single.tracks
                .groupBy { it.era?.takeIf { e -> e.isNotBlank() } ?: single.name }
                .map { (name, tracks) ->
                    repository.eraByName(name)?.copy(tracks = tracks, statsRaw = "")
                        ?: YeEra(name = name, tracks = tracks, coverArt = repository.coverForEra(name))
                }
        } else {
            tab.eras
        }
        // Se Unreleased non è ancora caricata le copertine mancano: si ricalcola alla prossima volta.
        if (eras !== tab.eras && !repository.coverSourcesLoaded()) return eras
        erasCache[tabKey] = tab to eras
        return eras
    }

    private val _extras = MutableStateFlow<Map<String, ExtraLoad>>(emptyMap())
    val extras: StateFlow<Map<String, ExtraLoad>> = _extras.asStateFlow()

    private fun isExtra(key: String) = yeSectionFor(key).kind != YeSectionKind.TRACKS

    private suspend fun fetchExtra(key: String, refresh: Boolean): YeSectionTab<*> = when (yeSectionFor(key).kind) {
        YeSectionKind.ART -> repository.artTab(refresh)
        YeSectionKind.TRACKLISTS -> repository.tracklistsTab(refresh)
        YeSectionKind.GROUPBUYS -> repository.groupbuysTab(refresh)
        YeSectionKind.SAMPLES -> repository.samplesTab(refresh)
        YeSectionKind.TRACKS -> error("non è una sezione extra")
    }

    private fun loadExtra(key: String, refresh: Boolean = false) {
        val current = _extras.value[key]
        if (!refresh && (current is ExtraLoad.Ready || current is ExtraLoad.Loading)) return
        if (current !is ExtraLoad.Ready) _extras.update { it + (key to ExtraLoad.Loading) }
        viewModelScope.launch {
            val result = runCatching { fetchExtra(key, refresh) }
            _extras.update {
                it + (key to result.fold(
                    { data -> ExtraLoad.Ready(data) },
                    { e -> (it[key] as? ExtraLoad.Ready) ?: ExtraLoad.Error(e.message ?: appContext.getString(com.lostf1sh.pixelplayeross.R.string.ye_network_error)) },
                ))
            }
        }
    }

    init {
        viewModelScope.launch {
            repository.extraUpdates.collect { key -> loadExtra(key, refresh = false) }
        }
        load("main")
        prefetchSections()
        // Se la sezione aperta viene nascosta (anche dalle Impostazioni), si passa alla prima visibile.
        viewModelScope.launch {
            visibleSections.collect { visible ->
                if (visible.none { it.key == _selected.value }) visible.firstOrNull()?.let { select(it.key) }
            }
        }
        viewModelScope.launch {
            repository.tabUpdates.collect { (key, tab) -> _tabs.update { it + (key to TabLoad.Ready(tab)) } }
        }
        viewModelScope.launch {
            runCatching { repository.manifest() }.onSuccess { _manifest.value = it }
            // Tiene allineata la libreria (Album, Artisti, Preferiti...) con il tracker.
            repository.syncLibrary()
        }
    }

    /**
     * Carica in anticipo, una alla volta e senza fretta, le altre sezioni con brani visibili (dalla
     * cache su disco, poi aggiornate in background). Così cambiando sezione la griglia è già
     * pronta: prima si vedeva la rotella per mezzo secondo e poi la griglia compariva di colpo.
     */
    private fun prefetchSections() {
        viewModelScope.launch {
            _tabs.first { it["main"] is TabLoad.Ready || it["main"] is TabLoad.Error }
            kotlinx.coroutines.delay(1200)
            val keys = visibleSections.value.filter { it.kind == YeSectionKind.TRACKS }.map { it.key }
            for (key in keys) {
                if (_tabs.value[key] != null) continue
                _tabs.update { it + (key to TabLoad.Loading) }
                val result = runCatching { repository.tab(key) }
                _tabs.update { current ->
                    result.fold(
                        { tab -> current + (key to TabLoad.Ready(tab)) },
                        { current - key }, // riproverà quando la sezione viene aperta
                    )
                }
                if (result.isFailure && _selected.value == key) load(key)
                result.getOrNull()?.let { erasFor(key, it) }
                kotlinx.coroutines.delay(150)
            }
        }
    }

    fun select(key: String) {
        _selected.value = key
        if (isExtra(key)) loadExtra(key) else load(key)
    }

    fun load(key: String) {
        val current = _tabs.value[key]
        if (current is TabLoad.Ready || current is TabLoad.Loading) return
        _tabs.update { it + (key to TabLoad.Loading) }
        viewModelScope.launch {
            val result = runCatching { repository.tab(key) }
            _tabs.update {
                it + (key to result.fold({ tab -> TabLoad.Ready(tab) }, { e -> TabLoad.Error(e.message ?: appContext.getString(com.lostf1sh.pixelplayeross.R.string.ye_network_error)) }))
            }
        }
    }

    fun refresh() {
        if (_refreshing.value) return
        val key = _selected.value
        if (isExtra(key)) {
            loadExtra(key, refresh = true)
            return
        }
        _refreshing.value = true
        viewModelScope.launch {
            runCatching { repository.manifest(refresh = true) }.onSuccess { _manifest.value = it }
            runCatching { repository.refreshTab(key) }.onSuccess { tab ->
                _tabs.update { it + (key to TabLoad.Ready(tab)) }
            }
            _refreshing.value = false
            repository.syncLibrary(force = true)
        }
    }

    fun retry(key: String) {
        if (isExtra(key)) {
            _extras.update { it - key }
            loadExtra(key)
            return
        }
        _tabs.update { it - key }
        load(key)
    }

    fun itemsFor(tabKey: String, tab: YeTab, era: YeEra): List<TrackerItem> {
        val label = yeSectionFor(tabKey).label
        return era.tracks.map { track ->
            val files = track.audioFiles(tab.files)
            val song = files.firstOrNull()?.let { repository.toSong(track, era.name, era.coverArt, label, it) }
            val media = track.mediaFiles(tab.files).filter { it.kind != YeMediaKind.AUDIO }
            // Tutti i brani di un album hanno la copertina dell'album: la copertina incorporata nei
            // file (es. "Tulsa" in God's Country, tutta bianca) non si usa più nelle righe.
            TrackerItem(track, era, song, files, media, null, era.coverArt ?: song?.albumArtUriString ?: repository.coverForEra(track.era))
        }
    }

    fun songForFile(tabKey: String, item: TrackerItem, file: YeAudioFile): Song =
        repository.toSong(item.track, item.era.name, item.era.coverArt, yeSectionFor(tabKey).label, file)

    fun search(tabKey: String, tab: YeTab, query: String): List<TrackerItem> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return erasFor(tabKey, tab).flatMap { era ->
            itemsFor(tabKey, tab, era).filter { item ->
                item.track.name.raw.lowercase().contains(q) ||
                    item.track.ogFilename?.lowercase()?.contains(q) == true ||
                    era.name.lowercase().contains(q)
            }
        }
    }
}
