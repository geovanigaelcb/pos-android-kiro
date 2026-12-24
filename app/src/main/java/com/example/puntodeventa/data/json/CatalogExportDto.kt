package com.example.puntodeventa.data.json

import kotlinx.serialization.Serializable

/**
 * Root DTO for the catalog JSON export/import.
 * Contains schema version, export timestamp, and the full catalog data.
 */
@Serializable
data class CatalogExport(
    val version: Int,
    val exportedAt: String,
    val catalog: CatalogData
)

@Serializable
data class CatalogData(
    val menuItems: List<MenuItemDto>,
    /** Units the user added, for the inventory of the products. */
    val units: List<UnitDto> = emptyList()
)

@Serializable
data class UnitDto(val id: String, val name: String, val base: String? = null, val amount: Double = 1.0)

@Serializable
data class MenuItemDto(
    val id: String,
    val emoji: String,
    val name: String,
    val categories: List<CategoryDto>
)

@Serializable
data class CategoryDto(
    val id: String,
    val name: String,
    val products: List<ProductDto>,
    /** Missing in copies saved before categories had one. */
    val emoji: String = ""
)

@Serializable
data class ProductDto(
    val id: String,
    val emoji: String,
    val name: String,
    val description: String,
    val basePrice: Double,
    val isActive: Boolean,
    val customizationGroups: List<CustomizationGroupDto>,
    /** Missing in copies saved before the inventory; empty when the product does not have one. */
    val inventory: List<InventoryUseDto>? = null,
    val cost: Double? = null,
    /** Null in copies made before it existed. (spec 30) */
    val sellsParts: Boolean? = null,
    /** 0 when it was not told; null in copies made before it existed. (spec 31) */
    val givesAmount: Double? = null,
    val givesUnit: String? = null,
    /** Empty when it is not rented; null in copies made before it existed. (spec 34) */
    val rentPer: String? = null
)

/** One supply the product spends; [own] is the stock of the product itself, which has no name. */
@Serializable
data class InventoryUseDto(
    val name: String = "",
    val unit: String,
    val amount: Double,
    val stock: Double = 0.0,
    val own: Boolean = false,
    val minStock: Double? = null,
    val cost: Double? = null
)

@Serializable
data class CustomizationGroupDto(
    val id: String,
    val groupName: String,
    val selectionType: String,
    val options: List<CustomizationOptionDto>
)

@Serializable
data class CustomizationOptionDto(
    val id: String,
    val optionName: String,
    val extraPrice: Double,
    /** The ingredient it spends; empty for none, missing in copies saved before there was one. */
    val supply: String? = null,
    val supplyUnit: String = "",
    val supplyAmount: Double = 0.0
)
