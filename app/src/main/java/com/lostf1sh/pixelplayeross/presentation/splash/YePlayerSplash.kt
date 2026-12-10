package com.lostf1sh.pixelplayeross.presentation.splash

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialShapes
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import androidx.graphics.shapes.Morph
import androidx.graphics.shapes.RoundedPolygon
import androidx.graphics.shapes.toPath
import com.lostf1sh.pixelplayeross.R
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

// ---------------------------------------------------------------------------------------------
// Geometria del MiniDisc, nelle unità del canvas 108 dell'icona.
// Deve restare allineata a tools/ye_icon.py (che genera drawable/splash_icon, il primo fotogramma).
// ---------------------------------------------------------------------------------------------
private const val CANVAS = 108f
private val PIVOT = Offset(54f, 54f)
private val SHELL = RoundRect(28f, 28f, 80f, 80f, CornerRadius(9f))
private val DISC_CENTER = Offset(51f, 54f)
private const val DISC_R = 18.5f
private const val DISC_GAP_R = 21f
private const val HUB_R = 7.2f
private const val DOT_R = 3.1f
private val TAB = Rect(63f, 45f, 81f, 63f)
private const val TAB_R = 2.5f
private const val TAB_GAP = 1.8f
private val SHUTTER = Rect(28f, 49f, 63f, 59f)   // fascia fumé dello sportello
private const val SHUTTER_ALPHA = 0.7f

// Stato "aperto" (primo fotogramma).
private val OPEN_DISC_OFFSET = Offset(-11f, -12f)
private val OPEN_SHELL_OFFSET = Offset(5f, 6f)
private const val OPEN_SHELL_ROTATION = 7f
private const val OPEN_TAB_ANGLE = 150f

/** Come in PixelPlayerSplash: il canvas 108dp dell'icona disegnato a 288dp dallo splash di sistema. */
private val SystemSplashIconSize = 288.dp
private const val StartScale = 0.78f
private const val SettledScale = 0.62f
private const val ClosedExtent = 56f
private const val ContainerToGlyph = 1.85f
private const val HaloToContainer = 1.24f

// Timeline (ms dall'uscita dello splash di sistema).
private const val SystemSplashWaitTimeoutMs = 700L
private const val CloseAtMs = 250L
private const val ShutterAtMs = 650L
private const val TabAtMs = 850L
private const val BeatAtMs = 1150L
private const val RevealAtMs = 1350L
private const val RevealDurationMs = 480
private const val SpinRampMs = 500f
private const val SpinDegPerSecond = 720f

private val EmphasizedAccelerate = CubicBezierEasing(0.3f, 0f, 0.8f, 0.15f)

