# Design: Medidas propias

- `StockUnit` deja de ser enum: `data class(id, label, short, measure, size)`. Las de fábrica
  (`StockUnit.entries`) conservan sus ids. Dos medidas se convierten si comparten `measure`.
- Tabla `stock_units(id, name, baseUnit?, amount)`. `baseUnit` es siempre una de fábrica; sin ella la
  medida es su propio `measure`. Va dentro de `MIGRATION_6_7`: la versión 7 aún no se había instalado
  en ninguna tablet.
- Las existencias se guardan con 9 decimales y se muestran con 3: 1/12 de docena o 5 ml de una cubeta
  se perderían redondeando a 3. "Agotado" es quedar por debajo de 0.0005.
