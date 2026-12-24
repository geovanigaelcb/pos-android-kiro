# AGENT.md — PuntoDeVenta

> **Mapa de contexto maestro.** Este archivo describe el estado **real** del proyecto (no el planificado).
> Última actualización: 2026-12-23 · Rama: `master` · Specs indexadas: 36 · Specs completas: 33/36
> **Reglas de trabajo:** ver [`CLAUDE.md`](../CLAUDE.md). Lo hecho sin spec propia está en §3, "Trabajo sin spec".
> Estado local: soporte **multiimpresora LAN + discovery** implementado; **dashboard de estadísticas enterprise** con gráfica de ventas interactiva, indicadores de comparación vs periodo anterior, desglose por método de pago y exportación CSV — entregado y pushed a `main` y `master`.

---

## 1. Resumen del Proyecto

**PuntoDeVenta** es una aplicación Android nativa de Punto de Venta (POS) para un negocio de comida
("LOS TACOS"), pensada principalmente para **tablet en horizontal** y con soporte de teléfono en vertical.

Flujo funcional completo hoy:

1. **Inicio** — el operador crea "menús" (tarjetas con emoji + nombre) y toca uno para entrar al POS.
2. **POS** — catálogo filtrable por menú / categoría / búsqueda, modal de producto con personalizaciones
   y notas, carrito editable con divisor de cuenta ("tijeras").
3. **Checkout** — nombre de cliente, estado de pago, **método de pago** (Efectivo/Tarjeta/Transferencia),
   teclado de denominaciones, asistente de cambio y modal de confirmación.
4. **Impresión** — genera ticket cliente + interno y los envía secuencialmente por **ESC/POS/TCP** a
   todas las impresoras LAN activas, respetando puerto, papel 58/80 mm y autocorte por destino; los
   reintentos omiten impresoras ya exitosas. De fábrica la orden solo se guarda cuando todas terminan; en
   Configuración → Imprimir al cobrar se puede cobrar sin ticket o seguir si la impresora falla (spec 28).
5. **Persistencia** — la orden se guarda en Room con el texto exacto de ambos tickets.
6. **Consulta** — pantallas de Estadísticas (**gráfica de tendencia de ventas** con granularidad
   adaptativa hora/día/mes, **indicadores % vs periodo anterior** en cada métrica, **desglose de
   ingresos por método de pago** con donut chart, top productos, órdenes recientes y **exportación
   CSV** vía SAF) e Historial de Tickets con reimpresión del ticket cliente a todas las impresoras
   activas.
7. **Productos** — CRUD de categorías/productos, alta con IA y notas rápidas.
8. **Inventario** — existencias por producto, ingredientes, recetas y medidas propias con conversión; aviso
   de "casi se acaba", extras que gastan y costos para la ganancia real.
   **Por cobrar** — pedidos con abono o sin pagar: anotar pagos, agregar, quitar, descontar y cancelar.
9. **Configuración** — impresoras (activación individual y discovery LAN), diseño de los tickets, tema y
   tamaño, copia de seguridad (**importar/exportar/modificar catálogo vía JSON**) y contraseña y permisos.

### Stack tecnológico (verificado en `app/build.gradle.kts` y `gradle/libs.versions.toml`)

| Área | Detalle |
|---|---|
| Lenguaje | Kotlin `2.2.10` (Java 11) |
| UI | Jetpack Compose (BOM `2026.02.01`) + Material 3 + `material-icons-extended` |
| Build | Gradle KTS + **version catalog** (`libs.*`), AGP `9.2.1`, KSP `2.2.10-2.0.2` |
| SDK | `minSdk 24` · `compileSdk 37` · `targetSdk 37` |
| Persistencia | Room `2.7.1` (KSP) + DataStore Preferences `1.1.4` (tema e impresoras) + SharedPreferences solo para migración legacy de impresoras. **AppDatabase v11** con migraciones 4→5 hasta 10→11. |
| Serialización | kotlinx-serialization-json `1.8.1` (catálogo y lista de impresoras) |
| Lifecycle | lifecycle `2.11.0` (viewmodel-compose, runtime-compose), activity-compose `1.13.0` |
| Arquitectura | MVVM + UDF, `StateFlow` / `collectAsStateWithLifecycle()` |
| DI | **Manual** en `MainActivity` (sin Hilt ni Koin) |
| Navegación | **Sin Navigation Compose**: `mutableStateOf<NavDestination>` + `when` |
| Tests (JVM) | JUnit4 `4.13.2`, kotest `5.9.1` (property), MockK `1.13.14`, Turbine `1.2.0`, coroutines-test — `useJUnitPlatform()` |
| Tests (device) | androidx-junit `1.3.0`, espresso `3.7.0`, `room-testing`, `compose-ui-test-junit4` |
| Red | Sockets TCP crudos; permisos `INTERNET`, `ACCESS_NETWORK_STATE` y `ACCESS_LOCAL_NETWORK` (runtime desde API 37). Sin Retrofit/OkHttp, Bluetooth ni USB. **Agregar con IA** (`data/ai`, `ui/ai`, `AiCatalogSaver`): REST a Gemini (`gemini-flash-latest`) con la clave del usuario; solo agrega productos, nunca reemplaza |

---

## 2. Arquitectura Real

### 2.1 Estructura de paquetes

