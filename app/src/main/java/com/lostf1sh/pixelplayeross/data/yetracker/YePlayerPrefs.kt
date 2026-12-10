package com.lostf1sh.pixelplayeross.data.yetracker

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Quali dati della qualità audio mostrare nel player (formato, frequenza, bit, kbps). */
data class YeQualityFields(
    val format: Boolean = true,
    val sampleRate: Boolean = true,
    val bitrate: Boolean = true,
    val bitDepth: Boolean = true,
)

/** I pulsanti del player che si possono mostrare, nascondere e spostare. */
enum class YePlayerAction(val key: String) {
    OUTPUT("output"), QUEUE("queue"), BOOKMARK("bookmark"),
    SHUFFLE("shuffle"), REPEAT("repeat"), FAVORITE("favorite"), DOWNLOAD("download"), INFO("info"),
    SPEED("speed"), TIMER("timer"), LYRICS("lyrics"), SHARE("share"),
    /** Aggiungi il brano a una playlist. */
    PLAYLIST("playlist"),
    /** Apri nel browser la pagina del file originale sul tracker. */
    SOURCE("source");

    companion object {
        fun fromKey(key: String) = entries.firstOrNull { it.key == key }
    }
}

/** Dove sta un pulsante: barra in alto, fila in basso, oppure nascosto. */
enum class YeButtonPlace { TOP, BOTTOM, HIDDEN }

/** Ordine e posizione dei pulsanti del player. */
data class YePlayerLayout(
    val order: List<YePlayerAction> = YePlayerAction.entries.toList(),
    val places: Map<YePlayerAction, YeButtonPlace> = DEFAULT_PLACES,
) {
    fun place(action: YePlayerAction) = places[action] ?: YeButtonPlace.HIDDEN
    val top: List<YePlayerAction> get() = order.filter { place(it) == YeButtonPlace.TOP }
    val bottom: List<YePlayerAction> get() = order.filter { place(it) == YeButtonPlace.BOTTOM }

    companion object {
        val DEFAULT_PLACES = mapOf(
            YePlayerAction.OUTPUT to YeButtonPlace.TOP,
            YePlayerAction.QUEUE to YeButtonPlace.TOP,
            YePlayerAction.BOOKMARK to YeButtonPlace.HIDDEN,
            YePlayerAction.SHUFFLE to YeButtonPlace.BOTTOM,
            YePlayerAction.REPEAT to YeButtonPlace.BOTTOM,
            YePlayerAction.FAVORITE to YeButtonPlace.BOTTOM,
            YePlayerAction.DOWNLOAD to YeButtonPlace.HIDDEN,
            YePlayerAction.INFO to YeButtonPlace.BOTTOM,
            YePlayerAction.SPEED to YeButtonPlace.HIDDEN,
            YePlayerAction.TIMER to YeButtonPlace.HIDDEN,
            YePlayerAction.LYRICS to YeButtonPlace.HIDDEN,
            YePlayerAction.SHARE to YeButtonPlace.HIDDEN,
            YePlayerAction.PLAYLIST to YeButtonPlace.TOP,
            YePlayerAction.SOURCE to YeButtonPlace.HIDDEN,
        )
    }
}

/** Stili della barra di avanzamento del brano (come su iOS). */
enum class YeProgressStyle(val key: String) {
    WAVE("wave"), BIG_WAVE("big_wave"), FLAT("flat"), THICK("thick"), THIN("thin");

    companion object {
        fun fromKey(key: String?) = entries.firstOrNull { it.key == key } ?: WAVE
    }
}

/** Gesti e dettagli del player. */
data class YePlayerBehavior(
    /** Scorrere a destra/sinistra sulla copertina per cambiare brano. */
    val coverSwipe: Boolean = true,
    /** Il player si scorre come una pagina: sotto ci sono le informazioni della versione. */
    val scrollToInfo: Boolean = true,
    /** La scritta "In riproduzione" (e l'icona della nuvola) nella barra in alto. */
    val showTitle: Boolean = false,
)

