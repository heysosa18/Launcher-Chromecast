package dev.heyner.tvhome.ui.backdrop

import java.io.File
import kotlinx.coroutines.runBlocking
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
    fun sinArchivoNoHayFoto() = runBlocking {
        assertNull(PhotoBackdrop { null }.load())
        assertNull(PhotoBackdrop { File("no-existe.webp") }.load())
    }
}
