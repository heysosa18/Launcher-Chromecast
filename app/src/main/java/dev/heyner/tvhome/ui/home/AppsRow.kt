package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.DockSize
import dev.heyner.tvhome.data.FocusScale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import androidx.compose.ui.res.stringResource
import dev.heyner.tvhome.R
import dev.heyner.tvhome.data.AppArt
import dev.heyner.tvhome.data.model.AppEntry
import dev.heyner.tvhome.ui.theme.TvHomeColors

private val CARD_CORNER = 14.dp
internal val CardShape = RoundedCornerShape(CARD_CORNER)

/**
 * Relleno interno de la fila dentro del dock. Horizontal: deja sitio a la tarjeta enfocada
 * (escala 1.1 → crece 8 dp por lado) sin chocar con las esquinas redondeadas del dock.
 * Vertical: (122 - 90) / 2 = 16 dp, la tarjeta queda centrada.
 */
private val RowSidePadding = 24.dp
private val RowPadding = PaddingValues(horizontal = RowSidePadding, vertical = 16.dp)
private val CardGap = 16.dp
internal val CardBg = TvHomeColors.Surface

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppsRow(
    apps: List<AppEntry>,
    /** Imagen de cada app (null = aún cargando); la da la caché del ViewModel. */
    artFor: @Composable (AppEntry) -> AppArt?,
    focusRequesterFor: (String) -> FocusRequester,
    upTarget: () -> FocusRequester,
    /** A dónde va ABAJO (la fila "Seguir viendo"). */
    downTarget: () -> FocusRequester,
    /** Tarjeta "Apps" al final de la fila: abre la parrilla. */
    appsCardFocus: FocusRequester,
    onAppsCardFocused: () -> Unit,
    onAppsCardClick: () -> Unit,
    onFocused: (AppEntry) -> Unit,
    onClick: (AppEntry) -> Unit,
    onLongClick: (AppEntry, MenuAnchor?) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    movingPkg: String? = null,
    onMoveKey: (KeyEvent) -> Boolean = { false },
    onMovingFocusLost: () -> Unit = {},
    /** Tamaño de las tarjetas y escala al enfocar (Ajustes). Por defecto, los de 1.0.0. */
    cardSize: DockSize = DockSize.NORMAL,
    focusedScale: Float = FocusScale.NORMAL.dockFactor,
) {
    val density = LocalDensity.current
    val scrollSpec = remember(density, cardSize) {
        with(density) { DockBringIntoViewSpec(cardSize.widthDp.dp.toPx(), CardGap.toPx(), RowSidePadding.toPx()) }
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides scrollSpec) {
        LazyRow(
            modifier = modifier,
            state = state,
            horizontalArrangement = Arrangement.spacedBy(CardGap),
            verticalAlignment = Alignment.CenterVertically,
            contentPadding = RowPadding,
        ) {
            items(apps, key = { it.packageName }) { app ->
                val moving = app.packageName == movingPkg
                val holder = remember { AnchorHolder() }
                MovableCard(moving = moving) {
                    AppCard(
                        app = app,
                        art = artFor(app),
                        onClick = { onClick(app) },
                        onLongClick = { onLongClick(app, holder.anchor(focusedScale, CARD_CORNER)) },
                        cardSize = cardSize,
                        focusedScale = focusedScale,
                        modifier = Modifier
                            .trackAnchor(holder)
                            .focusRequester(focusRequesterFor(app.packageName))
                            .focusProperties {
                                up = upTarget()
                                down = downTarget()
                                if (app.packageName == apps.firstOrNull()?.packageName) left = FocusRequester.Cancel
                            }
                            .onFocusChanged {
                                if (it.isFocused) onFocused(app) else if (moving) onMovingFocusLost()
                            }
                            .then(if (moving) Modifier.onPreviewKeyEvent(onMoveKey) else Modifier),
                    )
                }
            }
            item(key = APPS_CARD_KEY) {
                AppsCard(
                    cardSize = cardSize,
                    focusedScale = focusedScale,
                    onClick = onAppsCardClick,
                    modifier = Modifier
                        .focusRequester(appsCardFocus)
                        .focusProperties {
                            up = upTarget()
                            down = downTarget()
                            // DER se queda ahí: si no, saltaría al engranaje.
                            right = FocusRequester.Cancel
                        }
                        .onFocusChanged { if (it.isFocused) onAppsCardFocused() },
                )
            }
        }
    }
}

private const val DOTS = 3
private val TileFill = Brush.linearGradient(listOf(Color(0xFF3A4150), Color(0xFF1A1D24)))
private val DotColors = listOf(Color(0xFF8AB4F8), Color(0xFFA9A6FA), Color(0xFFD59BEB), Color(0xFFFF9FA8), Color(0xFFFFC078))

