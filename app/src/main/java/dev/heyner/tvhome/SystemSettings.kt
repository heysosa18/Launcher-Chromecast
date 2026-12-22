package dev.heyner.tvhome

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.util.Log
import android.widget.Toast

private const val TAG = "TvHome"

/** Abre Accesibilidad, donde se activa el servicio del botón Home, y dice qué activar. */
fun openAccessibilitySettings(context: Context) {
    try {
        context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Exception) {
        Log.w(TAG, "No se pudo abrir Accesibilidad; abro Ajustes", e)
        openSystemSettings(context)
    }
    Toast.makeText(context, R.string.assign_home_help, Toast.LENGTH_LONG).show()
}

/** Abre los Ajustes del sistema (engranaje y pulsación larga de Home). */
fun openSystemSettings(context: Context) {
    val primary = Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(primary)
        return
    } catch (e: ActivityNotFoundException) {
        Log.w(TAG, "ACTION_SETTINGS falló; uso respaldo explícito", e)
    } catch (e: SecurityException) {
        Log.w(TAG, "ACTION_SETTINGS sin permiso; uso respaldo explícito", e)
    }
    val fallback = Intent(Intent.ACTION_MAIN)
        .setComponent(ComponentName("com.android.tv.settings", "com.android.tv.settings.MainSettings"))
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        context.startActivity(fallback)
    } catch (e: Exception) {
        Log.e(TAG, "No se pudo abrir Ajustes", e)
    }
}
