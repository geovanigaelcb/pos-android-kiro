# Diseño

Sin cambios de base de datos.

## Un ingrediente para varios productos
- `SupplyDao.deleteUse` y `usesOf`; `InventoryRepository.setUsers(supplyId, changes)`: `changes` lleva solo lo que
  cambió (cantidad nueva, o null para quitarlo).
- `ProductStock.category` para filtrar. Pantalla: `ui/inventory/SupplyUsersDialog.kt`.

## Cantidad en el ticket
- `QuantityAs` (SOLD, GIVEN, BOTH) en `TicketDesign.quantityAs`; se guarda en `TicketStyleRepository`.
- `TicketLineItem.gives` y `Gives.ticketText`. En GIVEN el renglón guardado empieza con **un espacio** y
  luego el texto completo; así `EscPosPrinterLan.clientTicket` lo distingue de un renglón normal (empieza con
  dígito) y no le pone el símbolo de cantidad. En BOTH va como primera opción del producto.
- Un renglón GIVEN cuenta como 1 artículo en el total de la comanda.
- `OrderRepository` recibe `quantityAs` para rehacer el ticket de un pedido corregido.