/**
 * "Todas las apps": una portada más, con los nueve puntos de los cajones de apps como logo y su
 * título al lado. Al enfocarla los puntos crecen y se separan.
 */
@Composable
private fun AppsCard(cardSize: DockSize, focusedScale: Float, onClick: () -> Unit, modifier: Modifier) {
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val spread = animateFloatAsState(if (focused) 1f else 0f, tween(220), label = "dots")
    val label = stringResource(R.string.all_apps)
    Card(
        onClick = onClick,
        modifier = modifier.size(cardSize.widthDp.dp, cardSize.heightDp.dp).semantics { contentDescription = label },
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = focusedScale),
        border = CardDefaults.border(focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape)),
        colors = CardDefaults.colors(containerColor = CardBg),
        interactionSource = interactions,
    ) {
        Row(
            modifier = Modifier.fillMaxSize().background(TileFill).focusContrast(focused, CardShape),
            horizontalArrangement = Arrangement.spacedBy((cardSize.heightDp * 0.14f).dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Canvas(Modifier.size((cardSize.heightDp * 0.46f).dp)) {
                val step = size.height * (0.34f + 0.05f * spread.value)
                val radius = size.height * (0.1f + 0.02f * spread.value)
                repeat(DOTS) { row ->
                    repeat(DOTS) { col ->
                        drawCircle(DotColors[row + col], radius, Offset(center.x + (col - 1) * step, center.y + (row - 1) * step))
                    }
                }
            }
            Text(
                text = stringResource(R.string.apps_title),
                color = Color.White,
                fontSize = (cardSize.heightDp * 0.27f).sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
            )
        }
    }
}

/**
 * Tarjeta en modo mover: crece un poco (×1.08 sobre la escala de foco) y muestra flechas a los
 * lados. Fuera del modo no añade nada.
 */
@Composable
private fun MovableCard(moving: Boolean, content: @Composable () -> Unit) {
    // La estructura no cambia al entrar o salir del modo: si la tarjeta se recreara, perdería el foco.
    val scale by animateFloatAsState(if (moving) MOVING_SCALE else 1f, tween(150), label = "moveScale")
    // zIndex: la tarjeta agrandada y las flechas quedan encima de las vecinas.
    Box(Modifier.zIndex(if (moving) 1f else 0f), contentAlignment = Alignment.Center) {
        Box(Modifier.graphicsLayer { scaleX = scale; scaleY = scale }) { content() }
        if (moving) {
            Arrow("‹", Modifier.align(Alignment.CenterStart).offset(x = (-26).dp))
            Arrow("›", Modifier.align(Alignment.CenterEnd).offset(x = 26.dp))
        }
    }
}

/** No es un paquete: no choca con las claves de las apps. */
private const val APPS_CARD_KEY = ":apps"

private const val MOVING_SCALE = 1.08f

@Composable
private fun Arrow(symbol: String, modifier: Modifier) {
    Box(
        modifier = modifier.size(22.dp).background(Color.White, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(text = symbol, color = Color.Black, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    }
}

/** Tarjeta de una app: su banner o, si no tiene, ícono y nombre ([showLabel]). */
@Composable
internal fun AppCard(
    app: AppEntry,
    art: AppArt?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    cardSize: DockSize,
    focusedScale: Float,
    modifier: Modifier = Modifier,
    showLabel: Boolean = true,
) {
    val banner = remember(art) { art?.banner?.asImageBitmap() }
    val icon = remember(art) { art?.icon?.asImageBitmap() }
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.size(cardSize.widthDp.dp, cardSize.heightDp.dp),
        shape = CardDefaults.shape(CardShape),
        scale = CardDefaults.scale(focusedScale = focusedScale),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = CardShape),
        ),
        colors = CardDefaults.colors(containerColor = CardBg),
        interactionSource = interactions,
    ) {
        Box(Modifier.fillMaxSize().focusContrast(focused, CardShape)) {
            if (art == null) {
                // Cargando: solo el fondo de la tarjeta, sin el nombre, para que no parpadee.
            } else if (banner != null) {
                Image(
                    bitmap = banner,
                    contentDescription = app.label,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                // Respaldo: ícono + nombre.
                Column(
                    modifier = Modifier.fillMaxSize().padding(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    if (icon != null) {
                        Image(bitmap = icon, contentDescription = null, modifier = Modifier.size(40.dp))
                    }
                    if (showLabel) Text(
                        text = app.label,
                        color = Color.White,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}
