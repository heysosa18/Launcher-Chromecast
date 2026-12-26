package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.FocusScale
import kotlin.math.ceil
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.tv.material3.LocalTextStyle
import dev.heyner.tvhome.R
import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.ui.theme.Overscan
import dev.heyner.tvhome.ui.theme.TvHomeColors
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

internal val POSTER_CORNER = 12.dp
private val PosterShape = RoundedCornerShape(POSTER_CORNER)
/** Sombra para que los títulos se lean sobre las zonas claras de una foto. */
internal val ShelfTextStyle: TextStyle
    @Composable get() = LocalTextStyle.current.copy(shadow = Shadow(Color.Black, Offset(0f, 1f), blurRadius = 6f))
private val PlaceholderGray = Color(0xFF3A3F47)

/** Espacio vertical para que el póster enfocado (escala 1.08) no se recorte: 170 * 0.04 ≈ 7 dp. */
private val ScaleRoom = 8.dp

/** Margen para que el póster enfocado no se recorte: al menos [ScaleRoom]. */
private fun scaleRoom(posterHeightDp: Int, focusedScale: Float): Dp =
    maxOf(ScaleRoom, ceil(posterHeightDp * (focusedScale - 1f) / 2f).dp)

/**
 * Tira de contenido de la app enfocada: una sola LazyRow con todas las secciones seguidas.
 * [firstItemFocus] se engancha al primer póster (destino de ARRIBA desde el dock).
 * [upTarget] es el engranaje; [downTarget] la misma app del dock.
 */
@Composable
fun ContentShelf(
    state: ShelfState,
    firstItemFocus: FocusRequester,
    upTarget: FocusRequester,
    downTarget: () -> FocusRequester,
    onItemFocused: (ContentItem) -> Unit,
    onItemClick: (ContentItem) -> Unit,
    /** Avisa qué app muestra de verdad la tira (tras el fundido), para la navegación. */
    onDisplayed: (String?) -> Unit,
    modifier: Modifier = Modifier,
    /** Alto de los pósters y escala al enfocar (Ajustes). Por defecto, los de 1.0.0. */
    posterHeightDp: Int = POSTER_HEIGHT_DP,
    focusedScale: Float = FocusScale.NORMAL.factor,
    /** Al volver la conexión, los pósters que fallaron se piden otra vez. */
    online: Boolean = true,
) {
    // Fundido al cambiar de app: sale la tira vieja (100 ms) y entra la nueva (220 ms).
    // Una sola tira compuesta a la vez y alfa sin capa fuera de pantalla (ModulateAlpha): el
    // fundido cruzado de AnimatedContent causaba picos de 60–90 ms por fotograma en el Chromecast.
    // Un refresco de la misma app se aplica al instante y no reinicia la tira.
    var shown by remember { mutableStateOf(state) }
    val alpha = remember { Animatable(1f) }
    // Desplazamiento vertical en dp (positivo = abajo). Todo el movimiento va hacia ARRIBA
    // (pedido del usuario): la vieja sale subiendo un poco y la nueva entra desde abajo.
    val offsetDp = remember { Animatable(0f) }
    val key = state.shelfKey
    LaunchedEffect(key) {
        if (shown.shelfKey != key) {
            coroutineScope {
                launch { alpha.animateTo(0f, tween(100)) }
                launch { offsetDp.animateTo(-12f, tween(100)) }
            }
            shown = state
            onDisplayed(state.packageName)
            offsetDp.snapTo(40f)
            coroutineScope {
                launch { alpha.animateTo(1f, tween(220, easing = LinearOutSlowInEasing)) }
                launch { offsetDp.animateTo(0f, tween(260, easing = LinearOutSlowInEasing)) }
            }
        }
    }
    if (shown.shelfKey == key && shown != state) shown = state
    LaunchedEffect(Unit) { onDisplayed(shown.packageName) }

    Box(
        modifier = modifier.graphicsLayer {
            this.alpha = alpha.value
            translationY = offsetDp.value.dp.toPx()
            compositingStrategy = CompositingStrategy.ModulateAlpha
        },
    ) {
        when (val s = shown) {
            is ShelfState.Content -> key(s.packageName) {
                ShelfRow(
                    entries = remember(s.app, posterHeightDp) { flattenShelf(s.app, posterHeightDp) },
                    posterHeightDp = posterHeightDp,
                    focusedScale = focusedScale,
                    online = online,
                    firstItemFocus = firstItemFocus,
                    upTarget = upTarget,
                    downTarget = downTarget,
                    onItemFocused = onItemFocused,
                    onItemClick = onItemClick,
                )
            }
            ShelfState.PermissionMissing -> ShelfMessage(
                stringResource(R.string.shelf_permission_missing),
                stringResource(R.string.shelf_permission_command),
            )
            ShelfState.Error -> ShelfMessage(stringResource(R.string.shelf_error))
            // Sin contenido no se dice nada: se ve el fondo.
            is ShelfState.Empty, ShelfState.Loading -> Spacer(Modifier.fillMaxWidth().height(1.dp))
        }
    }
}

