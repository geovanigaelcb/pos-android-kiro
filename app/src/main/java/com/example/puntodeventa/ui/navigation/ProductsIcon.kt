package com.example.puntodeventa.ui.navigation

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Checkroom
import androidx.compose.material.icons.filled.Construction
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Fastfood
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.LocalFlorist
import androidx.compose.material.icons.filled.LocalGroceryStore
import androidx.compose.material.icons.filled.LocalPharmacy
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.Pets
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Spa
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.ui.graphics.vector.ImageVector

/** The picture of the Productos button: not every business sells food. (spec 30, Req 4.1) */
enum class ProductsIcon(val icon: ImageVector, val label: String) {
    GENERAL(Icons.Default.Category, "General"),
    STORE(Icons.Default.Storefront, "Tienda"),
    FOOD(Icons.Default.Fastfood, "Comida"),
    COFFEE(Icons.Default.LocalCafe, "Cafetería"),
    MATERIAL(Icons.Default.Construction, "Material"),
    DELIVERY(Icons.Default.LocalShipping, "Viajes"),
    TOOLS(Icons.Default.Build, "Herramienta"),
    CLOTHES(Icons.Default.Checkroom, "Ropa"),
    GROCERIES(Icons.Default.LocalGroceryStore, "Abarrotes"),
    PHARMACY(Icons.Default.LocalPharmacy, "Farmacia"),
    BEAUTY(Icons.Default.Spa, "Belleza"),
    FLOWERS(Icons.Default.LocalFlorist, "Flores"),
    PETS(Icons.Default.Pets, "Mascotas"),
    SCHOOL(Icons.Default.School, "Papelería"),
    DEVICES(Icons.Default.Devices, "Electrónica"),
    CARS(Icons.Default.DirectionsCar, "Autos");

    companion object {
        fun of(name: String?): ProductsIcon = entries.firstOrNull { it.name == name } ?: GENERAL
    }
}
