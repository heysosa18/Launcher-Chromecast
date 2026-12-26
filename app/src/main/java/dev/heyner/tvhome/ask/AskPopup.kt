package dev.heyner.tvhome.ask

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.ButtonDefaults
import androidx.tv.material3.Card
import androidx.tv.material3.CardDefaults
import androidx.tv.material3.Icon
import androidx.tv.material3.Text
import coil3.compose.AsyncImage
import dev.heyner.tvhome.R
import dev.heyner.tvhome.ui.theme.Overscan
import dev.heyner.tvhome.ui.theme.TvHomeColors
import kotlin.math.PI
import kotlin.math.sin
import kotlinx.coroutines.launch

private const val SCROLL_STEP = 160f
private val PanelShape = RoundedCornerShape(24.dp)
private val PanelColor = Color(0xFF191D24)
private val CardColor = Color(0xFF262B34)
private val NarrowPanel = 600.dp
private val WidePanel = 864.dp

/** Panel abajo al centro. Crece hacia arriba según el contenido y se ensancha si hay títulos. */
@Composable
fun AskPopup(
    state: AskState,
    level: () -> Float,
    hasCatalog: Boolean,
    onAsk: () -> Unit,
    onNewThread: () -> Unit,
    onEnterKey: (KeyKind) -> Unit,
    onOpenApp: (WatchApp) -> Unit,
) {
    val titles = (state as? AskState.Answered)?.titles.orEmpty()
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { enter.animateTo(1f, tween(220, easing = LinearOutSlowInEasing)) }
    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = enter.value }
            .background(Brush.verticalGradient(0.35f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)))
            .padding(horizontal = Overscan.Horizontal, vertical = Overscan.Vertical),
        contentAlignment = Alignment.BottomCenter,
    ) {
        Column(
            modifier = Modifier
                .graphicsLayer { translationY = (1f - enter.value) * 40.dp.toPx() }
                .width(if (titles.isEmpty()) NarrowPanel else WidePanel)
                .background(PanelColor, PanelShape)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            when (state) {
                is AskState.Listening -> StatusRow(state.partial.ifEmpty { stringResource(R.string.ask_listening) }, state.partial.isEmpty(), level)
                is AskState.Thinking -> {
                    Question(state.question)
                    StatusRow(stringResource(if (state.searching) R.string.ask_searching else R.string.ask_thinking), true, null)
                }
                else -> Reply(state, titles, hasCatalog, onAsk, onNewThread, onEnterKey, onOpenApp)
            }
        }
    }
}

@Composable
private fun Question(text: String) {
    Text(text, color = TvHomeColors.OnSurfaceMuted, fontSize = 15.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

/** Barras animadas y una línea de texto. Con [level] siguen la voz; sin él, se mueven solas. */
@Composable
private fun StatusRow(text: String, muted: Boolean, level: (() -> Float)?) {
    // Recibe el foco para que el botón de atrás y OK no lleguen a la app de detrás.
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { focus.requestFocus() }
    }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).focusRequester(focus).focusable(),
        horizontalArrangement = Arrangement.spacedBy(18.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        VoiceBars(level)
        Text(
            text,
            color = if (muted) TvHomeColors.OnSurfaceMuted else TvHomeColors.OnSurface,
            fontSize = 22.sp,
            lineHeight = 30.sp,
            maxLines = 3,
        )
    }
}

@Composable
private fun VoiceBars(level: (() -> Float)?) {
    val phase by rememberInfiniteTransition(label = "voz").animateFloat(
        initialValue = 0f,
        targetValue = (2 * PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1_100, easing = LinearEasing), RepeatMode.Restart),
        label = "fase",
    )
    val voice by animateFloatAsState(level?.invoke() ?: 0.35f, tween(90), label = "nivel")
    Canvas(Modifier.size(width = 44.dp, height = 36.dp)) {
        val bar = 6.dp.toPx()
        val gap = (size.width - bar * BARS) / (BARS - 1)
        repeat(BARS) { i ->
            val wave = (sin(phase + i * 0.9f) + 1f) / 2f
            val h = bar + (size.height - bar) * (0.12f + 0.88f * voice) * (0.35f + 0.65f * wave)
            drawRoundRect(
                color = TvHomeColors.Accent,
                topLeft = Offset(i * (bar + gap), (size.height - h) / 2f),
                size = Size(bar, h),
                cornerRadius = CornerRadius(bar / 2f),
            )
        }
    }
}

private const val BARS = 4

