# Instalación

1. Instala Fabric Loader 0.19.5 y Fabric API 0.92.13+1.20.1 para Minecraft 1.20.1 (Java 17).
2. Copia `hyperlink-<versión>.jar` en la carpeta `mods/` **del servidor y de cada jugador**. Las listas, los mapas y los avisos funcionan en el cliente: con el mod solo en el servidor, nadie ve nada.
3. **Xaero's es opcional.** Para ver las rutas en sus mapas usa exactamente **World Map 1.39.12** y **Minimap 25.2.10**. Con otra versión el mod avisa una vez en el log y no dibuja; todo lo demás funciona. Sin Xaero's tienes el mapa propio del panel.

Un servidor sin el mod no sirve: los comandos viven en el servidor.

## Copias de seguridad
Las rutas son archivos JSON en `<mundo>/hyperlink/routes/`, uno por ruta. Con el servidor parado, copia esa carpeta para guardarla y vuélvela a copiar para restaurarla.
