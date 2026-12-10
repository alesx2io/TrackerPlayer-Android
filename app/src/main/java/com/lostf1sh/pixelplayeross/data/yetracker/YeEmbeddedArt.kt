package com.lostf1sh.pixelplayeross.data.yetracker

import android.content.Context
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.key.Keyer
import coil.request.Options
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import okio.Buffer
import timber.log.Timber
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Modello Coil per la copertina incorporata in un file del tracker (APIC degli MP3, PICTURE dei
 * FLAC). Si scaricano solo i primi KB del file con una richiesta Range.
 */
data class YeEmbeddedArt(val fileId: String, val url: String, val mime: String) {
    val supported: Boolean get() = mime == "audio/mpeg" || mime == "audio/flac" || mime == "audio/x-flac"
}

class YeEmbeddedArtKeyer : Keyer<YeEmbeddedArt> {
    override fun key(data: YeEmbeddedArt, options: Options): String = "yeart:${data.fileId}"
}

class YeEmbeddedArtFetcher(
    private val data: YeEmbeddedArt,
    private val options: Options,
    private val loader: YeEmbeddedArtLoader,
) : Fetcher {
    override suspend fun fetch(): FetchResult {
        val bytes = loader.load(data) ?: throw IOException("Nessuna copertina incorporata in ${data.fileId}")
        return SourceResult(
            source = ImageSource(Buffer().write(bytes), options.context),
            mimeType = null,
            dataSource = DataSource.DISK,
        )
    }

    class Factory(context: Context) : Fetcher.Factory<YeEmbeddedArt> {
        private val loader by lazy { YeEmbeddedArtLoader(context.applicationContext) }
        override fun create(data: YeEmbeddedArt, options: Options, imageLoader: ImageLoader): Fetcher? =
            if (data.supported) YeEmbeddedArtFetcher(data, options, loader) else null
    }
}

/** Scarica e mette in cache su disco le copertine incorporate (o il fatto che non ci siano). */
class YeEmbeddedArtLoader(context: Context) {
    private val dir = File(context.cacheDir, "ye_embedded_art").apply { mkdirs() }
    private val client = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val permits = Semaphore(3)

    suspend fun load(art: YeEmbeddedArt): ByteArray? = withContext(Dispatchers.IO) {
        val hit = File(dir, "${art.fileId}.img")
        val miss = File(dir, "${art.fileId}.none")
        if (hit.exists()) return@withContext hit.readBytes()
        if (miss.exists()) return@withContext null
        // null = errore di rete (si riprova la prossima volta); vuoto = il file non ha copertina.
        val result: ByteArray? = permits.withPermit {
            try {
                extract(art.url) ?: ByteArray(0)
            } catch (e: Exception) {
                if (e is kotlinx.coroutines.CancellationException) throw e
                Timber.tag("YeEmbeddedArt").d(e, "Lettura copertina fallita: %s", art.fileId)
                null
            }
        }
        when {
            result == null -> null
            result.isEmpty() -> { miss.createNewFile(); null }
            else -> { hit.writeBytes(result); result }
        }
    }

    private fun range(url: String, end: Long): ByteArray =
        client.newCall(Request.Builder().url(url).header("Range", "bytes=0-${end - 1}").build()).execute().use { r ->
            if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
            r.body.bytes()
        }

    /** Restituisce i byte dell'immagine, oppure null se il file non ne contiene. */
    private fun extract(url: String): ByteArray? {
        var buf = range(url, FIRST_CHUNK)
        var offset = 0
        if (buf.size >= 10 && buf[0] == 'I'.code.toByte() && buf[1] == 'D'.code.toByte() && buf[2] == '3'.code.toByte()) {
            val tagSize = syncSafe(buf, 6) + 10
            if (tagSize > buf.size && tagSize <= MAX_FETCH && buf.size >= FIRST_CHUNK) buf = range(url, tagSize.toLong())
            parseId3(buf, tagSize)?.let { return it }
            offset = tagSize
        }
        if (offset + 4 <= buf.size && String(buf, offset, 4, Charsets.ISO_8859_1) == "fLaC") {
            var pos = offset + 4
            while (pos + 4 <= buf.size) {
                val header = buf[pos].toInt() and 0xFF
                val type = header and 0x7F
                val len = int24(buf, pos + 1)
                val end = pos + 4 + len
                if (type == 6) {
                    if (end > buf.size) {
                        if (end > MAX_FETCH) return null
                        buf = range(url, end.toLong())
                    }
                    return parseFlacPicture(buf, pos + 4)
                }
                if (header and 0x80 != 0) break
                pos = end
                if (pos + 4 > buf.size && pos < MAX_FETCH) buf = range(url, (pos + 4096).toLong())
            }
        }
        return null
    }