/** Preferenze del player di Ye Player, osservabili dal player mentre è aperto. */
object YePlayerPrefs {
    private const val FILE = "ye_player"
    private val _quality = MutableStateFlow(YeQualityFields())
    val quality: StateFlow<YeQualityFields> = _quality.asStateFlow()
    private val _layout = MutableStateFlow(YePlayerLayout())
    val layout: StateFlow<YePlayerLayout> = _layout.asStateFlow()
    private val _progressStyle = MutableStateFlow(YeProgressStyle.WAVE)
    val progressStyle: StateFlow<YeProgressStyle> = _progressStyle.asStateFlow()
    private val _behavior = MutableStateFlow(YePlayerBehavior())
    val behavior: StateFlow<YePlayerBehavior> = _behavior.asStateFlow()
    private var loaded = false

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = prefs(context)
        _quality.value = YeQualityFields(
            format = p.getBoolean("q_format", true),
            sampleRate = p.getBoolean("q_rate", true),
            bitrate = p.getBoolean("q_kbps", true),
            bitDepth = p.getBoolean("q_bits", true),
        )
        // Posizioni salvate; per chi aveva la versione precedente si riprendono gli interruttori b_*.
        val places = YePlayerAction.entries.associateWith { action ->
            p.getString("place_${action.key}", null)?.let { runCatching { YeButtonPlace.valueOf(it) }.getOrNull() }
                ?: p.takeIf { it.contains("b_${action.key}") }?.let {
                    if (it.getBoolean("b_${action.key}", false)) YeButtonPlace.BOTTOM else YeButtonPlace.HIDDEN
                }
                ?: YePlayerLayout.DEFAULT_PLACES[action] ?: YeButtonPlace.HIDDEN
        }
        val savedOrder = p.getString("order", null)?.split(",")?.mapNotNull { YePlayerAction.fromKey(it) }.orEmpty()
        val order = (savedOrder + YePlayerAction.entries).distinct()
        _layout.value = YePlayerLayout(order, places)
        _progressStyle.value = YeProgressStyle.fromKey(p.getString("progress_style", null))
        _behavior.value = YePlayerBehavior(
            coverSwipe = p.getBoolean("cover_swipe", true),
            scrollToInfo = p.getBoolean("scroll_info", true),
            showTitle = p.getBoolean("show_title", false),
        )
    }

    fun setQuality(context: Context, value: YeQualityFields) {
        _quality.value = value
        prefs(context).edit()
            .putBoolean("q_format", value.format)
            .putBoolean("q_rate", value.sampleRate)
            .putBoolean("q_kbps", value.bitrate)
            .putBoolean("q_bits", value.bitDepth)
            .apply()
    }

    fun setLayout(context: Context, value: YePlayerLayout) {
        _layout.value = value
        prefs(context).edit().apply {
            putString("order", value.order.joinToString(",") { it.key })
            value.places.forEach { (action, place) -> putString("place_${action.key}", place.name) }
        }.apply()
    }

    fun setPlace(context: Context, action: YePlayerAction, place: YeButtonPlace) {
        val current = _layout.value
        setLayout(context, current.copy(places = current.places + (action to place)))
    }

    fun move(context: Context, from: Int, to: Int) {
        val order = _layout.value.order.toMutableList()
        if (from !in order.indices || to !in order.indices) return
        order.add(to, order.removeAt(from))
        setLayout(context, _layout.value.copy(order = order))
    }

    fun resetLayout(context: Context) = setLayout(context, YePlayerLayout())

    fun setProgressStyle(context: Context, value: YeProgressStyle) {
        _progressStyle.value = value
        prefs(context).edit().putString("progress_style", value.key).apply()
    }

    fun setBehavior(context: Context, value: YePlayerBehavior) {
        _behavior.value = value
        prefs(context).edit()
            .putBoolean("cover_swipe", value.coverSwipe)
            .putBoolean("scroll_info", value.scrollToInfo)
            .putBoolean("show_title", value.showTitle)
            .apply()
    }
}

/**
 * Aspetto e navigazione di Ye Player: colore scelto (da cui Material You genera la tavolozza)
 * e schede nascoste della barra in basso.
 */
