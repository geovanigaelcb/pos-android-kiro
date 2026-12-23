# Diseño

## Base de datos v10
`products.givesAmount REAL` y `products.givesUnit TEXT`, los dos nulos si no se dijo. `MIGRATION_9_10` son dos `ALTER TABLE`.

## Qué se da
- `data/model/Gives.kt`: `Gives(amount, unit)` y `text(quantity)`.
- `InventoryRepository.gives()`: lo dicho en el producto, o lo que gasta cada venta de su propia cuenta.
- `PosViewModel.gives` → `ProductGrid`, `ProductModal`, `CartLine`.
- Copia JSON: `givesAmount` 0 = no tiene; nulo = copia vieja, se conserva lo que había.

## Borrar
`InventoryRepository.save(id, InventoryDraft())` ya quita la cuenta o la receta; solo faltaba el botón.

## Dibujos
- Cada dibujo es un carácter de uso privado (U+E100…) guardado en el mismo campo `emoji`. **No cambiar los códigos**: están guardados.
- `ui/common/Drawings.kt` los pinta con Canvas en una cuadrícula de 24; `EmojiText` reemplaza a `Text` donde sale un emoji.
- `ui/common/EmojiCatalog.kt`: grupos con palabras para buscar. `EmojiGrid` es el selector de los tres lugares.
- A la IA se le mandan como `:cemento:` y se convierten de regreso.

## Riesgos
Una versión anterior de la app mostraría un cuadrito en lugar del dibujo; nada más.
