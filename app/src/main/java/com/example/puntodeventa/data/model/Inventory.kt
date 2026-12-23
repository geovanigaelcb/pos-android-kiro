package com.example.puntodeventa.data.model

import java.math.BigDecimal
import java.math.RoundingMode

/** How something is counted. Units with the same [measure] convert into each other. (Req 1.4) */
enum class StockUnit(val label: String, val short: String, private val measure: String, private val size: Double) {
    PIECE("Piezas", "pza", "piece", 1.0),
    KILO("Kilos", "kg", "weight", 1000.0),
    GRAM("Gramos", "g", "weight", 1.0),
    LITER("Litros", "L", "volume", 1000.0),
    MILLILITER("Mililitros", "ml", "volume", 1.0),
    PACK("Paquetes", "paq", "pack", 1.0),
    BOX("Cajas", "caja", "box", 1.0),
    BAG("Bolsas", "bolsa", "bag", 1.0);

    /** The units an amount of this one can be typed in. */
    val compatible: List<StockUnit> get() = entries.filter { it.measure == measure }

    /** [amount] of this unit expressed in [other], or null when they do not measure the same. */
    fun convert(amount: Double, other: StockUnit): Double? =
        if (measure == other.measure) amount * size / other.size else null

    companion object {
        fun of(name: String): StockUnit = entries.firstOrNull { it.name == name } ?: PIECE

        /** Reads a unit written by a person or by the AI: "kg", "Kilo", "piezas"… */
        fun parse(text: String?): StockUnit? {
            val key = text.orEmpty().trim().lowercase().trimEnd('.')
            if (key.isEmpty()) return null
            return entries.firstOrNull { unit ->
                key == unit.name.lowercase() || key == unit.short.lowercase() ||
                    key.removeSuffix("s") == unit.label.lowercase().removeSuffix("s") || key in ALIASES.getValue(unit)
            }
        }

        private val ALIASES = mapOf(
            PIECE to setOf("pz", "pzas", "pzs", "unidad", "unidades"),
            KILO to setOf("kgs", "kilogramo", "kilogramos"),
            GRAM to setOf("gr", "grs", "gs"),
            LITER to setOf("lt", "lts"),
            MILLILITER to setOf("mls"),
            PACK to setOf("paqs"),
            BOX to emptySet(),
            BAG to emptySet()
        )
    }
}

/** What a product does with the inventory. (Req 1.1) */
enum class StockMode(val label: String) {
    NONE("No llevar"),
    PRODUCT("Por producto"),
    RECIPE("Por receta")
}

/** A supply that can be chosen for a recipe. */
data class SupplyOption(val id: String, val name: String, val unit: StockUnit)

/** One supply of a recipe while it is being typed. [unit] is how it is counted, [amountUnit] how it was typed. */
data class SupplyUse(
    val name: String,
    val unit: StockUnit,
    val amountText: String = "",
    val amountUnit: StockUnit = unit,
    /** Null for a supply that does not exist yet. */
    val supplyId: String? = null
) {
    /** What each sale spends, in [unit]. */
    val amount: Double? get() = parseQuantity(amountText)?.takeIf { it > 0 }?.let { amountUnit.convert(it, unit) }
}

/** The inventory of one product while it is being edited, in the product form and in the AI review. */
data class InventoryDraft(
    val mode: StockMode = StockMode.NONE,
    val unit: StockUnit = StockUnit.PIECE,
    val stockText: String = "",
    val perSaleText: String = "1",
    val uses: List<SupplyUse> = emptyList(),
    /** What [stockText] said when it was opened: if it is still the same, the count is not touched. (Req 5.2) */
    val loadedStockText: String? = null
) {
    val stockEdited: Boolean get() = stockText.trim() != loadedStockText

    /** What is missing before it can be saved, or null when it is fine. */
    val error: String?
        get() = when (mode) {
            StockMode.NONE -> null
            StockMode.PRODUCT -> when {
                parseQuantity(stockText) == null -> "Escribe cuántos hay (0 si no hay)"
                (parseQuantity(perSaleText) ?: 0.0) <= 0 -> "Escribe cuánto gasta cada venta"
                else -> null
            }
            StockMode.RECIPE -> when {
                uses.isEmpty() -> "Agrega al menos un insumo"
                uses.any { it.name.isBlank() } -> "Falta el nombre de un insumo"
                uses.any { it.amount == null } ->
                    "Escribe cuánto se usa de ${uses.first { it.amount == null }.name}"
                uses.map { it.name.trim().lowercase() }.toSet().size < uses.size -> "Hay un insumo repetido"
                else -> null
            }
        }

    /** One line for people: "Por receta: 100 g de Carne, 2 pza de Tortilla". */
    val summary: String
        get() = when (mode) {
            StockMode.NONE -> "No llevar"
            StockMode.PRODUCT -> "hay ${stockText.ifBlank { "?" }} ${unit.short}, gasta ${perSaleText.ifBlank { "?" }} por venta"
            StockMode.RECIPE -> uses.joinToString { "${it.amountText.ifBlank { "?" }} ${it.amountUnit.short} de ${it.name}" }
        }
}

private const val MAX_QUANTITY = 9_999_999.0

fun parseQuantity(text: String): Double? =
    text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it in -MAX_QUANTITY..MAX_QUANTITY }

/** Up to three decimals and no useless zeros: 5, 0.25. */
fun quantityText(value: Double): String {
    val rounded = BigDecimal.valueOf(value).setScale(3, RoundingMode.HALF_UP)
    return if (rounded.signum() == 0) "0" else rounded.stripTrailingZeros().toPlainString()
}

/** Keeps what can be part of a quantity while it is typed. */
fun cleanQuantity(text: String): String {
    val clean = text.replace(',', '.').filterIndexed { i, c -> c.isDigit() || c == '.' || (c == '-' && i == 0) }
    val dot = clean.indexOf('.')
    val once = if (dot < 0) clean else clean.take(dot + 1) + clean.drop(dot + 1).replace(".", "").take(3)
    return once.take(11)
}

/** A stored amount in the unit that reads best: 0.1 kg is shown as 100 g. */
fun readableAmount(amount: Double, unit: StockUnit): Pair<Double, StockUnit> {
    val smallest = unit.compatible.last()
    return if (amount < 1 && smallest != unit) unit.convert(amount, smallest)!! to smallest else amount to unit
}