```
app/src/main/java/com/example/puntodeventa/
├── MainActivity.kt              # Único Activity: DI manual + navegación por estado
├── data/
│   ├── local/                   # Room: AppDatabase, DatabaseSeeder, SeedCallback(muerto),
│   │                            #       SelectionType, 10 *Entity, 7 *Dao
│   ├── json/                    # DTOs @Serializable para import/export de catálogo JSON
│   ├── model/                   # Modelos de dominio/proyección: MenuItem, Category, Product,
│   │                            #       ProductSaleSummary, PrinterConfig (8 campos),
│   │                            #       PaymentMethod, PeriodSummary, PaymentMethodRevenue,
│   │                            #       OrderTotalPoint
│   ├── printer/                 # EscPosPrinterLan + LanPrinterDiscovery
│   └── repository/              # Menu, Category, Product, Order, CatalogJson,
│                                #       PrinterPreferences (lista JSON en DataStore dedicado),
│                                #       ThemePreferences (DataStore)
└── ui/
    ├── navigation/              # NavDestination.kt (sealed), AppNavRail.kt
    ├── theme/                   # AppTheme, ThemeColors, Theme, Color, Type,
    │                            #       ThemeSelectorScreen, ThemeCard, ThemeViewModel
    ├── home/                    # HomeScreen, HomeViewModel, MenuItemCard, AddMenuCard,
    │                            #       AddMenuDialog
    ├── pos/                     # PosScreen, PosViewModel, CatalogPanel, CartPanel, CartItem,
    │                            #       CheckoutPanel, CheckoutState, CashKeypad, BillsGrid,
    │                            #       ChangeAssistant, ConfirmationModal, CategoryTabBar,
    │                            #       MenuFilterBar, ProductGrid, ProductModal,
    │                            #       SearchTextField, PosHelpers, TicketFormatter
    ├── configuration/           # ConfigurationScreen, ConfigurationViewModel, ProductCard
    ├── newproduct/              # NewProductModal, NewProductViewModel, GroupCard,
    │                            #       EmojiPicker, SelectionTypeDropdown
    ├── stats/                   # StatsScreen, StatsViewModel, StatsUiState, StatsFormatters,
    │                            #       TimeFilter, DateRangePickerDialog, SalesTrendCalculator,
    │                            #       SalesTrendChart, PaymentMethodDonut, MetricDelta,
    │                            #       StatsCsvBuilder
    ├── tickets/                 # TicketsScreen(→TicketHistoryScreen), TicketHistoryViewModel,
    │                            #       TicketHistoryUiState, TicketCard, TicketHistoryTopBar
    ├── printer/                 # Pantalla/config multiimpresora: bottom sheet, formulario, switches,
    │                            #       discovery, ControlPanel, StatusPanel, ViewModel/UiState
    ├── inventory/               # InventoryScreen, InventoryViewModel, InventoryEditor (formulario e IA)
    ├── debts/                   # Por cobrar: DebtsScreen, DebtsViewModel, DebtDetailDialog (pagos, liquidar un producto, descuento, cancelar); agregar productos usa `PosScreen` con `AddingTo`
    ├── rentals/                 # Rentas: qué está rentado, quién lo tiene y qué va tarde
    ├── promotions/              # PromotionsDialog: promociones, aquí / para llevar y cambiar el precio
    ├── ai/                      # "Agregar con IA": AiAddDialog, AiAddViewModel
    ├── common/                  # Ventanas compartidas: AppDialog, ConfirmDialog, StepSection, OptionTile
    └── settings/                # SettingsScreen.kt (placeholder huérfano, sin ruta)
```

**No existen** los paquetes `domain/`, `di/`, `util/` ni `data/preferences/`. Tampoco hay clase
`Application` propia (el manifest no declara `android:name`).

### 2.2 Base de datos (Room)

`data/local/AppDatabase.kt` — `punto_de_venta_db`, **version = 11**, `exportSchema = false`,
singleton `@Volatile INSTANCE` + `synchronized` vía `getInstance(context)`.

Jerarquía de entidades (todas las FK con `onDelete = CASCADE` e `Index` en la columna FK):

```
menu_items (MenuItemEntity)
└── categories.associatedMenuId
    └── products.categoryId
        └── customization_groups.productId
            └── customization_options.groupId

supplies (SupplyEntity)                  # id, name, unit, stock, productId? (existencias propias de un producto)
└── product_supplies.supplyId + productId # amount: lo que gasta cada venta, en la unidad del insumo

stock_moves (StockMoveEntity)            # cambios a mano del inventario: supplyId, change, reason, timestamp
stock_units (StockUnitEntity)            # medidas del usuario: id, name, baseUnit?, amount
promotions (PromotionEntity)             # descuentos automáticos por producto, categoría o día

payments (PaymentEntity)                 # orderId, method, amount, timestamp: TODO el dinero cobrado sale de aquí
order_item_supplies                      # lo que gastó cada línea vendida, para regresarlo al cancelar

orders (OrderEntity)                     # id, timestamp, totalAmount, status:String,
└── order_items.orderId                  # customerName?, clientTicketText?, internalTicketText?,
    └── order_item_customizations.orderItemId # paymentMethod (NOT NULL DEFAULT 'EFECTIVO')
```

- **DAOs (7):** `SupplyDao` (inventario), `MenuItemDao`, `CategoryDao`, `ProductDao`, `CustomizationGroupDao`,
  `CustomizationOptionDao`, `OrderDao`. No hay DAO propio para `order_items` /
  `order_item_customizations`: sus inserts viven en `OrderDao`.
