# Design: Símbolos y espacio en los tickets

## Modelo

`TicketDesign` (data/model/TicketStyle.kt) suma:

| Campo | Default | Uso |
|---|---|---|
| `spaceBeforeTotal` | `false` (comanda: `true`) | renglón en blanco antes del total de la comanda |
| `quantitySymbol` | `x` | `2 x Taco` |
| `optionSymbol` | `-` | `- Sin cebolla` |
| `noteSymbol` | `*` | `* con salsa aparte` |

`TicketStyle.symbol(text)` limpia: quita dígitos, recorta espacios y deja 3 caracteres.
`TicketStyleRepository` guarda `<ticket>_space_total`, `<ticket>_quantity_symbol`,
`<ticket>_option_symbol`, `<ticket>_note_symbol`.

## Comanda

Los símbolos entran al armar el texto (`TicketFormatter.formatInternalTicketSegmented`). El espacio
antes del total lo agrega `EscPosPrinterLan.kitchenTicket`.

## Ticket del cliente

El texto guardado de cada venta no cambia (48 columnas con `      - ` y `      * Nota: `). Los
símbolos se ponen al imprimir en `EscPosPrinterLan.clientTicket`:
- Letra Mediana/Grande: el renglón del platillo usa `quantitySymbol`, las opciones `optionSymbol`,
  la nota `noteSymbol`.
- Letra Chica: se cambian los prefijos de opción y nota y se vuelve a cortar el renglón si pasa
  de 48 columnas.

## Pantalla

`TicketStyleDialog`: los campos de símbolos aparecen en los dos tickets; el de cantidad del cliente
solo con letra Mediana/Grande. El interruptor de espacio solo en la comanda.
