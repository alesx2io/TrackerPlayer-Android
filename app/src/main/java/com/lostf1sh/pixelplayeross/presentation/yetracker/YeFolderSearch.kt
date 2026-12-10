package com.lostf1sh.pixelplayeross.presentation.yetracker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.lostf1sh.pixelplayeross.R
import java.text.Normalizer
import java.util.Locale

/**
 * Ye Player: ricerca dentro una "cartella" (album/era del tracker, playlist, preferiti, download).
 * Ogni tipo di cartella si può nascondere in Impostazioni → Ye Player → Ricerca.
 */
enum class YeSearchPlace(val key: String) { ERA("era"), PLAYLIST("playlist"), FAVORITES("favorites"), DOWNLOADS("downloads") }

/** Campo di ricerca che compare sotto l'intestazione; si apre già con la tastiera. */
@Composable
fun YeFolderSearchField(
    visible: Boolean,
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AnimatedVisibility(
        visible = visible,
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
    ) {
        val focus = remember { FocusRequester() }
        LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
        OutlinedTextField(
            value = query,
            onValueChange = onQueryChange,
            placeholder = { Text(stringResource(R.string.ye_search_songs)) },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            trailingIcon = {
                IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, stringResource(R.string.ye_close_search)) }
            },
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).focusRequester(focus),
        )
    }
}

/** Confronto senza maiuscole e accenti: "beyonce" trova "Beyoncé". */
fun yeMatches(query: String, vararg fields: String?): Boolean {
    val q = yeFold(query.trim())
    if (q.isEmpty()) return true
    return fields.any { it != null && yeFold(it).contains(q) }
}

private fun yeFold(text: String): String =
    Normalizer.normalize(text, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase(Locale.ROOT)

/** true se in questo tipo di cartella il pulsante di ricerca è attivo. */
@Composable
fun rememberYeSearchEnabled(place: YeSearchPlace): Boolean {
    val context = androidx.compose.ui.platform.LocalContext.current
    remember { com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.load(context) }
    val hidden by com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs.hiddenSearch.collectAsStateWithLifecycle()
    return place.key !in hidden
}


/** Apertura di una sezione del Tracker da altre schermate (es. Cerca → Sezioni del Tracker). */
object YeTrackerNav {
    val pending = kotlinx.coroutines.flow.MutableStateFlow<String?>(null)
    fun open(sectionKey: String) { pending.value = sectionKey }
}
