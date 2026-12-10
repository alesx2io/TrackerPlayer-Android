package com.lostf1sh.pixelplayeross.data.yetracker

import android.content.Context
import androidx.compose.runtime.Immutable
import com.lostf1sh.pixelplayeross.data.model.Song
import com.lostf1sh.pixelplayeross.utils.GenreParser
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import timber.log.Timber
import java.io.File

/** Tipo ("Full", "OG File", "Snippet"...) e qualità ("CD Quality", "Lossless"...) di un brano del tracker. */
@Immutable
data class YeSongTag(val type: String?, val quality: String?)

/**
 * Tipo e qualità dei brani della libreria, per i filtri di Cerca e del selettore delle playlist.
 * Si scrivono a ogni sincronizzazione (il database dei brani non ha colonne per questi dati) e si
 * tengono in memoria; prima della prima sincronizzazione la mappa è vuota e quei filtri non compaiono.
 */
object YeSongTags {
    private const val FILE_NAME = "yetracker_tags.json"
    private val _tags = MutableStateFlow<Map<Long, YeSongTag>>(emptyMap())
    val tags: StateFlow<Map<Long, YeSongTag>> = _tags.asStateFlow()
    @Volatile private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val file = File(context.filesDir, FILE_NAME)
            if (!file.exists()) return
            val root = JSONObject(file.readText())
            val map = HashMap<Long, YeSongTag>(root.length())
            root.keys().forEach { key ->
                val values = root.optJSONArray(key) ?: return@forEach
                map[key.toLong()] = YeSongTag(values.optString(0).ifBlank { null }, values.optString(1).ifBlank { null })
            }
            _tags.value = map
        }.onFailure { Timber.tag("YeSongTags").w(it, "Lettura dei tag non riuscita") }
    }

    fun save(context: Context, map: Map<Long, YeSongTag>) {
        _tags.value = map
        loaded = true
        runCatching {
            val root = JSONObject()
            map.forEach { (id, tag) -> root.put(id.toString(), JSONArray().put(tag.type.orEmpty()).put(tag.quality.orEmpty())) }
            val target = File(context.filesDir, FILE_NAME)
            val temp = File(context.filesDir, "$FILE_NAME.tmp")
            temp.writeText(root.toString())
            if (!temp.renameTo(target)) { target.delete(); temp.renameTo(target) }
        }.onFailure { Timber.tag("YeSongTags").w(it, "Salvataggio dei tag non riuscito") }
    }
}

/**
 * Filtri per i brani: scaricati, sezioni del tracker, tipo e qualità. Dentro un gruppo basta una
 * delle voci scelte (Best Of *o* Special), fra gruppi diversi servono tutte (Best Of *e* Full).
 */
@Immutable
data class YeSongFilter(
    val downloaded: Boolean = false,
    val sections: Set<String> = emptySet(),
    val types: Set<String> = emptySet(),
    val qualities: Set<String> = emptySet(),
) {
    val isActive: Boolean get() = downloaded || sections.isNotEmpty() || types.isNotEmpty() || qualities.isNotEmpty()

    fun toggleSection(label: String) = copy(sections = sections.toggle(label))
    fun toggleType(value: String) = copy(types = types.toggle(value))
    fun toggleQuality(value: String) = copy(qualities = qualities.toggle(value))

    /**
     * [downloadedUris]: gli indirizzi dei brani scaricati (completati). [tags]: tipo e qualità per id.
     */
    fun matches(song: Song, downloadedUris: Set<String>, tags: Map<Long, YeSongTag>): Boolean {
        if (downloaded && song.contentUriString !in downloadedUris) return false
        if (sections.isNotEmpty()) {
            val songSections = GenreParser.split(song.genre)
            if (songSections.none { s -> sections.any { it.equals(s, ignoreCase = true) } }) return false
        }
        if (types.isNotEmpty() || qualities.isNotEmpty()) {
            val tag = song.id.toLongOrNull()?.let { tags[it] } ?: return false
            if (types.isNotEmpty() && tag.type !in types) return false
            if (qualities.isNotEmpty() && tag.quality !in qualities) return false
        }
        return true
    }

    companion object {
        private fun Set<String>.toggle(value: String) = if (value in this) this - value else this + value

        /** Ordine in cui mostrare i tipi più comuni; gli altri valori trovati seguono in ordine alfabetico. */
        private val TYPE_ORDER = listOf("OG File", "Full", "Tagged", "Partial", "Snippet", "Stem Bounce", "Beat Only")
        private val QUALITY_ORDER = listOf("Lossless", "CD Quality", "High Quality", "Low Quality", "Recording")

        fun typesIn(tags: Map<Long, YeSongTag>): List<String> = ordered(tags.values.mapNotNull { it.type }.toSet(), TYPE_ORDER)
        fun qualitiesIn(tags: Map<Long, YeSongTag>): List<String> = ordered(tags.values.mapNotNull { it.quality }.toSet(), QUALITY_ORDER)

        private fun ordered(values: Set<String>, preferred: List<String>): List<String> =
            preferred.filter { it in values } + values.filter { it !in preferred }.sorted()

        /** Le sezioni con brani, nello stesso ordine del tracker. */
        val sectionLabels: List<String> get() = YeTrackSections.map { it.label }
    }
}
