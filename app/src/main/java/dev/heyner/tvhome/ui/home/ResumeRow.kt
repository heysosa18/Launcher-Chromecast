package dev.heyner.tvhome.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Text
import dev.heyner.tvhome.data.LocalWatch
import dev.heyner.tvhome.data.MAX_ITEMS_PER_SECTION
import dev.heyner.tvhome.data.ResumePrefs
import dev.heyner.tvhome.data.continueWatching
import dev.heyner.tvhome.data.isDismissed
import dev.heyner.tvhome.data.model.ContentItem
import dev.heyner.tvhome.data.model.TvContentResult
import dev.heyner.tvhome.data.resumeKey
import dev.heyner.tvhome.data.watchedHere
import dev.heyner.tvhome.ui.theme.Overscan
import kotlinx.coroutines.launch

/**
 * "Seguir viendo" de todas las apps de [visible], de lo más reciente a lo más antiguo, sin las
 * apps ni los títulos que el usuario quitó ([prefs]). Con [local], solo lo visto en este dispositivo.
 */
fun resumeItems(
    result: TvContentResult?,
    visible: Collection<String>,
    prefs: ResumePrefs = ResumePrefs(),
    local: LocalWatch? = null,
): List<ContentItem> {
    val shown = visible.toSet() - prefs.blocked
    return continueWatching(result)
        .filter { it.packageName in shown && !isDismissed(prefs, it) }
        .filter { local == null || watchedHere(local, it) }
        .sortedByDescending { it.lastEngagementMillis }
        .take(MAX_ITEMS_PER_SECTION)
}

/** Póster que recibe el foco cuando desaparecen los que cumplen [removed]: el siguiente o, si no hay, el anterior. */
fun focusAfterRemove(items: List<ContentItem>, item: ContentItem, removed: (ContentItem) -> Boolean): ContentItem? {
    val i = items.indexOfFirst { resumeKey(it) == resumeKey(item) }
    if (i < 0) return null
    return items.drop(i + 1).firstOrNull { !removed(it) } ?: items.take(i).lastOrNull { !removed(it) }
}

/** Alto de la línea con el título y la app del póster enfocado, con su margen. */
const val RESUME_TITLE_DP = 30

/**
 * Fila bajo el dock: retomar lo último visto en cualquier app. ABAJO desde el dock entra al
 * primer póster; [upTarget] es el dock. Mantener OK sobre un póster permite quitarlo.
 */
@Composable
fun ResumeRow(
    items: List<ContentItem>,
    appLabel: (String) -> String?,
    posterHeightDp: Int,
    focusedScale: Float,
    online: Boolean,
    focusRequesterFor: (ContentItem) -> FocusRequester,
    upTarget: () -> FocusRequester,
    onFocused: () -> Unit,
    onClick: (ContentItem) -> Unit,
    onLongClick: (ContentItem, MenuAnchor?) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var focusedItem by remember { mutableStateOf<ContentItem?>(null) }
    Column(modifier.fillMaxWidth()) {
        LazyRow(
            state = listState,
            contentPadding = PaddingValues(horizontal = Overscan.Horizontal),
            horizontalArrangement = Arrangement.spacedBy(SHELF_ITEM_GAP_DP.dp),
            modifier = Modifier.fillMaxWidth().onFocusChanged {
                if (!it.hasFocus) {
                    focusedItem = null
                    // Vuelve al inicio: ABAJO desde el dock entra siempre al más reciente.
                    if (listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0) {
                        scope.launch { listState.scrollToItem(0) }
                    }
                }
            },
        ) {
            itemsIndexed(items, key = { _, item -> resumeKey(item) }) { i, item ->
                val holder = remember { AnchorHolder() }
                PosterCard(
                    item = item,
                    widthDp = posterWidthDp(item.aspect, posterHeightDp),
                    heightDp = posterHeightDp,
                    focusedScale = focusedScale,
                    online = online,
                    onClick = { onClick(item) },
                    onLongClick = { onLongClick(item, holder.anchor(focusedScale, POSTER_CORNER)) },
                    modifier = Modifier
                        .trackAnchor(holder)
                        .focusRequester(focusRequesterFor(item))
                        .focusProperties {
                            up = upTarget()
                            down = FocusRequester.Cancel
                            if (i == 0) left = FocusRequester.Cancel
                            if (i == items.lastIndex) right = FocusRequester.Cancel
                        }
                        .onFocusChanged {
                            if (it.isFocused) {
                                focusedItem = item
                                onFocused()
                            }
                        },
                )
            }
        }
        Text(
            text = focusedItem?.let { listOfNotNull(displayTitle(it.title), appLabel(it.packageName)).joinToString("  ·  ") }.orEmpty(),
            color = Color.White,
            fontSize = 15.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            style = ShelfTextStyle,
            modifier = Modifier
                .fillMaxWidth()
                .height(RESUME_TITLE_DP.dp)
                .padding(start = Overscan.Horizontal, end = Overscan.Horizontal, top = 10.dp),
        )
    }
}