/**
 * Animazione di avvio di Ye Player, con lo stesso impianto di [PixelPlayerSplash].
 *
 * Parte dal fotogramma dello splash di sistema (il MiniDisc aperto, in un solo colore) e poi:
 * 1. i colori passano a quelli dinamici del tema, il contenitore Expressive sboccia dietro
 *    con l'alone che gira al contrario, e il CD comincia a girare (e non si ferma più);
 * 2. il guscio si chiude sul disco, lo sportello fumé scorre, la linguetta ruota al suo posto
 *    con un rimbalzo e tutto il MiniDisc fa "clic";
 * 3. un foro con la forma del contenitore si allarga e rivela l'app, con il CD ancora in rotazione.
 *
 * Un solo Canvas in un layer offscreen; il MiniDisc sta in un sotto-layer perché i distacchi tra
 * le parti sono "buchi" (BlendMode.Clear) che lasciano vedere il contenitore dietro.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun YePlayerSplash(
    systemSplashGone: Boolean,
    onFinished: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // Stessi colori dell'app: seguono l'impostazione scelta (colori del sistema oppure della
    // canzone in riproduzione). La palette della canzone viene calcolata in background e può
    // arrivare ad animazione iniziata: i colori sfumano invece di cambiare di colpo.
    val scheme = MaterialTheme.colorScheme
    val colorSpec = tween<Color>(350, easing = FastOutSlowInEasing)
    val surface by animateColorAsState(scheme.surface, colorSpec, label = "splashSurface")
    val primaryContainer by animateColorAsState(scheme.primaryContainer, colorSpec, label = "splashContainer")
    val onPrimaryContainer by animateColorAsState(scheme.onPrimaryContainer, colorSpec, label = "splashShell")
    val tertiary by animateColorAsState(scheme.tertiary, colorSpec, label = "splashDisc")
    val outline by animateColorAsState(scheme.outline, colorSpec, label = "splashShutter")
    val primary by animateColorAsState(scheme.primary, colorSpec, label = "splashTab")
    val startBackground = colorResource(R.color.splash_background)
    val startGlyph = colorResource(R.color.splash_glyph)
    val currentOnFinished by rememberUpdatedState(onFinished)

    val containerMorphs = remember {
        morphChain(MaterialShapes.SoftBurst, MaterialShapes.Cookie9Sided, MaterialShapes.Cookie12Sided, MaterialShapes.Circle)
    }
    val haloMorphs = remember {
        morphChain(MaterialShapes.Cookie12Sided, MaterialShapes.SoftBurst, MaterialShapes.Cookie9Sided, MaterialShapes.Circle)
    }
    val scratch = remember { android.graphics.Path() }
    val shapes = remember { MiniDiscPaths() }
    val layerPaint = remember { Paint() }

    val blend = remember { Animatable(0f) }
    val enter = remember { Animatable(0f) }
    val settle = remember { Animatable(0f) }
    val spin = remember { Animatable(0f) }
    val morph = remember { Animatable(0f) }
    val close = remember { Animatable(0f) }
    val shutter = remember { Animatable(0f) }
    val tab = remember { Animatable(0f) }
    val beat = remember { Animatable(0f) }
    val reveal = remember { Animatable(0f) }
    var discAngle by remember { mutableFloatStateOf(0f) }

    val currentSystemSplashGone by rememberUpdatedState(systemSplashGone)
    LaunchedEffect(Unit) {
        withTimeoutOrNull(SystemSplashWaitTimeoutMs) {
            snapshotFlow { currentSystemSplashGone }.first { it }
        }
        coroutineScope {
            // Il CD accelera fino a SpinDegPerSecond e continua a girare fino all'ultimo fotogramma.
            launch {
                val start = withFrameMillis { it }
                while (isActive) {
                    val elapsed = withFrameMillis { it } - start
                    val ramp = SpinRampMs / 1000f
                    val t = elapsed / 1000f
                    discAngle = if (t < ramp) SpinDegPerSecond * t * t / (2 * ramp) else SpinDegPerSecond * (t - ramp / 2)
                }
            }
            launch {
                launch { blend.animateTo(1f, tween(420, easing = FastOutSlowInEasing)) }
                launch { enter.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 300f)) }
                launch { settle.animateTo(1f, spring(dampingRatio = 0.8f, stiffness = 320f)) }
                launch {
                    spin.animateTo(1f, tween((RevealAtMs + RevealDurationMs).toInt(), easing = LinearOutSlowInEasing))
                }
                launch {
                    morph.animateTo(2f, tween(RevealAtMs.toInt(), easing = FastOutSlowInEasing))
                    morph.animateTo(3f, tween(RevealDurationMs, easing = FastOutSlowInEasing))
                }
                launch {
                    delay(CloseAtMs)
                    close.animateTo(1f, spring(dampingRatio = 0.75f, stiffness = 260f))
                }
                launch {
                    delay(ShutterAtMs)
                    shutter.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
                }
                launch {
                    delay(TabAtMs)
                    tab.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 420f))
                }
                launch {
                    delay(BeatAtMs)
                    beat.animateTo(1f, tween(110, easing = FastOutSlowInEasing))
                    beat.animateTo(0f, spring(dampingRatio = 0.4f, stiffness = 420f))
                }
                delay(RevealAtMs)
                reveal.animateTo(1f, tween(RevealDurationMs, easing = EmphasizedAccelerate))
                currentOnFinished()
            }
        }
    }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { }
            // L'app sotto è già attiva: niente tocchi "alla cieca" durante l'animazione.
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                    }
                }
            }
            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    ) {
        val t = blend.value
        val r = reveal.value
        val emblemAlpha = (1f - r / 0.6f).coerceIn(0f, 1f)
        val emblemScale = (1f + 0.07f * beat.value) * (1f + 0.6f * r)
        val unit = SystemSplashIconSize.toPx() / CANVAS
        val glyphScale = (StartScale + (SettledScale - StartScale) * settle.value) * emblemScale
        val containerDiameter = ClosedExtent * unit * SettledScale * ContainerToGlyph
        val containerRotation = -70f + 160f * spin.value

        drawRect(lerp(startBackground, surface, t))

        if (r > 0f) {
            val start = containerDiameter * 0.45f
            val end = hypot(size.width, size.height) * 1.05f
            drawMorph(containerMorphs, morph.value, scratch, start + (end - start) * r, containerRotation, Color.Black, BlendMode.Clear)
        }
        if (emblemAlpha <= 0f) return@Canvas

        drawMorph(
            haloMorphs, morph.value, scratch,
            containerDiameter * HaloToContainer * enter.value * emblemScale,
            40f - 130f * spin.value,
            tertiary.copy(alpha = 0.22f * emblemAlpha * t),
        )
        drawMorph(
            containerMorphs, morph.value, scratch,
            containerDiameter * enter.value * emblemScale,
            containerRotation,
            primaryContainer.copy(alpha = emblemAlpha),
        )

        val colors = MiniDiscColors(
            shell = lerp(startGlyph, onPrimaryContainer, t),
            disc = lerp(startGlyph, tertiary, t),
            highlight = lerp(startGlyph, lerp(tertiary, Color.White, 0.65f), t),
            shutter = lerp(startGlyph, outline, t),
            tab = lerp(startGlyph, primary, t),
        )

        val iconSize = CANVAS * unit
        layerPaint.alpha = emblemAlpha
        drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), layerPaint) }
        withTransform({
            translate(center.x - iconSize / 2f, center.y - iconSize / 2f)
            scale(unit, unit, pivot = Offset.Zero)
            scale(glyphScale, glyphScale, pivot = PIVOT)
        }) {
            drawMiniDisc(
                paths = shapes,
                colors = colors,
                open = 1f - close.value,
                shutter = shutter.value,
                tab = tab.value,
                discAngle = discAngle,
            )
        }
        drawIntoCanvas { it.restore() }
    }
}

private class MiniDiscColors(val shell: Color, val disc: Color, val highlight: Color, val shutter: Color, val tab: Color)

/** Percorsi costanti del MiniDisc, costruiti una volta sola. */
private class MiniDiscPaths {
    val shell = Path().apply { addRoundRect(SHELL) }
    val tab = Path().apply { addRoundRect(RoundRect(TAB, CornerRadius(TAB_R))) }
    val tabGap = Path().apply {
        addRoundRect(RoundRect(TAB.inflate(TAB_GAP), CornerRadius(TAB_R + TAB_GAP)))
    }

