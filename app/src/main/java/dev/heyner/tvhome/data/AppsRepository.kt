package dev.heyner.tvhome.data

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import dev.heyner.tvhome.data.model.AppEntry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Paquetes que se muestran por defecto, en este orden. */
val DEFAULT_ORDER = listOf(
    "com.limelight",
    "tv.twitch.android.app",
    "com.amazon.amazonvideo.livingroom",
    "com.netflix.ninja",
    "com.google.android.youtube.tv",
    "com.disney.disneyplus",
    "tv.emby.embyatv",
    "com.rcntv.rcntv",
)

/** Paquetes que nunca aparecen en la fila. */
val ALWAYS_EXCLUDED = setOf("dev.heyner.tvhome", "dev.heyner.tvprobe")

/**
 * Apps de la fila: las instaladas que están visibles en [prefs], en su orden.
 * TvHome y TvProbe nunca aparecen.
 */
fun orderApps(installed: List<AppEntry>, prefs: AppPrefs): List<AppEntry> {
    val byPackage = installed.associateBy { it.packageName }
    return visiblePackages(prefs)
        .distinct()
        .filter { it !in ALWAYS_EXCLUDED }
        .mapNotNull { byPackage[it] }
}

/** Nombre del recurso de banner propio para [packageName]: `com.foo.bar` → `banner_override_com_foo_bar`. */
fun bannerOverrideName(packageName: String): String =
    "banner_override_" + packageName.replace(Regex("[^A-Za-z0-9_]"), "_").lowercase()

/** Parrilla: las apps de TV más las [mobile] que no tienen versión de TV, por nombre. */
fun gridApps(tv: List<AppEntry>, mobile: List<AppEntry>): List<AppEntry> =
    (tv + mobile)
        .distinctBy { it.packageName }
        .filter { it.packageName !in ALWAYS_EXCLUDED }
        .sortedBy { it.label.lowercase() }

class AppsRepository(context: Context) {
    private val appContext = context.applicationContext
    private val pm: PackageManager = appContext.packageManager

    /** Banner propio (app/src/local/res) que reemplaza al de la app, o null si no hay. */
    @android.annotation.SuppressLint("DiscouragedApi")
    private fun bannerOverride(packageName: String): android.graphics.drawable.Drawable? {
        val id = appContext.resources.getIdentifier(bannerOverrideName(packageName), "drawable", appContext.packageName)
        return if (id != 0) appContext.getDrawable(id) else null
    }

    /** Todas las apps con ícono de TV (sin TvHome ni TvProbe), ordenadas por nombre. */
    suspend fun loadInstalled(): List<AppEntry> =
        withContext(Dispatchers.IO) { query(Intent.CATEGORY_LEANBACK_LAUNCHER, pm::getLeanbackLaunchIntentForPackage) }

    /** Las apps con ícono de teléfono (p. ej. instaladas a mano); incluye las que también son de TV. */
    suspend fun loadMobile(): List<AppEntry> =
        withContext(Dispatchers.IO) { query(Intent.CATEGORY_LAUNCHER, pm::getLaunchIntentForPackage) }

    private fun query(category: String, launchIntent: (String) -> Intent?): List<AppEntry> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(category)
        return pm.queryIntentActivities(intent, 0)
            .distinctBy { it.activityInfo.packageName }
            .filter { it.activityInfo.packageName !in ALWAYS_EXCLUDED }
            .map { ri ->
                val ai = ri.activityInfo
                val launch = launchIntent(ai.packageName)
                AppEntry(
                    packageName = ai.packageName,
                    label = ri.loadLabel(pm).toString(),
                    launchIntent = launch,
                    updatedAt = runCatching { pm.getPackageInfo(ai.packageName, 0).lastUpdateTime }.getOrDefault(0L),
                    launchComponent = launch?.component?.flattenToString(),
                    loadBanner = {
                        bannerOverride(ai.packageName) ?: ai.loadBanner(pm) ?: ai.applicationInfo.loadBanner(pm)
                    },
                    loadIcon = { ai.loadIcon(pm) },
                )
            }
            .sortedBy { it.label.lowercase() }
    }
}
