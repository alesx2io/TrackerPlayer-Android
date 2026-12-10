package com.lostf1sh.pixelplayeross.data.yetracker

import android.content.Context
import com.lostf1sh.pixelplayeross.data.database.AlbumEntity
import com.lostf1sh.pixelplayeross.data.database.ArtistEntity
import com.lostf1sh.pixelplayeross.data.database.MusicDao
import com.lostf1sh.pixelplayeross.data.database.SongArtistCrossRef
import com.lostf1sh.pixelplayeross.data.database.SongEntity
import com.lostf1sh.pixelplayeross.data.database.SourceType
import com.lostf1sh.pixelplayeross.data.database.serializeArtistRefs
import com.lostf1sh.pixelplayeross.data.model.ArtistRef
import com.lostf1sh.pixelplayeross.data.model.Song
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import kotlinx.serialization.decodeFromString
import okhttp3.Cache
import okhttp3.CacheControl
import okhttp3.OkHttpClient
import okhttp3.Request
import timber.log.Timber
import com.lostf1sh.pixelplayeross.utils.GenreParser
import java.io.File
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.concurrent.ConcurrentHashMap
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sorgente "Ye Tracker": legge l'API JSON di yetracker.cc (generata dal foglio Google di
 * yetracker.net) e sincronizza i brani riproducibili nella libreria unificata di PixelPlayer
 * con `source_type = YETRACKER`. Gli URL audio sono link diretti a imgur.gg, quindi il player
 * li riproduce in streaming senza proxy.
 */
