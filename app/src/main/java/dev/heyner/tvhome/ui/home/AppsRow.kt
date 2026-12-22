package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.DockSize
import dev.heyner.tvhome.data.FocusScale
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import dev.heyner.tvhome.data.AppArt
import dev.heyner.tvhome.data.model.AppEntry
import dev.heyner.tvhome.ui.theme.TvHomeColors

private val CardShape = RoundedCornerShape(14.dp)

/**
 * Relleno interno de la fila dentro del dock. Horizontal: deja sitio a la tarjeta enfocada
 * (escala 1.1 → crece 8 dp por lado) sin chocar con las esquinas redondeadas del dock.
 * Vertical: (122 - 90) / 2 = 16 dp, la tarjeta queda centrada.
 */
private val RowPadding = PaddingValues(horizontal = 24.dp, vertical = 16.dp)
private val CardBg = TvHomeColors.Surface

@Composable
fun AppsRow(
    apps: List<AppEntry>,
    /** Imagen de cada app (null = aún cargando); la da la caché del ViewModel. */
    artFor: @Composable (AppEntry) -> AppArt?,
    focusRequesterFor: (String) -> FocusRequester,
    upTarget: () -> FocusRequester,
    onFocused: (AppEntry) -> Unit,
    onClick: (AppEntry) -> Unit,
    onLongClick: (AppEntry) -> Unit,
    modifier: Modifier = Modifier,
    state: LazyListState = rememberLazyListState(),
    movingPkg: String? = null,
    onMoveKey: (KeyEvent) -> Boolean = { false },
    onMovingFocusLost: () -> Unit = {},
    /** Tamaño de las tarjetas y escala al enfocar (Ajustes). Por defecto, los de 1.0.0. */
    cardSize: DockSize = DockSize.NORMAL,
    focusedScale: Float = FocusScale.NORMAL.dockFactor,
) {
    LazyRow(
        modifier = modifier,
        state = state,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        contentPadding = RowPadding,
    ) {
        items(apps, key = { it.packageName }) { app ->
            val moving = app.packageName == movingPkg
            MovableCard(moving = moving) {
                AppCard(
                    app = app,
                    art = artFor(app),
                    onClick = { onClick(app) },
                    onLongClick = { onLongClick(app) },
                    cardSize = cardSize,
                    focusedScale = focusedScale,
                    modifier = Modifier
                        .focusRequester(focusRequesterFor(app.packageName))
                        .focusProperties {
                            up = upTarget()
                            // DER en la última app se queda ahí (antes saltaba al engranaje).
                            if (app.packageName == apps.lastOrNull()?.packageName) right = FocusRequester.Cancel
                            if (app.packageName == apps.firstOrNull()?.packageName) left = FocusRequester.Cancel
                        }
                        .onFocusChanged {
                            if (it.isFocused) onFocused(app) else if (moving) onMovingFocusLost()
                        }
                        .then(if (moving) Modifier.onPreviewKeyEvent(onMoveKey) else Modifier),
                )
            }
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

@Composable
private fun AppCard(
    app: AppEntry,
    art: AppArt?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    cardSize: DockSize,
    focusedScale: Float,
    modifier: Modifier = Modifier,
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
                    Text(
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
