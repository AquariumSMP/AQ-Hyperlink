# Seguir una ruta

Con una ruta activa:

## Avisos en pantalla
- **Fin de tramo**: «Fin del tramo 1. Entra al portal: el siguiente tramo empieza en el Nether (15, 70, 30).» Sale al entrar en el radio de llegada del último punto del tramo.
- **Destino**: «¡Has llegado a tu destino!» al final del último tramo.

Ajustes en `config/hyperlink.json` (de tu cliente):

| Clave | Por defecto | Rango |
|---|---|---|
| `arrivalRadius` | 5.0 bloques | 1 a 64 |
| `noticeSeconds` | 10 | 1 a 60 |

## Mapas
- **Mapa del panel**: siempre disponible, con o sin Xaero's.
- **Xaero's World Map y Minimap** (versiones exactas en [Instalación](Instalacion)): la ruta activa se dibuja como línea con inicio verde y final rojo en cada tramo, siguiendo zoom y desplazamiento. En el World Map hay además un botón **Hyperlink** que abre el panel.