- **Migraciones:** `MIGRATION_4_5`, `MIGRATION_5_6`, `MIGRATION_6_7` (inventario: solo tablas nuevas) y
  `MIGRATION_7_8` (pagos, promociones, descuentos, costos; crea un pago por cada venta ya cobrada).
  `fallbackToDestructiveMigrationFrom` cubre únicamente las versiones 1, 2 y 3.
- **TypeConverters:** ninguno. `SelectionType` se serializa a mano (`value` / `fromValue`).
- **FK enforcement:** `Callback.onOpen { PRAGMA foreign_keys = ON }`.
- **Seeder:** `DatabaseSeeder.seedIfEmpty(db)` con IDs deterministas
  (`UUID.nameUUIDFromBytes`), invocado desde `getInstance` con `runBlocking(Dispatchers.IO)`.

### 2.3 Inyección de dependencias

Todo se construye a mano en `MainActivity.onCreate`: `AppDatabase.getInstance(this)` y luego los seis
repositorios. Los ViewModels se obtienen en Composables con
`viewModel(factory = XViewModel.Factory(...))`; **cada ViewModel declara su propia
`class Factory : ViewModelProvider.Factory`**. Ese es el patrón a replicar para cualquier ViewModel nuevo.

### 2.4 Navegación

`ui/navigation/NavDestination.kt` es una `sealed class` con 10 objetos:
`Home`, `Pos` ("Vender"), `Tickets`, `Debts` ("Por cobrar"), `Stats`, `Inventory`, `Products`, `Settings`, y dentro de Settings
`Printer` y `Appearance`. Cada uno dice su `area` (lo que se puede cerrar con contraseña) y su `parent`
(a dónde lleva "atrás"). Para cambiar de pantalla usa `goTo(...)` de `MainActivity`, que revisa el permiso.
`MainActivity` mantiene `var currentDestination by rememberSaveable { mutableStateOf(NavDestination.Home) }` y
un `when` que renderiza la pantalla. `AppNavRail` es el rail izquierdo persistente.
Los `route` existen pero **no se usan** (no hay `NavHost`, ni back stack, ni deep links).
Ojo: `NavDestination.Products` renderiza `ConfigurationScreen` (nombre antiguo); `Settings`, `SettingsScreen`.

**Permisos:** `Area` y `AccessRepository` (`SharedPreferences("access")`, contraseña con hash) + `AccessViewModel`.
Una parte nueva que deba poder cerrarse se agrega al enum `Area` y se abre con `access.request(area) { … }`.

### 2.5 Impresión

- `data/model/PrinterConfig.kt`: configuración por destino con 8 campos (`id`, `name`, `ipAddress`,
  `port`, `paperSize`, `autoCut`, `protocol`, `isActive`). Defaults: 9100, 80 mm, autocorte,
  `ESC/POS`, activa.
- `PrinterPreferencesRepository`: la fuente de verdad es una lista JSON en el Preferences DataStore
  dedicado `printer_preferences` (clave `printers_json`). En el primer acceso sin datos migra desde
  `SharedPreferences` legacy `printer_config`: prioriza `printers_json`; si falta o está corrupto,
  usa `ip_address` o `192.168.1.248` y crea la impresora estable `default-printer`. JSON corrupto en
  DataStore también recupera esa impresora inicial. Conserva las APIs síncronas y legacy de IP solo
  por compatibilidad; todas operan sobre la colección DataStore.
- UI multiimpresora: `ModalBottomSheet` de guardadas, selección para editar, switches de activación,
  eliminación individual y alta repetible de múltiples impresoras. El formulario cubre nombre, IPv4,
  puerto, papel 58/80, autocorte y protocolo; defaults
  de alta: `Nueva impresora`, IP vacía, 9100, 80 mm, autocorte, ESC/POS y activa.
- Discovery: `LanPrinterDiscovery` escanea la `/24` de una IPv4 privada activa, hosts 1..254 (excepto
  la IP local), en el puerto del borrador/default 9100, con 64 probes concurrentes y timeout 1.000 ms (segunda pasada de 2.000 ms si no hay resultados), priorizando Wi-Fi/Ethernet.
  Solo detecta puertos TCP abiertos: **no garantiza ESC/POS ni que el host sea una impresora**.
  `ACCESS_LOCAL_NETWORK` se solicita en runtime desde API 37; el manifest también declara
  `INTERNET` y `ACCESS_NETWORK_STATE`.
- Complete Order obtiene únicamente impresoras activas y, salvo que `PrintOptions` permita cobrar sin ticket, bloquea si no hay ninguna. Imprime
  secuencialmente a cada activa; `printOrder()` abre una conexión por impresora para sus dos tickets
  (cliente + interno), usando `port`, `paperSize` (80 = 48 columnas; 58 = 32), `autoCut` y `protocol`.
  Los IDs exitosos se conservan durante el checkout para que un reintento procese solo las fallidas.
  Room se ejecuta únicamente después del éxito de todas.
- Historial reimprime solo el ticket cliente a **todas** las impresoras activas, secuencialmente y con
  la configuración de cada destino.
- `EscPosPrinterLan` sigue siendo `object`: TCP crudo, connect/read timeout 5 s, timeout global 15 s,
  `Dispatchers.IO` y **Cp850**. Solo admite protocolo ESC/POS; usa `ESC @`, corte `GS V 0` condicional
  y doble altura para los items del ticket interno.
- `TicketFormatter` permanece puro: base de 48 columnas, IVA 16 %, efectivo/cambio,
  personalizaciones, notas y divisores. Folio = `(orderCount + 1).padStart(3, '0')`.
