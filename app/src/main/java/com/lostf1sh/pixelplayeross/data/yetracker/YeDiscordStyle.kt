package com.lostf1sh.pixelplayeross.data.yetracker

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Che cosa fa un pulsante sotto lo stato di Discord. */
enum class YeDiscordButton(val key: String) { NONE("none"), TRACKER("tracker"), CUSTOM("custom") }

/**
 * Come appare "In ascolto su Ye Player" su Discord: testi delle due righe e della copertina (con i
 * segnaposto {title} {artist} {era} {section}), copertina e tempo, due pulsanti, sezioni nascoste.
 */
data class YeDiscordStyle(
    val line1: String = DEFAULT_LINE1,
    val line2: String = DEFAULT_LINE2,
    val coverText: String = DEFAULT_COVER_TEXT,
    val showCover: Boolean = true,
    val showTime: Boolean = true,
    val button1: YeDiscordButton = YeDiscordButton.NONE,
    val button1Label: String = "",
    val button1Url: String = "",
    val button2: YeDiscordButton = YeDiscordButton.NONE,
    val button2Label: String = "",
    val button2Url: String = "",
    val hiddenSections: Set<String> = emptySet(),
) {
    /** Sostituisce i segnaposto con i dati del brano; le parti vuote spariscono con i separatori. */
    fun render(template: String, track: YeDiscordPresence.Track): String {
        val text = template
            .replace("{title}", track.title)
            .replace("{artist}", track.artist.ifBlank { "Kanye West" })
            .replace("{era}", track.album)
            .replace("{section}", com.lostf1sh.pixelplayeross.utils.GenreParser.split(track.section).firstOrNull().orEmpty())
        return text.split(" · ").filter { it.isNotBlank() }.joinToString(" · ").trim()
    }

    /** I pulsanti validi: etichetta e link (Discord ne accetta al massimo due). */
    fun buttons(): List<Pair<String, String>> = listOf(
        Triple(button1, button1Label, button1Url),
        Triple(button2, button2Label, button2Url),
    ).mapNotNull { (kind, label, url) ->
        when (kind) {
            YeDiscordButton.NONE -> null
            YeDiscordButton.TRACKER -> "Ye Tracker" to "https://yetracker.cc"
            YeDiscordButton.CUSTOM -> {
                val link = url.trim().let { if (it.isNotEmpty() && !it.startsWith("http")) "https://$it" else it }
                if (label.isBlank() || !link.startsWith("https://")) null else label.trim().take(32) to link.take(512)
            }
        }
    }

    companion object {
        const val DEFAULT_LINE1 = "{title}"
        const val DEFAULT_LINE2 = "{artist}"
        const val DEFAULT_COVER_TEXT = "{era}"
    }
}

object YeDiscordStylePrefs {
    private const val FILE = "ye_discord_style"
    private val _style = MutableStateFlow(YeDiscordStyle())
    val style: StateFlow<YeDiscordStyle> = _style.asStateFlow()
    private var loaded = false

    fun load(context: Context) {
        if (loaded) return
        loaded = true
        val p = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        fun button(key: String) = YeDiscordButton.entries.firstOrNull { it.key == p.getString(key, null) } ?: YeDiscordButton.NONE
        _style.value = YeDiscordStyle(
            line1 = p.getString("line1", null) ?: YeDiscordStyle.DEFAULT_LINE1,
            line2 = p.getString("line2", null) ?: YeDiscordStyle.DEFAULT_LINE2,
            coverText = p.getString("cover_text", null) ?: YeDiscordStyle.DEFAULT_COVER_TEXT,
            showCover = p.getBoolean("show_cover", true),
            showTime = p.getBoolean("show_time", true),
            button1 = button("button1"),
            button1Label = p.getString("button1_label", "") ?: "",
            button1Url = p.getString("button1_url", "") ?: "",
            button2 = button("button2"),
            button2Label = p.getString("button2_label", "") ?: "",
            button2Url = p.getString("button2_url", "") ?: "",
            hiddenSections = p.getStringSet("hidden_sections", emptySet()) ?: emptySet(),
        )
    }

    fun set(context: Context, value: YeDiscordStyle) {
        _style.value = value
        context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
            .putString("line1", value.line1)
            .putString("line2", value.line2)
            .putString("cover_text", value.coverText)
            .putBoolean("show_cover", value.showCover)
            .putBoolean("show_time", value.showTime)
            .putString("button1", value.button1.key)
            .putString("button1_label", value.button1Label)
            .putString("button1_url", value.button1Url)
            .putString("button2", value.button2.key)
            .putString("button2_label", value.button2Label)
            .putString("button2_url", value.button2Url)
            .putStringSet("hidden_sections", value.hiddenSections)
            .apply()
        // Lo stato su Discord si aggiorna subito con il nuovo stile.
        YeDiscordPresence.resend()
    }
}
