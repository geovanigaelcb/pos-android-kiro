# Requirements: Inventario

## Introducción

El usuario quiere un apartado de inventario: lo que compra se suma, lo que vende se gasta. Es
opcional por producto y cada quien elige cómo llevarlo. La IA también debe entenderlo.

## Requisitos

### Req 1 — Elegir por producto
- **1.1** En el formulario de producto (Configuración) se elige: **No llevar** (como hasta hoy),
  **Por producto** o **Por receta**. Lo normal es "No llevar".
- **1.2** Por producto: unidad, cuántos hay y cuánto gasta cada venta (1 si no se cambia).
- **1.3** Por receta: uno o más insumos con la cantidad que usa cada venta. El insumo puede ya
  existir o crearse ahí mismo.
- **1.4** Unidades: piezas, kilos, gramos, litros, mililitros, paquetes, cajas y bolsas. La cantidad
  de una receta se puede escribir en gramos aunque el insumo esté en kilos (igual ml y litros).

### Req 2 — Vender
- **2.1** Al guardar la venta se descuenta, en la misma transacción: o se guarda todo o nada.
- **2.2** En la caja cada producto con inventario dice "Quedan N" o "Agotado" en rojo, contando lo
  que ya está en el pedido.
- **2.3** Agotado **no impide vender**; las existencias pueden quedar en negativo.

### Req 3 — Apartado Inventario
- **3.1** Pantalla propia en el menú de la izquierda con insumos y productos contados.
- **3.2** "Sumar compra" agrega lo que entró; "Corregir" pone la cantidad real.
- **3.3** Se pueden crear, renombrar y borrar insumos. Al borrar uno en uso se avisa en cuántos
  productos está.
- **3.4** Se puede ver solo lo agotado.

### Req 4 — IA
- **4.1** "Agregar con IA" puede poner o cambiar el inventario de un producto y conoce los insumos
  que ya existen, para no repetirlos.
- **4.2** No inventa cantidades: solo pone inventario si el usuario lo pide.
- **4.3** Se revisa y se corrige antes de guardar, igual que el precio.

### Req 5 — Datos
- **5.1** Actualizar la app conserva ventas, productos y ajustes.
- **5.2** Editar, apagar o cambiar un producto con la IA no altera sus existencias.
- **5.3** El respaldo del catálogo incluye el inventario. Recuperar un respaldo viejo, que no lo trae,
  no borra el que ya tienen los productos que siguen existiendo.

## Fuera de alcance
- Que los extras ("queso extra") gasten insumos, historial de movimientos y costos.
