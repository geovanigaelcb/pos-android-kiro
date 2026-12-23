# Design: Contraseña del administrador

- `Area` (enum) son las partes que se pueden cerrar.
- `AccessRepository` guarda en `SharedPreferences("access")` las partes cerradas y la contraseña como
  SHA-256 con sal; nunca el texto. Sin nada guardado vale la de fábrica.
- `AccessViewModel` guarda en memoria si está abierto: sobrevive a girar la tablet o cambiar el tamaño
  de la app, pero no a cerrarla. `request(area) { … }` hace la acción o abre la ventana de contraseña.
- Protege del uso diario de los empleados, no de alguien que conecte la tablet a una computadora.
