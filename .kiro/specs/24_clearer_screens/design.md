# Design: Pantallas más claras

- `ui/common/ScreenHeader` es el encabezado de todas las pantallas; `FoldSection` es un bloque plegable.
- `NavDestination.Products` es la pantalla que antes se llamaba Configuración (`ConfigurationScreen`).
  `Settings` es `SettingsScreen`; desde ella se llega a `Printer` y `Appearance`, y "atrás" regresa ahí.
- La copia de seguridad se separa en `BackupDialogs`, con el mismo `ConfigurationViewModel`.
- El diseño de tickets se abre desde Configuración o desde Tickets.
