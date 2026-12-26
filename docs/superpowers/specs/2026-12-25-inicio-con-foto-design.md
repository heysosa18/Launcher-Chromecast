# Inicio con foto de fondo: diseño

Estado: aprobado el 2026-12-25 (pósters de 110 dp, apps de 72 dp).

## Intención

Un inicio limpio con una foto de fondo, iconos de apps más pequeños y una fila
para retomar lo último visto en cualquier app. Referencia: un launcher de Android TV con foto a pantalla completa.

```
⚙                                 Martes 21  19:25

  Seguir viendo
  [póster ▂▂]  [póster ▂]  [póster]
╭────────────────────────────────────────────────╮
│ [app]  [app]  [app]  [app]  [app]  [app]       │
╰────────────────────────────────────────────────╯
  [póster]  [póster]  [póster]      ← asoma: lo último de todas las apps
```

## Qué cambia

1. **Foto de fondo.** Nuevo valor "Foto" en el ajuste Fondo, junto a "Color de la app" y "Negro".
   - La app lee `fondo.webp` de su carpeta externa (la misma de la copia de seguridad).
   - Script nuevo `scripts\wallpaper.ps1 <imagen>` para copiarla a la TV.
   - Si no hay foto o está dañada, se usa el color de la app.
   - Con "Foto", el fondo no cambia al moverse por el dock.
2. **Legibilidad.** La foto se oscurece arriba y abajo una sola vez, al cargarla. Con "Foto", el dock
   lleva un relleno oscuro translúcido.
3. **Barra superior.** Engranaje a la izquierda; fecha y hora pequeñas a la derecha.
   - Fecha visible y nombre de la app oculto de fábrica; los dos ajustes siguen existiendo.
   - Sin icono de wifi (quitado tras probarlo). "Sin conexión" sale solo cuando falta la red.
4. **Tira de contenido.** Sigue encima del dock y por app enfocada, solo con
   recomendaciones: "Seguir viendo" va en la fila de abajo.
   - Pósters más bajos: 110 dp de fábrica (hoy 170), como opción nueva junto a 140, 170 y 200.
   - Si la app no publica nada, no se muestra nada: se elimina "Esta app no publica contenido".
   - Los avisos de permiso y de error de lectura se conservan.
5. **Apps más pequeñas.** 128x72 dp de fábrica (hoy 160x90), la proporción de la referencia.
6. **"Seguir viendo" de todas las apps.** Fila debajo del dock, de lo más reciente a lo más antiguo
   (máximo 20, solo apps visibles). Solo asoma; ▼ la sube y ▲ o Atrás vuelven. Se puede apagar.
   - Mantener OK sobre un póster: quitar ese título (vuelve si se ve de nuevo) o toda su app.
   - Ajustes → "Apps en Seguir viendo": lista de apps con interruptor.
   - Solo la app dueña puede borrar su título de TvProvider: HeynerTV lo oculta.
7. **Todas las apps.** Última tarjeta del dock, portada con nueve puntos de color y el título "Apps": parrilla con las instaladas; mantener OK, su información.
   Las portadas en miniatura se probaron y se descartaron.
8. **Menús de mantener OK.** Salen junto al elemento pulsado, que queda iluminado, con un icono por opción.
9. **Suspender.** En el menú del engranaje, si el servicio de Home está activo.

Los accesos a pantallas de Ajustes (Wi-Fi, Bluetooth…) se probaron en la TV y se descartaron: aportaban
poco y el engranaje ya lleva a ellas.

Los valores de fábrica nuevos no pisan lo que ya esté guardado en la TV.

## Límites

- **La foto nunca entra en el repo ni en el APK:** el repositorio es público. Vive en `backups/`
  (ignorada por git) y en la TV.
- Sin desenfoque ni degradados en vivo a pantalla completa: costaban unos 45 ms de GPU por fotograma.
- Una sola foto en memoria, a 1920x1080 como máximo (unos 8 MB).
- No cambian: dock de una fila, mover y ocultar apps, menús, botón Home, paquete `dev.heyner.tvhome`.

## Enfoques considerados

| Decisión | Elegido | Alternativa y motivo |
|---|---|---|
| Origen de la foto | Archivo en la TV | Dentro del APK: obligaría a meterla en el repo público |
| Posición de los pósters | Recomendaciones encima del dock; "Seguir viendo" de todas, debajo | "Seguir viendo" también arriba: repetido |

## Cómo se comprueba

- Tests JVM: ajustes nuevos y antiguos, fila combinada, parrilla, destino del foco entre las filas.
- `./gradlew test assembleRelease`.
- En el Chromecast: fila de abajo, parrilla, Suspender, legibilidad y fluidez.
