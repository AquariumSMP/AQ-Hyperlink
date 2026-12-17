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

## Minimapa en pantalla
La ruta activa se dibuja en una esquina de la pantalla, con o sin Xaero's: un cuadrado que te sigue, norte arriba, con los tramos de la dimensión en la que estás (si la ruta no tiene tramos ahí, no se dibuja). Se configura en el panel → **Minimapa**; cada botón cambia un ajuste y se guarda al momento:

- **Minimapa**: sí / no. También con la tecla *Mostrar/ocultar minimapa de la ruta* (sin asignar por defecto).
- **Esquina**: arriba izquierda, arriba derecha, abajo izquierda, abajo derecha.
- **Tamaño**: 64, 96, 128 o 160.
- **Zoom**: toda la ruta, o un radio de 32, 64, 128 o 256 bloques alrededor de ti.
- **Fondo**: opacidad 25, 50, 75 o 100 %.

También se edita a mano en `config/hyperlink-minimap.json`. Se oculta mientras el panel está abierto. Si coincide con el minimapa de Xaero's, cambia de esquina.

## Mapas
- **Mapa del panel**: siempre disponible, con o sin Xaero's.
- **Xaero's World Map y Minimap** (versiones exactas en [Instalación](Instalacion)): la ruta activa se dibuja como línea con inicio verde y final rojo en cada tramo, siguiendo zoom y desplazamiento. En el World Map hay además un botón **Hyperlink** que abre el panel.
