# HeynerTV

Launcher propio para **Chromecast con Google TV** (Android 14, 2 GB de RAM).
Paquete: `dev.heyner.tvhome` (nombre de trabajo: TvHome). Versión **1.4.0**.

Qué hace:
- Dock inferior translúcido con tus apps (mantener OK sobre una app → Mover / Ocultar / Info de la app). Las apps de TV que instales aparecen solas al final.
- Arriba, las recomendaciones que la app enfocada publica en TvProvider. OK sobre un póster lo abre en su app; un póster solo puede abrir la app que lo publicó.
- Debajo del dock asoma "Seguir viendo" de todas las apps, de lo más reciente a lo más antiguo, con barra de progreso cuando la app publica duración y posición: ▼ la sube. Mantener OK sobre un póster lo quita (vuelve si lo ves de nuevo) o quita todo lo de esa app; en Ajustes, "Apps en Seguir viendo" elige qué apps aparecen.
- "Seguir viendo" muestra solo lo visto en esta TV, no lo de tu cuenta en otros dispositivos: cuenta un título si su última fecha cae mientras su app estaba abierta aquí, desde que se instala esta versión. Necesita el servicio del botón Home activo. Si una app publica fechas que no son reales, puede fallar. Se apaga en Ajustes, "Solo lo visto en esta TV".
- Al final del dock, **Todas las apps**: parrilla con las instaladas, también las de teléfono; mantener OK abre su información.
- Fondo con una o varias fotos propias que rotan cada ciertas horas (ver [Fotos de fondo](#fotos-de-fondo)) o con el color de la app enfocada.
- Reloj y engranaje: OK abre Ajustes del sistema; mantener OK abre un menú: "Ajustes de HeynerTV", "Ajustes del sistema" y "Orden y apps visibles"; si Home no está asignado a HeynerTV, también "Asignar el botón Home" (abre Accesibilidad).
- Ajustes de HeynerTV: tamaño del dock, nombre de la app enfocada en la barra superior, altura de pósters, zoom al enfocar, tipo de letra (Lexend de fábrica; también Outfit, Nunito, Figtree, Atkinson Hyperlegible Next o la del sistema), reloj (sistema / 12 h / 24 h / oculto), fecha junto al reloj, fondo (foto, color de la app o negro), cada cuánto cambia la foto y su intensidad, mostrar "Seguir viendo", recomendaciones y qué apps aparecen en "Seguir viendo", qué hace mantener Home y la voz de Claude (14 voces femeninas; al cambiar suena una muestra). OK o › cambia el valor, ‹ vuelve al anterior; el home cambia en vivo detrás del panel. "Restablecer" vuelve a los valores de fábrica. "Exportar copia" e "Importar copia" guardan y restauran orden, ocultas y ajustes (ver [Copia de seguridad](#copia-de-seguridad)).
- El botón Home del control abre HeynerTV (servicio de accesibilidad propio, como Projectivy). Mantener Home hace lo que elijas en Ajustes (por defecto, abre los Ajustes del sistema).
- **Preguntar a Claude** (icono de micrófono o botón de micrófono del control): preguntas por voz y responde hablando, en un popup sobre lo que estés viendo; si habla de títulos, salen con póster, plataforma y un acceso a la app (ver [Preguntar a Claude](#preguntar-a-claude)).

### Novedades de 1.4.0

- Preguntar a Claude por voz, desde el icono de micrófono o el botón del control, en un popup sobre lo que estés viendo.
- Responde hablando, con la voz de la TV o con una de 14 voces de Google Cloud (opcional).
- Los títulos salen con póster, plataforma y un acceso a la app, con datos de TMDB y JustWatch.
- Recuerda las últimas preguntas durante unos minutos.
- Las claves de cada servicio se guardan cifradas solo en la TV.

### Novedades de 1.3.0

- Foto de fondo propia, copiada a la TV con un script.
- "Seguir viendo" de todas las apps en una sola fila debajo del dock; se pueden quitar títulos o apps enteras.
- Parrilla con todas las apps instaladas, desde la última tarjeta del dock.
- Los menús de mantener OK salen junto a la app o el póster, con iconos.
- "Suspender" en el menú del engranaje (necesita el servicio del botón Home).
- De fábrica: apps y pósters más pequeños, fecha visible y nombre de la app oculto. Al actualizar se conservan los ajustes guardados.
- Engranaje a la izquierda; fecha y hora a la derecha.
- Si una app no publica contenido, ya no aparece un aviso.

### Novedades de 1.2.1

- Ajustes de HeynerTV agrupados en secciones, con aviso cuando hay más opciones abajo.
- Textos de la barra superior más legibles y borde de enfoque visible también sobre iconos blancos.
- Si Home no está asignado, el aviso dice cómo arreglarlo y el menú del engranaje abre Accesibilidad.
- El botón Home cierra los menús y paneles abiertos, y un archivo de ajustes dañado ya no impide abrir la app.
- Gradle, Kotlin, Compose y Coil actualizados.

### Novedades de 1.2.0

- Tipo de letra ajustable, con Lexend por defecto (ver [Licencias de fuentes](#licencias-de-fuentes)).
- Menú al mantener OK sobre una app: Mover, Ocultar e Info de la app.
- Barra de progreso en "Seguir viendo", nombre de la app enfocada y fecha opcional en la barra superior, aviso "Sin conexión".
- Copia de seguridad de orden, ocultas y ajustes (Exportar / Importar copia).
- Seguridad: los pósters solo abren la app que los publicó, la release no escribe logs informativos y ya no pide `READ_EPG_DATA`.
- Rendimiento: TvProvider no se relee con HeynerTV en segundo plano, banners del dock cargados fuera del hilo principal y baseline profile.

Kotlin + Jetpack Compose for TV. Sin Android Studio: todo por línea de comandos.

## Compilar

Requisitos: JDK 17+ (`JAVA_HOME`), Android SDK con `platforms;android-37.2`. Gradle lo baja el wrapper.

```bash
./gradlew test assembleRelease
```
APK: `dist/tvhome-<versión>.apk` (lo crea `assembleRelease`; ~2 MB, R8).

**Firma:** la release se firma con el keystore propio de `~/.android/tvhome-release.jks`, cuyos datos lee Gradle de `~/.android/tvhome-release.properties` (ambos fuera del repositorio; se crean una vez con `scripts\new-keystore.ps1`). Si ese archivo no existe, Gradle avisa y firma con la clave debug. **Guarda una copia de los dos archivos:** sin ellos, actualizar obliga a desinstalar.

Para desarrollar: `./gradlew assembleDebug` (más lenta en el dispositivo; la fluidez se mide con la release).

## Instalar

1. En el Chromecast: Ajustes → Sistema → Opciones de desarrollador → Depuración inalámbrica activada.
2. En PowerShell, en esta carpeta:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\install.ps1
   ```
   Conecta por ADB (descubre IP y puerto solo; si tienes varios dispositivos, define `$env:TVHOME_IP` o pasa `-Ip`), instala la `dist/tvhome-<versión>.apk` más nueva, da el permiso `READ_TV_LISTINGS` y pregunta si el botón Home debe abrir HeynerTV.

Si la HeynerTV instalada tiene otra firma, el script lo dice y pregunta antes de desinstalarla (se pierden orden, ocultas y ajustes; antes puedes hacer una copia, ver abajo).

### Fotos de fondo

```powershell
powershell -ExecutionPolicy Bypass -File scripts\wallpaper.ps1 <imagen> [<imagen>...]
```

Añade las imágenes (JPG, PNG o WebP; ideal 1920x1080) a la carpeta de HeynerTV en la TV; con `-Replace` borra antes las que hubiera. Se usan con el ajuste **Fondo → Foto**; si no hay ninguna, se ve el color de la app. Con varias, **Cambiar foto** elige cada cuánto rotan (1, 3, 6, 12 o 24 h, o nunca; 3 h de fábrica). No guardes en este repositorio imágenes con derechos de autor.

### Preguntar a Claude

Necesita una API key de Claude (de pago por uso) y, para saber dónde se ve cada título, una clave gratuita de TMDB. Con una clave de Google Cloud (API Text-to-Speech, opcional) responde con la voz Chirp 3 HD; sin ella, con la voz de la TV. HeynerTV deja de usarla al llegar a 900.000 caracteres al mes, por debajo del cupo gratis de 1 millón. Las claves se ponen en Ajustes de HeynerTV, se guardan cifradas en la TV y no entran en "Exportar copia". Para enviarlas desde el portapapeles del PC, abre en la TV la pantalla de la clave y ejecuta `scripts\send-key.ps1`.

Para abrirlo con el botón de micrófono del control: `scripts\use-claude-mic.ps1`. HeynerTV pasa a ser el asistente de la TV y ese botón deja de abrir el Asistente de Google; se deshace con `scripts\use-claude-mic.ps1 -Undo`.

La voz la transcribe el reconocimiento de la TV (Google); el texto de la pregunta va a Anthropic y los títulos buscados, a TMDB. Con la voz de Google Cloud, el texto de la respuesta va a Google. Claude recuerda las últimas 5 preguntas hasta 10 minutos después de la última respuesta, o hasta pulsar «Nueva conversación»; ese hilo se reenvía a Anthropic con cada pregunta y solo está en la memoria de la TV: HeynerTV no lo guarda en disco.

This product uses the TMDB API but is not endorsed or certified by TMDB. Datos de disponibilidad: JustWatch.

### Copia de seguridad

En Ajustes de HeynerTV, **Exportar copia** guarda el orden de la fila, las apps ocultas, las quitadas de "Seguir viendo" y los ajustes en un archivo de texto en la TV; **Importar copia** los restaura (las apps que ya no estén instaladas se saltan y las nuevas quedan ocultas). Para guardar la copia en el PC o llevarla a otra instalación:

```powershell
powershell -ExecutionPolicy Bypass -File scripts\backup.ps1 -Pull
powershell -ExecutionPolicy Bypass -File scripts\backup.ps1 -Push backups\heynertv-backup-<fecha>.txt
```

`-Pull` la trae a `backups/` (ignorada por git); `-Push` la deja en la TV, y luego se usa **Importar copia**.

## Alternar con Projectivy

Solo un launcher puede tener el botón Home a la vez:
```powershell
powershell -ExecutionPolicy Bypass -File scripts\use-tvhome.ps1
```
```powershell
powershell -ExecutionPolicy Bypass -File scripts\use-projectivy.ps1
```

**Ojo:** "Forzar detención" de HeynerTV (o `adb shell am force-stop` / `am start -S`) hace que Android apague su servicio y Home vuelve al launcher de Google. Arreglo: `scripts\use-tvhome.ps1`. Reinstalar con `adb install -r` sí conserva el servicio.

## Volver al estado original

1. Devolver Home a Projectivy:
   ```powershell
   powershell -ExecutionPolicy Bypass -File scripts\use-projectivy.ps1
   ```
2. Desinstalar HeynerTV:
   ```powershell
   & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" uninstall dev.heyner.tvhome
   ```

Con eso el Chromecast queda como antes: el launcher de Google (`launcherx`) nunca se desactivó.

## Limitaciones conocidas

- **Netflix** solo publica "Continuar viendo" (sin recomendaciones).
- **RCN** no publica nada: muestra "Esta app no publica contenido".
- El contenido es solo el que cada app publica en TvProvider (sin APIs propias de Twitch/Emby).
- Primer arranque justo tras instalar/actualizar: ~3 s. Luego abre en 0,1–1 s.
- Sin red, la barra superior muestra "Sin conexión" y los pósters que no cargan muestran solo su título; al volver la red se piden otra vez.
- El HOME enviado por ADB lo atiende el respaldo (ventana), con un parpadeo del launcher de Google; con el control físico no se ve.

## Desarrollo

Activa una vez el hook que rechaza commits con datos personales o secretos (IP de la red local, rutas `C:\Users\…`, correos `@gmail.com`, claves privadas y contraseñas escritas en el código):

```bash
git config core.hooksPath scripts/hooks
```

En GitHub, cada push y pull request a `main` pasa por CI (`.github/workflows/ci.yml`): `./gradlew test lintRelease assembleRelease` (firmada con la clave debug) y [gitleaks](https://github.com/gitleaks/gitleaks) sobre todo el historial con las reglas de `.gitleaks.toml`. Dependabot propone cada semana actualizaciones de Gradle y de las acciones.

## Estructura

- `app/` — código de la app (`dev.heyner.tvhome`).
- `scripts/` — `install.ps1`, `connect.ps1`, `use-tvhome.ps1`, `use-projectivy.ps1`, `new-keystore.ps1`, `backup.ps1` (copia de orden y ajustes), `p9-measure.sh` (medir rendimiento), `hooks/pre-commit`.
- `.github/` — CI y Dependabot.

## Licencia

[MIT](LICENSE).

## Licencias de fuentes

Las fuentes de `app/src/main/res/font/` vienen de [Google Fonts](https://github.com/google/fonts) y se distribuyen bajo la [SIL Open Font License 1.1](https://openfontlicense.org). El texto de cada licencia está en `third_party/fonts/`.

| Fuente | Archivo | Licencia |
|---|---|---|
| Lexend | `lexend.ttf` | `OFL-Lexend.txt` |
| Outfit | `outfit.ttf` | `OFL-Outfit.txt` |
| Nunito | `nunito.ttf` | `OFL-Nunito.txt` |
| Figtree | `figtree.ttf` | `OFL-Figtree.txt` |
| Atkinson Hyperlegible Next | `atkinson_next.ttf` | `OFL-AtkinsonHyperlegibleNext.txt` |
