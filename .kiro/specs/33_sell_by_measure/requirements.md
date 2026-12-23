# Requisitos — Vender escribiendo los metros, kilos o la medida que sea

Pedido el 2026-12-23: "que haya una opción de escoger la cantidad; si puso kilos, que la escriba, si me salió 12.213".

## Req 1 — Escribir la medida al vender
- 1.1 En un producto que se vende por partes y dice cuánto se da (spec 31), se escribe directo la medida:
  `12.213` metros cúbicos. Es lo primero que sale.
- 1.2 Se puede escribir en otra medida que se convierta (toneladas o kilos), también en las del usuario.
- 1.3 El precio es exacto: se calcula con lo escrito, no con una fracción redondeada. 12.213 m³ de un viaje de 6 m³
  a $3000 son $6,106.50.
- 1.4 Los botones y +/− cuentan en esa medida. "Por partes" (1/2, 1/4…) sigue a un toque.
- 1.5 Al editar un producto del pedido se ve la medida que se puso.

## Req 2 — Que se lea exacto en todos lados
- 2.1 Si la cantidad en viajes no se puede decir exacta (2.0355), el ticket y la comanda dicen lo que se da
  (`12.213 metros cúbicos de Arena`) aunque esté elegida "Cantidad vendida".
- 2.2 En el pedido, en la tarjeta del producto y en Por cobrar se ve lo que se dio, nunca "2.036" viajes.
