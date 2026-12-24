# Diseño

Base v11 (`MIGRATION_10_11`): `products.rentPer`, `order_items.rentUntil` y `rentReturnedAt`, tabla `stock_moves`.

- `Rent.kt`: `RentPer` y las fechas. La línea guarda `basePrice` = precio × tiempo, así todo lo demás no cambia.
- `CartItem.rentPer/rentTimes/ownPrice`; `notesAt(now)` agrega «Renta 3 días, regresa…» a la nota de tickets y pedido.
- `OrderRepository.returnRental` regresa solo el inventario propio del producto y borra lo tomado, para no sumarlo dos veces.
- Lo rentado no se gasta: su costo es 0 en la ganancia.
- `InventoryRepository.add/setStock` anotan un `StockMoveEntity` con su motivo.
- `SaleOptionsRepository.changesPrice`; el permiso es `Area.CANCEL`, igual que un descuento.
- `PayDialog` usa `Bill`, `Coin` y `ReceivedPieces` de `CheckoutPanel`.
