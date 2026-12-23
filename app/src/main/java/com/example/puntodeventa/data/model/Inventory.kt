package com.example.puntodeventa.data.model

import java.math.BigDecimal
import java.math.RoundingMode

/**
 * How something is counted. Units with the same [measure] convert into each other: one of this unit is
 * [size] of the smallest. The user can add more to the ones in [entries]. (spec 22)
 */
data class StockUnit(
    val id: String,
    val label: String,
    val short: String,
    val measure: String,
    val size: Double,
    /** What one of them equals, "19 L", when it is worth telling. */
    val equals: String? = null
) {
    val isCustom: Boolean get() = entries.none { it.id == id }

    /** The name of a single one: "tonelada". The user's own are said as they were written. */
    val singular: String get() = SINGULAR[id] ?: label

    /** [amount] of this unit expressed in [other], or null when they do not measure the same. */
    fun convert(amount: Double, other: StockUnit): Double? =
        if (measure == other.measure) amount * size / other.size else null

    /** What a single serving is usually measured in: grams for kilos, pieces for a dozen. */
    val small: StockUnit
        get() = if (id == CUBIC_METER.id) LITER
        else if (id == TON.id) KILO
        else entries.filter { it.measure == measure }.minByOrNull { it.size } ?: this

    /** What a new supply is counted in when a recipe spends it in this unit: grams are bought by the kilo. */
    val bought: StockUnit
        get() = when {
            isCustom || id == CUBIC_METER.id || id == TON.id -> this
            measure == KILO.measure -> KILO
            measure == LITER.measure -> LITER
            measure == PIECE.measure -> PIECE
            else -> this
        }

    companion object {
        val PIECE = StockUnit("PIECE", "Piezas", "pza", "piece", 1.0)
        val KILO = StockUnit("KILO", "Kilos", "kg", "weight", 1000.0)
        val TON = StockUnit("TON", "Toneladas", "ton", "weight", 1_000_000.0, "1000 kg")
        val GRAM = StockUnit("GRAM", "Gramos", "g", "weight", 1.0)
        val LITER = StockUnit("LITER", "Litros", "L", "volume", 1000.0)
        val MILLILITER = StockUnit("MILLILITER", "Mililitros", "ml", "volume", 1.0)
        val PACK = StockUnit("PACK", "Paquetes", "paq", "pack", 1.0)
        val BOX = StockUnit("BOX", "Cajas", "caja", "box", 1.0)
        val BAG = StockUnit("BAG", "Bolsas", "bolsa", "bag", 1.0)

        // (spec 29, Req 1)
        val CUBIC_METER = StockUnit("CUBIC_METER", "Metros cúbicos", "m³", "volume", 1_000_000.0, "1000 L")
        val DOZEN = StockUnit("DOZEN", "Docenas", "docena", "piece", 12.0, "12 pza")
        val GALLON = StockUnit("GALLON", "Galones", "gal", "volume", 3785.411784, "3.785 L")
        val FLUID_OUNCE = StockUnit("FLUID_OUNCE", "Onzas líquidas", "oz", "volume", 29.5735295625, "29.574 ml")
        val METER = StockUnit("METER", "Metros", "m", "length", 1.0)

        /** The ones that come with the app. */
        val entries = listOf(
            PIECE, DOZEN, KILO, GRAM, TON, LITER, MILLILITER, FLUID_OUNCE, GALLON, CUBIC_METER, METER, PACK, BOX, BAG
        )

        /** Those of the app and the user's [own], which win when both have the same name. (spec 29, Req 1.3) */
        fun with(own: List<StockUnit>): List<StockUnit> {
            val replaced = own.mapNotNull { parse(it.label)?.id }.toSet()
            return entries.filter { it.id !in replaced } + own
        }

        /** One of the user's own: [amount] of [base], or something of its own when there is no base. */
        fun custom(id: String, name: String, base: StockUnit?, amount: Double): StockUnit {
            val clean = name.trim()
            return if (base == null) StockUnit(id, clean, clean.lowercase(), id, 1.0)
            else StockUnit(
                id, clean, clean.lowercase(), base.measure, base.size * amount, "${quantityText(amount)} ${base.short}"
            )
        }

        fun of(id: String, units: List<StockUnit> = entries): StockUnit =
            units.firstOrNull { it.id == id } ?: entries.firstOrNull { it.id == id }
                ?: StockUnit(id, "Otra medida", "u", id, 1.0)

        /** Reads a unit written by a person or by the AI: "kg", "Kilo", "piezas"… */
        fun parse(text: String?, units: List<StockUnit> = entries): StockUnit? {
            val key = text.orEmpty().trim().lowercase().trimEnd('.')
            if (key.isEmpty()) return null
            return units.firstOrNull { unit ->
                key == unit.id.lowercase() || key == unit.short.lowercase() ||
                    key.removeSuffix("s") == unit.label.lowercase().removeSuffix("s") || key in ALIASES[unit.id].orEmpty()
            }
        }

        private val SINGULAR = mapOf(
            "PIECE" to "pieza", "DOZEN" to "docena", "KILO" to "kilo", "GRAM" to "gramo", "TON" to "tonelada",
            "LITER" to "litro", "MILLILITER" to "mililitro", "FLUID_OUNCE" to "onza líquida", "GALLON" to "galón",
            "CUBIC_METER" to "metro cúbico", "METER" to "metro", "PACK" to "paquete", "BOX" to "caja", "BAG" to "bolsa"
        )

        private val ALIASES = mapOf(
            "PIECE" to setOf("pz", "pzas", "pzs", "unidad", "unidades"),
            "KILO" to setOf("kgs", "kilogramo", "kilogramos"),
            "GRAM" to setOf("gr", "grs", "gs"),
            "TON" to setOf("tons", "tn", "t"),
            "LITER" to setOf("lt", "lts"),
            "MILLILITER" to setOf("mls"),
            "PACK" to setOf("paqs"),
            "CUBIC_METER" to setOf("m3", "mts3", "metro cúbico", "metro cubico", "metros cubicos"),
            "DOZEN" to setOf("doc", "dz"),
            "GALLON" to setOf("galón", "galon", "gals"),
            "FLUID_OUNCE" to setOf("onza", "onzas", "fl oz", "onza líquida", "onza liquida", "onzas liquidas"),
            "METER" to setOf("mt", "mts")
        )
    }
}

