package com.example.puntodeventa.data.repository

import com.example.puntodeventa.data.local.PromotionDao
import com.example.puntodeventa.data.local.PromotionEntity
import com.example.puntodeventa.data.model.PromoKind
import com.example.puntodeventa.data.model.PromoScope
import com.example.puntodeventa.data.model.Promotion
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** The promotions of the business. (spec 26, Req 1.1) */
class PromotionRepository(private val dao: PromotionDao) {

    val all: Flow<List<Promotion>> = dao.allFlow().map { rows -> rows.mapNotNull { it.toDomain() } }

    suspend fun save(promotion: Promotion) = dao.save(
        with(promotion) {
            PromotionEntity(id, name.trim(), kind.name, value, buy, pay, scope.name, targetId, days.sorted().joinToString(""), active)
        }
    )

    suspend fun delete(id: String) = dao.delete(id)

    private fun PromotionEntity.toDomain(): Promotion? {
        val kind = PromoKind.entries.firstOrNull { it.name == kind } ?: return null
        val scope = PromoScope.entries.firstOrNull { it.name == scope } ?: return null
        return Promotion(id, name, kind, value, buy, pay, scope, targetId, days.mapNotNull { it.digitToIntOrNull() }.toSet(), active)
    }
}
