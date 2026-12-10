package com.lostf1sh.pixelplayeross.data.yetracker

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * URI dei brani scaricati, aggiornato dall'Application. Le righe brano di tutta l'app lo leggono
 * per mostrare il badge "scaricato" senza dover passare lo stato a ogni schermata.
 */
object YeDownloadIndex {
    private val _completed = MutableStateFlow<Set<String>>(emptySet())
    val completed: StateFlow<Set<String>> = _completed.asStateFlow()

    fun update(sourceUris: Set<String>) {
        _completed.value = sourceUris
    }
}