/** The units an amount of [unit] can be typed in. */
fun List<StockUnit>.compatibleWith(unit: StockUnit): List<StockUnit> =
    filter { it.measure == unit.measure }.ifEmpty { listOf(unit) }

/** Below this there is nothing left, whatever the rounding of the conversions says. */
const val NOTHING_LEFT = 0.0005

/** What a product does with the inventory. (Req 1.1) */
enum class StockMode(val label: String) {
    NONE("No llevar"),
    PRODUCT("Por producto"),
    RECIPE("Por receta")
}

/** A supply that can be chosen for a recipe. */
data class SupplyOption(val id: String, val name: String, val unit: StockUnit)

/** What there is to choose from while setting up an inventory. */
data class Pantry(
    val supplies: List<SupplyOption> = emptyList(),
    val units: List<StockUnit> = StockUnit.entries
)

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
                uses.isEmpty() -> "Agrega al menos un ingrediente"
                uses.any { it.name.isBlank() } -> "Falta el nombre de un ingrediente"
                uses.any { it.amount == null } ->
                    "Escribe cuánto se usa de ${uses.first { it.amount == null }.name}"
                uses.map { it.name.trim().lowercase() }.toSet().size < uses.size -> "Hay un ingrediente repetido"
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
    val smallest = unit.small
    return if (amount < 1 && smallest != unit) unit.convert(amount, smallest)!! to smallest else amount to unit
}
