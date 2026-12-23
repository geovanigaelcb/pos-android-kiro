# Requirements — Vender por partes, liquidar un producto y agregar como en Vender

Contexto: el usuario ahora también vende material. Un viaje de cemento cuesta $3000 y a veces piden la mitad.

## Req 1 — Vender por partes
- **1.1** Cada producto tiene un interruptor "Se puede vender por partes". Viene apagado.
- **1.2** Encendido, al vender se elige 1/4, 1/3, 1/2, 3/4, o se escribe la cantidad: `0.5`, `1/2`, `1 1/2`, `2.75`.
  Escribir la cantidad es lo primero que se ve y acepta cualquiera (`0.10`, `1/8`); los botones son atajos.
- **1.3** El precio se calcula solo: medio viaje de $3000 son $1500. Los extras y promociones también van en proporción.
- **1.4** El inventario, la ganancia y Estadísticas cuentan la parte vendida, no uno completo.
- **1.5** La cantidad se lee igual en pantalla, ticket y comanda: `1/2`, `1 1/2`, `2.75`.
- **1.6** Se puede pedir a la IA y va en la copia de seguridad.
- **1.7** El máximo por producto sube de 99 a 999.

## Req 2 — Liquidar un producto en Por cobrar
- **2.1** Cada producto del pedido tiene su botón "Liquidar" con lo que falta de ese producto; también acepta una parte.
- **2.2** El pago dice de qué producto fue y el producto queda marcado como liquidado.
- **2.3** Nunca se cobra más de lo que falta del pedido completo (pudo haber abonos antes).
- **2.4** Si el producto cambia de cantidad o de descuento, lo pagado de más cuenta para el resto del pedido.

## Req 3 — Agregar a un pedido como en Vender
- **3.1** "Agregar algo más" abre la misma pantalla de Vender: menús, categorías, buscador, tarjetas y lista.
- **3.2** Se pueden juntar varios productos y se agregan todos de una vez, con un solo aviso a cocina.

## Req 4 — No todo es comida
- **4.1** El botón Productos tiene un icono neutro y se puede cambiar en Configuración.
- **4.2** Hay dibujos de material, herramienta, ropa y más para los productos.