private val ShelfState.shelfKey: Pair<String?, Boolean>
    get() = packageName to (this is ShelfState.Content)

@Composable
private fun ShelfRow(
    entries: List<ShelfEntry>,
    firstItemFocus: FocusRequester?,
    upTarget: FocusRequester,
    downTarget: () -> FocusRequester,
    onItemFocused: (ContentItem) -> Unit,
    onItemClick: (ContentItem) -> Unit,
    posterHeightDp: Int,
    focusedScale: Float,
    online: Boolean,
) {
    val room = scaleRoom(posterHeightDp, focusedScale)
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var focusedTitle by remember { mutableStateOf<String?>(null) }

    Column(modifier = Modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = Overscan.Horizontal, vertical = room),
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged {
                    if (!it.hasFocus) {
                        focusedTitle = null
                        // Al salir de la tira vuelve al inicio: ARRIBA desde el dock entra al primer ítem.
                        if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                            scope.launch { listState.scrollToItem(0) }
                        }
                    }
                },
        ) {
            items(entries, key = { it.item.id }) { entry ->
                val startGap = when {
                    entry.isFirst -> 0
                    entry.sectionTitle != null -> SHELF_SECTION_GAP_DP
                    else -> SHELF_ITEM_GAP_DP
                }
                PosterItem(
                    entry = entry,
                    onClick = { onItemClick(entry.item) },
                    posterHeightDp = posterHeightDp,
                    focusedScale = focusedScale,
                    room = room,
                    online = online,
                    modifier = Modifier.padding(start = startGap.dp),
                    cardModifier = Modifier
                        .then(if (entry.isFirst && firstItemFocus != null) Modifier.focusRequester(firstItemFocus) else Modifier)
                        .focusProperties {
                            up = upTarget
                            down = downTarget()
                            if (entry.isFirst) left = FocusRequester.Cancel
                            if (entry.isLast) right = FocusRequester.Cancel
                        }
                        .onFocusChanged {
                            if (it.isFocused) {
                                focusedTitle = entry.item.title
                                onItemFocused(entry.item)
                            }
                        },
                )
            }
        }
        // Título del ítem enfocado bajo la tira: una línea con elipsis (alto reservado
        // aunque esté vacío, para que la tira no salte).
        Text(
            text = focusedTitle?.let(::displayTitle).orEmpty(),
            color = Color.White,
            fontSize = 15.sp,
            lineHeight = 19.sp,
            maxLines = TITLE_MAX_LINES,
            overflow = TextOverflow.Ellipsis,
            style = ShelfTextStyle,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = Overscan.Horizontal)
                .padding(top = 2.dp)
                .height(20.dp),
        )
    }
}

