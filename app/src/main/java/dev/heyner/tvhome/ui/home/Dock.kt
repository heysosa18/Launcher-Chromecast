package dev.heyner.tvhome.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

/** Medidas del dock (diseño v2). */
object DockSpec {
    /** Margen lateral: el dock va de x=32 a x=928 dp en un lienzo de 960. */
    val SideMargin = 32.dp
    /** Margen vertical entre la tarjeta y el borde del dock. */
    val VerticalPadding = 16.dp
    /** Alto con la tarjeta de 1.0.0: 90 + 16 arriba + 16 abajo. */
    val Height = 90.dp + VerticalPadding * 2
    val CornerRadius = 28.dp
    val Fill = Color.White.copy(alpha = 0.12f)
    /** Relleno sobre una foto: el blanco se pierde en las zonas claras. */
    val PhotoFill = Color(0xA6101216)
    val BorderColor = Color.White.copy(alpha = 0.22f)
    val BorderWidth = 1.dp
}

private val DockShape = RoundedCornerShape(DockSpec.CornerRadius)

/**
 * Panel translúcido redondeado pegado abajo. Sin desenfoque (caro en este dispositivo).
 * El contenido se recorta a la forma del dock.
 */
@Composable
fun Dock(
    modifier: Modifier = Modifier,
    cardHeight: Dp = 90.dp,
    fill: Color = DockSpec.Fill,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = DockSpec.SideMargin)
            .height(cardHeight + DockSpec.VerticalPadding * 2)
            .clip(DockShape)
            .background(fill)
            .border(DockSpec.BorderWidth, DockSpec.BorderColor, DockShape),
        contentAlignment = Alignment.CenterStart,
        content = content,
    )
}
