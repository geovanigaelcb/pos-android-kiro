# Requisitos: imprimir con o sin ticket

Pedido: elegir en Configuración si se imprime ticket y qué pasa cuando la impresora no responde.

## Req 1. Al cobrar
- **1.1** Se elige: imprimir siempre (de fábrica, como hoy), preguntar en cada venta o no imprimir.
- **1.2** Si pregunta, al cobrar hay dos botones: con ticket y sin ticket.
- **1.3** Se elige qué sale: ticket del cliente, comanda o los dos.
- **1.4** Sin imprimir, el ticket queda guardado y se puede imprimir después desde Tickets.

## Req 2. Si la impresora no responde
- **2.1** Se elige: no cobrar hasta que imprima (de fábrica, como hoy), preguntar, o cobrar sin ticket.
- **2.2** Preguntar: ofrece reintentar o cobrar sin ticket.
- **2.3** Cobrar sin ticket: imprime solo si detecta la impresora, espera poco y avisa que no salió, con un
  botón para volver a intentar que no repite lo que ya se imprimió.

## Req 3. Por cobrar
- **3.1** "Avisar a cocina" empieza apagado si el negocio no imprime comandas.
