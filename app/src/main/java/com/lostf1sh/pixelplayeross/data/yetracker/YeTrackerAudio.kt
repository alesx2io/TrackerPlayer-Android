package com.lostf1sh.pixelplayeross.data.yetracker

import android.net.Uri
import java.util.Locale

private const val FILE_LINK_PREFIX = "imgur.gg/f/"
private val WHITESPACE = Regex("""\s+""")
private val AAC_M4A = Regex("""\.(aac|m4a)$""", RegexOption.IGNORE_CASE)

/**
 * Converte i link `https://imgur.gg/f/<id>` di un brano in URL audio diretti, con la stessa logica
 * di yetracker.cc: `https://{b|i}.imgur.gg/<id>-<nome>` oppure, per gli AIFF che Android non
 * decodifica, il convertitore `https://a.yetracker.cc/wav/<id>`.
 */
fun YeTrack.audioFiles(files: Map<String, YeFile>): List<YeAudioFile> =
    links.mapNotNull { link ->
        val idx = link.indexOf(FILE_LINK_PREFIX)
        if (idx < 0) return@mapNotNull null
        val id = link.substring(idx + FILE_LINK_PREFIX.length).substringBefore('/').substringBefore('?')
        val info = files[id]?.takeIf { it.isAudio() } ?: return@mapNotNull null
        YeAudioFile(id = id, url = info.streamUrl(id), fileName = info.name, mime = info.playbackMime(), size = info.size)
    }

/** Tutti i file imgur.gg di un brano, classificati per tipo. */
fun YeTrack.mediaFiles(files: Map<String, YeFile>): List<YeMediaFile> =
    links.mapNotNull { link ->
        val idx = link.indexOf(FILE_LINK_PREFIX)
        if (idx < 0) return@mapNotNull null
        val id = link.substring(idx + FILE_LINK_PREFIX.length).substringBefore('/').substringBefore('?')
        val info = files[id] ?: return@mapNotNull null
        val kind = when {
            info.isAudio() -> YeMediaKind.AUDIO
            info.mime.startsWith("video/") -> YeMediaKind.VIDEO
            info.mime.startsWith("image/") -> YeMediaKind.IMAGE
            else -> YeMediaKind.OTHER
        }
        YeMediaFile(id = id, url = info.streamUrl(id), fileName = info.name, mime = info.mime, size = info.size, kind = kind)
    }

fun YeFile.isAudio(): Boolean =
    mime.startsWith("audio/") || (mime == "video/mp4" && AAC_M4A.containsMatchIn(name))

private fun YeFile.isAiff() = mime.contains("aiff", ignoreCase = true)

fun YeFile.playbackMime(): String = when {
    isAiff() -> "audio/wav"
    mime == "video/mp4" -> "audio/mp4"
    else -> mime
}

fun YeFile.streamUrl(id: String): String {
    if (isAiff()) return "https://a.yetracker.cc/wav/$id"
    val sub = if (host == "b") "b" else "i"
    return "https://$sub.imgur.gg/$id-${Uri.encode(name.replace(WHITESPACE, "_"))}"
}

/** La pagina del file sul tracker (imgur.gg/f/<id>), da aprire nel browser o condividere. */
val YeAudioFile.originalLink: String get() = "https://imgur.gg/f/$id"

/**
 * La pagina del file originale di un brano del tracker, ricavata dal suo indirizzo di streaming
 * (`i.imgur.gg/<id>-nome`, `b.imgur.gg/...` o `a.yetracker.cc/wav/<id>`); null per gli altri brani.
 */
fun yeOriginalLink(contentUri: String?): String? {
    if (contentUri.isNullOrBlank()) return null
    val lower = contentUri.lowercase(Locale.ROOT)
    val id = when {
        lower.startsWith("https://i.imgur.gg/") || lower.startsWith("https://b.imgur.gg/") ->
            contentUri.substringAfter("imgur.gg/").substringBefore('-').substringBefore('/').substringBefore('?')
        lower.startsWith("https://a.yetracker.cc/wav/") ->
            contentUri.substringAfter("/wav/").substringBefore('/').substringBefore('?')
        else -> return null
    }
    return id.takeIf { it.isNotBlank() }?.let { "https://imgur.gg/f/$it" }
}

/** Link non audio (YouTube, articoli, archivi...) da aprire nel browser. */
fun YeTrack.externalLinks(): List<String> =
    links.filter { !it.contains(FILE_LINK_PREFIX) && it.startsWith("http") }

fun isYeTrackerStreamUri(uri: String?): Boolean {
    if (uri.isNullOrBlank()) return false
    val lower = uri.lowercase(Locale.ROOT)
    return lower.startsWith("https://i.imgur.gg/") ||
        lower.startsWith("https://b.imgur.gg/") ||
        lower.startsWith("https://a.yetracker.cc/wav/")
}

/** "3:43" o "1:02:10" → millisecondi. */
fun parseTrackLengthMs(raw: String?): Long {
    if (raw.isNullOrBlank()) return 0L
    val parts = raw.trim().split(':').map { it.trim().toLongOrNull() ?: return 0L }
    val seconds = parts.fold(0L) { acc, p -> acc * 60 + p }
    return seconds * 1000
}

fun formatBytes(bytes: Long): String = when {
    bytes >= 1L shl 30 -> String.format(Locale.ROOT, "%.1f GB", bytes / (1L shl 30).toDouble())
    bytes >= 1L shl 20 -> String.format(Locale.ROOT, "%.1f MB", bytes / (1L shl 20).toDouble())
    bytes >= 1L shl 10 -> String.format(Locale.ROOT, "%.0f KB", bytes / (1L shl 10).toDouble())
    else -> "$bytes B"
}

/** "40 Full\n0 Tagged\n4 Partial" → "40 Full · 4 Partial" */
fun statsSummary(statsRaw: String, max: Int = 3): String =
    statsRaw.lines()
        .map { it.trim() }
        .filter { it.isNotEmpty() && !it.startsWith("0 ") && !it.contains("Unavailable") }
        .take(max)
        .joinToString(" · ")
