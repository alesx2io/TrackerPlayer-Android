package com.lostf1sh.pixelplayeross.data.yetracker

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** `GET https://yetracker.cc/api/manifest` */
@Serializable
data class YeManifest(
    val lastUpdated: String? = null,
    val tabs: Map<String, YeTabSummary> = emptyMap(),
)

@Serializable
data class YeTabSummary(val count: Int = 0, val files: Int = 0, val bytes: Long = 0)

/** `GET https://yetracker.cc/api/tab/<key>` */
@Immutable
@Serializable
data class YeTab(
    val headers: List<String> = emptyList(),
    val eras: List<YeEra> = emptyList(),
    val files: Map<String, YeFile> = emptyMap(),
)

@Immutable
@Serializable
data class YeEra(
    val name: String,
    val aka: List<String> = emptyList(),
    val timeline: String = "",
    val description: String = "",
    @SerialName("stats_raw") val statsRaw: String = "",
    @SerialName("cover_art") val coverArt: String? = null,
    val color: String? = null,
    @SerialName("text_color") val textColor: String? = null,
    val tracks: List<YeTrack> = emptyList(),
)

@Immutable
@Serializable
data class YeTrack(
    val name: YeTrackName,
    val notes: String = "",
    @SerialName("notes_segments") val notesSegments: List<YeNoteSegment>? = null,
    @SerialName("track_length") val trackLength: String? = null,
    @SerialName("file_date") val fileDate: String? = null,
    @SerialName("leak_date") val leakDate: String? = null,
    @SerialName("release_date") val releaseDate: String? = null,
    @SerialName("available_length") val availableLength: String? = null,
    val quality: String? = null,
    @SerialName("release_type") val releaseType: String? = null,
    val streaming: String? = null,
    val bpm: String? = null,
    val subsection: String? = null,
    @SerialName("og_filename") val ogFilename: String? = null,
    /** Era di origine nelle sezioni trasversali (Best Of, Released, ...). */
    val era: String? = null,
    val links: List<String> = emptyList(),
)

@Immutable
@Serializable
data class YeTrackName(
    val raw: String = "",
    val title: String = "",
    val credits: List<String> = emptyList(),
    @SerialName("alt_titles") val altTitles: List<String> = emptyList(),
)

@Immutable
@Serializable
data class YeNoteSegment(val text: String = "", val href: String? = null, val color: String? = null)

/** Voce della mappa `files`: id del file su imgur.gg → metadati. */
@Immutable
@Serializable
data class YeFile(
    @SerialName("s") val size: Long = 0,
    @SerialName("t") val mime: String = "",
    @SerialName("n") val name: String = "",
    @SerialName("h") val host: String? = null,
)

enum class YeMediaKind { AUDIO, VIDEO, IMAGE, OTHER }

/** Qualsiasi file collegato a un brano (audio, video, immagine...). */
@Immutable
data class YeMediaFile(
    val id: String,
    val url: String,
    val fileName: String,
    val mime: String,
    val size: Long,
    val kind: YeMediaKind,
)

/** Un file audio riproducibile di un brano del tracker. */
@Immutable
data class YeAudioFile(
    val id: String,
    val url: String,
    val fileName: String,
    val mime: String,
    val size: Long,
)

/** Tipo di contenuto di una sezione del tracker. */
enum class YeSectionKind { TRACKS, ART, TRACKLISTS, GROUPBUYS, SAMPLES }

/** Sezioni del tracker, nello stesso ordine di yetracker.cc. */
@Immutable
data class YeSection(val key: String, val label: String, val emoji: String, val kind: YeSectionKind = YeSectionKind.TRACKS)

val YeSections = listOf(
    YeSection("main", "Unreleased", "🔒"),
    YeSection("best", "Best Of", "⭐"),
    YeSection("recent", "Recent", "⏱"),
    YeSection("released", "Released", "📀"),
    YeSection("special", "Special", "✨"),
    YeSection("grails", "Grails", "🏆"),
    YeSection("worst", "Worst Of", "🗑"),
    YeSection("shared", "Shared", "🤝"),
    YeSection("ssc", "SSC", "⛪"),
    YeSection("fakes", "Fakes", "🎭"),
    YeSection("stems", "Stems", "🎚"),
    YeSection("copies", "Album Copies", "💿"),
    YeSection("misc", "Misc", "🗃"),
    YeSection("art", "Art", "🖼", YeSectionKind.ART),
    YeSection("tracklists", "Tracklists", "📋", YeSectionKind.TRACKLISTS),
    YeSection("groupbuys", "Groupbuys", "💰", YeSectionKind.GROUPBUYS),
    YeSection("samples", "Samples", "🎙", YeSectionKind.SAMPLES),
)

/** Solo le sezioni con brani: sono quelle sincronizzate nella libreria. */
val YeTrackSections: List<YeSection> get() = YeSections.filter { it.kind == YeSectionKind.TRACKS }

fun yeSectionFor(key: String): YeSection = YeSections.firstOrNull { it.key == key } ?: YeSections.first()


/** La sezione del tracker con questa etichetta (i brani in libreria hanno la sezione come genere). */
fun yeSectionForLabel(label: String?): YeSection? {
    val key = label?.trim()?.lowercase() ?: return null
    return YeSections.firstOrNull { it.label.lowercase() == key && it.kind == YeSectionKind.TRACKS }
}