@Composable
private fun Reply(
    state: AskState,
    titles: List<FoundTitle>,
    hasCatalog: Boolean,
    onAsk: () -> Unit,
    onNewThread: () -> Unit,
    onEnterKey: (KeyKind) -> Unit,
    onOpenApp: (WatchApp) -> Unit,
) {
    val main = remember { FocusRequester() }
    val firstCard = remember { FocusRequester() }
    val needsKey = state == AskState.NeedsKey
    questionOf(state)?.let { Question(it) }
    AnswerText(bodyOf(state))
    (state as? AskState.Answered)?.notice?.let {
        Text(stringResource(it), color = TvHomeColors.OnSurfaceMuted, fontSize = 13.sp)
    }
    if (titles.isNotEmpty()) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            titles.forEachIndexed { i, title ->
                TitleCard(title, onOpenApp, Modifier.weight(1f).then(if (i == 0) Modifier.focusRequester(firstCard) else Modifier))
            }
            // Con uno o dos títulos las tarjetas conservan su ancho.
            repeat(3 - titles.size) { Box(Modifier.weight(1f)) }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PillButton(
            text = stringResource(if (needsKey) R.string.ask_enter_key else R.string.ask_again),
            mic = !needsKey,
            modifier = Modifier.focusRequester(main),
        ) { if (needsKey) onEnterKey(KeyKind.CLAUDE) else onAsk() }
        if (state is AskState.Answered) PillButton(stringResource(R.string.ask_new_thread), onClick = onNewThread)
        if (state is AskState.Problem && state.message == R.string.ask_bad_key) {
            PillButton(stringResource(R.string.ask_enter_key)) { onEnterKey(KeyKind.CLAUDE) }
        }
        if (!hasCatalog && !needsKey) {
            PillButton(stringResource(R.string.ask_enter_tmdb_key)) { onEnterKey(KeyKind.TMDB) }
        }
        if (titles.isNotEmpty()) {
            Box(Modifier.weight(1f))
            Image(painterResource(R.drawable.logo_tmdb), contentDescription = "TMDB")
            Text(stringResource(R.string.ask_source), color = TvHomeColors.OnSurfaceMuted, fontSize = 12.sp)
        }
    }
    // Al llegar títulos el foco va al primero; si no, al botón de preguntar.
    LaunchedEffect(state) {
        withFrameNanos { }
        runCatching { (if (titles.isNotEmpty()) firstCard else main).requestFocus() }
    }
}

@Composable
private fun PillButton(text: String, modifier: Modifier = Modifier, mic: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        scale = ButtonDefaults.scale(focusedScale = 1.03f),
        colors = ButtonDefaults.colors(containerColor = CardColor, contentColor = TvHomeColors.OnSurface),
    ) {
        if (mic) Icon(painterResource(R.drawable.ic_mic), contentDescription = null, Modifier.padding(end = 8.dp).size(18.dp))
        Text(text, fontSize = 14.sp)
    }
}

/** Solo se puede enfocar si no cabe: entonces arriba / abajo lo desplazan. */
@Composable
private fun AnswerText(text: String) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    LaunchedEffect(text) { scroll.scrollTo(0) }
    Column(
        Modifier
            .fillMaxWidth()
            .heightIn(max = 170.dp)
            .onKeyEvent { e ->
                // En los extremos la tecla pasa, y el foco sale del texto.
                val step = when {
                    e.key == Key.DirectionUp && scroll.canScrollBackward -> -SCROLL_STEP
                    e.key == Key.DirectionDown && scroll.canScrollForward -> SCROLL_STEP
                    else -> return@onKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step) }
                true
            }
            .focusable(scroll.canScrollForward || scroll.canScrollBackward)
            .verticalScroll(scroll),
    ) {
        Text(text, color = TvHomeColors.OnSurface, fontSize = 20.sp, lineHeight = 29.sp)
    }
}

/** Póster, título y dónde verlo. OK abre la app si está instalada. */
@Composable
private fun TitleCard(title: FoundTitle, onOpenApp: (WatchApp) -> Unit, modifier: Modifier) {
    Card(
        onClick = { title.app?.let(onOpenApp) },
        modifier = modifier.height(132.dp),
        scale = CardDefaults.scale(focusedScale = 1.03f),
        colors = CardDefaults.colors(containerColor = CardColor),
    ) {
        Row(Modifier.fillMaxSize()) {
            AsyncImage(
                model = title.posterUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.width(88.dp).fillMaxHeight().background(TvHomeColors.BackgroundTop),
            )
            Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.SpaceBetween) {
                Column {
                    Text(
                        title.title,
                        color = TvHomeColors.OnSurface,
                        fontSize = 15.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    title.year?.let { Text(it.toString(), color = TvHomeColors.OnSurfaceMuted, fontSize = 13.sp) }
                }
                Text(
                    whereToWatch(title),
                    color = if (title.app != null) TvHomeColors.Accent else TvHomeColors.OnSurfaceMuted,
                    fontSize = 13.sp,
                    lineHeight = 17.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun whereToWatch(title: FoundTitle): String = when {
    title.app != null -> stringResource(R.string.ask_open_app, title.app.label)
    title.streaming.isNotEmpty() -> stringResource(R.string.ask_not_installed, title.streaming.first())
    title.paid.isNotEmpty() -> stringResource(R.string.ask_paid, title.paid.first())
    else -> stringResource(R.string.ask_nowhere)
}

private fun questionOf(state: AskState): String? = when (state) {
    is AskState.Answered -> state.question
    is AskState.Problem -> state.question
    else -> null
}

@Composable
private fun bodyOf(state: AskState): String = when (state) {
    is AskState.Answered -> state.answer
    is AskState.Problem -> {
        val message = stringResource(state.message)
        state.status?.let { stringResource(R.string.ask_status, message, it) } ?: message
    }
    AskState.NeedsKey -> stringResource(R.string.ask_needs_key)
    is AskState.Listening, is AskState.Thinking -> ""
}
