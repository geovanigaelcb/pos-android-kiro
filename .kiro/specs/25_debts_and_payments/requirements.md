# Requirements: Por cobrar, abonos, pago dividido y cancelar ventas

## 1. Cobrar en partes
- **1.1** Al cobrar se puede repartir el pago entre efectivo, tarjeta y transferencia.
- **1.2** Si lo recibido no alcanza, lo que falta queda en "Por cobrar"; en ese caso el nombre del cliente es obligatorio.
- **1.3** Solo el efectivo puede dar cambio.
- **1.4** El ticket dice cuánto pagó con cada cosa y cuánto resta.

## 2. Pantalla "Por cobrar"
- **2.1** Muestra quién debe, el total del pedido, cuánto ha pagado y cuánto le falta.
- **2.2** Se busca por nombre o número, se filtra por fecha y por con/sin abono, y se ordena. El total de arriba es el de lo que se ve.
- **2.3** Se anotan abonos con su forma de pago; queda la lista con fecha. Al completar, el pedido pasa a pagado.
- **2.4** Se agregan productos (con aviso a cocina), se cambia la cantidad o se quitan.
- **2.5** Se puede hacer un descuento.
- **2.6** Si al quitar algo ya había pagado de más, se anota la devolución y la app dice cuánto regresar.

## 3. Cancelar una venta
- **3.1** Desde Tickets o Por cobrar, con motivo. La venta no se borra: queda como "Cancelado".
- **3.2** No cuenta en Estadísticas y lo vendido regresa al inventario tal como se descontó.
- **3.3** De fábrica pide contraseña (junto con los descuentos a mano); el administrador lo puede quitar.

## 4. Lo que ya existía
- **4.1** Las ventas anteriores no cambian y sus totales por periodo siguen iguales.
- **4.2** Lo cobrado cuenta el día en que entró el dinero.
