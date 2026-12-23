# Requisitos — Un ingrediente para varios productos y cómo se imprime la cantidad

Pedido el 2026-12-23. Una tortería tiene varios sabores de torta y todos gastan un bolillo. En el
negocio de material la gente entiende mejor "1 metro" que "1/8" de viaje.

## Req 1 — Un ingrediente para varios productos
- 1.1 Desde un ingrediente se marcan todos los productos que lo gastan, sin entrar uno por uno.
- 1.2 Se escribe una vez cuánto gasta cada venta; cada producto puede llevar una cantidad distinta.
- 1.3 Se puede filtrar por categoría y marcar todos los que se ven.
- 1.4 Solo cambia ese ingrediente: lo demás de cada receta se queda igual, y lo que no se tocó no se reescribe.
- 1.5 Un producto que se cuenta por su cuenta ("Por producto") no se puede marcar, y se dice por qué.
- 1.6 Al crear un ingrediente se abre esa lista.

## Req 2 — Escoger cómo se imprime la cantidad
- 2.1 En cada ticket (cliente y comanda) se elige: cantidad vendida (`1/8 x Arena`), lo que se da
  (`1 metro cúbico de Arena`) o las dos.
- 2.2 Viene en cantidad vendida: nadie ve un cambio que no pidió.
- 2.3 Solo aplica a productos que dicen cuánto se da (spec 31) en algo que no sean piezas; los demás salen igual.
- 2.4 Menos de una tonelada, kilo, litro o docena se dice en la medida chica: 500 kilos, no 1/2 tonelada.
- 2.5 Los tickets guardados se siguen reimprimiendo como salieron. Los que se corrigen en Por cobrar usan lo elegido.
