package dev.heyner.tvhome.ui.home

import dev.heyner.tvhome.data.ClockMode
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.LaunchedEffect
import androidx.tv.material3.Icon
import androidx.tv.material3.IconButton
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import dev.heyner.tvhome.R
import dev.heyner.tvhome.ask.AskActivity
import dev.heyner.tvhome.openSystemSettings
import java.util.Calendar
import kotlinx.coroutines.delay

/** Zoom de fábrica de IconButton al enfocarlo. */
private const val GEAR_SCALE = 1.1f

/** Mínimo que llega a 4,5:1 sobre el fondo (ver [dev.heyner.tvhome.ui.backdrop.legibleBackdrop]). */
private val BarText = Color.White.copy(alpha = 0.85f)

/**
 * Barra superior: engranaje, micrófono (preguntar a Claude), aviso si no hay conexión ([online]) y texto ([leftText], ver [topBarLeftText]) a la
 * izquierda; fecha ([showDate]) y reloj a la derecha.
 * [settingsFocusRequester] permite llegar al engranaje con DPAD_UP.
 * [downTarget] es a dónde va el foco con DPAD_DOWN (la última app enfocada).
 * Pulsación corta del engranaje: Ajustes del sistema. Larga: [onSettingsLongClick] (menú del engranaje).
 */
@Composable
fun TopBar(
    settingsFocusRequester: FocusRequester,
    downTarget: () -> FocusRequester,
    leftText: String?,
    leftStyle: TopBarTextStyle,
    onSettingsLongClick: (MenuAnchor?) -> Unit,
    modifier: Modifier = Modifier,
    clockMode: ClockMode = ClockMode.SYSTEM,
    online: Boolean = true,
    showDate: Boolean = false,
) {
    val context = LocalContext.current
    val holder = remember { AnchorHolder() }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(
            onClick = { openSystemSettings(context) },
            onLongClick = { onSettingsLongClick(holder.anchor(GEAR_SCALE, 20.dp)) },
            modifier = Modifier
                .trackAnchor(holder)
                .focusRequester(settingsFocusRequester)
                .focusProperties { down = downTarget() },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_settings),
                contentDescription = stringResource(R.string.settings_title),
                modifier = Modifier.size(24.dp),
            )
        }
        IconButton(
            onClick = { context.startActivity(Intent(context, AskActivity::class.java)) },
            modifier = Modifier.focusProperties { down = downTarget() },
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mic),
                contentDescription = stringResource(R.string.ask_title),
                modifier = Modifier.size(24.dp),
            )
        }
        if (!online) OfflineNotice()
        if (leftText == null) {
            Spacer(Modifier.weight(1f))
        } else {
            Text(
                text = leftText,
                color = BarText,
                fontSize = when (leftStyle) {
                    TopBarTextStyle.HINT -> 15.sp
                    TopBarTextStyle.WARNING -> 14.sp
                    TopBarTextStyle.APP_NAME -> 16.sp
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        if (clockMode != ClockMode.HIDDEN || showDate) Clock(clockMode, showDate)
    }
}

/** Aviso discreto de que no hay conexión, junto al engranaje. */
@Composable
private fun OfflineNotice() {
    val color = BarText
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            painter = painterResource(R.drawable.ic_no_network),
            contentDescription = null,
            tint = color,
            modifier = Modifier.size(16.dp),
        )
        Text(text = stringResource(R.string.offline), color = color, fontSize = 14.sp, maxLines = 1)
    }
}

/**
 * Fecha (si [showDate]) y hora (salvo reloj oculto). Se actualizan en cada cambio de minuto, solo
 * mientras la Activity es visible.
 */
@Composable
private fun Clock(mode: ClockMode, showDate: Boolean) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var now by remember(mode) { mutableStateOf(currentClockText(context, mode)) }
    LaunchedEffect(lifecycleOwner, mode) {
        lifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = currentClockText(context, mode)
                delay(millisToNextMinute(System.currentTimeMillis()))
            }
        }
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showDate) {
            Text(text = now.date, color = BarText, fontSize = 16.sp, maxLines = 1)
        }
        now.time?.let {
            Text(text = it, fontSize = 18.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, color = MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** [time] es null con el reloj oculto. */
private data class ClockText(val date: String, val time: String?)

private fun currentClockText(context: Context, mode: ClockMode): ClockText {
    val now = Calendar.getInstance()
    return ClockText(
        date = formatDate(
            now.get(Calendar.DAY_OF_WEEK),
            now.get(Calendar.DAY_OF_MONTH),
        ),
        time = clockIs24(mode, DateFormat.is24HourFormat(context))?.let { is24 ->
            formatClock(now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), is24)
        },
    )
}
