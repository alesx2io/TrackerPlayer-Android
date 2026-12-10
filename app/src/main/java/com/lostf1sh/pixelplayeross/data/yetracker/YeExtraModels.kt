package com.lostf1sh.pixelplayeross.data.yetracker

import androidx.compose.runtime.Immutable
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Sezioni del tracker che non contengono brani (Art, Tracklists, Groupbuys, Samples):
 * stessa struttura a gruppi di `/api/tab/<key>`, ma voci con campi propri.
 */
@Immutable
@Serializable
data class YeSectionTab<T>(
    val eras: List<YeGroup<T>> = emptyList(),
    val files: Map<String, YeFile> = emptyMap(),
)

@Immutable
@Serializable
data class YeGroup<T>(
    val name: String = "",
    val timeline: String = "",
    val description: String = "",
    val tracks: List<T> = emptyList(),
)

@Immutable
@Serializable
data class YeArtEntry(
    val era: String? = null,
    val name: String = "",
    val notes: String = "",
    @SerialName("notes_segments") val notesSegments: List<YeNoteSegment>? = null,
    val designer: String? = null,
    @SerialName("art_type") val artType: String? = null,
    val image: String? = null,
    @SerialName("project_type") val projectType: String? = null,
    val use: String? = null,
    val links: List<String> = emptyList(),
)

@Immutable
@Serializable
data class YeTracklistEntry(
    val era: String? = null,
    val name: String = "",
    val tracklist: String = "",
    @SerialName("tracklist_segments") val tracklistSegments: List<YeNoteSegment>? = null,
    val image: String? = null,
    @SerialName("date_made") val dateMade: String? = null,
    val quality: String? = null,
    val source: String? = null,
    val links: List<String> = emptyList(),
)

@Immutable
@Serializable
data class YeGroupBuyEntry(
    val era: String? = null,
    val name: YeTrackName = YeTrackName(),
    val notes: String = "",
    @SerialName("notes_segments") val notesSegments: List<YeNoteSegment>? = null,
    val price: String? = null,
    @SerialName("start_date") val startDate: String? = null,
    @SerialName("end_date") val endDate: String? = null,
    @SerialName("gb_type") val gbType: String? = null,
    val finished: String? = null,
    val year: String? = null,
    val links: List<String> = emptyList(),
)

@Immutable
@Serializable
data class YeSampleEntry(
    val era: String? = null,
    val name: YeTrackName = YeTrackName(),
    val sources: List<YeSampleSource> = emptyList(),
    val status: String? = null,
    val links: List<String> = emptyList(),
)

@Immutable
@Serializable
data class YeSampleSource(
    val source: String = "",
    val type: String? = null,
    val link: String? = null,
)

/** File imgur.gg collegati a una voce qualsiasi (stessa logica dei brani). */
fun mediaFilesOf(links: List<String>, files: Map<String, YeFile>): List<YeMediaFile> =
    YeTrack(name = YeTrackName(), links = links).mediaFiles(files)

/** Link esterni (YouTube, ibb.co, articoli...) di una voce. */
fun externalLinksOf(links: List<String>): List<String> =
    YeTrack(name = YeTrackName(), links = links).externalLinks()
