package com.example.puntodeventa.data.model

import java.math.BigDecimal
import java.math.RoundingMode

enum class PromoKind(val label: String) {
    BUNDLE("2x1, 3x2…"),
    PERCENT("Porcentaje"),
    AMOUNT("Pesos menos")
}

enum class PromoScope(val label: String) {
    ALL("Todo"),
    CATEGORY("Una categoría"),
    PRODUCT("Un producto")
}

/** A discount that applies by itself. (spec 26, Req 1.1) */
data class Promotion(
    val id: String,
    val name: String,
    val kind: PromoKind,
    /** Percentage, or pesos off each piece. Not used by a bundle. */
    val value: Double = 0.0,
    /** Take [buy] and pay [pay]. */
    val buy: Int = 2,
    val pay: Int = 1,
    val scope: PromoScope = PromoScope.ALL,
    val targetId: String? = null,
    /** 1 = Monday … 7 = Sunday; empty means every day. */
    val days: Set<Int> = emptySet(),
    val active: Boolean = true
) {
    fun appliesOn(day: Int) = active && (days.isEmpty() || day in days)

    val offer: String
        get() = when (kind) {
            PromoKind.BUNDLE -> "${buy}x$pay"
            PromoKind.PERCENT -> "${quantityText(value)}% menos"
            PromoKind.AMOUNT -> "$${quantityText(value)} menos por pieza"
        }

    /** What is missing before it can be saved, or null when it is fine. */
    val error: String?
        get() = when {
            name.isBlank() -> "Ponle un nombre"
            kind == PromoKind.BUNDLE && (pay < 1 || buy <= pay || buy > 20) -> "Se debe llevar más de lo que paga"
            kind == PromoKind.PERCENT && (value <= 0 || value > 100) -> "El porcentaje va de 1 a 100"
            kind == PromoKind.AMOUNT && value <= 0 -> "Escribe cuántos pesos menos"
            scope != PromoScope.ALL && targetId == null -> "Elige a qué se aplica"
            else -> null
        }

    private fun covers(line: PriceLine) = when (scope) {
        PromoScope.ALL -> true
        PromoScope.CATEGORY -> line.categoryId != null && line.categoryId == targetId
        PromoScope.PRODUCT -> line.productId == targetId
    }

    /** Discount of every line, looking at the whole order for a bundle. */
    internal fun discounts(lines: List<PriceLine>): Map<String, Double> {
        val mine = lines.filter(::covers)
        return when (kind) {
            PromoKind.PERCENT -> mine.associate { it.id to cents(it.total * value / 100) }
            // Extras are always paid in full. (Req 1.3)
            PromoKind.AMOUNT -> mine.associate { it.id to cents(minOf(value, it.basePrice) * it.quantity) }
            // Only whole pieces make a bundle. (spec 30, Req 1.3)
            PromoKind.BUNDLE -> mine.flatMap { line -> List(line.quantity.toInt()) { line } }
                .sortedByDescending { it.basePrice }
                .chunked(buy).filter { it.size == buy }
                .flatMap { it.takeLast(buy - pay) }
                .groupBy { it.id }
                .mapValues { (_, free) -> cents(free.sumOf { it.basePrice }) }
        }.filterValues { it > 0 }
    }
}

/** What a line of the order needs to be priced. [total] includes its extras. */
data class PriceLine(
    val id: String,
    val productId: String,
    val categoryId: String?,
    val basePrice: Double,
    val quantity: Double,
    val total: Double
)

data class AppliedPromo(val promotion: Promotion, val perLine: Map<String, Double>) {
    val total: Double get() = cents(perLine.values.sum())
}

/** A discount typed by the cashier: a percentage or pesos. (Req 1.5) */
data class ManualDiscount(val value: Double, val isPercent: Boolean) {
    fun of(total: Double): Double = cents(if (isPercent) total * value / 100 else value).coerceIn(0.0, total)
}

/** The order with every discount worked out. */
data class OrderPrice(
    val subtotal: Double = 0.0,
    val promos: List<AppliedPromo> = emptyList(),
    val manual: Double = 0.0,
    val perLine: Map<String, Double> = emptyMap()
) {
    val discount: Double get() = cents(promos.sumOf { it.total } + manual)
    val total: Double get() = cents(subtotal - discount)
    val note: String
        get() = (promos.map { it.promotion.name } + if (manual > 0) listOf("Descuento") else emptyList()).joinToString()
}

/** Each line gets only one promotion, the one that takes the most off. (Req 1.2) */
fun applyPromotions(lines: List<PriceLine>, promotions: List<Promotion>): List<AppliedPromo> {
    val (bundles, simple) = promotions.partition { it.kind == PromoKind.BUNDLE }
    fun bestSimple(line: PriceLine): Pair<Promotion, Double>? =
        simple.mapNotNull { promo -> promo.discounts(listOf(line))[line.id]?.let { promo to it } }.maxByOrNull { it.second }

    val left = lines.toMutableList()
    val applied = mutableListOf<AppliedPromo>()
    for (bundle in bundles.sortedByDescending { it.discounts(lines).values.sum() }) {
        val perLine = bundle.discounts(left)
        val touched = left.filter { it.id in perLine }
        // The other pieces of the bundle are paid because of it, so they do not get another discount.
        val covered = left.filter { line -> bundle.discounts(listOf(line.copy(quantity = bundle.buy.toDouble()))).isNotEmpty() }
        if (touched.isEmpty() || perLine.values.sum() <= covered.sumOf { bestSimple(it)?.second ?: 0.0 }) continue
        applied += AppliedPromo(bundle, perLine)
        left -= covered.toSet()
    }
    left.mapNotNull { line -> bestSimple(line)?.let { (promo, off) -> Triple(promo, line.id, off) } }
        .groupBy { it.first }
        .forEach { (promo, rows) -> applied += AppliedPromo(promo, rows.associate { it.second to it.third }) }
    return applied
}

fun priceOf(lines: List<PriceLine>, promotions: List<Promotion>, manual: ManualDiscount? = null): OrderPrice {
    val promos = applyPromotions(lines, promotions)
    val perLine = lines.associate { line -> line.id to cents(promos.sumOf { it.perLine[line.id] ?: 0.0 }) }
    val subtotal = lines.fold(BigDecimal.ZERO) { sum, line -> sum + BigDecimal.valueOf(line.total) }
        .setScale(2, RoundingMode.HALF_UP).toDouble()
    val rest = lines.associate { it.id to cents(it.total - (perLine[it.id] ?: 0.0)) }
    val off = manual?.of(cents(rest.values.sum())) ?: 0.0
    val shares = share(off, rest)
    return OrderPrice(subtotal, promos, off, perLine.mapValues { (id, promo) -> cents(promo + (shares[id] ?: 0.0)) }.filterValues { it > 0 })
}