@Singleton
class YeTrackerRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val musicDao: MusicDao,
    baseClient: OkHttpClient,
) {
    private val httpCache = Cache(File(context.cacheDir, "yetracker_http"), 128L * 1024 * 1024)

    /** Spazio occupato dai dati del tracker salvati e svuotamento (Impostazioni → Spazio e cache). */
    fun httpCacheSize(): Long = runCatching { httpCache.size() + savedDir.walkTopDown().filter { it.isFile }.sumOf { it.length() } }.getOrDefault(0L)
    fun clearHttpCache() {
        runCatching { httpCache.evictAll() }
        runCatching { savedDir.deleteRecursively() }
    }

    /**
     * Copie permanenti delle sezioni (non si svuotano da sole come la cache HTTP): si usano quando
     * il server non risponde. Unreleased a volte va in 504 perché il server la genera in decine
     * di secondi; senza questa copia l'app mostrava l'errore invece del tracker.
     */
    private val savedDir = File(context.filesDir, "yetracker_saved")

    private fun savedFile(url: String): File =
        File(savedDir, url.substringAfter("/api/").replace('/', '_').ifBlank { "root" } + ".json")

    private val client: OkHttpClient = baseClient.newBuilder()
        .cache(httpCache)
        // Il server genera Unreleased in 20-40 secondi: si aspetta fino a due minuti.
        .readTimeout(120, TimeUnit.SECONDS)
        .callTimeout(150, TimeUnit.SECONDS)
        .build()

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        explicitNulls = false
    }

    private val prefs by lazy { context.getSharedPreferences("yetracker", Context.MODE_PRIVATE) }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val inflightLock = Mutex()
    private val inflight = HashMap<String, Deferred<Any>>()
    private val syncMutex = Mutex()
    private val tabs = ConcurrentHashMap<String, YeTab>()
    @Volatile private var manifest: YeManifest? = null

    /** Sezioni aggiornate dalla rete dopo essere state mostrate dalla cache. */
    private val _tabUpdates = MutableSharedFlow<Pair<String, YeTab>>(extraBufferCapacity = 16)
    val tabUpdates: SharedFlow<Pair<String, YeTab>> = _tabUpdates.asSharedFlow()

    private val _syncState = MutableStateFlow<YeSyncState>(YeSyncState.Idle)
    val syncState: StateFlow<YeSyncState> = _syncState.asStateFlow()

    /** Il manifest è piccolo e veloce: sempre dalla rete, con la cache come riserva offline. */
    suspend fun manifest(refresh: Boolean = false): YeManifest {
        if (!refresh) manifest?.let { return it }
        return deduped("manifest") {
            fetchNetworkOrCache<YeManifest>("$BASE_URL/api/manifest").also { manifest = it }
        }
    }

    /**
     * Una sezione del tracker, prima dalla cache. Se c'è una copia in cache viene restituita subito
     * e la versione aggiornata arriva in background su [tabUpdates]: alcune sezioni (Unreleased,
     * ~1,4 MB compressi) il server le genera in decine di secondi.
     */
    suspend fun tab(key: String): YeTab {
        tabs[key]?.let { return it }
        val cached = runCatching { fetchCacheOnly<YeTab>(tabUrl(key)) }.getOrNull()
        if (cached != null) {
            tabs[key] = cached
            scope.launch { runCatching { refreshTab(key) } }
            return cached
        }
        return refreshTab(key)
    }

    /** Scarica la sezione dalla rete; richieste contemporanee per la stessa sezione si uniscono. */
    suspend fun refreshTab(key: String): YeTab = deduped("tab:$key") {
        val fresh = fetchNetworkOrCache<YeTab>(tabUrl(key))
        val previous = tabs.put(key, fresh)
        if (previous != fresh) _tabUpdates.tryEmit(key to fresh)
        fresh
    }

    private fun tabUrl(key: String) = "$BASE_URL/api/tab/$key"

    // --- Sezioni senza brani (Art, Tracklists, Groupbuys, Samples) -------------------------
    private val extraTabs = ConcurrentHashMap<String, Any>()
    private val _extraUpdates = MutableSharedFlow<String>(extraBufferCapacity = 8)
    /** Chiave della sezione aggiornata dalla rete dopo essere stata mostrata dalla cache. */
    val extraUpdates: SharedFlow<String> = _extraUpdates.asSharedFlow()

    suspend fun artTab(refresh: Boolean = false): YeSectionTab<YeArtEntry> = extraTab("art", refresh)
    suspend fun tracklistsTab(refresh: Boolean = false): YeSectionTab<YeTracklistEntry> = extraTab("tracklists", refresh)
    suspend fun groupbuysTab(refresh: Boolean = false): YeSectionTab<YeGroupBuyEntry> = extraTab("groupbuys", refresh)
    suspend fun samplesTab(refresh: Boolean = false): YeSectionTab<YeSampleEntry> = extraTab("samples", refresh)

    @Suppress("UNCHECKED_CAST")
    private suspend inline fun <reified T : Any> extraTab(key: String, refresh: Boolean): T {
        if (!refresh) extraTabs[key]?.let { return it as T }
        if (!refresh) {
            val cached = runCatching { fetchCacheOnly<T>(tabUrl(key)) }.getOrNull()
            if (cached != null) {
                extraTabs[key] = cached
                scope.launch {
                    runCatching {
                        deduped("extra:$key") { fetchNetworkOrCache<T>(tabUrl(key)) }
                    }.onSuccess { fresh ->
                        if (fresh != cached) { extraTabs[key] = fresh; _extraUpdates.tryEmit(key) }
                    }
                }
                return cached
            }
        }
        return deduped("extra:$key") { fetchNetworkOrCache<T>(tabUrl(key)) }.also { extraTabs[key] = it }
    }

    @Suppress("UNCHECKED_CAST")
    private suspend fun <T : Any> deduped(id: String, block: suspend () -> T): T {
        val deferred = inflightLock.withLock {
            inflight[id] ?: scope.async { block() }.also { job ->
                inflight[id] = job
                job.invokeOnCompletion { scope.launch { inflightLock.withLock { if (inflight[id] === job) inflight.remove(id) } } }
            }
        }
        return deferred.await() as T
    }

    private suspend inline fun <reified T> fetchNetworkOrCache(url: String): T = withContext(Dispatchers.IO) {
        // Revalida con ETag: se il tracker non è cambiato il server risponde 304 e si usa la cache.
        val request = Request.Builder().url(url).cacheControl(CacheControl.Builder().noCache().build()).build()
        try {
            execute<T>(request)
        } catch (first: IOException) {
            // 504 o timeout: il server spesso finisce di generare la sezione poco dopo. Si riprova
            // una volta, poi si usa la copia salvata (cache HTTP o file permanente).
            Timber.tag(TAG).w(first, "Prima richiesta fallita per %s, riprovo", url)
            kotlinx.coroutines.delay(4_000)
            try {
                execute<T>(request)
            } catch (e: IOException) {
                Timber.tag(TAG).w(e, "Server non disponibile, uso la copia salvata per %s", url)
                runCatching { execute<T>(Request.Builder().url(url).cacheControl(CacheControl.FORCE_CACHE).build()) }
                    .getOrNull()
                    ?: readSaved<T>(url)
                    ?: throw e
            }
        }
    }

    private suspend inline fun <reified T> fetchCacheOnly(url: String): T = withContext(Dispatchers.IO) {
        runCatching { execute<T>(Request.Builder().url(url).cacheControl(CacheControl.FORCE_CACHE).build()) }
            .getOrNull()
            ?: readSaved<T>(url)
            ?: throw IOException("Nessuna copia salvata per $url")
    }

    @OptIn(ExperimentalSerializationApi::class)
    private inline fun <reified T> readSaved(url: String): T? = runCatching {
        val file = savedFile(url)
        if (!file.isFile) return@runCatching null
        file.inputStream().buffered().use { json.decodeFromStream<T>(it) }
    }.getOrNull()

    @OptIn(ExperimentalSerializationApi::class)
    private inline fun <reified T> execute(request: Request): T =
        client.newCall(request).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code} su ${request.url}")
            val bytes = r.body.bytes()
            val value = json.decodeFromString<T>(bytes.decodeToString())
            // Risposta valida: si aggiorna la copia permanente (in un file temporaneo, poi rinominato,
            // così una scrittura interrotta non rovina quella vecchia).
            if (r.networkResponse != null && r.networkResponse?.code != 304 || !savedFile(request.url.toString()).isFile) {
                runCatching {
                    val target = savedFile(request.url.toString())
                    target.parentFile?.mkdirs()
                    val tmp = File(target.parentFile, target.name + ".tmp")
                    tmp.writeBytes(bytes)
                    tmp.renameTo(target)
                }
            }
            value
        }

    // ---------------------------------------------------------------------------------------
    // Conversione in brani della libreria
    // ---------------------------------------------------------------------------------------

    /**
     * Copertina di un'era per nome. Le sezioni trasversali (Best Of, Grails...) non hanno le
     * copertine delle ere d'origine: le prendiamo da Unreleased/Released.
     */
    fun coverForEra(eraName: String?): String? = eraByName(eraName)?.coverArt

    /**
     * L'era "vera" con questo nome (da Unreleased/Released/Recent), per copertina e descrizione.
     * Le sezioni trasversali scrivono i nomi in modo diverso: "DAYTONA" invece di
     * "Pusha T - DAYTONA", "NASIR" invece di "Nas - NASIR". Prima si cercava il nome esatto e
     * queste ere restavano senza copertina; ora si confrontano maiuscole, punteggiatura e il
     * nome senza l'artista davanti.
     */
    private val eraLookup = java.util.concurrent.ConcurrentHashMap<String, Any>()
    @Volatile private var eraLookupStamp = emptyList<Int>()
    private object NoEra

    fun eraByName(eraName: String?): YeEra? {
        if (eraName.isNullOrBlank()) return null
        // Cache dei risultati, valida finché non cambiano le sezioni da cui si prendono le copertine
        // (nelle liste lunghe la stessa era viene cercata migliaia di volte).
        val stamp = COVER_SOURCES.map { System.identityHashCode(tabs[it]) }
        if (stamp != eraLookupStamp) {
            eraLookup.clear()
            eraLookupStamp = stamp
        }
        eraLookup[eraName]?.let { return it as? YeEra }
        val found = findEra(eraName)
        eraLookup[eraName] = found ?: NoEra
        return found
    }

    private fun findEra(eraName: String): YeEra? {
        val exact = eraName.trim().lowercase(Locale.ROOT)
        for (source in COVER_SOURCES) {
            tabs[source]?.eras?.firstOrNull { it.name.trim().lowercase(Locale.ROOT) == exact }?.let { return it }
        }
        val wanted = setOf(eraKey(eraName), eraKey(withoutArtist(eraName)))
        for (source in COVER_SOURCES) {
            tabs[source]?.eras?.firstOrNull { era ->
                eraKey(era.name) in wanted || eraKey(withoutArtist(era.name)) in wanted
            }?.let { return it }
        }
        return null
    }

    /** true quando le sezioni da cui prendere le copertine sono già caricate. */
    fun coverSourcesLoaded(): Boolean = tabs["main"] != null

    private fun withoutArtist(name: String): String = name.substringAfter(" - ", name)

    private fun eraKey(name: String): String =
        name.lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '¥' || it == '$' }

    // Preferenze del Tracker condivise: Impostazioni e Tracker usano ViewModel diversi, quindi lo
    // stato vive qui (singleton) e ogni modifica si vede subito in tutte le schermate.

    /** Come scegliere la sezione: fila di schede scorrevoli o selettore compatto. */
    private val _compactSections by lazy { MutableStateFlow(prefs.getBoolean("compact_sections", false)) }
    val compactSectionsFlow: StateFlow<Boolean> get() = _compactSections
    fun compactSections(): Boolean = _compactSections.value
    fun setCompactSections(value: Boolean) {
        prefs.edit().putBoolean("compact_sections", value).apply()
        _compactSections.value = value
    }

    // Ordine e visibilità delle sezioni, copertine per riga, stile della pagina dell'era.
    private val _sectionOrder by lazy {
        MutableStateFlow((prefs.getString("section_order", "") ?: "").split(',').filter { it.isNotBlank() })
    }
    val sectionOrderFlow: StateFlow<List<String>> get() = _sectionOrder
    fun sectionOrder(): List<String> = _sectionOrder.value
    fun setSectionOrder(keys: List<String>) {
        prefs.edit().putString("section_order", keys.joinToString(",")).apply()
        _sectionOrder.value = keys
    }

    private val _hiddenSections by lazy {
        MutableStateFlow((prefs.getString("hidden_sections", "") ?: "").split(',').filter { it.isNotBlank() }.toSet())
    }
    val hiddenSectionsFlow: StateFlow<Set<String>> get() = _hiddenSections
    fun hiddenSections(): Set<String> = _hiddenSections.value
    fun setHiddenSections(keys: Set<String>) {
        prefs.edit().putString("hidden_sections", keys.joinToString(",")).apply()
        _hiddenSections.value = keys
    }

    private val _gridColumns by lazy { MutableStateFlow(prefs.getInt("grid_columns", 2).coerceIn(1, 5)) }
    val gridColumnsFlow: StateFlow<Int> get() = _gridColumns
    fun gridColumns(): Int = _gridColumns.value
    fun setGridColumns(value: Int) {
        prefs.edit().putInt("grid_columns", value.coerceIn(1, 5)).apply()
        _gridColumns.value = value.coerceIn(1, 5)
    }

    private val _eraImmersive by lazy { MutableStateFlow(prefs.getBoolean("era_immersive", true)) }
    val eraImmersiveFlow: StateFlow<Boolean> get() = _eraImmersive
    fun eraImmersive(): Boolean = _eraImmersive.value
    fun setEraImmersive(value: Boolean) {
        prefs.edit().putBoolean("era_immersive", value).apply()
        _eraImmersive.value = value
    }

    fun viewMode(sectionKey: String): String = prefs.getString("view_$sectionKey", VIEW_ALBUM) ?: VIEW_ALBUM
    fun setViewMode(sectionKey: String, mode: String) = prefs.edit().putString("view_$sectionKey", mode).apply()

    /** Il brano della libreria corrispondente a [file] di [track]; stesso id della sincronizzazione. */
    /**
     * La voce del tracker di un brano in riproduzione: cerca nelle sezioni già caricate e, se
     * serve, carica quella del brano (il genere del brano è il nome della sezione) e Unreleased.
     */
    suspend fun versionFor(song: Song): Triple<YeTrack, YeEra, YeTab>? {
        val fileId = song.contentUriString.substringAfterLast('/').substringBefore('-').substringBefore('?')
        if (fileId.isBlank()) return null
        fun search(): Triple<YeTrack, YeEra, YeTab>? {
            for (tab in tabs.values) for (era in tab.eras) for (track in era.tracks) {
                if (track.links.any { it.contains("imgur.gg/f/$fileId") }) return Triple(track, era, tab)
            }
            return null
        }
        search()?.let { return it }
        val key = com.lostf1sh.pixelplayeross.utils.GenreParser.split(song.genre).firstNotNullOfOrNull { label -> YeSections.firstOrNull { it.label == label }?.key }
        if (key != null) runCatching { tab(key) }
        search()?.let { return it }
        runCatching { tab("main") }
        return search()
    }

    fun toSong(track: YeTrack, eraName: String, coverArt: String?, sectionLabel: String, file: YeAudioFile): Song {
        val artists = artistRefsFor(track)
        val primary = artists.first()
        val albumName = track.era?.takeIf { it.isNotBlank() } ?: eraName
        val cover = (if (track.era != null && track.era != eraName) coverForEra(track.era) else null)
            ?: coverArt ?: coverForEra(albumName)
        return Song(
            id = songIdFor(file.id).toString(),
            title = track.name.title.ifBlank { file.fileName },
            artist = primary.name,
            artistId = primary.id,
            artists = artists,
            album = albumName,
            albumId = albumIdFor(albumName),
            albumArtist = MAIN_ARTIST,
            path = track.ogFilename ?: file.fileName,
            contentUriString = file.url,
            albumArtUriString = cover,
            duration = parseTrackLengthMs(track.trackLength),
            genre = sectionLabel,
            year = yearFor(track),
            dateAdded = dateAddedFor(track),
            mimeType = file.mime,
            bitrate = null,
            sampleRate = null,
        )
    }

    private fun artistRefsFor(track: YeTrack): List<ArtistRef> {
        val names = LinkedHashSet<String>()
        names += MAIN_ARTIST
        track.name.credits.forEach { credit ->
            FEAT_REGEX.findAll(credit).forEach { match ->
                match.groupValues[1].split(ARTIST_SPLIT).map { it.trim() }
                    .filter { it.isNotEmpty() && it != "???" && !it.equals(MAIN_ARTIST, ignoreCase = true) }
                    .forEach { names += it }
            }
        }
        return names.mapIndexed { index, name -> ArtistRef(id = artistIdFor(name), name = name, isPrimary = index == 0) }
    }

    // ---------------------------------------------------------------------------------------
    // Sincronizzazione nella libreria unificata
    // ---------------------------------------------------------------------------------------

    /**
     * Scarica tutte le sezioni e aggiorna i brani Ye Tracker nella libreria. Se il tracker non è
     * cambiato dall'ultima sincronizzazione (stesso `lastUpdated`) non fa nulla, salvo [force].
     */
    suspend fun syncLibrary(force: Boolean = false): Result<Int> = syncMutex.withLock {
        runCatching {
            val m = manifest(refresh = force)
            val existingIds = musicDao.getAllYeTrackerSongIds()
            // Il tracker cambia ogni pochi minuti: risincronizziamo al massimo ogni 6 ore
            // (o quando l'utente aggiorna a mano), per non riscaricare ~2 MB e riscrivere
            // migliaia di righe a ogni avvio.
            val sameVersion = m.lastUpdated != null && prefs.getString(PREF_LAST_SYNCED, null) == m.lastUpdated
            val recent = System.currentTimeMillis() - prefs.getLong(PREF_LAST_SYNC_TIME, 0L) < SYNC_INTERVAL_MS
            // Versione del formato della libreria: quando cambia si risincronizza una volta (ripara le
            // copertine perse da una sincronizzazione fatta mentre Unreleased non era disponibile).
            val formatOk = prefs.getInt(PREF_SYNC_FORMAT, 0) >= SYNC_FORMAT
            if (!force && formatOk && existingIds.isNotEmpty() && (sameVersion || recent)) {
                return@runCatching existingIds.size
            }

            // Prima le sezioni da cui vengono le copertine: senza Unreleased i brani verrebbero
            // salvati senza copertina, quindi in quel caso la libreria resta com'è.
            COVER_SOURCES.forEach { key -> runCatching { refreshTab(key) } }
            if (tabs["main"] == null) throw IOException("Unreleased non disponibile: sincronizzazione rimandata")

            val songs = LinkedHashMap<Long, SongEntity>()
            val albums = LinkedHashMap<Long, AlbumEntity>()
            val artists = LinkedHashMap<Long, ArtistEntity>()
            val crossRefs = ArrayList<SongArtistCrossRef>()
            // Tutte le sezioni in cui compare ogni brano (es. Unreleased + Best Of): diventano i suoi
            // generi, così Cerca mostra anche Best Of e Special e i filtri per sezione funzionano.
            val sectionsById = HashMap<Long, LinkedHashSet<String>>()
            // Tipo e qualità per i filtri di Cerca e delle playlist (vedi YeSongTags).
            val tagsById = HashMap<Long, YeSongTag>()

            YeTrackSections.forEachIndexed { index, section ->
                _syncState.value = YeSyncState.Syncing(section.label, index, YeTrackSections.size)
                // Una sezione non disponibile annulla la sincronizzazione: un risultato a metà
                // cancellerebbe i suoi brani dalla libreria.
                val tab = tabs[section.key]?.takeIf { section.key in COVER_SOURCES }
                    ?: runCatching { refreshTab(section.key) }
                        .onFailure { Timber.tag(TAG).w(it, "Sezione %s non disponibile", section.key) }
                        .getOrElse { throw IOException("Sezione ${section.label} non disponibile: sincronizzazione rimandata", it) }

                tab.eras.forEach { era ->
                    era.tracks.forEach { track ->
                        val file = track.audioFiles(tab.files).firstOrNull() ?: return@forEach
                        val song = toSong(track, era.name, era.coverArt, section.label, file)
                        val songId = song.id.toLong()
                        sectionsById.getOrPut(songId) { LinkedHashSet() }.add(section.label)
                        if (songId in songs) return@forEach

                        song.artists.forEach { ref ->
                            artists.putIfAbsent(ref.id, ArtistEntity(id = ref.id, name = ref.name, trackCount = 0))
                            crossRefs += SongArtistCrossRef(songId = songId, artistId = ref.id, isPrimary = ref.isPrimary)
                        }
                        val existingAlbum = albums[song.albumId]
                        if (existingAlbum == null || existingAlbum.albumArtUriString == null) {
                            albums[song.albumId] = AlbumEntity(
                                id = song.albumId,
                                title = song.album,
                                artistName = MAIN_ARTIST,
                                artistId = artistIdFor(MAIN_ARTIST),
                                albumArtUriString = song.albumArtUriString ?: existingAlbum?.albumArtUriString,
                                songCount = 0,
                                dateAdded = existingAlbum?.dateAdded ?: song.dateAdded,
                                year = existingAlbum?.year?.takeIf { it > 0 } ?: song.year,
                                albumArtist = MAIN_ARTIST,
                            )
                        }
                        songs[songId] = song.toEntity()
                        tagsById[songId] = YeSongTag(track.availableLength ?: track.releaseType, track.quality)
                    }
                }
            }

            sectionsById.forEach { (id, labels) ->
                if (labels.size > 1) songs[id]?.let { songs[id] = it.copy(genre = GenreParser.joinValues(labels)) }
            }

            val albumCounts = songs.values.groupingBy { it.albumId }.eachCount()
            val finalAlbums = albums.values.map { it.copy(songCount = albumCounts[it.id] ?: 0) }
                .filter { it.songCount > 0 }
            val deleted = existingIds.filter { it !in songs.keys }

            musicDao.incrementalSyncMusicData(
                songs = songs.values.toList(),
                albums = finalAlbums,
                artists = artists.values.toList(),
                crossRefs = crossRefs,
                deletedSongIds = deleted,
            )
            YeSongTags.save(context, tagsById)
            prefs.edit()
                .putString(PREF_LAST_SYNCED, m.lastUpdated)
                .putLong(PREF_LAST_SYNC_TIME, System.currentTimeMillis())
                .putInt(PREF_SYNC_FORMAT, SYNC_FORMAT)
                .apply()
            Timber.tag(TAG).i("Sincronizzati %d brani (%d rimossi)", songs.size, deleted.size)
            songs.size
        }.also { result ->
            _syncState.value = result.fold(
                onSuccess = { YeSyncState.Done(it) },
                onFailure = { YeSyncState.Failed(it.message ?: "Errore di sincronizzazione") },
            )
        }
    }

    private fun Song.toEntity() = SongEntity(
        id = id.toLong(),
        title = title,
        artistName = artist,
        artistId = artistId,
        albumArtist = albumArtist,
        albumArtistId = artistIdFor(MAIN_ARTIST),
        albumName = album,
        albumId = albumId,
        contentUriString = contentUriString,
        albumArtUriString = albumArtUriString,
        duration = duration,
        genre = genre,
        filePath = path,
        parentDirectoryPath = PARENT_DIRECTORY,
        year = year,
        dateAdded = dateAdded,
        mimeType = mimeType,
        artistsJson = serializeArtistRefs(artists),
        sourceType = SourceType.YETRACKER,
    )

    companion object {
        private const val TAG = "YeTracker"
        const val BASE_URL = "https://yetracker.cc"
        const val MAIN_ARTIST = "Kanye West"
        const val VIEW_ALBUM = "album"
        const val VIEW_LIST = "list"
        const val PARENT_DIRECTORY = "/yetracker"
        private const val PREF_LAST_SYNCED = "last_synced_manifest"
        private const val PREF_LAST_SYNC_TIME = "last_sync_time"
        private const val PREF_SYNC_FORMAT = "library_sync_format"
        private const val SYNC_FORMAT = 3
        private const val SYNC_INTERVAL_MS = 6 * 60 * 60 * 1000L
        private val COVER_SOURCES = listOf("main", "released", "recent")

        private const val SONG_ID_OFFSET = 15_000_000_000_000L

        /** true per i brani che vengono dal tracker. */
        fun isTrackerSong(song: Song): Boolean =
            song.id.toLongOrNull()?.let { -it in SONG_ID_OFFSET until ALBUM_ID_OFFSET } == true ||
                song.contentUriString.contains("imgur.gg") || song.contentUriString.contains("yetracker.cc")
        private const val ALBUM_ID_OFFSET = 16_000_000_000_000L
        private const val ARTIST_ID_OFFSET = 17_000_000_000_000L
        private const val ID_SPACE = 1_000_000_000_000L

        private val FEAT_REGEX = Regex("""\((?:feat\.|with)\s+([^)]+)\)""", RegexOption.IGNORE_CASE)
        private val ARTIST_SPLIT = Regex("""\s*(?:,|&|\band\b)\s*""")
        private val YEAR_REGEX = Regex("""\b(19|20)\d{2}\b""")
        private val DATE_FORMATS = listOf("MMM d, yyyy", "MMMM d, yyyy", "MM/dd/yyyy")

        fun songIdFor(fileId: String): Long = -(SONG_ID_OFFSET + stableHash(fileId))
        fun albumIdFor(eraName: String): Long = -(ALBUM_ID_OFFSET + stableHash(eraName.trim().lowercase(Locale.ROOT)))
        fun artistIdFor(name: String): Long = -(ARTIST_ID_OFFSET + stableHash(name.trim().lowercase(Locale.ROOT)))

        /** FNV-1a a 64 bit ridotto a [ID_SPACE]: collisioni trascurabili su ~10k file. */
        private fun stableHash(value: String): Long {
            var hash = -0x340d631b7bdddcdbL
            for (ch in value) {
                hash = hash xor ch.code.toLong()
                hash *= 0x100000001b3L
            }
            return (hash and Long.MAX_VALUE) % ID_SPACE
        }

        private fun yearFor(track: YeTrack): Int =
            listOfNotNull(track.releaseDate, track.fileDate, track.leakDate)
                .firstNotNullOfOrNull { YEAR_REGEX.find(it)?.value?.toIntOrNull() } ?: 0

        private fun dateAddedFor(track: YeTrack): Long {
            val raw = track.leakDate ?: track.releaseDate ?: return 0L
            for (pattern in DATE_FORMATS) {
                runCatching { SimpleDateFormat(pattern, Locale.US).parse(raw.trim())?.time }
                    .getOrNull()?.let { return it }
            }
            return 0L
        }
    }
}

sealed interface YeSyncState {
    data object Idle : YeSyncState
    data class Syncing(val section: String, val index: Int, val total: Int) : YeSyncState
    data class Done(val songCount: Int) : YeSyncState
    data class Failed(val message: String) : YeSyncState
}
