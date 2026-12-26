package dev.heyner.tvhome.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.tv.material3.Text
import dev.heyner.tvhome.R
import dev.heyner.tvhome.data.AppArt
import dev.heyner.tvhome.data.DockSize
import dev.heyner.tvhome.data.model.AppEntry
import dev.heyner.tvhome.ui.theme.Overscan

/** Cinco tarjetas de 160 dp y cuatro huecos de 16 dp ocupan justo el ancho entre márgenes. */
private const val COLUMNS = 5
private val Gap = 16.dp
private val GridBackground = Color(0xE608090C)

/** Parrilla a pantalla completa con todas las apps instaladas. OK abre; mantener OK, su información. */
@Composable
fun AppGrid(
    apps: List<AppEntry>,
    artFor: @Composable (AppEntry) -> AppArt?,
    focusedScale: Float,
    onOpen: (AppEntry) -> Unit,
    onInfo: (AppEntry) -> Unit,
    onDismiss: () -> Unit,
) {
    val first = remember { FocusRequester() }
    val firstPkg = apps.firstOrNull()?.packageName
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        Column(Modifier.fillMaxSize().background(GridBackground).padding(top = Overscan.Vertical)) {
            Text(
                text = stringResource(R.string.all_apps),
                color = Color.White,
                fontSize = 22.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.padding(horizontal = Overscan.Horizontal),
            )
            LazyVerticalGrid(
                columns = GridCells.Fixed(COLUMNS),
                contentPadding = PaddingValues(Overscan.Horizontal, 20.dp, Overscan.Horizontal, Overscan.Vertical),
                horizontalArrangement = Arrangement.spacedBy(Gap),
                verticalArrangement = Arrangement.spacedBy(Gap),
                modifier = Modifier.fillMaxSize(),
            ) {
                items(apps, key = { it.packageName }) { app ->
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        AppCard(
                            app = app,
                            art = artFor(app),
                            onClick = { onOpen(app) },
                            onLongClick = { onInfo(app) },
                            cardSize = DockSize.NORMAL,
                            focusedScale = focusedScale,
                            showLabel = false,
                            modifier = if (app.packageName == firstPkg) Modifier.focusRequester(first) else Modifier,
                        )
                        Text(
                            text = app.label,
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 13.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.width(DockSize.NORMAL.widthDp.dp).padding(top = 10.dp),
                        )
                    }
                }
            }
        }
        LaunchedEffect(apps.isNotEmpty()) {
            if (apps.isEmpty()) return@LaunchedEffect
            withFrameNanos { }
            runCatching { first.requestFocus() }
        }
    }
}
