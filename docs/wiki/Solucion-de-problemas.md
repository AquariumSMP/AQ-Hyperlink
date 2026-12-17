# Solución de problemas

| Síntoma | Causa y solución |
|---|---|
| No veo rutas ni panel | El mod debe estar en el servidor **y** en tu cliente. |
| Botones de edición desactivados | El servidor no tiene el mod o tiene otra versión. Actualiza ambos al mismo jar. |
| Xaero's no dibuja la ruta | Versiones exactas: World Map 1.39.12 y Minimap 25.2.10. Mira el log: `Hyperlink: Xaero's World Map hook active`. Sin Xaero's usa el mapa del panel. |
| El servidor rechaza un punto | Un punto repetido o de otra dimensión se rechaza; cierra el tramo con **Tramo** antes de cambiar de dimensión. El motivo sale en el panel y en el chat. |
| La ruta activa desaparece al reconectar | Es normal: la activación no se guarda entre sesiones. |
| La tecla H no abre nada | Revisa conflictos en *Opciones → Controles → Hyperlink*. |

Cada comando ejecutado con éxito queda en el log del servidor como `Hyperlink: <jugador> ran "<comando>"`.
