# Design

- BD v8: `supplies.minStock`, `supplies.cost` (por unidad), `products.cost`, `customization_options.supplyId/supplyAmount`, `order_items.cost` (por pieza, con extras; NULL = no se sabe).
- `OrderRepository.persistOrder` calcula costo y consumo dentro de la transacción de la venta.
- `OrderDao.getProfitFlow` → `ProfitSummary`.
- JSON: campos opcionales nuevos; una copia vieja se sigue pudiendo recuperar.
