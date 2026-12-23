# Requirements: Símbolos y espacio en los tickets

## Introducción

El usuario quiere que la comanda no se confunda y poder cambiar los símbolos que se imprimen
(x, -, *, /…) desde **Tickets → Modificar tickets**, tanto en la comanda como en el ticket del
cliente.

## Requisitos

### Req 1 — Comanda (cocina)
- **1.1** Un interruptor "Espacio antes del total" deja un renglón en blanco entre el último
  producto y "Total: N Artículos". Viene encendido.
- **1.2** Se puede cambiar el símbolo entre la cantidad y el producto (`2 x Taco`), el de cada
  opción (`- Sin cebolla`) y el de la nota (`* con salsa`).
- **1.3** Un símbolo tiene hasta 3 caracteres y nunca números. Cantidad vacía imprime `2 Taco`;
  opción o nota vacías vuelven a `-` y `*` para no confundirse con un producto.

### Req 2 — Ticket del cliente
- **2.1** El ticket del cliente tiene sus propios símbolos de opción y de nota.
- **2.2** El símbolo de cantidad del cliente solo se usa cuando los productos van en letra
  Mediana o Grande (en Chica el ticket va en columnas y no lleva símbolo); el campo solo se muestra
  entonces.
- **2.3** Los símbolos se aplican al imprimir, así que también cambian al reimprimir pedidos viejos.

### Req 3 — Pantalla
- **3.1** La vista previa cambia al momento.
- **3.2** "Poner lo mismo en el otro ticket" copia también los símbolos.
