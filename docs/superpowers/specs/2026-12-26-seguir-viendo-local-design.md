# "Seguir viendo": solo lo visto en esta TV

**Qué:** la fila no debe mostrar títulos vistos con la misma cuenta en otros dispositivos.
Vale empezar de cero al instalar: lo anterior no importa (decisión del usuario).

**Límite de Android:** TvProvider no dice en qué dispositivo se vio un título, solo cuándo.

## Regla

- Un título aparece si su última fecha cae mientras su app estaba abierta en esta TV (con 30 s de margen al salir).
- Una vez reconocido se recuerda, aunque después se continúe en otro dispositivo.
- Si se quita de la fila, solo vuelve si se ve de nuevo en esta TV.
- Con la pantalla apagada o el salvapantallas la app no cuenta como abierta.
- Sin el servicio del botón Home no se reconoce nada nuevo: se prefiere que falte un título a que salga uno ajeno.
- Ajuste "Solo lo visto en esta TV", encendido de fábrica. Los datos se quedan en la TV y no van en la copia.

## Enfoques

| Enfoque | Resultado |
|---|---|
| Anotar las apps abiertas con el servicio de Home | Elegido: sin permisos nuevos |
| Historial de uso de Android | Da también lo anterior, pero pide otro permiso por ADB |
| Quitar apps enteras | Ya existe; oculta también lo visto aquí |

**Riesgo:** una app que ponga como fecha la de sincronización colaría títulos ajenos. Hay que comprobarlo en la TV.