- Documento detallado: **`.kiro/steering/printer_architecture.md`**.

### 2.6 Theming

Motor de temas dinámico y persistido, **completamente integrado** en toda la UI:

- `ui/theme/AppTheme.kt` — `enum AppTheme` con **9 temas**: los 4 originales `DEFAULT_GREEN`,
  `DARK_NEON`, `OCEAN_BLUE`, `SUNSET_ORANGE` + 5 de la expansión `MIDNIGHT_SLATE`, `CHARCOAL_AMBER`,
  `ROSE_QUARTZ`, `EMERALD_TEAL`, `ROYAL_PLUM`. Incluye `displayName` (ES) y `previewColors`.
- `ui/theme/ThemeColors.kt` — `AppTheme.toColorScheme()` con `when` exhaustivo (9 ramas). Incluye todos
  los roles de Material3: primary, secondary, tertiary, surface, surfaceVariant, outline, error, y sus
  variantes on*/container. **6 esquemas claros + 3 oscuros**; todos los pares texto/fondo verificados
  con contraste WCAG 2.1 ≥ 4.5:1. Hex completos documentados en `.kiro/specs/18_theme_engine/design.md`.
- `ui/theme/Theme.kt` — `PuntoDeVentaTheme(appTheme, content)`.
- `ui/theme/ThemeSelectorScreen.kt` — cuadrícula **adaptable** (`GridCells.Adaptive(minSize = 160.dp)`,
  scrollable) que escala el número de columnas al ancho de pantalla a medida que crece el catálogo.
- Persistencia en **DataStore** (`themeDataStore`, clave `selected_theme`) vía `ThemePreferencesRepository`.
- **Todos los componentes** usan `MaterialTheme.colorScheme` — el cambio de tema se refleja en tiempo
  real sin reiniciar la app. `Color.kt` permanece como documentación/referencia histórica.

---

## 3. Índice de Specs (`.kiro/specs/`)

Cada carpeta contiene `requirements.md` (o `bugfix.md`), `design.md`, `tasks.md` y `.config.kiro`
(`{ specId, workflowType, specType }`). El estado se deriva de los checkboxes de `tasks.md`.

**⚠️ Regla dura: estas carpetas son de solo lectura para tareas de documentación. No fusionar,
renumerar, mover ni borrar specs.**

> Faltan los números `02` y `09`. Por contenido y dependencias, `local-data-persistence` ocupa el
> hueco 02 y `pos-main-screen` el hueco 09. `statistics-dashboard` y `printer-audit-and-ticket-format`
> son posteriores a la numeración. Es una inferencia, no está declarado en los archivos.

### Specs numeradas

| # | Spec | Tareas | Propósito |
|---|---|---|---|
| 01 | `01_main_menu` | **58/58 ✅** | Estructura base de la pantalla principal: fondo verde a pantalla completa, paleta única en `Color.kt`, NavRail persistente de 5 destinos y tarjeta "+" para crear menús. v1.2 añade borrado desde el modal de edición. |
| 03 | `03_products_database` | **38/38 ✅** | Fase 1 del catálogo relacional, **solo capa de datos**: entidades `Category`, `Product`, `CustomizationGroup`, `CustomizationOption` con FKs, sus DAOs, migración de `AppDatabase` a v2 y repositorios con `Flow`. Sin UI. |
| 04 | `04_configuration_screen_ui` | **20/20 ✅** | Fase 2: `ConfigurationScreen` con tabs de categoría, `ProductCard` con toggle `isActive` y menú contextual (Editar/Duplicar/Eliminar). Import/export JSON queda fuera de alcance. |
| 05 | `05_new_product_modal` | **32/32 ✅** | `ModalBottomSheet` "Nuevo Producto": emoji, nombre, descripción, precio, asignación menú/categoría y N grupos de personalización con N opciones. Persiste el árbol completo en **una sola transacción Room**. |
| 06 | `06_bugfixes_config` | **38/38 ✅** | Cuatro bugs de las fases 2–3 (usa `bugfix.md`, sin `requirements.md`): parpadeo del modal por recomposición excesiva, botón "Editar" inerte, duplicado con IDs compartidos y espaciado del top bar. Un commit por bug. |
| 07 | `07_category_improvements` | **17/17 ✅** | Dos mejoras a `ConfigurationScreen`: `ORDER BY name ASC` en `getProductsByCategory` para orden determinístico al togglear `isActive`, y borrado de categoría con `AlertDialog` de confirmación. |
| 08 | `08_printer_config_ui` | **42/42 ✅** | Solo UI y ruteo de la pantalla de impresora POS-8360: layout de dos columnas (Control Panel verde oscuro / Status Panel gris), campo de IP, botones Probar y Guardar. Sin lógica de red. |
| 10 | `10_checkout_and_print` | **33/33 ✅** | Flujo de cobro completo: `CheckoutPanel` que reemplaza al catálogo, nombre de cliente, estado de pago, teclado de denominaciones, cálculo de cambio, generación de ticket cliente + interno, impresión LAN y persistencia con `clientTicketText`/`internalTicketText`. Incluye `bugfix_checkout_crash.md`. |
| 11 | `11_database_seeding` | **19/19 ✅** | `DatabaseSeeder`: detecta `menu_items` vacío y siembra menú, categorías, productos y personalizaciones por defecto en una transacción atómica, en orden FK-safe, antes de exponer la DB. |
| 12 | `12_lan_printer_connection` | **16/16 ✅** | Conexión real ESC/POS por TCP: permiso `INTERNET`, IP por defecto `192.168.1.248`, connect timeout con `InetSocketAddress`, encoding CP850 y test de impresión cableado hasta la UI. |
| 13 | `13_ticket_printing_fixes` | **11/11 ✅** | Tres bugs de impresión (usa `bugfix.md`): folio UUID en vez de secuencial `001`, ticket interno nunca enviado a la impresora, y desalineación del formato respecto a las plantillas (prefijos `Fecha:`/`Estado:`, separadores, columna `IMPORTE`). |
| 14 | `14_cart_edit_and_ticket_options` | **23/23 ✅** | `TicketLineItem.customizations` para imprimir personalizaciones indentadas (`"      - {opción}"`) en ambos tickets, y edición in-place de ítems del carrito (`Edit_Mode`, botón "Actualizar"). |
| 15 | `15_ticket_history` | **17/17 ✅** | Pantalla "Historial de Tickets" que sustituye el placeholder de la ruta `tickets`: query por rango de timestamps, `TimeFilter` (Hoy/Ayer/Este mes/Todo), tarjetas con estilo de recibo monoespaciado y reimpresión. |
| 16 | `16_sprint_correcciones` | **37/37 ✅** | Sprint UX de tres frentes: `MenuFilterBar` + búsqueda en el POS, divisor de orden con tijeras (`isDivider`) e impresión de línea separadora con doble altura, y rediseño del checkout estilo "calculadora/asistente" en tema claro. |
| 17 | `17_ux_polish_sprint` | **27/27 ✅** | Pulido UX: navegación directa Home → POS aplicando el `menuId` tocado, lógica anti-spam del botón de tijeras, limpieza del `CheckoutPanel` y estado visual "glow" en los botones de completar orden. |
| 18 | `18_theme_engine` | **25/25 ✅** | Motor de temas dinámico: enum `AppTheme` (**ampliado a 9 temas**: 4 originales + 5 premium `MIDNIGHT_SLATE`/`CHARCOAL_AMBER`/`ROSE_QUARTZ`/`EMERALD_TEAL`/`ROYAL_PLUM`), persistencia en Preferences DataStore con fallback a `DEFAULT_GREEN`, `ThemeViewModel` reactivo, `ThemeSelectorScreen` en cuadrícula adaptable y migración completa de todos los componentes a `MaterialTheme.colorScheme`. 6 claros + 3 oscuros, contraste WCAG ≥ 4.5:1. Sin reinicio de app. |
| 19 | `19_json_management` | **10/10 ✅** | Gestión de catálogo vía JSON: exportar a archivo (SAF `CreateDocument`), importar desde archivo (SAF `OpenDocument` con validación y replace-all transaccional), y editor JSON in-app con `TextField` monospace. DTOs con `kotlinx.serialization`, `CatalogJsonRepository` para la lógica y diálogos de confirmación. |

