package dev.heyner.tvhome.ask

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Button
import androidx.tv.material3.Text
import dev.heyner.tvhome.R
import dev.heyner.tvhome.ui.theme.Overscan
import dev.heyner.tvhome.ui.theme.TvHomeColors
import kotlinx.coroutines.launch

private const val SCROLL_STEP = 200f

/** Pregunta arriba, respuesta en grande y botones abajo. Arriba / abajo desplazan una respuesta larga. */
@Composable
fun AskScreen(state: AskState, onAsk: () -> Unit, onEnterKey: () -> Unit) {
    val scroll = rememberScrollState()
    val scope = rememberCoroutineScope()
    val main = remember { FocusRequester() }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(TvHomeColors.BackgroundTop, TvHomeColors.BackgroundBottom)))
            .padding(horizontal = Overscan.Horizontal, vertical = Overscan.Vertical)
            .onPreviewKeyEvent { e ->
                val step = when (e.key) {
                    Key.DirectionUp -> -SCROLL_STEP
                    Key.DirectionDown -> SCROLL_STEP
                    else -> return@onPreviewKeyEvent false
                }
                if (e.type == KeyEventType.KeyDown) scope.launch { scroll.animateScrollBy(step) }
                true
            },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.ask_title), color = TvHomeColors.Accent, fontSize = 16.sp)
        questionOf(state)?.let { Text("“$it”", color = TvHomeColors.OnSurfaceMuted, fontSize = 18.sp, maxLines = 2) }
        Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
            Text(bodyOf(state), color = TvHomeColors.OnSurface, fontSize = 24.sp, lineHeight = 34.sp)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val needsKey = state == AskState.NeedsKey
            Button(onClick = if (needsKey) onEnterKey else onAsk, modifier = Modifier.focusRequester(main)) {
                Text(stringResource(if (needsKey) R.string.ask_enter_key else R.string.ask_again))
            }
            if (state is AskState.Problem && state.message == R.string.ask_bad_key) {
                Button(onClick = onEnterKey) { Text(stringResource(R.string.ask_enter_key)) }
            }
        }
    }
    LaunchedEffect(state) { scroll.scrollTo(0) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        runCatching { main.requestFocus() }
    }
}

private fun questionOf(state: AskState): String? = when (state) {
    is AskState.Thinking -> state.question
    is AskState.Answered -> state.question
    is AskState.Problem -> state.question
    AskState.Idle, AskState.NeedsKey -> null
}

@Composable
private fun bodyOf(state: AskState): String = when (state) {
    AskState.Idle -> stringResource(R.string.ask_idle)
    AskState.NeedsKey -> stringResource(R.string.ask_needs_key)
    is AskState.Thinking -> stringResource(R.string.ask_thinking)
    is AskState.Answered -> state.answer
    is AskState.Problem -> stringResource(state.message)
}
