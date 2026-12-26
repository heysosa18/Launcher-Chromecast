package dev.heyner.tvhome.ui.backdrop

import java.io.File
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhotoBackdropTest {
    @Test
    fun unaFotoDe1080pSeUsaEntera() {
        assertEquals(1, photoSampleSize(1920, 1080, 1920, 1080))
        assertEquals(Crop(0, 0, 1920, 1080), centerCrop(1920, 1080, 1920, 1080))
    }

    @Test
    fun una4kSeReduceALaMitad() {
        assertEquals(2, photoSampleSize(3840, 2160, 1920, 1080))
        assertEquals(1, photoSampleSize(3000, 2000, 1920, 1080))
    }

    @Test
    fun otrasProporcionesSeRecortanAlCentro() {
        assertEquals(Crop(0, 437, 2000, 1562), centerCrop(2000, 2000, 1920, 1080))
        assertEquals(Crop(960, 0, 2880, 1080), centerCrop(3840, 1080, 1920, 1080))
    }

    @Test
    fun soloCuentanLasFotosDeFondoYEnOrden() {
        assertEquals(
            listOf("fondo-dunas.webp", "fondo.webp"),
            photoNames(listOf("fondo.webp", "heynertv-backup.txt", "fondo-dunas.webp", "otra.webp")),
        )
    }

    @Test
    fun laFotoCambiaCadaTurnoYDaLaVuelta() {
        val h = 3_600_000L
        val photos = listOf("a", "b")
        assertEquals(listOf("a", "a", "a", "b", "b", "b", "a"), (0..6).map { photoFor(photos, photoSlot(it * h, 3)) })
        assertEquals(h, millisToNextSlot(2 * h, 3))
        assertEquals(3 * h, millisToNextSlot(3 * h, 3)) // justo en el cambio: el siguiente completo
        assertNull(photoFor(emptyList<String>(), 5))
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    @Test
    fun elTurnoAvanzaSoloAlLlegarSuHora() = runTest {
        val h = 3_600_000L
        val start = 2 * h // faltan 1 h para el primer cambio y 4 h para el segundo
        val seen = photoSlots(3) { start + currentTime }.take(3).map { it to currentTime }.toList()
        assertEquals(listOf(0L to 0L, 1L to h, 2L to 4 * h), seen)
        assertEquals(listOf(0L), photoSlots(0) { start }.toList())
    }

    @Test
    fun sinRotacionSiempreLaPrimera() {
        assertEquals(0L, photoSlot(123_456_789_000L, 0))
    }

    @Test
    fun sinArchivoNoHayFoto() = runBlocking {
        assertNull(PhotoBackdrop { null }.load())
        assertNull(PhotoBackdrop { File("no-existe") }.load())
    }
}