| 20 | `20_ticket_signs` | **✅** | Símbolos de cantidad, opciones y notas en la comanda y en el ticket del cliente, y espacio antes del total en la comanda. |
| 21 | `21_inventory` | **10/11 🟡** | Inventario opcional por producto o por receta: descuenta al vender, avisa "Agotado" sin impedir la venta, pantalla propia, IA y respaldo JSON. |
| 22 | `22_custom_units` | **5/5 ✅** | Medidas propias con conversión (1 Cubeta = 19 Litros) para comprar, contar y poner recetas. |
| 23 | `23_admin_password` | **4/4 ✅** | El administrador elige qué partes piden contraseña (de fábrica `141592`). Vender siempre está libre. |
| 24 | `24_clearer_screens` | **6/6 ✅** | Menú nuevo, Productos separado de Configuración, encabezados iguales, formulario plegable e Inventario en pestañas. |
| 25 | `25_debts_and_payments` | **5/5 ✅** | Pago dividido y abonos (`payments`), pantalla Por cobrar con filtros, agregar/quitar productos y cancelar ventas. |
| 26 | `26_promotions_and_service` | **4/4 ✅** | Promociones automáticas, descuento manual y comer aquí / llevar / domicilio opcional. |
| 27 | `27_low_stock_extras_profit` | **4/4 ✅** | Aviso "casi se acaba", extras que gastan inventario, costos y ganancia real. |
| 28 | `28_print_options` | **4/4 ✅** | Con o sin ticket, qué tickets salen y qué hacer si la impresora no responde (`SaleOptionsRepository.printing`). |
| 29 | `29_more_units` | **3/3 ✅** | Metro cúbico, docena, galón, onza líquida, metro y tonelada vienen de fábrica (`StockUnit.entries`). |
| 30 | `30_fractions_and_line_payments` | **7/7 ✅** | Vender por partes (`products.sellsParts`, cantidades `Double`, `data/model/Quantity.kt`), liquidar un producto (`order_items.paid`, `payments.concept`), agregar a un pedido con la pantalla de Vender e icono de Productos (`ProductsIcon`). |
| 31 | `31_what_is_given_and_drawings` | **6/7** | Qué se da en cada venta (`products.givesAmount/givesUnit`, `Gives`), borrar el inventario de un producto, dibujos propios guardados como carácter privado (`Drawing`; **sus códigos no se cambian**) y lista de emojis con buscador (`EmojiGrid`). Donde salga un emoji se usa `EmojiText`, no `Text`. Falta: que la IA llene cuánto se da. |
| 32 | `32_shared_ingredient_and_ticket_quantity` | **3/3** | Marcar desde un ingrediente todos los productos que lo gastan (`SupplyUsersDialog`, `InventoryRepository.setUsers`) y elegir cómo sale la cantidad en cada ticket (`TicketDesign.quantityAs`). En el texto guardado, un renglón con lo que se da **empieza con un espacio**. |
| 33 | `33_sell_by_measure` | **3/3** | Al vender se escribe directo la medida (12.213 m³, 750 kg) en productos por partes que dicen cuánto se da; `Gives.quantityFor/amountIn`. La cantidad guardada sigue en productos y sin redondear; si no se dice exacta (`isSaidExactly`), los tickets dicen lo que se da. |
| 34 | `34_rent_price_adjust` | **6/7** | Renta (`products.rentPer`, `order_items.rentUntil/rentReturnedAt`, pantalla Rentas; `basePrice` de la línea ya es precio × tiempo), cambiar el precio al vender (`SaleOptionsRepository.changesPrice`), agregar/quitar/corregir inventario con motivo (`AdjustDialog`) y billetes en Anotar pago. Falta corregir los nombres mal escritos en la caja. |

