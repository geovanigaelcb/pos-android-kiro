# Design

## Base de datos v8 → v9 (`MIGRATION_8_9`)
- `products.sellsParts INTEGER NOT NULL DEFAULT 0`
- `payments.concept TEXT` — producto que se liquidó, null si fue abono general
- `order_items`: `quantity` pasa de INTEGER a REAL y se agrega `paid REAL NOT NULL DEFAULT 0`. SQLite no
  cambia el tipo de una columna, así que se copia a una tabla nueva **conservando el rowid** (los productos
  se muestran en ese orden) y se renombra.
- **Riesgo:** borrar la tabla vieja con `foreign_keys` encendido borraría opciones e inventario gastado. Room
  migra antes de encenderlo; la migración lo comprueba y se detiene si no es así.

## Cantidades
- `data/model/Quantity.kt`: `quantityLabel` (escribir) y `parseParts` (leer). Los tercios se guardan completos
  (0.3333…) para que 1/3 de $3000 sean $1000.
- Las promociones 2x1 solo cuentan piezas enteras; porcentaje y pesos menos van en proporción.
- `clampQuantity`: "−" nunca deja en cero; 1 1/2 baja a 1/2.
- Ticket: la columna CANT mide 5; si la cantidad es más larga le quita lugar al nombre.
- Al cambiar la cantidad de un pedido guardado, el total se calcula del precio y no del total anterior
  (3.33 × 3 no es 10).

## Liquidar
- `order_items.paid` es lo pagado de esa línea. `OrderRepository.payItem` anota el pago con `concept`.
- `OrderItemEntity.owed(orderOwed)` = lo menor entre lo que falta de la línea y del pedido.

## Agregar como en Vender
- `PosScreen` recibe `adding: AddingTo?`; con él cambia Cobrar por "Agregar al pedido".
- Usa otro `PosViewModel` (clave `add-to-order`) sin borrador ni impresoras: no toca el pedido que se está tomando.

## Icono
- `ProductsIcon` guardado en `SaleOptionsRepository.productsIcon`.
