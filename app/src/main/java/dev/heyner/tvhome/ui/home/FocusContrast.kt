package dev.heyner.tvhome.ui.home

import androidx.compose.foundation.border
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Línea oscura por dentro del borde blanco de foco: sin ella el borde no se distingue sobre
 * imágenes claras (Netflix, YouTube), sobre todo con "Sin zoom". El borde blanco (3 dp) va
 * centrado en el canto y tapa 1,5 dp de esta línea; quedan 2 dp a la vista.
 */
fun Modifier.focusContrast(focused: Boolean, shape: Shape): Modifier =
    if (focused) border(3.5.dp, Color(0xFF101216), shape) else this
