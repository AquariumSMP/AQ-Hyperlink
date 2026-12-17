# Crear una ruta

Una ruta se compone de **tramos**; cada tramo está en una dimensión y tiene **puntos** (mínimo 2 para cerrarlo). Tramos vecinos deben estar en dimensiones distintas (el portal une un tramo con el siguiente).

1. Panel → **+ Nueva** → escribe el nombre. Empieza un borrador con un tramo vacío en tu dimensión actual. Solo tienes un borrador a la vez y solo tú lo ves.
2. Camina y pulsa **Punto aquí** (o la tecla *Añadir punto aquí*) en cada punto de paso. Se rechaza un punto repetido o de otra dimensión.
3. Al llegar al portal: **Tramo** cierra el tramo actual y abre el siguiente. Pasa por el portal y sigue añadiendo puntos.
4. **Deshacer** quita el último punto (o el tramo vacío final).
5. **Terminar** publica la ruta. **Cancelar** descarta el borrador.

El borrador se guarda en cada cambio: si te desconectas, sigue ahí.

Equivalentes por comando: `/hyperlink nueva`, `punto`, `tramo`, `deshacer`, `terminar`, `cancelar` ([referencia](Comandos)).
