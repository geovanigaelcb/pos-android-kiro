# CLAUDE.md — Reglas del proyecto PuntoDeVenta

App Android (Kotlin + Compose) de punto de venta para un negocio de comida. El dueño escribe en
español informal y con prisa: responde en español sencillo y corto, sin tecnicismos.

## 1. Antes de tocar algo

1. Lee **`.kiro/AGENT.md`**: es el mapa del proyecto (paquetes, base de datos, reglas, specs).
2. Busca la spec de la parte que vas a cambiar en **`.kiro/specs/`** y lee su `requirements.md`,
   `design.md` y `tasks.md`.

## 2. Método de trabajo: specs (como Kiro)

Todo cambio que no sea un arreglo de una o dos líneas se hace con spec:

1. **Crea la carpeta** `.kiro/specs/NN_nombre_corto/` con el siguiente número libre
   (mira el índice en `.kiro/AGENT.md`). Dentro:
   - `requirements.md` — qué pidió el usuario, en requisitos numerados (`Req 1.1`, `Req 1.2`…).
     Para arreglos usa `bugfix.md` en su lugar.
   - `design.md` — cómo se hace: tablas, clases, pantallas, migraciones, riesgos.
   - `tasks.md` — lista de tareas con casillas `- [ ]`.
2. **Programa** siguiendo las tareas. Marca cada una `- [x]` al terminarla y deja en el código
   comentarios `// (Req 2.3)` donde se cumple un requisito importante.
3. **Actualiza `.kiro/AGENT.md`**: índice de specs, versión de la base de datos y lo que cambie
   del mapa. Si algo queda pendiente, que se vea en `tasks.md` sin marcar.
4. No modifiques, renumeres ni borres specs viejas salvo que el usuario lo pida.

## 3. Reglas que nunca se rompen

### Base de datos
- Cada cambio de tablas sube `version` en `AppDatabase` **con su `Migration`**. Nunca se borra la
  base para migrar: tiene miles de ventas reales.
- Las columnas nuevas llevan `@ColumnInfo(defaultValue = ...)` igual al `DEFAULT` del `ALTER TABLE`.
- Prueba la migración abriendo **una copia de la base real** (del respaldo) en la app de prueba
  `.demo`, nunca en la caja.

### Tablets
- **R92Y40XJDKN es la caja real**, con ventas de verdad. **R92Y40XJ4WY** es la de la cafetería y
  sus datos también son reales.
- Antes de instalar: respaldo completo en `Documentos\Respaldo-POS-<fecha>-<motivo>` (base de datos,
  ajustes y el APK anterior).
- Instala **encima** (`adb install -r`). Nunca desinstales, borres datos ni hagas ventas de prueba
  en esas tablets sin que el usuario diga que sí.
- Después de instalar compara la base de antes y después, y revisa que la app abra sin errores.
- Para probar pantallas usa la app aparte `com.example.puntodeventa.demo` y desinstálala al acabar.

### Git
- Nunca subas `ejemplos/`, `tablet-pos.png`, respaldos ni claves (la clave de Gemini del usuario no
  va en el código ni en GitHub). Usa `git add app/src .kiro CLAUDE.md` y lo que corresponda.
- Antes de cada commit: `.\gradlew.bat assembleDebug testDebugUnitTest` sin fallas.
- Sube a GitHub solo cuando el usuario lo diga.

## 4. Estilo de código

Sigue lo que ya está en `.kiro/AGENT.md` §4: MVVM con `UiState` + `StateFlow`, DI manual en
`MainActivity`, `MaterialTheme.colorScheme` (sin colores fijos), `TicketFormatter` puro, tests con
kotest + mockk.
