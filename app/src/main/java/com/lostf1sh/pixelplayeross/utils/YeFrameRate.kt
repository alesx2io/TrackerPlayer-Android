package com.lostf1sh.pixelplayeross.utils

import android.app.Activity
import android.os.Build
import android.view.Display
import android.view.View
import android.view.WindowManager
import com.lostf1sh.pixelplayeross.data.yetracker.YeAppearancePrefs

/**
 * Ye Player: frequenza dello schermo scelta nelle impostazioni (massima, es. 120 Hz, oppure 60 Hz).
 *
 * Senza una richiesta esplicita il sistema (frequenza adattiva di Android 15+) lascia molte
 * animazioni a 60 Hz, ad esempio quella del tasto indietro. Qui la finestra chiede la modalità
 * dello schermo voluta e, a 120, la categoria di frequenza alta.
 */
object YeFrameRate {
    /** Modalità dello schermo con la stessa risoluzione e la frequenza più vicina a quella voluta. */
    private fun targetMode(display: Display?, high: Boolean): Display.Mode? {
        val current = display?.mode ?: return null
        val sameSize = display.supportedModes.filter {
            it.physicalWidth == current.physicalWidth && it.physicalHeight == current.physicalHeight
        }
        return if (high) sameSize.maxByOrNull { it.refreshRate }
        else sameSize.minByOrNull { kotlin.math.abs(it.refreshRate - 60f) }
    }

    fun apply(activity: Activity) {
        YeAppearancePrefs.load(activity.applicationContext)
        val high = YeAppearancePrefs.highRefresh.value
        val window = activity.window ?: return
        runCatching {
            val display = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) activity.display
            else @Suppress("DEPRECATION") window.windowManager.defaultDisplay
            targetMode(display, high)?.let { mode ->
                window.attributes = window.attributes.apply {
                    preferredDisplayModeId = mode.modeId
                    preferredRefreshRate = mode.refreshRate
                }
            }
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching {
                window.decorView.requestedFrameRate =
                    if (high) View.REQUESTED_FRAME_RATE_CATEGORY_HIGH else View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL
                window.frameRateBoostOnTouchEnabled = high
            }
        }
    }

    /**
     * Per le finestre separate (pannelli dal basso, menu): solo la categoria di frequenza della vista.
     * Non si cambiano i parametri della finestra: un updateViewLayout durante l'apertura del pannello
     * faceva rivalutare la modalità dello schermo e bloccava l'animazione per 2-3 fotogrammi.
     * La modalità a 120 Hz resta comunque quella chiesta dalla finestra dell'app, che sta sotto.
     */
    fun applyToWindowOf(view: View) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        YeAppearancePrefs.load(view.context.applicationContext)
        val high = YeAppearancePrefs.highRefresh.value
        runCatching {
            view.rootView.requestedFrameRate =
                if (high) View.REQUESTED_FRAME_RATE_CATEGORY_HIGH else View.REQUESTED_FRAME_RATE_CATEGORY_NORMAL
        }
    }
}

/** Da mettere nel contenuto di un pannello o menu: la sua finestra usa la stessa frequenza dell'app. */
@androidx.compose.runtime.Composable
fun YeMatchAppRefreshRate() {
    val view = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(view) {
        YeFrameRate.applyToWindowOf(view)
        onDispose { }
    }
}
