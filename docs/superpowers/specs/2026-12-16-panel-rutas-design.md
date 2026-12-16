# Panel de rutas y mapa propio — diseño

## Intención
Manejar Hyperlink con botones además de con comandos, ver las rutas aunque no haya Xaero e integrarse mejor con Xaero. Los comandos siguen funcionando igual.

## Objetivos
- Todo lo que hoy se hace por comando se puede hacer desde el panel.
- Las rutas se ven en un mapa propio dentro del panel, haya o no Xaero.
- El panel se abre con una tecla, con `/hyperlink` (solo si el servidor tiene el mod) y desde un botón en el mapa de Xaero.

## No objetivos
- Mapa con terreno.
- Minimapa propio en el HUD.
- Clic sobre las líneas en el mapa de Xaero.
- Usar el mod en servidores que no lo tienen.
- Soportar otras versiones de Xaero o de Minecraft (1.19.4).

## Enfoques considerados
- **A. Los botones envían los comandos existentes.** Sin cambios en el servidor ni en el protocolo. Las respuestas salen en el chat y el cliente no conoce el borrador.
- **B. Mensajes propios.** La pantalla muestra errores y borrador. Más código y servidor y clientes deben actualizarse a la vez.

**Elegido por el usuario: ambos**, por fases. Fase 1 = A. Fase 2 = lo que aporta B.
Decisión mía para la fase 2: los botones siguen enviando comandos (una sola ruta de validación) y solo se añaden mensajes servidor → cliente. No se duplica cada operación como paquete de petición.

## Fase 1 — panel (protocolo v1, servidor sin cambios)
Se amplía `RouteListScreen`. Widgets de Minecraft, sin librerías nuevas. La pantalla no pausa el juego.

```
┌ Hyperlink ─────────────────────────────────────┐
│ [Buscar...]              [+ Nueva] [Importar]  │
│ ★ Base → Mina   3 tramos │ [Over][Nether][End] │
│   Aldea → End   5 tramos │  I──o──F    ▲ tú    │
│ [Activar] [Desactivar] [Editar] [Renombrar]    │
│ [Exportar] [Borrar]                            │
│ Creación: [Punto aquí] [Tramo] [Deshacer]      │
│           [Terminar] [Cancelar]      [Cerrar]  │
└────────────────────────────────────────────────┘
```

- Cada botón envía `/hyperlink ...` con `sendChatCommand`. Los nombres se entrecomillan con `RouteQuery.quote` donde el argumento no es `greedyString`.
- Borrar, borrar tramo y cancelar piden confirmación en pantalla y luego envían el comando (`... confirmar` donde existe).
- **Nueva, Renombrar, Importar:** pantalla pequeña con un campo de texto. Importar pide el nombre del archivo.
- **Editar:** subpantalla con los tramos y puntos de la ruta y los botones Mover aquí, Mover a x y z, Insertar aquí (antes del seleccionado, o al final), Borrar punto y Borrar tramo.
- "Punto aquí" y "Tramo" cierran el panel para seguir caminando.
- Activar y Desactivar siguen actuando sobre el catálogo local, como hoy, sin enviar comando.
- Sin mod en el servidor o con protocolo distinto: se desactivan los botones que modifican rutas, exportan o importan, y se muestra el aviso que ya existe.
- En la fase 1, Editar solo alcanza rutas terminadas; el borrador no está en el cliente.
- El cliente no conoce el borrador: los botones de creación están siempre activos y el servidor responde el error.

### Mapa propio
Esquemático: la ruta seleccionada (o la activa), una dimensión a la vez, norte arriba, escalado para caber. Líneas, puntos, inicio "I" y fin "F" (distinguibles sin color) y la flecha del jugador con su orientación si está en esa dimensión. La proyección es una clase pura con test.

### Teclas
- "Abrir panel": `H` por defecto.
- "Añadir punto aquí": sin asignar, para no abrir el panel en cada punto.

Ambas reasignables en Controles.

### Xaero
Botón "Hyperlink" en su pantalla de mapa, añadido con `ScreenEvents.AFTER_INIT` (sin mixin nuevo), reconociendo la pantalla por su nombre de clase `xaero.map.gui.GuiMap`. Si la clase de la pantalla no coincide, no aparece y no pasa nada más.

## Fase 2 — borrador y errores en el panel (protocolo v2)
- Servidor → autor: paquete `draft` con su borrador o vacío, tras el handshake y en cada cambio. Los borradores siguen sin llegar a otros jugadores (RN-003).
- Servidor → jugador con el mod: paquete `reply` con el texto de cada respuesta que da el servidor y si es error (los errores de sintaxis del comando y los mensajes que escribe el propio cliente quedan solo en el chat). El panel lo muestra; el chat sigue igual.
- El panel muestra el estado del borrador (nombre, tramo, puntos) y activa solo los botones aplicables.
- El borrador se dibuja en el mapa propio y en Xaero con otro color y línea discontinua.
- `Protocol.VERSION` pasa a 2: cliente y servidor deben actualizarse juntos.

## Restricciones
- Textos en `es_es.json`, como hoy.
- Navegable con teclado y narrador, como los widgets vanilla.
- Utilizable a 320×240 (escala de interfaz grande).
- Las dependencias de Xaero siguen siendo opcionales.

## Verificación
Tests unitarios para la construcción de comandos, la proyección y (fase 2) los paquetes; `./gradlew build`; prueba en el juego con y sin Xaero.

## A criterio de quien construya
Medidas exactas, colores, nombres de clases y reparto en archivos.
