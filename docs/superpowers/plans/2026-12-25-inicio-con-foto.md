# Inicio con foto de fondo: plan

**Objetivo:** foto de fondo leída de la TV, apps de 72 dp, pósters de 110 dp y accesos directos bajo el dock.

**Diseño:** `docs/superpowers/specs/2026-12-25-inicio-con-foto-design.md`

**Ejecución:** en la misma sesión, tarea a tarea (dependen unas de otras).

## Restricciones

- La foto nunca entra en el repo ni en el APK. Sin desenfoque ni degradados en vivo a pantalla completa.
- Paquete `dev.heyner.tvhome`. Los valores guardados en la TV no se pisan.

## Tareas

- [x] **1. Ajustes** (`data/Settings.kt`, `ui/home/SettingsRows.kt`; tests `SettingsTest`, `SettingsRowsTest`)
  - `PosterHeight.MINI("mini", 110)`, `BackdropMode.PHOTO("photo")`, `showShortcuts` (`show_shortcuts`).
  - De fábrica: dock pequeño, pósters mínimos, foto, fecha visible, nombre de la app oculto, accesos visibles.
  - `fittingPosterHeightDp(HomeSettings): Int`: con accesos visibles, como máximo `278 - alto del dock`.
- [x] **2. Foto de fondo** (`ui/backdrop/PhotoBackdrop.kt`, `BackdropCache.kt`, `BackdropLogic.kt`; test `PhotoBackdropTest`)
  - `photoSampleSize(w, h, outW, outH): Int` y `centerCrop(w, h, outW, outH): Crop`.
  - `PhotoBackdrop.load(): ImageBitmap?`: null si falta o está dañada; relee solo si cambia el archivo.
  - Sin foto, `BackdropRepository` usa el color de la app. `scripts/wallpaper.ps1` la copia a la TV.
- [x] **3. Barra superior** (`TopBar.kt`, `ClockFormat.kt`; test `ClockFormatTest`)
  - Engranaje y red a la izquierda, fecha "Viernes 25" y hora a la derecha.
- [x] **4. Accesos directos** (`ui/home/Shortcuts.kt`, `HomeScreen.kt`, `AppsRow.kt`, `HomeButtonService.kt`; test `ShortcutsTest`)
  - `availableShortcuts(canSuspend, resolves): List<Shortcut>`. ▼ desde el dock entra; ▲ o Atrás vuelven.
  - Se elimina `shelf_empty`.
- [x] **5. Verificación:** `./gradlew test assembleRelease`; en la TV, accesos, Suspender, legibilidad y fluidez.

## Casos a vigilar

1. Archivo de foto dañado o ausente: color de la app, sin cierre inesperado.
2. Foto cambiada con la app abierta: se ve al mover el foco.
3. Ajustes guardados por 1.2.1: conservan su valor.
4. Servicio de Home apagado: Suspender no aparece.
5. Dock y pósters grandes a la vez: los pósters se limitan para que todo quepa.
