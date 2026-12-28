# HeynerTV — instrucciones para Claude

Launcher para Chromecast con Google TV. Kotlin + Jetpack Compose for TV, sin Android Studio (todo por `./gradlew`).
Paquete `dev.heyner.tvhome`: no cambiarlo (rompe la actualización de la app instalada y el servicio de Home).

## Este repositorio es PÚBLICO

Todo lo que se commitea aquí se publica en GitHub. Antes de cada commit:

1. **Nada de secretos:** contraseñas, tokens, API keys, keystores (`*.jks`, `*.keystore`), `*-release.properties`, `.env`. La firma vive fuera del repo, en `~/.android/`.
2. **Nada de datos personales:** correo personal, IPs de la red local, rutas con el usuario de Windows (`C:\Users\<usuario>`), seriales del dispositivo, logcat o dumps del Chromecast.
3. **Nada de capturas** con contenido de streaming ("Seguir viendo", recomendaciones) ni imágenes con derechos de autor.
4. **Autor de los commits:** solo el correo noreply de GitHub configurado en este repo (`git config user.email`). Verificar con `git log -1 --format='%an <%ae>'`.
5. **Revisar antes de commitear:** `git diff --cached` y buscar patrones sensibles (IP privada, `password`, `C:\Users`, `@gmail`, `BEGIN PRIVATE KEY`). El hook `scripts/hooks/pre-commit` lo comprueba solo (activarlo con `git config core.hooksPath scripts/hooks`); en GitHub, gitleaks repite el escaneo en CI.
6. **Push solo con aprobación explícita** del usuario en el chat.

Rutas y datos locales del equipo van en `CLAUDE.local.md` (ignorado por git), nunca aquí.

## Preguntar a Claude (`app/src/main/java/dev/heyner/tvhome/ask/`)

Pregunta por voz y responde hablando, en un popup sobre lo que se esté viendo. Uso y privacidad: README.

- `AskActivity` y `AskPopup`: el popup. `VoiceInput`: voz a texto con el reconocimiento de la TV. `VoiceOutput`: voz de la TV o, con clave, la de Google Cloud (`CloudVoice`).
- `ClaudeClient`: API de Anthropic por HTTP; el modelo está en `CLAUDE_MODEL`. Claude busca títulos con la herramienta `buscar_titulos`, que resuelve `Tmdb`. Cada pregunta gasta saldo: no hacer pruebas contra la API real sin permiso.
- `Conversation`: últimas 5 preguntas, hasta 10 minutos.
- `ApiKeyStore`: claves de Claude, TMDB y Google Cloud, cifradas con Android Keystore y solo en la TV. Se escriben en `ApiKeyActivity`. Nunca van en el código, el log, las pruebas ni "Exportar copia". No cambiar `prefs` ni `alias` de `KeyKind`: se perdería la clave guardada.
- `CloudVoice.VOICE_MONTHLY_LIMIT` corta la voz de Google Cloud antes de agotar el cupo gratuito: no subirlo sin preguntar.
- Botón de micrófono del control: `scripts\use-claude-mic.ps1` (`-Undo` devuelve el Asistente de Google).

## Compilar y verificar

```bash
./gradlew test assembleRelease
```

Instalar en el Chromecast: `scripts\install.ps1` (ver README). Nunca usar `am start -S` ni `am force-stop` con la app: apagan el servicio de Home.
