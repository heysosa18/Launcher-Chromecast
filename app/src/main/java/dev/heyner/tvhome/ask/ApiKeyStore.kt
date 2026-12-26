package dev.heyner.tvhome.ask

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import android.util.Log
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Servicios con clave propia. [prefs] y [alias] no se cambian: se perdería la clave guardada. */
enum class KeyKind(val prefs: String, val alias: String, private val format: Regex) {
    CLAUDE("claude_key", "claude_api_key", Regex("sk-ant-[A-Za-z0-9_-]{10,}")),

    /** Clave corta (v3) o token de lectura (v4) de TMDB. */
    TMDB("tmdb_key", "tmdb_api_key", Regex("[0-9a-f]{32}|eyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+")),

    /** Clave de Google Cloud para Text-to-Speech. */
    VOICE("voice_key", "voice_api_key", Regex("AIza[A-Za-z0-9_-]{35}|AQ\\.[A-Za-z0-9_-]{20,}"));

    /** Clave pegada sin espacios ni saltos de línea; null si no tiene el formato de este servicio. */
    fun clean(raw: String): String? = raw.filterNot { it.isWhitespace() }.takeIf { format.matches(it) }
}

/**
 * Clave de un servicio, cifrada con una clave de Android Keystore que no sale del equipo.
 * Queda fuera de "Exportar copia" (ver data/Backup.kt) y nunca se escribe en el log.
 */
class ApiKeyStore(context: Context, private val kind: KeyKind) {
    private val prefs = context.applicationContext.getSharedPreferences(kind.prefs, Context.MODE_PRIVATE)

    fun hasKey(): Boolean = prefs.contains(VALUE)

    /** false si no se pudo cifrar o guardar. */
    fun save(apiKey: String): Boolean = try {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, secretKey()) }
        val data = cipher.iv + cipher.doFinal(apiKey.toByteArray())
        prefs.edit().putString(VALUE, Base64.encodeToString(data, Base64.NO_WRAP)).commit()
    } catch (e: GeneralSecurityException) {
        Log.w(TAG, "No se pudo cifrar la clave: ${e.javaClass.simpleName}")
        false
    }

    /** null si no hay clave o ya no se puede descifrar. */
    fun read(): String? {
        val stored = prefs.getString(VALUE, null) ?: return null
        return try {
            val data = Base64.decode(stored, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey(), GCMParameterSpec(TAG_BITS, data, 0, IV_BYTES))
            String(cipher.doFinal(data, IV_BYTES, data.size - IV_BYTES))
        } catch (e: GeneralSecurityException) {
            Log.w(TAG, "No se pudo descifrar la clave: ${e.javaClass.simpleName}")
            null
        } catch (e: IllegalArgumentException) {
            Log.w(TAG, "Clave guardada dañada")
            null
        }
    }

    fun clear() {
        prefs.edit().clear().commit()
    }

    private fun secretKey(): SecretKey {
        val store = KeyStore.getInstance(PROVIDER).apply { load(null) }
        (store.getKey(kind.alias, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(kind.alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, PROVIDER).apply { init(spec) }.generateKey()
    }

    private companion object {
        const val TAG = "ApiKeyStore"
        const val PROVIDER = "AndroidKeyStore"
        const val VALUE = "value"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val TAG_BITS = 128
    }
}
