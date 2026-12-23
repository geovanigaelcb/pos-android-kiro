# Design
- `StockUnit.entries` crece; no cambia la base de datos porque solo guarda el id de la medida.
- `StockUnit.with(own)` junta las de fábrica con las del usuario y quita la de fábrica si se llama igual.
- `StockUnit.bought`: en qué se cuenta un ingrediente nuevo de la IA (kilo, litro, pieza). Antes era "la
  más grande", que ahora habría sido el metro cúbico.
- `StockUnit.small` del metro cúbico es el litro, no el mililitro.
- La onza es la líquida (bebidas). La de peso se puede crear como medida propia.