    /** Due riflessi a settore di corona circolare, centrati sull'origine: rendono visibile la rotazione. */
    val highlights = Path().apply {
        val outer = Rect(Offset.Zero, DISC_R - 2.2f)
        val inner = Rect(Offset.Zero, HUB_R + 2f)
        for (start in floatArrayOf(0f, 180f)) {
            arcTo(outer, start, 55f, forceMoveTo = true)
            arcTo(inner, start + 55f, -55f, forceMoveTo = false)
            close()
        }
    }
}

private fun DrawScope.drawMiniDisc(
    paths: MiniDiscPaths,
    colors: MiniDiscColors,
    open: Float,
    shutter: Float,
    tab: Float,
    discAngle: Float,
) {
    val discCenter = DISC_CENTER + OPEN_DISC_OFFSET * open
    val shellOffset = OPEN_SHELL_OFFSET * open
    val shellRotation = OPEN_SHELL_ROTATION * open

    // Le parti solidali al guscio (guscio, sportello, linguetta) si muovono insieme.
    fun DrawScope.onShell(block: DrawScope.() -> Unit) = withTransform({
        translate(shellOffset.x, shellOffset.y)
        rotate(shellRotation, pivot = PIVOT)
    }, block)

    onShell { drawPath(paths.shell, colors.shell) }

    // Disco: foro nel guscio, disco, riflessi che girano, mozzo vuoto e perno.
    drawCircle(Color.Black, DISC_GAP_R, discCenter, blendMode = BlendMode.Clear)
    drawCircle(colors.disc, DISC_R, discCenter)
    withTransform({
        translate(discCenter.x, discCenter.y)
        rotate(discAngle, pivot = Offset.Zero)
    }) {
        drawPath(paths.highlights, colors.highlight)
    }
    drawCircle(Color.Black, HUB_R, discCenter, blendMode = BlendMode.Clear)
    drawCircle(colors.shell, DOT_R, discCenter)

    onShell {
        // Sportello fumé che scorre da sinistra verso la linguetta.
        if (shutter > 0.01f) {
            val width = SHUTTER.width * shutter
            drawRoundRect(
                color = colors.shutter.copy(alpha = colors.shutter.alpha * SHUTTER_ALPHA),
                topLeft = SHUTTER.topLeft,
                size = androidx.compose.ui.geometry.Size(width, SHUTTER.height),
                cornerRadius = CornerRadius(1.5f),
            )
        }
        // Linguetta incernierata sul bordo destro: la rotazione "in 3D" è una scala orizzontale.
        val k = cos(Math.toRadians((OPEN_TAB_ANGLE * (1f - tab)).toDouble())).toFloat()
        withTransform({ scale(k, 1f, pivot = Offset(TAB.right, TAB.center.y)) }) {
            // Il distacco dal guscio serve solo da chiusa; da aperta la linguetta sta fuori.
            if (k > 0f) drawPath(paths.tabGap, Color.Black, blendMode = BlendMode.Clear)
            if (abs(k) > 0.02f) drawPath(paths.tab, colors.tab)
        }
    }
}

private fun morphChain(vararg shapes: RoundedPolygon): List<Morph> = shapes.toList().zipWithNext { a, b -> Morph(a, b) }

private fun DrawScope.drawMorph(
    chain: List<Morph>,
    progress: Float,
    scratch: android.graphics.Path,
    diameter: Float,
    rotation: Float,
    color: Color,
    blendMode: BlendMode = BlendMode.SrcOver,
) {
    if (diameter <= 0f) return
    val index = progress.toInt().coerceIn(0, chain.lastIndex)
    val fraction = (progress - index).coerceIn(0f, 1f)
    scratch.rewind()
    chain[index].toPath(fraction, scratch)
    withTransform({
        translate(center.x, center.y)
        rotate(rotation, pivot = Offset.Zero)
        scale(diameter, diameter, pivot = Offset.Zero)
        translate(-0.5f, -0.5f)
    }) {
        drawPath(scratch.asComposePath(), color, blendMode = blendMode)
    }
}
