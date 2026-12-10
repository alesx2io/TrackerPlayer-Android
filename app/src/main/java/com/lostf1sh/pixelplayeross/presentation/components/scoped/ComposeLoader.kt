package com.lostf1sh.pixelplayeross.presentation.components.scoped

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.flow.first
import androidx.compose.runtime.snapshotFlow

@Composable
fun DeferAt(
    expansionFraction: Float,
    threshold: Float,
    keepAliveKey: Any? = "default",
    content: @Composable () -> Unit
) {
    var ready by rememberSaveable(keepAliveKey) { mutableStateOf(false) }
    LaunchedEffect(expansionFraction) {
        if (!ready && expansionFraction >= threshold) ready = true
    }
    if (ready) content()
}


@Composable
fun DeferUntil(
    condition: Boolean,
    keepAliveKey: Any? = "default",
    content: @Composable () -> Unit
) {
    var ready by rememberSaveable(keepAliveKey) { mutableStateOf(false) }
    LaunchedEffect(condition) { if (condition) ready = true }
    if (ready) content()
}

@Composable
fun rememberSmoothProgress(
    isPlayingProvider: () -> Boolean,
    currentPositionProvider: () -> Long,
    totalDuration: Long,
    sampleWhilePlayingMs: Long = 200L,
    sampleWhilePausedMs: Long = 800L,
    isVisible: Boolean = true,
    // Ye Player: con il player aperto la posizione avanza a ogni fotogramma, stimata tra un
    // campione e l'altro. Prima saltava ogni 180 ms: sui brani brevi ogni salto era ben visibile.
    frameSmooth: Boolean = false
): Pair<androidx.compose.runtime.State<Float>, androidx.compose.runtime.State<Long>> {
    var sampledPosition by remember { mutableLongStateOf(0L) }
    var sampledFraction by remember { mutableFloatStateOf(0f) }

    val latestPositionProvider by rememberUpdatedState(newValue = currentPositionProvider)
    val latestIsPlayingProvider by rememberUpdatedState(newValue = isPlayingProvider)
    val latestSampleWhilePlayingMs by rememberUpdatedState(sampleWhilePlayingMs)
    val latestSampleWhilePausedMs by rememberUpdatedState(sampleWhilePausedMs)
    val latestIsVisible by rememberUpdatedState(isVisible)
    val latestFrameSmooth by rememberUpdatedState(frameSmooth)

    val safeUpperBound = totalDuration.coerceAtLeast(0L)
    val safeDuration = totalDuration.coerceAtLeast(1L)

    LaunchedEffect(totalDuration) {
        fun publish(position: Long) {
            val clampedPosition = position.coerceIn(0L, safeUpperBound)
            sampledPosition = clampedPosition
            sampledFraction = (clampedPosition / safeDuration.toFloat()).coerceIn(0f, 1f)
        }
        fun sampleNow() = publish(latestPositionProvider())

        sampleNow()

        // Ultimo valore reale ricevuto e quando è cambiato: la posizione mostrata avanza da lì.
        var anchorRaw = latestPositionProvider()
        var anchorNanos = 0L
        var shown = anchorRaw.toDouble()

        while (isActive) {
            val isVisible = latestIsVisible
            val isPlaying = latestIsPlayingProvider()

            if (!isVisible || !isPlaying) {
                val initialPos = latestPositionProvider()
                snapshotFlow {
                    latestIsVisible && (latestIsPlayingProvider() || latestPositionProvider() != initialPos)
                }.first { it }

                sampleNow()
                anchorRaw = latestPositionProvider()
                anchorNanos = 0L
                shown = anchorRaw.toDouble()
                if (!latestIsVisible || !latestIsPlayingProvider()) {
                    continue
                }
            }

            if (latestFrameSmooth) {
                androidx.compose.runtime.withFrameNanos { now ->
                    val raw = latestPositionProvider()
                    if (anchorNanos == 0L || raw != anchorRaw) {
                        val jump = raw - shown
                        // Un salto grande (seek, cambio brano) si applica subito; altrimenti la
                        // posizione mostrata si riallinea dolcemente al valore reale.
                        if (anchorNanos == 0L || kotlin.math.abs(jump) > 400) shown = raw.toDouble()
                        anchorRaw = raw
                        anchorNanos = now
                    }
                    val elapsedMs = (now - anchorNanos) / 1_000_000.0
                    // Mai oltre un intervallo di aggiornamento in avanti rispetto all'ultimo valore reale.
                    val predicted = anchorRaw + elapsedMs.coerceAtMost(600.0)
                    // Correzione morbida verso la previsione: niente salti, niente passi indietro.
                    shown = maxOf(shown, shown + (predicted - shown) * 0.35)
                    publish(shown.toLong())
                }
            } else {
                val delayMillis = latestSampleWhilePlayingMs
                delay(delayMillis.coerceAtLeast(1L))
                sampleNow()
                anchorNanos = 0L
            }
        }
    }

    val fractionState = remember {
        derivedStateOf { sampledFraction }
    }

    val displayedPositionState = remember(totalDuration) {
        derivedStateOf {
            sampledPosition.coerceIn(0L, totalDuration.coerceAtLeast(0L))
        }
    }

    return fractionState to displayedPositionState
}