### Trabajo sin spec (después de la 19)

Se hizo antes de retomar las specs. El detalle está en cada commit (`git show <commit>`).

| Commit | Fecha | Qué |
|---|---|---|
| `74dd659` | 2026-12-12 | feat: ask the AI to change drafts and existing products |
| `382fe1c` | 2026-12-12 | fix: find printers on more ranges, retry printing, empty initial catalog and AI deletions |
| `65e2e67` | 2026-12-12 | feat: redesign order taking and checkout |
| `c7a04f6` | 2026-12-12 | feat: move customer name field to the top of the payment screen |
| `1319836` | 2026-12-12 | feat: let the business write its own quick notes |
| `35059e4` | 2026-12-12 | feat: write quick notes per section or per product |
| `76c2296` | 2026-12-12 | feat: redesign the configuration screen |
| `595f688` | 2026-12-12 | feat: redesign the windows inside configuration |
| `aef0b7d` | 2026-12-12 | feat: show every bill received and delete order lines directly |
| `680d1c3` | 2026-12-13 | feat: type the amount received |
| `bed7f97` | 2026-12-13 | feat: redesign statistics and collect unpaid orders |
| `ea4d951` | 2026-12-13 | feat: redesign tickets, printer and appearance screens |
| `317d824` | 2026-12-13 | fix: harden checkout, cart, reports and 58 mm printing |
| `479d8b5` | 2026-12-13 | feat: larger kitchen ticket |
| `56d153e` | 2026-12-13 | fix: prevent catalog data loss and harden checkout recovery |
| `dcad4e5` | 2026-12-13 | feat: add fortune phrases to the client ticket |
| `e0fb1e4` | 2026-12-13 | feat: edit categories with emoji and add an app size setting |
| `712bacf` | 2026-12-13 | feat: adjustable size and texts for both tickets |
| `7267cef` | 2026-12-13 | feat: payment totals, full order list and editable checkout |
| `3672fd6` | 2026-12-13 | feat: set up the client and kitchen tickets separately |
| `a7b6f54` | 2026-12-19 | feat: kitchen ticket signs and spacing, scrollable stats with all best sellers |

### Specs con nombre (previas a la numeración)

| Spec | Tareas | Propósito |
|---|---|---|
| `local-data-persistence` | **24/24 ✅** | Introduce Room para que los menús sobrevivan al cierre de la app: `MenuItemEntity`, `MenuItemDao`, `AppDatabase` v1, `MenuRepository` y `HomeViewModel` recableado con `ViewModelFactory`. Es la base histórica de toda la capa de datos. |
| `pos-main-screen` | **38/38 ✅** | Pantalla POS de dos paneles (catálogo 70 % / carrito 30 %), tabs de categoría con pestaña TODO, `ProductModal` con cantidad, personalizaciones y notas, y esquema de órdenes (`OrderEntity`, `OrderItemEntity`, `OrderItemCustomizationEntity`) con `AppDatabase` v3 y cascadas. |
| `printer-audit-and-ticket-format` | **28/28 ✅** | Dos entregables: auditoría documentada del flujo de impresión (hoy mantenida en **`.kiro/steering/printer_architecture.md`**) y corrección del ticket de cliente para incluir efectivo/cambio y las `extraNotes` bajo cada producto. |
| `statistics-dashboard` | **29/29 ✅** | Dashboard "Estadísticas" sobre el historial de órdenes: `ProductSaleSummary` como proyección sin `@Entity`, queries agregadas por rango (`SUM`, `COUNT`, `COUNT DISTINCT customerName`, top 50 productos) y `Time_Filter` de cuatro opciones. |

### Lectura del estado

- **✅ (x/x)** — todas las tareas marcadas. La feature está implementada y verificada en el código.
- **🟡 (n/m)** — quedan tareas sin marcar. En la mayoría de casos la funcionalidad principal **sí está
  en el código** y lo pendiente son tareas de test, validación o pulido. Antes de retomar una spec 🟡,
  lee su `tasks.md` para ver exactamente qué quedó abierto: no asumas que la feature falta.

---

## 4. Reglas Generales y Patrones a Respetar

### 4.1 Proceso (spec-driven)

1. **Los specs son la fuente de verdad de requisitos.** Antes de tocar una feature, lee su
   `requirements.md` / `design.md` / `tasks.md`.
2. **No modifiques specs existentes** salvo petición explícita. Nada de fusionar, renumerar o borrar
   carpetas de `.kiro/specs/`.