    private fun parseId3(b: ByteArray, tagSize: Int): ByteArray? {
        val major = b[3].toInt()
        val flags = b[5].toInt()
        var pos = 10
        if (flags and 0x40 != 0) {
            pos += if (major >= 4) syncSafe(b, 10) else int32(b, 10) + 4
        }
        val limit = minOf(tagSize, b.size)
        var fallback: ByteArray? = null
        while (pos + 10 <= limit) {
            if (major == 2) {
                val id = String(b, pos, 3, Charsets.ISO_8859_1)
                val size = int24(b, pos + 3)
                if (id[0] == '\u0000' || size <= 0) break
                val start = pos + 6
                if (id == "PIC" && start + size <= limit) {
                    // codifica(1) formato(3) tipo(1) descrizione
                    val enc = b[start].toInt()
                    val type = b[start + 4].toInt()
                    val dataStart = skipText(b, start + 5, enc, start + size)
                    val img = b.copyOfRange(dataStart, start + size)
                    if (type == 3) return img
                    fallback = fallback ?: img
                }
                pos = start + size
                continue
            }
            val id = String(b, pos, 4, Charsets.ISO_8859_1)
            val size = if (major >= 4) syncSafe(b, pos + 4) else int32(b, pos + 4)
            if (id[0] == '\u0000' || size <= 0) break
            val start = pos + 10
            if (id == "APIC" && start + size <= limit) {
                val enc = b[start].toInt()
                var p = start + 1
                while (p < start + size && b[p] != 0.toByte()) p++ // mime
                val type = b[p + 1].toInt()
                val dataStart = skipText(b, p + 2, enc, start + size)
                val img = b.copyOfRange(dataStart, start + size)
                if (type == 3) return img
                fallback = fallback ?: img
            }
            pos = start + size
        }
        return fallback?.takeIf { it.size > 64 }
    }

    /** Salta una stringa terminata da null nella codifica ID3 indicata. */
    private fun skipText(b: ByteArray, from: Int, enc: Int, end: Int): Int {
        var p = from
        if (enc == 1 || enc == 2) {
            while (p + 1 < end && !(b[p] == 0.toByte() && b[p + 1] == 0.toByte())) p += 2
            return minOf(p + 2, end)
        }
        while (p < end && b[p] != 0.toByte()) p++
        return minOf(p + 1, end)
    }

    private fun parseFlacPicture(b: ByteArray, start: Int): ByteArray? {
        var p = start + 4 // tipo immagine
        val mimeLen = int32(b, p); p += 4 + mimeLen
        val descLen = int32(b, p); p += 4 + descLen
        p += 16 // larghezza, altezza, profondità, colori
        val dataLen = int32(b, p); p += 4
        if (dataLen <= 0 || p + dataLen > b.size) return null
        return b.copyOfRange(p, p + dataLen)
    }

    private fun syncSafe(b: ByteArray, i: Int) =
        ((b[i].toInt() and 0x7F) shl 21) or ((b[i + 1].toInt() and 0x7F) shl 14) or
            ((b[i + 2].toInt() and 0x7F) shl 7) or (b[i + 3].toInt() and 0x7F)

    private fun int32(b: ByteArray, i: Int) =
        ((b[i].toInt() and 0xFF) shl 24) or ((b[i + 1].toInt() and 0xFF) shl 16) or
            ((b[i + 2].toInt() and 0xFF) shl 8) or (b[i + 3].toInt() and 0xFF)

    private fun int24(b: ByteArray, i: Int) =
        ((b[i].toInt() and 0xFF) shl 16) or ((b[i + 1].toInt() and 0xFF) shl 8) or (b[i + 2].toInt() and 0xFF)

    private companion object {
        const val FIRST_CHUNK = 256L * 1024
        const val MAX_FETCH = 8 * 1024 * 1024
    }
}
