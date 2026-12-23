# Design

- **BD v8** (`MIGRATION_7_8`): tabla `payments` (orderId, amount, method, timestamp); columnas `orders.discount/discountNote/service/cancelReason/cancelledAt`. La migración crea un pago por cada venta ya pagada, con su misma fecha, para que las sumas no cambien (4.1).
- `order_item_supplies` guarda lo que cada renglón descontó; cancelar o quitar regresa exactamente eso (3.2).
- `data/model/Payments.kt`: `settle(total, parts)` puro: qué se aplica, cambio y resta (1.1–1.3).
- `OrderRepository`: `addPayment`, `addItem`, `setQuantity`, `setDiscount`, `cancel`, todo en transacción; `recompute` ajusta total, estado y devolución, y reescribe el texto del ticket.
- `ui/debts/`: `DebtsScreen`, `DebtsViewModel`, `DebtDetailDialog`, `CancelSaleDialog`.
- Estadísticas suma `payments` y excluye `Cancelado`.
- `Area.CANCEL` (cerrada de fábrica) y `AccessViewModel.requestOnce`: abre solo esa acción, no el resto de la app.
