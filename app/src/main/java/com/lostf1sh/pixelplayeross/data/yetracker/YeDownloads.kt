package com.lostf1sh.pixelplayeross.data.yetracker

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.webkit.MimeTypeMap
import com.lostf1sh.pixelplayeross.data.database.MusicDao
import com.lostf1sh.pixelplayeross.data.offline.CloudDownloadExports
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import timber.log.Timber
import java.io.File
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Copie locali dei brani scaricati. Il percorso salvato in `offline_tracks.local_path` può essere
 * un file privato dell'app (comportamento originale di PixelPlayer) oppure un documento
 * `content://` nella cartella scelta dall'utente (download di Ye Tracker).
 */
object YeLocalCopy {
    fun isDocument(path: String?): Boolean = path?.startsWith("content://") == true

    fun exists(context: Context, path: String?): Boolean {
        if (path.isNullOrBlank()) return false
        if (!isDocument(path)) return File(path).let { it.isFile && it.length() > 0L }
        return runCatching {
            context.contentResolver.query(
                Uri.parse(path), arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null
            )?.use { c -> c.moveToFirst() && (c.isNull(0) || c.getLong(0) > 0L) } ?: false
        }.getOrDefault(false)
    }

    fun delete(context: Context, path: String?) {
        if (path.isNullOrBlank()) return
        if (isDocument(path)) {
            runCatching { DocumentsContract.deleteDocument(context.contentResolver, Uri.parse(path)) }
        } else {
            File(path).takeIf { it.exists() }?.delete()
        }
    }

    fun toUri(path: String): Uri = if (isDocument(path)) Uri.parse(path) else Uri.fromFile(File(path))
}

/** Impostazioni dei download di Ye Player (la cartella è quella di [CloudDownloadExports]). */
@Singleton
class YeDownloadSettings @Inject constructor(@ApplicationContext context: Context) {
    private val prefs = context.getSharedPreferences("ye_downloads", Context.MODE_PRIVATE)

    private val _wifiOnly = MutableStateFlow(prefs.getBoolean(KEY_WIFI_ONLY, false))
    val wifiOnly: StateFlow<Boolean> = _wifiOnly.asStateFlow()

    private val _subfolders = MutableStateFlow(prefs.getBoolean(KEY_SUBFOLDERS, true))
    /** Organizza i file in `Sezione/Era/` dentro la cartella scelta. */
    val subfolders: StateFlow<Boolean> = _subfolders.asStateFlow()

    fun setWifiOnly(value: Boolean) {
        prefs.edit().putBoolean(KEY_WIFI_ONLY, value).apply(); _wifiOnly.value = value
    }

    fun setSubfolders(value: Boolean) {
        prefs.edit().putBoolean(KEY_SUBFOLDERS, value).apply(); _subfolders.value = value
    }

    private companion object {
        const val KEY_WIFI_ONLY = "wifi_only"
        const val KEY_SUBFOLDERS = "subfolders"
    }
}

/**
 * Salva un brano scaricato nella cartella scelta dall'utente, con il nome usato dal tracker
 * (es. "⭐ Dream Come True.mp3") invece del nome del file originale.
 */
@Singleton
class YeDownloadStore @Inject constructor(
    @ApplicationContext private val context: Context,
    private val exports: CloudDownloadExports,
    private val musicDao: MusicDao,
    private val settings: YeDownloadSettings,
) {
    private val resolver get() = context.contentResolver
    private val origins = context.getSharedPreferences("ye_download_origins", Context.MODE_PRIVATE)

    /**
     * Ricorda da quale sezione ed era si sta scaricando (es. Best Of / Graduation), perché nella
     * libreria ogni file compare una sola volta con la sezione in cui appare per prima.
     */
    fun rememberOrigin(songs: Collection<com.lostf1sh.pixelplayeross.data.model.Song>) {
        val editor = origins.edit()
        songs.forEach { song ->
            // Il genere può contenere più sezioni ("Unreleased; Best Of"): la cartella è la prima.
            val section = com.lostf1sh.pixelplayeross.utils.GenreParser.split(song.genre).firstOrNull().orEmpty()
            editor.putString(song.id, "$section\u0000${song.album}")
        }
        editor.apply()
    }

    /** Restituisce l'URI `content://` del file salvato, oppure null se non c'è una cartella scelta. */
    suspend fun store(file: File, title: String, songId: String, mimeType: String?): String? = withContext(Dispatchers.IO) {
        val tree = exports.folder.first()?.uri ?: return@withContext null
        val folders = origins.getString(songId, null)?.split('\u0000')
            ?: songId.toLongOrNull()?.let { musicDao.getSongByIdOnce(it) }?.let { listOfNotNull(com.lostf1sh.pixelplayeross.utils.GenreParser.split(it.genre).firstOrNull(), it.albumName) }
            ?: emptyList()
        var dir = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        if (settings.subfolders.value) {
            folders.map(::safeName).filter { it.isNotBlank() }.forEach { part ->
                dir = findOrCreateDir(tree, dir, part)
            }
        }
        val extension = file.extension.ifBlank {
            mimeType?.let { MimeTypeMap.getSingleton().getExtensionFromMimeType(it) } ?: "mp3"
        }
        val displayName = "${safeName(title).ifBlank { "Brano" }}.$extension"
        val mime = MimeTypeMap.getSingleton().getMimeTypeFromExtension(extension) ?: mimeType ?: "audio/mpeg"
        val target = findChild(tree, dir, displayName)
            ?: DocumentsContract.createDocument(resolver, dir, mime, displayName)
            ?: throw IOException("Impossibile creare $displayName")
        try {
            file.inputStream().buffered().use { input ->
                (resolver.openOutputStream(target, "wt") ?: throw IOException("Scrittura non riuscita")).buffered().use { output ->
                    input.copyTo(output, DEFAULT_BUFFER_SIZE * 8)
                }
            }
        } catch (e: Exception) {
            runCatching { DocumentsContract.deleteDocument(resolver, target) }
            throw e
        }
        Timber.tag("YeDownloads").i("Salvato %s", displayName)
        target.toString()
    }

    private fun findOrCreateDir(tree: Uri, parent: Uri, name: String): Uri =
        findChild(tree, parent, name, directory = true)
            ?: DocumentsContract.createDocument(resolver, parent, DocumentsContract.Document.MIME_TYPE_DIR, name)
            ?: throw IOException("Impossibile creare la cartella $name")

    private fun findChild(tree: Uri, parent: Uri, name: String, directory: Boolean = false): Uri? {
        val children = DocumentsContract.buildChildDocumentsUriUsingTree(tree, DocumentsContract.getDocumentId(parent))
        val columns = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        resolver.query(children, columns, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val isDir = c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR
                if (c.getString(1) == name && isDir == directory) {
                    return DocumentsContract.buildDocumentUriUsingTree(tree, c.getString(0))
                }
            }
        }
        return null
    }

    companion object {
        private val unsupported = Regex("""[\\/:*?"<>|\p{Cc}]""")

        /** Nome valido per file e cartelle, mantenendo emoji e lettere accentate. */
        fun safeName(value: String): String =
            value.replace(unsupported, "_").replace(Regex("""\s+"""), " ").trim(' ', '.').take(120).trimEnd(' ', '.')
    }
}
