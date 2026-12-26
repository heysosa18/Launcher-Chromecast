package dev.heyner.tvhome.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupTest {
    private val sample = Backup(
        apps = AppPrefs(order = listOf("com.a", "com.x", "com.b"), hidden = setOf("com.x")),
        settings = HomeSettings(font = AppFont.ATKINSON, dockSize = DockSize.LARGE, showDate = true),
    )

    @Test
    fun idaYVuelta() {
        assertEquals(sample, decodeBackup(encodeBackup(sample)))
    }

    @Test
    fun idaYVueltaDeAppsQuitadasDeSeguirViendo() {
        for (blocked in listOf(emptySet(), setOf("com.a", "com.b"))) {
            val b = sample.copy(resumeBlocked = blocked)
            assertEquals(b, decodeBackup(encodeBackup(b)))
        }
    }

    @Test
    fun idaYVueltaSinOcultas() {
        val b = sample.copy(apps = AppPrefs(order = listOf("com.a"), hidden = emptySet()))
        assertEquals(b, decodeBackup(encodeBackup(b)))
    }

    @Test
    fun copiaSinCabeceraEsNula() {
        assertNull(decodeBackup("order=a,b"))
    }

    @Test
    fun versionFuturaEsNula() {
        assertNull(decodeBackup("heynertv-backup=2\norder=a"))
    }

    @Test
    fun textoVacioEsNulo() {
        assertNull(decodeBackup(""))
    }

    @Test
    fun ajusteDesconocidoSeIgnora() {
        val text = encodeBackup(sample).replace("\nfont=", "\nxyz=1\nfont=")
        assertEquals(sample, decodeBackup(text))
    }

    @Test
    fun lineasMalFormadasSeIgnoran() {
        val text = encodeBackup(sample).replace("\nfont=", "\nesto no vale\n\nfont=")
        assertEquals(sample, decodeBackup(text))
    }

    @Test
    fun aceptaFinesDeLineaDeWindows() {
        assertEquals(sample, decodeBackup(encodeBackup(sample).replace("\n", "\r\n")))
    }

    @Test
    fun copiaSinOrdenEsNula() {
        assertNull(decodeBackup("heynertv-backup=1\nhidden=a\nfont=lexend"))
    }

    @Test
    fun restaurarAjustaALasInstaladas() {
        // com.b desinstalada; com.n nueva → al final y oculta.
        val r = restoredPrefs(sample.apps, listOf("com.a", "com.x", "com.n"))
        assertEquals(AppPrefs(order = listOf("com.a", "com.x", "com.n"), hidden = setOf("com.x", "com.n")), r)
    }

    @Test
    fun restaurarSinAppsVisiblesInstaladasEsNulo() {
        assertNull(restoredPrefs(sample.apps, listOf("com.x", "com.otra")))
    }

    @Test
    fun cabeceraEsLaPrimeraLinea() {
        assertEquals("heynertv-backup=1", encodeBackup(sample).lines().first())
    }
}
