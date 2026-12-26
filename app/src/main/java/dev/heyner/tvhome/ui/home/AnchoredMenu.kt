package dev.heyner.tvhome.ui.home

import androidx.annotation.DrawableRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import dev.heyner.tvhome.ui.theme.Overscan
import kotlin.math.roundToInt

/** Aspecto común de los menús y diálogos. */
internal val MenuShape = RoundedCornerShape(18.dp)
internal val MenuFill = Brush.verticalGradient(listOf(Color(0xF72C313B), Color(0xF7181B21)))
internal val MenuBorder = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f))

private val RowShape = RoundedCornerShape(12.dp)
private val MenuGap = 14.dp

/** Lo que sobresale el borde blanco de una tarjeta enfocada. */
private val FocusRing = 5.dp
private const val SCRIM_ALPHA = 0.6f

/** Elemento sobre el que se mantuvo OK. [bounds] en píxeles, sin el zoom del foco. */
data class MenuAnchor(val bounds: Rect, val focusedScale: Float, val corner: Dp)

/** Recuerda dónde está un elemento, sin estado de Compose: moverse no recompone. */
internal class AnchorHolder {
    var coordinates: LayoutCoordinates? = null

    fun anchor(focusedScale: Float, corner: Dp): MenuAnchor? =
        coordinates?.takeIf { it.isAttached }?.let { MenuAnchor(it.boundsInWindow(), focusedScale, corner) }
}

internal fun Modifier.trackAnchor(holder: AnchorHolder): Modifier = onGloballyPositioned { holder.coordinates = it }

data class MenuItem(@param:DrawableRes val icon: Int, val label: String, val onClick: () -> Unit)

/**
 * Esquina superior izquierda del menú: encima del elemento si cabe; si no, debajo. Alineado con su
 * borde izquierdo y siempre dentro de los márgenes. Todo en píxeles.
 */
fun menuPosition(
    anchor: Rect, menuWidth: Int, menuHeight: Int, screenWidth: Int, screenHeight: Int, gap: Int, marginX: Int, marginY: Int,
): IntOffset {
    val above = anchor.top.roundToInt() - gap - menuHeight
    val y = if (above >= marginY) above else anchor.bottom.roundToInt() + gap
    return IntOffset(
        x = anchor.left.roundToInt().coerceIn(marginX, maxOf(marginX, screenWidth - marginX - menuWidth)),
        y = y.coerceIn(marginY, maxOf(marginY, screenHeight - marginY - menuHeight)),
    )
}

/**
 * Menú de mantener OK: sale junto al elemento, que queda iluminado mientras el resto se oscurece.
 * Ignora el resto de la pulsación que lo abrió ([OpeningKeyGuard]).
 */
@Composable
fun AnchoredMenu(anchor: MenuAnchor?, items: List<MenuItem>, onDismiss: () -> Unit) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        // La oscuridad la dibuja el menú, para poder dejar un hueco en el elemento.
        SideEffect { window?.setDimAmount(0f) }
        val guard = remember { OpeningKeyGuard() }
        val first = remember { FocusRequester() }
        val open = remember { Animatable(0f) }
        LaunchedEffect(Unit) { open.animateTo(1f, tween(OPEN_MS, easing = FastOutSlowInEasing)) }
        Box(
            Modifier.fillMaxSize().onPreviewKeyEvent { e ->
                guard.consume(e.type == KeyEventType.KeyDown, e.nativeKeyEvent.repeatCount)
            },
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val shade = Path().apply {
                    fillType = PathFillType.EvenOdd
                    addRect(Rect(0f, 0f, size.width, size.height))
                    anchor?.let { a ->
                        val ring = FocusRing.toPx()
                        val dx = a.bounds.width * (a.focusedScale - 1f) / 2f + ring
                        val dy = a.bounds.height * (a.focusedScale - 1f) / 2f + ring
                        val b = a.bounds
                        addRoundRect(
                            RoundRect(
                                Rect(b.left - dx, b.top - dy, b.right + dx, b.bottom + dy),
                                CornerRadius(a.corner.toPx() * a.focusedScale + ring),
                            ),
                        )
                    }
                }
                drawPath(shade, Color.Black, alpha = SCRIM_ALPHA * open.value)
            }
            Column(
                modifier = Modifier
                    .layout { measurable, constraints ->
                        val menu = measurable.measure(constraints.copy(minWidth = 0, minHeight = 0))
                        val w = constraints.maxWidth
                        val h = constraints.maxHeight
                        layout(w, h) {
                            val at = if (anchor == null) {
                                IntOffset((w - menu.width) / 2, (h - menu.height) / 2)
                            } else {
                                menuPosition(
                                    anchor.bounds, menu.width, menu.height, w, h,
                                    MenuGap.roundToPx(), Overscan.Horizontal.roundToPx(), Overscan.Vertical.roundToPx(),
                                )
                            }
                            // Crece desde el elemento.
                            val fromBelow = anchor != null && at.y < anchor.bounds.top
                            menu.placeWithLayer(at) {
                                alpha = open.value
                                scaleX = 0.92f + 0.08f * open.value
                                scaleY = scaleX
                                transformOrigin = TransformOrigin(0.2f, if (fromBelow) 1f else 0f)
                            }
                        }
                    }
                    .width(IntrinsicSize.Max)
                    .widthIn(min = 220.dp)
                    .background(MenuFill, MenuShape)
                    .border(MenuBorder, MenuShape)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                items.forEachIndexed { i, item ->
                    MenuRow(item, if (i == 0) Modifier.focusRequester(first) else Modifier)
                }
            }
        }
        LaunchedEffect(Unit) {
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
    }
}

private const val OPEN_MS = 160

@Composable
private fun MenuRow(item: MenuItem, modifier: Modifier) {
    Surface(
        onClick = item.onClick,
        modifier = modifier.fillMaxWidth(),
        shape = ClickableSurfaceDefaults.shape(RowShape),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Transparent,
            contentColor = Color.White.copy(alpha = 0.9f),
            focusedContainerColor = Color.White,
            focusedContentColor = Color(0xFF14171C),
            pressedContainerColor = Color.White.copy(alpha = 0.85f),
            pressedContentColor = Color(0xFF14171C),
        ),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 11.dp),
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(painterResource(item.icon), contentDescription = null, modifier = Modifier.size(20.dp))
            Text(text = item.label, fontSize = 15.sp, maxLines = 1)
        }
    }
}
