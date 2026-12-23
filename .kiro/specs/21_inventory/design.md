# Design: Inventario

## Idea central

Todo lo que se cuenta es un **insumo** (`supplies`). Un producto "por producto" tiene un insumo
propio (`supplies.productId`); uno "por receta" usa insumos compartidos. Así vender, calcular lo que
queda y contar es la misma operación en los dos casos.

El modo no se guarda, se deduce: sin usos → NONE; con insumo propio → PRODUCT; si no → RECIPE.

## Base de datos (v6 → v7)

`MIGRATION_6_7` solo crea tablas; no toca las existentes (Req 5.1).

```
supplies(id PK, name, unit, stock REAL, productId? UNIQUE FK→products CASCADE)
product_supplies(productId FK→products CASCADE, supplyId FK→supplies CASCADE, amount REAL, PK(ambos))
```

- `amount` siempre está en la unidad del insumo.
- El stock no vive en `products` a propósito: esa fila se reescribe completa al editar, apagar o usar
  la IA, y pisaría las existencias (Req 5.2).

## Piezas

| Archivo | Qué hace |
|---|---|
| `data/model/Inventory.kt` | `StockUnit`, `StockMode`, `InventoryDraft`, conversión y validación (puro) |
| `data/local/SupplyEntity.kt`, `SupplyDao.kt` | Room |
| `data/repository/InventoryRepository.kt` | leer y guardar el inventario de un producto, compras, conteo |
| `ui/inventory/` | pantalla, ViewModel e `InventoryEditor` (el mismo en el formulario y en la IA) |

- **Venta:** `OrderRepository.persistOrder` llama a `SupplyDao.spend` dentro de su transacción (Req 2.1).
- **Caja:** `SupplyDao.leftFlow()` da por producto `MIN(stock / amount)`; `PosViewModel.stockLeft`.
- **Existencias al editar:** si el número no se tocó en el formulario, se respeta el actual de la
  base (pudo haber ventas mientras estaba abierto); si se cambió, se guarda ese.
- **Unidad de un insumo compartido:** no se cambia después de crearlo; las recetas dependen de ella.
- **IA:** `AiProduct.inventory`; `null` = no cambia.
- **Respaldo JSON:** `ProductDto.inventory`; `null` = archivo viejo, se conserva lo que había (Req 5.3).
  Las existencias actuales mandan sobre las del archivo.
