# Diseño
- `data/model/PrintOptions.kt`: `WhenCharging`, `IfPrinterFails`, `PrintOptions`. Sin cambios de base de datos:
  se guarda en `SaleOptionsRepository.printing` (SharedPreferences `sale_options`).
- `EscPosPrinterLan.printOrder(client, kitchen, quick)`: qué tickets manda; `quick` = 2 intentos de 2 s.
- `PosViewModel.confirmPayment(withTicket)`; `printProblem` abre la pregunta (Req 2.2);
  `CompletedOrder.ticket` (PRINTED, NONE, FAILED) dice qué mostrar al terminar.
- `ui/settings/PrintOptionsDialog.kt`, abierta con `Setting.PRINTING` (permiso `Area.PRINTER`).
- Riesgo: con "cobrar sin ticket" la cocina puede no enterarse; por eso el aviso es rojo y se puede reintentar.