3. Al implementar, marca la tarea en el `tasks.md` correspondiente y **referencia el requisito en un
   comentario** con el formato ya usado en el código: `// (Req 3.2)`.
4. Los sprints de corrección usan `bugfix.md` en lugar de `requirements.md` y se resuelven
   **un commit por bug**.

### 4.2 Capa de datos

- Lecturas de DAO **reactivas** con `Flow<List<...>>`; escrituras `suspend`.
  Variantes puntuales con sufijo `...Once()` (`suspend`, no `Flow`).
- `@Insert(onConflict = OnConflictStrategy.REPLACE)`.
- Operaciones multi-tabla siempre dentro de `database.withTransaction { }`.
- Toda query que alimente una lista debe llevar **`ORDER BY` explícito** con desempate estable
  (lección de la spec 07: sin él, Room reordena la UI en cada emisión).
- Los repositorios son **clases concretas sin interfaz**, wrappers finos del DAO que mapean
  Entity → modelo de `data/model`.
- IDs de dominio: `String` con `UUID.randomUUID().toString()`. En el seeder, IDs **deterministas**
  con `UUID.nameUUIDFromBytes`.
- Si añades una entidad o cambias el esquema: **sube `version` en `AppDatabase` y escribe su
  `Migration`**. La base tiene ventas reales: nunca se borra para migrar. Pruébala con una copia de la
  base real en la app `.demo`.
- Los productos se guardan con `@Upsert`: `REPLACE` borraría la fila y, en cascada, sus opciones e inventario.
- Las existencias no viven en `products`: esa fila se reescribe completa al editar y las pisaría.

### 4.3 Capa de presentación

- **MVVM + UDF.** Un `XUiState` inmutable (`data class` con valores por defecto) por pantalla,
  expuesto como `StateFlow` y consumido con `collectAsStateWithLifecycle()`.
- Composables **stateless**: reciben estado + lambdas `onXxx`. Los eventos son llamadas a métodos del
  ViewModel, no una jerarquía sellada de intents.
- Un Composable por archivo para componentes reutilizables (`ProductCard.kt`, `StatusInfoRow.kt`).
- Nomenclatura fija: `XEntity.kt`, `XDao.kt`, `XRepository.kt`, `XScreen.kt`, `XViewModel.kt`,
  `XUiState.kt`.
- Cada ViewModel expone su propia `class Factory(...) : ViewModelProvider.Factory`.
- Errores: se capturan con `try/catch` o `runCatching` y se publican en el `UiState`
  (`errorMessage`). No se propagan excepciones a la UI ni existe un `Result<T>` propio;
  para resultados de guardado se usa `sealed interface SaveResult { Success | Failure(message) }`.
- Comentarios de sección con el estilo `// ── Título ──────────`.

### 4.4 Impresión y tickets

- `TicketFormatter` debe permanecer **puro y testeable** (sin Android, sin I/O). Su formato base es
  de **48 columnas** para 80 mm; la adaptación a **32 columnas** para 58 mm pertenece al printer.
- La fuente de verdad es `PrinterPreferencesRepository.getPrinters()` (lista JSON). Los flujos de
  orden y reimpresión operan solo sobre `isActive`; nunca vuelvas a asumir una IP única.
- Complete Order imprime secuencialmente y abre **una conexión por impresora para los dos tickets**.
  Respeta `port`, `paperSize`, `autoCut` y `protocol`, registra IDs exitosos y en reintentos procesa
  solo destinos fallidos. Si no hay activas o alguna sigue fallando, **no se persiste la orden**.
- Historial reimprime el ticket cliente a todas las activas; no imprime el interno.
- Envío de bytes siempre por `EscPosPrinterLan`, con **Cp850**, connect/read timeout de 5 s y timeout
  global de 15 s. El discovery usa el puerto del borrador y solo prueba apertura TCP: no lo presentes
  como identificación segura de impresoras ESC/POS.
- Errores de Complete Order: hasta **3 intentos** (`printAttempts`); el carrito se conserva.
- Antes de tocar el flujo, lee `.kiro/steering/printer_architecture.md`. La validación física de la
  implementación multiimpresora/discovery continúa pendiente.

### 4.5 Colores y tema

- **Toda la UI** usa `MaterialTheme.colorScheme` para que los 9 temas se propaguen dinámicamente.
- No introduzcas literales `Color(0x...)` en Composables. Si necesitas un token de marca fijo,
  sácalo de `ThemeColors.kt` mediante un color role del ColorScheme.
- Al añadir un tema, el `when` de `AppTheme.toColorScheme()` es exhaustivo: el compilador te obligará
  a cubrirlo (así está diseñado a propósito, Req 1.3 de la spec 18).
- `Color.kt` permanece como referencia histórica pero **no se importa** desde archivos de producción.

### 4.6 Testing

- `app/src/test/` (JVM, ~40 archivos): lógica pura, formatters y ViewModels. Frameworks:
  **kotest-property** (mayoría), JUnit, MockK, Turbine, coroutines-test.
  El módulo usa `useJUnitPlatform()`, así que kotest (JUnit5) y JUnit4 conviven.
- `app/src/androidTest/` (~34 archivos): DAOs y Room (`room-testing`), y UI con `compose-ui-test`.
- Sufijos en uso: `...PropertyTest` (property-based), `...UnitTest`, `...Test`, y por bug
  `...BugConditionTest` / `...PreservationTest`.
- Los specs definen propiedades de corrección explícitas; cúbrelas con property tests, no solo
  con casos de ejemplo.

