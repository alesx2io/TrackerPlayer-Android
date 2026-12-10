package com.lostf1sh.pixelplayeross.presentation.yetracker

import android.graphics.drawable.BitmapDrawable
import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.layout.statusBars
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import androidx.palette.graphics.Palette
import coil.compose.AsyncImage
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Colori della copertina per la pagina immersiva: alto (più vivo) e basso (più scuro). */
data class CoverColors(val top: Color, val bottom: Color, val accent: Color)

/** Estrae i colori dalla copertina con Palette (in background, da una versione piccola). */
@Composable
fun rememberCoverColors(url: String?, fallback: Color): CoverColors? {
    val context = LocalContext.current
    var colors by remember(url) { mutableStateOf<CoverColors?>(null) }
    LaunchedEffect(url) {
        if (url == null) return@LaunchedEffect
        val request = ImageRequest.Builder(context).data(url).allowHardware(false).size(160).build()
        val bitmap = (context.imageLoader.execute(request).drawable as? BitmapDrawable)?.bitmap ?: return@LaunchedEffect
        colors = withContext(Dispatchers.Default) {
            val palette = Palette.from(bitmap).maximumColorCount(16).generate()
            val base = fallback.toArgb()
            val vivid = palette.getVibrantColor(palette.getDominantColor(base))
            val dark = palette.getDarkMutedColor(palette.getDarkVibrantColor(palette.getDominantColor(base)))
            CoverColors(
                top = Color(withLightness(vivid, max = 0.36f)),
                bottom = Color(withLightness(dark, max = 0.12f)),
                accent = Color(withLightness(vivid, min = 0.62f, max = 0.78f)),
            )
        }
    }
    return colors
}

private fun withLightness(argb: Int, min: Float = 0f, max: Float = 1f): Int {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(argb, hsl)
    hsl[2] = hsl[2].coerceIn(min, max)
    return ColorUtils.HSLToColor(hsl)
}

/**
 * Pagina immersiva come gli album di Apple Music: i colori della copertina riempiono tutta la
 * pagina, con la copertina sfocata in alto che sfuma nel colore. Il testo diventa chiaro.
 */
@Composable
fun ImmersiveCoverBackground(
    coverUrl: String?,
    eraColor: Color,
    content: @Composable BoxScope.() -> Unit,
) {
    val colors = rememberCoverColors(coverUrl, eraColor)
    val top by animateColorAsState(colors?.top ?: eraColor.copy(alpha = 1f).let { Color(withLightness(it.toArgb(), max = 0.36f)) }, tween(500), label = "top")
    val bottom by animateColorAsState(colors?.bottom ?: Color(0xFF101010), tween(500), label = "bottom")
    val accent = colors?.accent ?: MaterialTheme.colorScheme.primary
    val base = MaterialTheme.colorScheme
    val white = Color.White
    // Contenitori pieni (non trasparenti): menu e finestre restano leggibili sopra la pagina.
    fun tint(amount: Float) = androidx.compose.ui.graphics.lerp(bottom, white, amount)
    val scheme = base.copy(
        surface = Color.Transparent,
        onSurface = white,
        onSurfaceVariant = white.copy(alpha = 0.72f),
        surfaceContainer = tint(0.10f),
        surfaceContainerHigh = tint(0.14f),
        surfaceContainerHighest = tint(0.18f),
        surfaceContainerLow = tint(0.07f),
        surfaceContainerLowest = tint(0.04f),
        secondaryContainer = white.copy(alpha = 0.16f),
        onSecondaryContainer = white,
        primary = accent,
        onPrimary = Color(withLightness(accent.toArgb(), max = 0.15f)),
        primaryContainer = accent.copy(alpha = 0.35f),
        onPrimaryContainer = white,
        tertiaryContainer = white.copy(alpha = 0.16f),
        errorContainer = white.copy(alpha = 0.16f),
    )
    // Il colore della copertina scende per tutta la pagina: in alto la copertina sfocata che
    // sfuma dolcemente (prima finiva con un bordo netto a metà), poi il colore che si scurisce piano.
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to top, 0.55f to androidx.compose.ui.graphics.lerp(top, bottom, 0.55f), 1f to bottom))) {
        // Sfocatura "gratis": la copertina caricata a 20 px e ingrandita con filtro bilineare.
        // Prima era un blur da 70 dp (RenderEffect) ricalcolato a ogni fotogramma delle animazioni
        // (scorrimento, indietro), che faceva scendere la pagina a 60 fps.
        val blurContext = androidx.compose.ui.platform.LocalContext.current
        val tinyCover = remember(coverUrl) {
            coil.request.ImageRequest.Builder(blurContext).data(coverUrl).size(20).allowHardware(true).build()
        }
        AsyncImage(
            model = tinyCover,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
            modifier = Modifier
                .fillMaxWidth()
                .height(560.dp)
                .graphicsLayer { compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen; alpha = 0.55f }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        Brush.verticalGradient(0f to Color.Black, 0.45f to Color.Black.copy(alpha = 0.7f), 1f to Color.Transparent),
                        blendMode = androidx.compose.ui.graphics.BlendMode.DstIn,
                    )
                },
        )
        MaterialTheme(colorScheme = scheme, typography = MaterialTheme.typography, shapes = MaterialTheme.shapes) {
            content()
        }
        // Sfumatura sotto la barra di stato: il testo che scorre non si sovrappone a ora e icone.
        Box(
            Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(androidx.compose.foundation.layout.WindowInsets.statusBars)
                .background(top.copy(alpha = 0.92f)),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(top = with(androidx.compose.ui.platform.LocalDensity.current) { androidx.compose.foundation.layout.WindowInsets.statusBars.getTop(this).toDp() })
                .height(18.dp)
                .background(Brush.verticalGradient(listOf(top.copy(alpha = 0.92f), Color.Transparent))),
        )
    }
}