@Composable
private fun PosterItem(
    entry: ShelfEntry,
    onClick: () -> Unit,
    modifier: Modifier,
    cardModifier: Modifier,
    posterHeightDp: Int,
    focusedScale: Float,
    room: Dp,
    online: Boolean,
) {
    val width = entry.widthDp.dp
    Column(modifier = modifier.width(width)) {
        // Título de sección encima de su primer ítem; puede ser más ancho que el póster
        // (hasta el ancho de la sección). Los demás ítems reservan el mismo alto.
        Box(modifier = Modifier.width(width).height(24.dp)) {
            if (entry.sectionTitle != null) {
                Text(
                    text = entry.sectionTitle,
                    color = Color.White.copy(alpha = 0.85f),
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = ShelfTextStyle,
                    modifier = Modifier
                        .wrapContentWidth(Alignment.Start, unbounded = true)
                        .widthIn(max = (entry.sectionWidthDp - 8).coerceAtLeast(entry.widthDp).dp),
                )
            }
        }
        Spacer(Modifier.height(room))
        PosterCard(entry.item, entry.widthDp, posterHeightDp, focusedScale, online, onClick, cardModifier)
    }
}

@Composable
internal fun PosterCard(
    item: ContentItem,
    widthDp: Int,
    heightDp: Int,
    focusedScale: Float,
    online: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    onLongClick: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val wPx = with(density) { widthDp.dp.roundToPx() }
    val hPx = with(density) { heightDp.dp.roundToPx() }
    // Pedir a Coil el tamaño exacto de la tarjeta, no la imagen original.
    val request = remember(item.posterUri, wPx, hPx) {
        // crossfade: el póster aparece con fundido sobre el gris en vez de saltar.
        ImageRequest.Builder(context).data(item.posterUri).size(wPx, hPx).crossfade(200).build()
    }
    Card(
        onClick = onClick,
        onLongClick = onLongClick,
        modifier = modifier.size(widthDp.dp, heightDp.dp),
        shape = CardDefaults.shape(PosterShape),
        scale = CardDefaults.scale(focusedScale = focusedScale),
        border = CardDefaults.border(
            focusedBorder = Border(BorderStroke(3.dp, Color.White), shape = PosterShape),
        ),
        // Gris de marcador: se ve mientras carga y si la imagen falla.
        colors = CardDefaults.colors(containerColor = PlaceholderGray, focusedContainerColor = PlaceholderGray),
        interactionSource = interactions,
    ) {
        // La tarjeta apila su contenido en columna: el Box superpone imagen, título y barra.
        Box(modifier = Modifier.fillMaxSize().focusContrast(focused, PosterShape)) {
            // Marcador de error (sin red, URL rota o sin póster): el título sobre el gris.
            var failed by remember(item.posterUri) { mutableStateOf(item.posterUri == null) }
            // Coil compara los ImageRequest por contenido: uno nuevo e igual no repite la carga.
            // Para pedir el póster otra vez hay que recrear el AsyncImage.
            var attempt by remember(item.posterUri) { mutableIntStateOf(0) }
            LaunchedEffect(online) {
                if (shouldRetryPoster(online, failed, item.posterUri)) attempt++
            }
            if (item.posterUri != null) {
                key(attempt) {
                    AsyncImage(
                        model = request,
                        contentDescription = item.title,
                        contentScale = ContentScale.Crop,
                        onError = { failed = true },
                        onSuccess = { failed = false },
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
            if (failed) {
                Box(modifier = Modifier.fillMaxSize().padding(10.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = displayTitle(item.title),
                        color = Color.White.copy(alpha = 0.75f),
                        fontSize = 13.sp,
                        lineHeight = 16.sp,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            item.progress?.let { ProgressBar(it, Modifier.align(Alignment.BottomCenter)) }
        }
    }
}

/** Barra de lo ya visto, sobre el borde inferior del póster. */
@Composable
private fun ProgressBar(progress: Float, modifier: Modifier) {
    Box(
        modifier = modifier
            .padding(start = 8.dp, end = 8.dp, bottom = 6.dp)
            .fillMaxWidth()
            .height(4.dp)
            .background(Color.White.copy(alpha = 0.3f)),
    ) {
        Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(TvHomeColors.Accent))
    }
}

@Composable
private fun ShelfMessage(text: String, detail: String? = null) {
    Column(modifier = Modifier.fillMaxWidth().padding(horizontal = Overscan.Horizontal, vertical = 12.dp)) {
        Text(text = text, color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp)
        if (detail != null) {
            Text(text = detail, color = Color.White.copy(alpha = 0.7f), fontSize = 14.sp, modifier = Modifier.padding(top = 4.dp))
        }
    }
}
