# Diseño

Sin cambios de base de datos: la cantidad vendida sigue siendo cuántos productos son (`Double` completo, 12.213 / 6).

- `Gives.quantityFor(amount, typedIn)` pasa lo escrito a cantidad y `Gives.amountIn(quantity, unit)` regresa.
- `Quantity.kt`: `parseMeasure` (como `parseParts`, hasta 9,999,999) e `isSaidExactly`.
- `ProductModal`: `byMeasure` y `typedIn`; la cantidad (`quantity`) sigue siendo la única que se guarda.
- `PosViewModel.units` da las medidas, incluidas las del usuario.
- `TicketFormatter.givenLine`: en SOLD usa lo que se da solo si la cantidad no se dice exacta.
