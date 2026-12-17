# Editar y gestionar rutas

## Editar (panel → Editar)
Muestra los tramos y puntos de la ruta. Con un punto seleccionado:

- **Mover aquí**: lo lleva a tu posición (misma dimensión que el tramo).
- **Mover a x y z**: escribe las coordenadas.
- **Insertar aquí**: añade tu posición antes del punto seleccionado, o al final.
- **Borrar punto**: un tramo cerrado conserva al menos 2.
- **Borrar tramo**: los tramos vecinos no pueden quedar en la misma dimensión.

Cada edición sube en 1 la versión de la ruta.

## Renombrar y borrar
**Renombrar** pide el nombre nuevo. **Borrar** pide confirmación y no se puede deshacer.

## Exportar e importar
- **Exportar** escribe `<mundo>/hyperlink/export/<nombre>.json` en el servidor.
- **Importar** pide el nombre de un archivo de `<mundo>/hyperlink/import/` y crea una ruta nueva (siempre con id nuevo). Si el nombre ya existe se rechaza; usa otro. Máximo 8 MiB.
