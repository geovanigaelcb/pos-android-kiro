# Design

- Tabla `promotions` (BD v8). `data/model/Promotion.kt`: `applyPromotions` y `priceOf`, puros.
- El descuento se guarda repartido por renglón (`order_items.discount`), así "Lo más vendido" y la ganancia usan lo que de verdad se cobró. `orders.totalAmount` ya es el neto.
- `SaleOptionsRepository` (`SharedPreferences("sale_options")`): aquí/llevar.
- Configuración: `Setting.PROMOTIONS` y `Setting.SERVICE`, con `Area.SALES`.
- Fuera de alcance: las promociones no van en la copia JSON del catálogo.
