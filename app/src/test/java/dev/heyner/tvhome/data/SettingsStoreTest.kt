package dev.heyner.tvhome.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import androidx.datastore.core.okio.OkioStorage
import androidx.datastore.preferences.core.PreferencesSerializer
import okio.FileSystem
import okio.Path.Companion.toOkioPath
import java.io.File

class SettingsStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private val scopes = mutableListOf<CoroutineScope>()
    private val file: File by lazy { File(tmp.root, "settings.preferences_pb") }

    /**
     * Un DataStore por "arranque" de la app; el anterior se cierra antes (como al reiniciar).
     * Okio y no File: el FileStorage de DataStore usa File.renameTo, que en Windows falla
     * al sobrescribir (en Android no pasa).
     */
    private suspend fun open(): DataStore<Preferences> {
        // cancel() solo no basta: el archivo se libera cuando el Job termina.
        scopes.lastOrNull()?.coroutineContext?.job?.cancelAndJoin()
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob()).also { scopes += it }
        val storage = OkioStorage(FileSystem.SYSTEM, PreferencesSerializer) { file.toOkioPath() }
        return PreferenceDataStoreFactory.create(storage = storage, corruptionHandler = resetOnCorruption, scope = scope)
    }

    @After fun close() = scopes.forEach { it.cancel() }

    @Test
    fun sinNadaGuardadoDaLosValoresPorDefecto() = runBlocking {
        assertEquals(HomeSettings(), SettingsStore(open()).settings.first())
    }

    @Test
    fun archivoDanadoVuelveALosValoresPorDefectoYSePuedeGuardar() = runBlocking {
        file.writeBytes(ByteArray(64) { 0xFF.toByte() })
        val store = SettingsStore(open())
        assertEquals(HomeSettings(), store.settings.first())

        val changed = HomeSettings(dockSize = DockSize.LARGE)
        store.update { changed }
        assertEquals(changed, SettingsStore(open()).settings.first())
    }

    @Test
    fun loGuardadoSobreviveAUnReinicio() = runBlocking {
        val changed = HomeSettings(dockSize = DockSize.LARGE, clockMode = ClockMode.H24, showRecommendations = false)
        SettingsStore(open()).update { changed }

        assertEquals(changed, SettingsStore(open()).settings.first())
    }

    @Test
    fun updateRecibeLoGuardado() = runBlocking {
        val store = SettingsStore(open())
        store.update { it.copy(posterHeight = PosterHeight.LARGE) }
        store.update { it.copy(focusScale = FocusScale.NONE) }

        val s = store.settings.first()
        assertEquals(PosterHeight.LARGE, s.posterHeight)
        assertEquals(FocusScale.NONE, s.focusScale)
    }

    @Test
    fun valoresCorruptosEnDiscoCaenAlDefecto() = runBlocking {
        open().edit { p ->
            p[stringPreferencesKey("dock_size")] = "gigante"
            p[intPreferencesKey("poster_height")] = 999 // tipo equivocado
            p[stringPreferencesKey("clock_mode")] = "hidden"
        }

        val s = SettingsStore(open()).settings.first()
        assertEquals(HomeSettings(clockMode = ClockMode.HIDDEN), s)
    }

    @Test
    fun restablecerVuelveALosValoresDeFabrica() = runBlocking {
        val store = SettingsStore(open())
        store.update { it.copy(backdropMode = BackdropMode.BLACK, homeLongPress = HomeLongPressAction.NOTHING) }
        store.reset()

        assertEquals(HomeSettings(), SettingsStore(open()).settings.first())
    }

    @Test
    fun fuenteSobreviveAUnReinicio() = runBlocking {
        SettingsStore(open()).update { it.copy(font = AppFont.OUTFIT) }

        assertEquals(AppFont.OUTFIT, SettingsStore(open()).settings.first().font)
    }
}