object YeAppearancePrefs {
    private const val FILE = "ye_appearance"
    private val _seed = MutableStateFlow<Int?>(null)
    /** Colore base dell'app; null = colori di sistema (Material You dallo sfondo del telefono). */
    val seed: StateFlow<Int?> = _seed.asStateFlow()
    private val _paletteStyle = MutableStateFlow("tonal_spot")
    /** Stile Material You (Tonal Spot, Vibrant...) applicato anche al colore scelto a mano. */
    val paletteStyle: StateFlow<String> = _paletteStyle.asStateFlow()
    private val _hiddenTabs = MutableStateFlow<Set<String>>(emptySet())
    /** Rotte delle schede nascoste (Home, Cerca, Libreria; il Tracker resta sempre). */
    val hiddenTabs: StateFlow<Set<String>> = _hiddenTabs.asStateFlow()
    private val _eraCaptions = MutableStateFlow(true)
    /** Didascalie sotto le copertine nella vista Album (OG File, Full, Partial...). */
    val eraCaptions: StateFlow<Boolean> = _eraCaptions.asStateFlow()
    private val _rowAddButton = MutableStateFlow(true)
    /** Pulsante "+" (aggiungi a playlist) nelle righe dei brani del Tracker. */
    val rowAddButton: StateFlow<Boolean> = _rowAddButton.asStateFlow()
    private val _hiddenSearch = MutableStateFlow<Set<String>>(emptySet())
    /** Cartelle in cui non mostrare il pulsante di ricerca ("era", "playlist", "favorites", "downloads"). */
    val hiddenSearch: StateFlow<Set<String>> = _hiddenSearch.asStateFlow()
    private val _hiddenHeader = MutableStateFlow<Set<String>>(emptySet())
    /** Pulsanti in alto nel Tracker nascosti ("view", "search", "refresh"); restano nel menu ⋮. */
    val hiddenHeader: StateFlow<Set<String>> = _hiddenHeader.asStateFlow()
    private val _highRefresh = MutableStateFlow(true)
    /** true = frequenza massima dello schermo (es. 120 Hz), false = 60 Hz per risparmiare batteria. */
    val highRefresh: StateFlow<Boolean> = _highRefresh.asStateFlow()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        _highRefresh.value = p.getBoolean("high_refresh", true)
        _hiddenHeader.value = p.getStringSet("hidden_header", emptySet()) ?: emptySet()
        _hiddenSearch.value = p.getStringSet("hidden_search", emptySet()) ?: emptySet()
        _eraCaptions.value = p.getBoolean("era_captions", true)
        _rowAddButton.value = p.getBoolean("row_add_button", true)
        _seed.value = if (p.contains("seed")) p.getInt("seed", 0) else null
        _hiddenTabs.value = p.getStringSet("hidden_tabs", emptySet()) ?: emptySet()
        _paletteStyle.value = p.getString("palette_style", "tonal_spot") ?: "tonal_spot"
    }

    fun setEraCaptions(context: Context, value: Boolean) {
        _eraCaptions.value = value
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("era_captions", value).apply()
    }

    fun setRowAddButton(context: Context, value: Boolean) {
        _rowAddButton.value = value
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("row_add_button", value).apply()
    }

    fun setSearchHidden(context: Context, key: String, hidden: Boolean) {
        val next = if (hidden) _hiddenSearch.value + key else _hiddenSearch.value - key
        _hiddenSearch.value = next
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putStringSet("hidden_search", next).apply()
    }

    fun setHeaderHidden(context: Context, key: String, hidden: Boolean) {
        val next = if (hidden) _hiddenHeader.value + key else _hiddenHeader.value - key
        _hiddenHeader.value = next
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putStringSet("hidden_header", next).apply()
    }

    fun setHighRefresh(context: Context, value: Boolean) {
        _highRefresh.value = value
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putBoolean("high_refresh", value).apply()
    }

    fun setPaletteStyle(context: Context, key: String) {
        if (_paletteStyle.value == key) return
        _paletteStyle.value = key
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putString("palette_style", key).apply()
    }

    fun setSeed(context: Context, argb: Int?) {
        _seed.value = argb
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().apply {
            if (argb == null) remove("seed") else putInt("seed", argb)
        }.apply()
    }

    fun setTabHidden(context: Context, route: String, hidden: Boolean) {
        val next = if (hidden) _hiddenTabs.value + route else _hiddenTabs.value - route
        _hiddenTabs.value = next
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit().putStringSet("hidden_tabs", next).apply()
    }
}