### 4.7 Build y comandos (Windows / PowerShell)

```powershell
.\gradlew.bat assembleDebug              # APK debug
.\gradlew.bat testDebugUnitTest          # tests JVM
.\gradlew.bat connectedDebugAndroidTest  # tests instrumentados (requiere dispositivo)
```

- Toda dependencia nueva se declara **en el version catalog** (`gradle/libs.versions.toml`) y se
  referencia como `libs.*`. No pongas coordenadas literales en `build.gradle.kts`.
- Room usa **KSP**, no kapt.

---

## 5. Deuda Técnica Conocida

Contexto para no "arreglar" cosas que son decisiones conscientes, y para saber dónde están las minas.

| # | Tema | Detalle |
|---|---|---|
| 1 | DI manual | Repos y DB se instancian por Activity. `PosScreen` recibe **DAOs de Room directamente** y `NewProductViewModel.Factory` recibe el `AppDatabase` completo: la UI está acoplada a la persistencia. |
| 2 | `runBlocking` en `getInstance` | El seeder se ejecuta con `runBlocking(Dispatchers.IO)` desde `MainActivity.onCreate`, es decir bloqueando el main thread. |
| 3 | Migraciones incompletas | Solo `Migration(4,5)` existe. `fallbackToDestructiveMigration(dropAllTables = true)` en v5 y `exportSchema = false`: cualquier bump **diferente a la ruta 4→5** borra los datos. |
| 4 | Dos DataStores/formato distinto | Impresora y tema usan **Preferences DataStore** dedicados, pero impresora conserva API síncrona y serializa una lista JSON, mientras tema expone `Flow` y guarda un enum simple. `SharedPreferences printer_config` queda solo como origen de migración legacy. |
| 5 | ~~Theming a medias~~ | **Resuelto.** Todos los componentes (`ui/pos`, `ui/printer`, `ui/newproduct`, `ui/home`, `AppNavRail`) ahora usan `MaterialTheme.colorScheme` y reaccionan dinámicamente al cambio de tema sin reinicio de app. `Color.kt` permanece como referencia histórica pero ya no se importa desde producción. |
| 6 | Navegación simple | Sin Navigation Compose ni back stack: el destino es `rememberSaveable` (se guarda su `route`) y "atrás" va a `parent`. |
| 7 | Código muerto | `data/local/SeedCallback.kt` y `ui/settings/SettingsScreen.kt` no se referencian desde ningún sitio. |
| 8 | Impresión no mockeable | `object EscPosPrinterLan` se llama estáticamente desde `PosViewModel` y `TicketHistoryViewModel`; no hay interfaz que permita sustituirlo en test JVM. `TicketFormatter` vive en `ui/pos` en lugar de una capa de datos/dominio. |
| 9 | Sin capa `domain` | La lógica de negocio (IVA 16 % hardcodeado, totales, mapeo carrito → orden) vive repartida entre `PosViewModel` y `TicketFormatter`. |
| 10 | `PosViewModel` monolítico | ~750 líneas y ~14 `MutableStateFlow` internos, con `@OptIn(ExperimentalCoroutinesApi, FlowPreview)`. |
| 11 | Tests inconsistentes | `PrinterConfigViewModelTest` está **duplicado** en `test/` y `androidTest/`; `androidTest/assets/printer_sources/` contiene **copias de fuentes de producción** que se desincronizarán; hay property tests instrumentados que en realidad son puros. |
| 12 | Build | `compileSdk`/`targetSdk` 37 (preview) con `minSdk 24`; release sin minify ni firma; `kotlinx-coroutines-core` no se declara (llega transitivamente). |
| 13 | `OrderEntity.status` | Es un `String` libre; los valores válidos (`Pagado`, `No pagó`, `Paga después`) solo están documentados en la enum `PaymentStatus`. `paymentMethod` sí es un enum (`EFECTIVO`/`TARJETA`/`TRANSFERENCIA`) con fallback a cash para tokens desconocidos. |

---

## 6. Business Rules / Contextual UI

| # | Regla | Detalle |
|---|---|---|
| 1 | Botón TOTAL con comportamiento dual | El botón TOTAL (en `CartPanel`) tiene doble función: en la vista de catálogo (checkout oculto), abre el panel de checkout (`showCheckout()`); dentro del panel de checkout, si las condiciones de pago se cumplen (`isCompletarOrdenEnabled == true`), funciona como atajo para completar la orden (`showConfirmationModal()`). |
| 2 | Nombre de cliente permite espacios | El campo "Nombre del cliente" en el `CheckoutPanel` acepta espacios internos (para apellidos). La validación de "no vacío" se hace con `.trim().isEmpty()` solo al evaluar `isCompletarOrdenEnabled`, no al almacenar el valor. |
| 3 | Filtrado de fechas con rangos rápidos y personalizados | El filtrado de fechas en toda la app (Estadísticas e Historial de Tickets) soporta tanto rangos rápidos predefinidos (Hoy, Ayer, Este mes, Todo) como rangos personalizados de timestamps mediante un DateRangePicker de Material 3. El usuario accede al rango personalizado tocando la pill "📅 Rango" en el selector de filtros. Al seleccionar un rango, el `endMillis` se ajusta al final del día (23:59:59.999) para incluir todas las órdenes del último día seleccionado. El `TimeFilter.CUSTOM` se maneja de forma especial: no pasa por `computeRange()` sino que usa los timestamps explícitos almacenados en el UiState. |
